package ir.harraf.app.transcription

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class GatewayClientTest {
    private val server = MockWebServer()
    private val audio = File.createTempFile("clip", ".m4a").apply { writeText("AUDIO") }
    private var token = "code"
    private val client by lazy { GatewayClient(server.url("/").toString().removeSuffix("/")) { token } }

    @Before
    fun start() = server.start()

    @After
    fun stop() {
        server.close()
        audio.delete()
    }

    private fun answer(status: Int, body: String) = server.enqueue(MockResponse(code = status, body = body))

    private fun failure() = assertThrows(TranscriptionException::class.java) { client.transcribe(audio) }.reason

    @Test
    fun `sends the clip and returns the text`() {
        answer(200, """{"text":"سلام","audio_seconds":7.4,"later":true}""")
        assertEquals("سلام", client.transcribe(audio))
        val request = server.takeRequest()
        assertEquals("POST /v1/transcribe", "${request.method} ${request.url.encodedPath}")
        assertEquals("Bearer code", request.headers["Authorization"])
        val body = request.body!!.utf8()
        assertTrue(body.contains("name=\"file\"; filename=\"audio.m4a\""))
        assertTrue(body.contains("AUDIO"))
    }

    @Test
    fun `every gateway error has its own reason`() {
        val expected = mapOf(
            "unauthorized" to FailureReason.UNAUTHORIZED,
            "no_speech" to FailureReason.NO_SPEECH,
            "audio_too_long" to FailureReason.AUDIO_TOO_LONG,
            "quota_exceeded" to FailureReason.QUOTA_EXCEEDED,
            "provider_unavailable" to FailureReason.SERVER_ERROR,
            "something_new" to FailureReason.SERVER_ERROR,
        )
        expected.forEach { (code, reason) ->
            answer(400, """{"error":"$code"}""")
            assertEquals(reason, failure())
        }
    }

    @Test
    fun `an unexpected page is a server error`() {
        answer(502, "<html>")
        assertEquals(FailureReason.SERVER_ERROR, failure())
        answer(200, "<html>")
        assertEquals(FailureReason.SERVER_ERROR, failure())
    }

    @Test
    fun `a code that cannot be a header is refused, not a crash`() {
        token = "کد۱۲۳"
        assertEquals(FailureReason.UNAUTHORIZED, failure())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `no connection`() {
        client
        server.close()
        assertEquals(FailureReason.UNREACHABLE, failure())
    }

    @Test(timeout = 10_000)
    fun `cancel ends a waiting request`() {
        server.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
        thread {
            server.takeRequest(5, TimeUnit.SECONDS)
            client.cancel()
        }
        assertEquals(FailureReason.UNREACHABLE, failure())
    }
}
