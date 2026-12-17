package ir.harraf.gateway

import kotlin.io.path.createTempFile
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class ConfigTest {
    private val valid = mapOf("AVALAI_API_KEY" to "key", "ACCESS_TOKENS" to "ali:aaaaaaaaaaaa, sara:bbbbbbbbbbbb")

    @Test
    fun `defaults and testers`() {
        val config = Config.from(valid)
        assertEquals("scribe_v2", config.model)
        assertEquals("127.0.0.1", config.host)
        assertEquals(mapOf("aaaaaaaaaaaa" to "ali", "bbbbbbbbbbbb" to "sara"), config.testers)
    }

    @Test
    fun `unsafe or missing settings stop the start`() {
        fun rejects(vararg changes: Pair<String, String>) {
            assertFailsWith<IllegalArgumentException> { Config.from(valid + changes) }
        }
        rejects("AVALAI_API_KEY" to "")
        rejects("ACCESS_TOKENS" to "")
        rejects("ACCESS_TOKENS" to "ali:short")
        rejects("ACCESS_TOKENS" to "ali:aaaaaaaaaaaa,sara:aaaaaaaaaaaa")
        rejects("ACCESS_TOKENS" to "ali:aaaaaaaaaaaa,ali:bbbbbbbbbbbb")
        rejects("PORT" to "web")
    }

    @Test
    fun `a code without a name is explained, not printed`() {
        val error = assertFailsWith<IllegalArgumentException> { Config.from(valid + ("ACCESS_TOKENS" to "44ca1d2d")) }
        assertContains(error.message!!, "name:code")
        assertFalse("44ca1d2d" in error.message!!)
    }

    @Test
    fun `the fake provider needs no key`() {
        assertEquals("fake", Config.from(valid + mapOf("AVALAI_API_KEY" to "", "STT_PROVIDER" to "fake")).provider)
    }

    @Test
    fun `reads a dot env file`() {
        val file = createTempFile().apply { writeText("# note\n\nA=1\nB = \"x=y\" \nC=\n") }
        assertEquals(mapOf("A" to "1", "B" to "x=y", "C" to ""), readDotEnv(file.toFile()))
    }
}
