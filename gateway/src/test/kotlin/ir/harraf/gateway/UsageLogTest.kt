package ir.harraf.gateway

import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class UsageLogTest {
    private val file = Files.createTempDirectory("usage").resolve("data/usage.csv").toFile()

    private fun log(time: String = "2026-12-17T10:00:00Z") =
        UsageLog(file, dailySeconds = 100.0, Clock.fixed(Instant.parse(time), ZoneOffset.UTC))

    private fun UsageLog.use(user: String, seconds: Double) =
        record(assertNotNull(reserve(user, seconds)), seconds, "fake", "m", "ok", 5)

    @Test
    fun `clips being transcribed count towards the limit`() {
        val log = log()
        val first = assertNotNull(log.reserve("ali", 60.0))
        assertNull(log.reserve("ali", 60.0))
        assertNotNull(log.reserve("sara", 60.0))
        log.release(first)
        assertNotNull(log.reserve("ali", 60.0))
    }

    @Test
    fun `what was really used replaces the reservation`() {
        val log = log()
        log.record(assertNotNull(log.reserve("ali", 90.0)), 10.0, "fake", "m", "ok", 5)
        assertNotNull(log.reserve("ali", 90.0))
    }

    @Test
    fun `the limit survives a restart and ends at midnight in Tehran`() {
        log().use("ali", 80.0)
        file.appendText("2026-12-17T10:0") // Cut short by a crash.
        assertNull(log().reserve("ali", 30.0))
        assertNull(log("2026-12-17T20:29:00Z").reserve("ali", 30.0))
        assertNotNull(log("2026-12-17T20:31:00Z").reserve("ali", 30.0))
    }

    @Test
    fun `one line per transcription`() {
        log().use("ali", 7.4)
        assertEquals("2026-12-17T10:00:00Z,ali,7.40,fake,m,ok,5", file.readLines()[1])
    }
}
