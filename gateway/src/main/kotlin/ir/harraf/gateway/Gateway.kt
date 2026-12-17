package ir.harraf.gateway

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.contentType
import io.ktor.server.request.header
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class TranscribeReply(val text: String, @SerialName("audio_seconds") val audioSeconds: Double)

@Serializable
private data class ErrorReply(val error: String)

/** The only errors the app knows about. Adding one needs an app update. */
enum class ApiError(val status: HttpStatusCode) {
    INVALID_REQUEST(HttpStatusCode.BadRequest),
    UNAUTHORIZED(HttpStatusCode.Unauthorized),
    AUDIO_TOO_LONG(HttpStatusCode.PayloadTooLarge),
    NO_SPEECH(HttpStatusCode.UnprocessableEntity),
    QUOTA_EXCEEDED(HttpStatusCode.TooManyRequests),
    PROVIDER_UNAVAILABLE(HttpStatusCode.BadGateway),
}

/** A minute of the app's audio is about 250 KB. */
private const val MAX_UPLOAD_BYTES = 2_000_000L

fun Application.gateway(config: Config, provider: TranscriptionProvider, usage: UsageLog) {
    install(ContentNegotiation) { json() }
    routing {
        get("/health") { call.respondText("ok") }
        post("/v1/transcribe") {
            val user = config.testers[call.bearerToken()] ?: return@post call.fail(ApiError.UNAUTHORIZED)
            val bytes = call.receiveAudio() ?: return@post call.fail(ApiError.INVALID_REQUEST)
            if (bytes.size > MAX_UPLOAD_BYTES) return@post call.fail(ApiError.AUDIO_TOO_LONG)
            val seconds = m4aSeconds(bytes) ?: return@post call.fail(ApiError.INVALID_REQUEST)
            if (seconds > config.maxClipSeconds) return@post call.fail(ApiError.AUDIO_TOO_LONG)
            val reservation = usage.reserve(user, seconds) ?: return@post call.fail(ApiError.QUOTA_EXCEEDED)

            val startedAt = System.nanoTime()
            val transcript = try {
                provider.transcribe(AudioInput(bytes, seconds))
            } catch (e: Throwable) {
                usage.release(reservation)
                if (e !is ProviderException) throw e
                log.warn("transcription failed for {}: {}", user, e.message)
                return@post call.fail(ApiError.PROVIDER_UNAVAILABLE)
            }
            val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000

            // Silence is counted too: the provider charges for it.
            val outcome = if (transcript.text.isBlank()) "no_speech" else "ok"
            withContext(Dispatchers.IO) {
                usage.record(reservation, transcript.audioSeconds, config.provider, config.model, outcome, elapsedMs)
            }
            log.info("{} {} {} s in {} ms", user, outcome, transcript.audioSeconds, elapsedMs)
            if (transcript.text.isBlank()) return@post call.fail(ApiError.NO_SPEECH)
            call.respond(TranscribeReply(transcript.text, transcript.audioSeconds))
        }
    }
}

private suspend fun ApplicationCall.fail(error: ApiError) =
    respond(error.status, ErrorReply(error.name.lowercase()))

private fun ApplicationCall.bearerToken(): String? =
    request.header(HttpHeaders.Authorization)?.takeIf { it.startsWith("Bearer ") }?.removePrefix("Bearer ")?.trim()

/** The `file` field, cut off just past the size limit. Null when there is none. */
private suspend fun ApplicationCall.receiveAudio(): ByteArray? {
    if (!request.contentType().match(ContentType.MultiPart.FormData)) return null
    var audio: ByteArray? = null
    receiveMultipart().forEachPart { part ->
        if (part is PartData.FileItem && part.name == "file" && audio == null) {
            audio = part.provider().readBuffer(MAX_UPLOAD_BYTES + 1).readByteArray()
        }
        part.release()
    }
    return audio
}
