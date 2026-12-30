package tools.fmc.companion

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import tools.fmc.companion.wire.RpcError
import tools.fmc.companion.wire.RpcStatus

internal class SpeechService(private val context: Context, private val grants: Grants) {
    private val device = DeviceSpeech(context)
    private val hosted = WhisperSpeech(grants)

    /** audio.transcribe's finish: runs system SpeechRecognizer or Hosted according to per-app priority, with guarded fallback.
     *  Audio stays in memory and is never logged; keys and transcripts are never logged. */
    suspend fun transcribe(pkg: String, wav: ByteArray): String {
        val priority = grants.transcribePriority(pkg)
        val order = speechProviders(
            priority, grants.of(pkg)["hosted"] == true,
            SpeechProvider("system", device::recognize),
            hosted.provider(pkg),
        )
        var lastError: RpcError? = null
        for (provider in order) {
            currentCoroutineContext().ensureActive()
            val engine = provider.id
            try {
                val text = provider.recognize(wav)
                DevLog.log(context, "$pkg audio.transcribe [$engine] → OK")
                return text
            } catch (e: CancellationException) {
                throw e
            } catch (_: NoSpeechException) {
                DevLog.log(context, "$pkg audio.transcribe [$engine] → UNAVAILABLE")
                return ""
            } catch (e: RpcError) {
                DevLog.log(context, "$pkg audio.transcribe [$engine] → ${rpcStatusLabel(e.status)}")
                lastError = e
            } catch (_: Exception) {
                DevLog.log(context, "$pkg audio.transcribe [$engine] → UNAVAILABLE")
                lastError = RpcError(RpcStatus.UNAVAILABLE)
            }
        }
        throw lastError ?: RpcError(RpcStatus.DENIED)
    }

    private fun rpcStatusLabel(status: Int): String = when (status) {
        RpcStatus.OK -> "OK"
        RpcStatus.BAD_REQUEST -> "BAD_REQUEST"
        RpcStatus.DENIED -> "DENIED"
        RpcStatus.UNAVAILABLE -> "UNAVAILABLE"
        RpcStatus.ASK -> "ASK"
        RpcStatus.TOO_LARGE -> "TOO_LARGE"
        RpcStatus.NOT_FOUND -> "NOT_FOUND"
        RpcStatus.CONFLICT -> "CONFLICT"
        else -> "$status"
    }
}
