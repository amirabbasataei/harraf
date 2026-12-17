package ir.harraf.gateway

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class AvalAiProviderTest {
    private val audio = AudioInput("AUDIO".toByteArray(), 3.0)

    private fun answer(body: String, status: HttpStatusCode = HttpStatusCode.OK) = runBlocking {
        AvalAiProvider("key", "scribe_v2", MockEngine { respond(body, status) }).transcribe(audio)
    }

    @Test
    fun `sends the documented request`() = runBlocking {
        val engine = MockEngine { respond("""{"text":"سلام"}""") }
        AvalAiProvider("key", "scribe_v2", engine).transcribe(audio)
        val request = engine.requestHistory.single()
        assertEquals("https://api.avalai.ir/v1/audio/transcriptions", request.url.toString())
        assertEquals("Bearer key", request.headers["Authorization"])
        val body = String(request.body.toByteArray()).replace("\"", "")
        assertContains(body, "name=model")
        assertContains(body, "scribe_v2")
        assertContains(body, "name=file; filename=audio.m4a")
        assertContains(body, "AUDIO")
    }

    @Test
    fun `uses the reported duration, or else the file's own`() {
        assertEquals(Transcript("سلام", 3.5), answer("""{"text":" سلام ","duration":3.5,"words":[]}"""))
        assertEquals(Transcript("سلام", 3.0), answer("""{"text":"سلام"}"""))
    }

    @Test
    fun `sound tags alone are not speech`() {
        assertEquals("", answer("""{"text":"(موسیقی) [noise]."}""").text)
        assertEquals("سلام (خنده)", answer("""{"text":"سلام (خنده)"}""").text)
    }

    @Test
    fun `errors keep the code but never the body`() {
        val error = assertFailsWith<ProviderException> {
            answer("""{"error":{"message":"secret","code":"insufficient_quota"}}""", HttpStatusCode.TooManyRequests)
        }
        assertEquals("AvalAI answered 429 insufficient_quota", error.message)
        assertFalse(assertFailsWith<ProviderException> { answer("secret text") }.message!!.contains("secret"))
        assertFailsWith<ProviderException> { answer("<html>", HttpStatusCode.BadGateway) }
        assertFailsWith<ProviderException> { answer("""{"words":[]}""") }
    }

    @Test
    fun `a broken connection is a provider failure`() {
        assertFailsWith<ProviderException> {
            runBlocking { AvalAiProvider("key", "m", MockEngine { throw IOException() }).transcribe(audio) }
        }
    }
}
