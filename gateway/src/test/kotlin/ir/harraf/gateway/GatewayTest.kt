package ir.harraf.gateway

import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class GatewayTest {
    private val code = "aaaaaaaaaaaa"
    private val usageFile = Files.createTempDirectory("usage").resolve("usage.csv").toFile()
    private val config = Config.from(
        mapOf("STT_PROVIDER" to "fake", "ACCESS_TOKENS" to "ali:$code", "DAILY_SECONDS_PER_USER" to "100"),
    )

    private class StubProvider(val text: String? = "سلام") : TranscriptionProvider {
        var calls = 0
        override suspend fun transcribe(audio: AudioInput): Transcript {
            calls++
            return Transcript(text ?: throw ProviderException("down"), audio.seconds)
        }
    }

    private fun gatewayTest(provider: TranscriptionProvider, test: suspend ApplicationTestBuilder.() -> Unit) =
        testApplication {
            application { gateway(config, provider, UsageLog(usageFile, config.dailySecondsPerUser)) }
            test()
        }

    private suspend fun ApplicationTestBuilder.send(
        audio: ByteArray = fakeM4a(7.4),
        token: String? = code,
        field: String = "file",
    ): HttpResponse = client.submitFormWithBinaryData(
        "/v1/transcribe",
        formData {
            append(field, audio, Headers.build { append(HttpHeaders.ContentDisposition, "filename=\"a.m4a\"") })
        },
    ) { if (token != null) header("Authorization", "Bearer $token") }

    private suspend fun assertReply(status: Int, body: String, response: HttpResponse) {
        assertEquals(status, response.status.value)
        assertEquals(body, response.bodyAsText())
    }

    @Test
    fun `returns the text and logs the seconds but not the text`() = gatewayTest(StubProvider()) {
        assertReply(200, """{"text":"سلام","audio_seconds":7.4}""", send())
        val line = usageFile.readLines()[1]
        assertEquals(listOf("ali", "7.40", "fake", "scribe_v2", "ok"), line.split(',').subList(1, 6))
    }

    @Test
    fun `bad requests never reach the provider`() {
        val provider = StubProvider()
        gatewayTest(provider) {
            assertReply(401, """{"error":"unauthorized"}""", send(token = null))
            assertReply(401, """{"error":"unauthorized"}""", send(token = "wrong"))
            assertReply(413, """{"error":"audio_too_long"}""", send(fakeM4a(66.0)))
            assertReply(413, """{"error":"audio_too_long"}""", send(ByteArray(3_000_000)))
            assertReply(400, """{"error":"invalid_request"}""", send("not audio".toByteArray()))
            assertReply(400, """{"error":"invalid_request"}""", send(field = "other"))
            val noForm = client.post("/v1/transcribe") { header("Authorization", "Bearer $code") }
            assertReply(400, """{"error":"invalid_request"}""", noForm)
        }
        assertEquals(0, provider.calls)
    }

    @Test
    fun `silence is an error but is counted`() = gatewayTest(StubProvider("")) {
        assertReply(422, """{"error":"no_speech"}""", send())
        assertEquals("no_speech", usageFile.readLines()[1].split(',')[5])
    }

    @Test
    fun `provider failures are not counted`() = gatewayTest(StubProvider(null)) {
        repeat(3) { assertReply(502, """{"error":"provider_unavailable"}""", send(fakeM4a(60.0))) }
        assertEquals(1, usageFile.readLines().size)
    }

    @Test
    fun `stops at the daily limit`() = gatewayTest(StubProvider()) {
        assertEquals(200, send(fakeM4a(60.0)).status.value)
        assertReply(429, """{"error":"quota_exceeded"}""", send(fakeM4a(60.0)))
        assertEquals(200, send(fakeM4a(30.0)).status.value)
    }
}
