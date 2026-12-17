package ir.harraf.app.transcription

import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Talks to our own gateway. The contract is in PLAN.md. */
class GatewayClient(private val baseUrl: String, private val accessToken: () -> String) : Transcriber {
    @Serializable
    private class Reply(val text: String)

    @Serializable
    private class ErrorReply(val error: String)

    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        // The gateway gives the provider 45 seconds. callTimeout is the limit that counts.
        .readTimeout(0, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()

    override fun transcribe(audio: File): String {
        val token = accessToken()
        // A header cannot hold other characters, such as Persian digits.
        if (token.any { it !in '!'..'~' }) throw TranscriptionException(FailureReason.UNAUTHORIZED)

        val request = Request.Builder()
            .url("$baseUrl/v1/transcribe")
            .header("Authorization", "Bearer $token")
            .post(
                MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("file", "audio.m4a", audio.asRequestBody("audio/mp4".toMediaType()))
                    .build(),
            )
            .build()
        val (successful, body) = try {
            http.newCall(request).execute().use { it.isSuccessful to it.body.string() }
        } catch (_: IOException) {
            throw TranscriptionException(FailureReason.UNREACHABLE)
        }
        if (!successful) throw TranscriptionException(failureReason(body))
        return try {
            json.decodeFromString<Reply>(body).text
        } catch (_: SerializationException) {
            throw TranscriptionException(FailureReason.SERVER_ERROR)
        }
    }

    override fun cancel() = http.dispatcher.cancelAll()

    private fun failureReason(body: String): FailureReason {
        val code = try {
            json.decodeFromString<ErrorReply>(body).error
        } catch (_: SerializationException) {
            null
        }
        return when (code) {
            "unauthorized" -> FailureReason.UNAUTHORIZED
            "no_speech" -> FailureReason.NO_SPEECH
            "audio_too_long" -> FailureReason.AUDIO_TOO_LONG
            "quota_exceeded" -> FailureReason.QUOTA_EXCEEDED
            else -> FailureReason.SERVER_ERROR
        }
    }
}
