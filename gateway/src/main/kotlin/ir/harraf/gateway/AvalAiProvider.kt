package ir.harraf.gateway

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** https://docs.avalai.ir/en/api-reference/audio */
class AvalAiProvider(
    private val apiKey: String,
    private val model: String,
    engine: HttpClientEngine,
) : TranscriptionProvider {
    private val client = HttpClient(engine) {
        install(HttpTimeout) {
            connectTimeoutMillis = 10_000
            requestTimeoutMillis = 45_000
        }
    }

    override suspend fun transcribe(audio: AudioInput): Transcript {
        try {
            val response = client.submitFormWithBinaryData(
                url = "https://api.avalai.ir/v1/audio/transcriptions",
                formData = formData {
                    append("model", model)
                    append(
                        "file",
                        audio.bytes,
                        Headers.build {
                            append(HttpHeaders.ContentType, "audio/mp4")
                            append(HttpHeaders.ContentDisposition, "filename=\"audio.m4a\"")
                        },
                    )
                },
            ) { bearerAuth(apiKey) }
            val body = response.bodyAsText()
            if (!response.status.isSuccess()) {
                throw ProviderException("AvalAI answered ${response.status.value} ${errorCode(body)}")
            }
            val json = Json.parseToJsonElement(body).jsonObject
            val text = json["text"]?.jsonPrimitive?.contentOrNull
                ?: throw ProviderException("AvalAI answered without text")
            return Transcript(withoutLoneSoundTags(text), json["duration"].number() ?: audio.seconds)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ProviderException) {
            throw e
        } catch (e: Exception) {
            // Only the type: a parser's message can quote the transcript.
            throw ProviderException("AvalAI request failed: ${e.javaClass.simpleName}")
        }
    }

    private fun errorCode(body: String): String = try {
        val error = Json.parseToJsonElement(body).jsonObject["error"] as JsonObject
        error["code"]?.jsonPrimitive?.contentOrNull.orEmpty()
    } catch (_: Exception) {
        ""
    }

    private fun JsonElement?.number(): Double? = (this as? JsonPrimitive)?.doubleOrNull
}

/** Scribe describes sounds in brackets, such as "(music)". With nothing else in the text, nobody spoke. */
internal fun withoutLoneSoundTags(text: String): String {
    val rest = text.replace(Regex("""\([^()]*\)|\[[^\[\]]*]"""), "")
    return if (rest.none { it.isLetterOrDigit() }) "" else text.trim()
}
