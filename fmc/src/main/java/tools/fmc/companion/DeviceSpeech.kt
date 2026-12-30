package tools.fmc.companion

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import tools.fmc.companion.wire.RpcError
import tools.fmc.companion.wire.RpcStatus

internal class NoSpeechException : Exception()

internal class DeviceSpeech(private val context: Context) {
    @android.annotation.TargetApi(33)
    private suspend fun installedLanguage(recognizer: SpeechRecognizer): String {
        val locale = java.util.Locale.getDefault()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
        val languages = withTimeoutOrNull(1500) {
            suspendCancellableCoroutine<List<String>> { reply ->
                recognizer.checkRecognitionSupport(intent, context.mainExecutor, object : android.speech.RecognitionSupportCallback {
                    override fun onSupportResult(result: android.speech.RecognitionSupport) {
                        if (reply.isActive) reply.resume(result.installedOnDeviceLanguages)
                    }
                    override fun onError(error: Int) {
                        if (reply.isActive) reply.resume(emptyList())
                    }
                })
            }
        }.orEmpty()
        val selected = speechLocale(locale, languages)
        return selected
    }

    /** On-device / system SpeechRecognizer via EXTRA_AUDIO_SOURCE (API 33+) on the main looper. */
    suspend fun recognize(wav: ByteArray): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) throw RpcError(RpcStatus.UNAVAILABLE)
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) throw RpcError(RpcStatus.UNAVAILABLE)
        val pcmOffset = if (wav.size > 44 && wav.copyOfRange(0, 4).contentEquals("RIFF".toByteArray())) 44 else 0
        if (wav.size <= pcmOffset) throw RpcError(RpcStatus.BAD_REQUEST)
        val pcm16k = upsample8kTo16k(wav, pcmOffset)
        return withContext(Dispatchers.Main.immediate) {
            val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            val language = try {
                installedLanguage(recognizer)
            } catch (e: Throwable) {
                recognizer.destroy()
                throw e
            }
            val pipe = ParcelFileDescriptor.createPipe()
            val readPfd = pipe[0]
            val writePfd = pipe[1]
            val readySignal = CompletableDeferred<Unit>()
            var lastPartial = ""
            val writer = launch(Dispatchers.IO) {
                runCatching {
                    withTimeoutOrNull(500) { readySignal.await() }
                    ParcelFileDescriptor.AutoCloseOutputStream(writePfd).use { out ->
                        var pos = 0
                        val chunk = 3200
                        while (pos < pcm16k.size) {
                            val n = minOf(chunk, pcm16k.size - pos)
                            out.write(pcm16k, pos, n)
                            out.flush()
                            pos += n
                            if (pos < pcm16k.size) delay(15)
                        }
                    }
                }
            }
            try {
                withTimeoutOrNull(20_000) {
                    suspendCancellableCoroutine { cont ->
                        recognizer.setRecognitionListener(object : RecognitionListener {
                            override fun onReadyForSpeech(params: Bundle?) { readySignal.complete(Unit) }
                            override fun onBeginningOfSpeech() {}
                            override fun onRmsChanged(rmsdB: Float) {}
                            override fun onBufferReceived(buffer: ByteArray?) {}
                            override fun onEndOfSpeech() {}
                            override fun onPartialResults(partialResults: Bundle?) {
                                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
                                if (partial.isNotEmpty()) lastPartial = partial
                            }
                            override fun onEvent(eventType: Int, params: Bundle?) {}
                            override fun onError(error: Int) {
                                readySignal.complete(Unit)
                                if (!cont.isActive) return
                                if (error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) {
                                    DevLog.log(context, "Offline speech pack missing ($language)")
                                    android.widget.Toast.makeText(context, "Download offline speech for $language, then retry.", android.widget.Toast.LENGTH_LONG).show()
                                }
                                val isNoSpeech = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                                if (isNoSpeech && lastPartial.isNotEmpty()) {
                                    cont.resume(lastPartial)
                                } else if (isNoSpeech) {
                                    cont.resumeWithException(NoSpeechException())
                                } else {
                                    val status = if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) RpcStatus.DENIED else RpcStatus.UNAVAILABLE
                                    cont.resumeWithException(RpcError(status))
                                }
                            }
                            override fun onResults(results: Bundle?) {
                                readySignal.complete(Unit)
                                if (!cont.isActive) return
                                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
                                    .ifEmpty { lastPartial }
                                if (text.isEmpty()) {
                                    cont.resumeWithException(NoSpeechException())
                                } else {
                                    cont.resume(text)
                                }
                            }
                        })
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readPfd)
                            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, 16000)
                        }
                        recognizer.startListening(intent)
                    }
                } ?: throw RpcError(RpcStatus.UNAVAILABLE)
            } finally {
                readySignal.complete(Unit)
                writer.cancel()
                runCatching { recognizer.cancel() }
                runCatching { recognizer.destroy() }
                runCatching { readPfd.close() }
                runCatching { writePfd.close() }
            }
        }
    }

    /** Peak-normalizes (up to 8x) and linearly upsamples 8 kHz mono PCM16 LE to 16 kHz mono PCM16 LE. */
    private fun upsample8kTo16k(wav: ByteArray, offset: Int): ByteArray {
        val sampleCount = (wav.size - offset) / 2
        if (sampleCount <= 0) return ByteArray(0)
        var peak = 0
        for (i in 0 until sampleCount) {
            val idx = offset + i * 2
            val s = ((wav[idx].toInt() and 0xFF) or (wav[idx + 1].toInt() shl 8)).toShort().toInt()
            val abs = if (s < 0) -s else s
            if (abs > peak) peak = abs
        }
        val gain = if (peak in 1 until 24_000) minOf(8.0, 24_000.0 / peak) else 1.0
        val out = ByteArray(sampleCount * 4)
        for (i in 0 until sampleCount) {
            val idx = offset + i * 2
            val raw0 = ((wav[idx].toInt() and 0xFF) or (wav[idx + 1].toInt() shl 8)).toShort().toInt()
            val raw1 = if (i + 1 < sampleCount) {
                ((wav[idx + 2].toInt() and 0xFF) or (wav[idx + 3].toInt() shl 8)).toShort().toInt()
            } else {
                raw0
            }
            val s0 = (raw0 * gain).toInt().coerceIn(-32768, 32767)
            val s1 = (raw1 * gain).toInt().coerceIn(-32768, 32767)
            val mid = (s0 + s1) / 2
            val o = i * 4
            out[o] = (s0 and 0xFF).toByte()
            out[o + 1] = ((s0 ushr 8) and 0xFF).toByte()
            out[o + 2] = (mid and 0xFF).toByte()
            out[o + 3] = ((mid ushr 8) and 0xFF).toByte()
        }
        return out
    }
}
