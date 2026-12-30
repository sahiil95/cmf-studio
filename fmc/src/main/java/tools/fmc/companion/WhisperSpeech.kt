package tools.fmc.companion

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import tools.fmc.companion.wire.HOSTED_BOUNDARY
import tools.fmc.companion.wire.RpcError
import tools.fmc.companion.wire.RpcStatus
import tools.fmc.companion.wire.hostedMultipart

/** One immutable destination per operation. A changed destination requires a new recording. */
internal class WhisperSpeech(private val grants: Grants) {
    fun provider(pkg: String): SpeechProvider? {
        val config = grants.endpoint(pkg) ?: return null
        return SpeechProvider("hosted") { wav ->
            val allowed = grants.of(pkg)
            if (allowed["transcription"] != true || allowed["hosted"] != true ||
                !config.matches(grants.endpoint(pkg))) throw RpcError(RpcStatus.DENIED)
            recognize(config, wav)
        }
    }

    private suspend fun recognize(config: SpeechEndpoint, wav: ByteArray): String =
        suspendCancellableCoroutine { result ->
            val request = Request.Builder().url(config.url)
                .header("Authorization", "Bearer ${config.token}")
                .header("Content-Type", "multipart/form-data; boundary=$HOSTED_BOUNDARY")
                .post(hostedMultipart(wav, config.model).toRequestBody()).build()
            val call = client.newCall(request)
            result.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    result.resumeWithException(RpcError(RpcStatus.UNAVAILABLE))
                }

                override fun onResponse(call: Call, response: Response) {
                    result.resumeWith(runCatching {
                        response.use {
                            when (it.code) {
                                401, 403 -> throw RpcError(RpcStatus.DENIED)
                                413 -> throw RpcError(RpcStatus.TOO_LARGE)
                                !in 200..299 -> throw RpcError(RpcStatus.UNAVAILABLE)
                            }
                            val source = it.body?.source() ?: throw RpcError(RpcStatus.UNAVAILABLE)
                            if (source.request(8193L)) throw RpcError(RpcStatus.TOO_LARGE)
                            source.readUtf8().trim()
                        }
                    })
                }
            })
        }

    private companion object {
        val client by lazy {
            OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
                .retryOnConnectionFailure(false).callTimeout(20, TimeUnit.SECONDS).build()
        }
    }
}
