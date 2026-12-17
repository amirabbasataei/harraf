package ir.harraf.gateway

import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * Audio seconds used by each tester: one CSV line per transcription, and the daily limit.
 * Never add audio or transcript text to it.
 */
class UsageLog(
    private val file: File,
    private val dailySeconds: Double,
    private val clock: Clock = Clock.systemUTC(),
) {
    class Reservation internal constructor(internal val day: LocalDate, val user: String, internal val seconds: Double)

    private val used = mutableMapOf<Pair<LocalDate, String>, Double>()

    init {
        if (file.exists()) {
            // A line cut short by a crash is skipped.
            file.readLines().drop(1).map { it.split(',') }.filter { it.size == COLUMNS }.forEach { line ->
                add(Instant.parse(line[0]).atZone(TEHRAN).toLocalDate(), line[1], line[2].toDouble())
            }
        } else {
            file.absoluteFile.parentFile.mkdirs()
            file.writeText("time,user,audio_seconds,provider,model,outcome,elapsed_ms\n")
        }
    }

    /** Holds the seconds while the clip is transcribed. Null when that would pass the daily limit. */
    @Synchronized
    fun reserve(user: String, seconds: Double): Reservation? {
        val day = clock.instant().atZone(TEHRAN).toLocalDate()
        if ((used[day to user] ?: 0.0) + seconds > dailySeconds) return null
        add(day, user, seconds)
        return Reservation(day, user, seconds)
    }

    /** Gives the seconds back after a failure. */
    @Synchronized
    fun release(reservation: Reservation) = add(reservation.day, reservation.user, -reservation.seconds)

    /** Replaces the reservation with what was really used. */
    @Synchronized
    fun record(
        reservation: Reservation,
        seconds: Double,
        provider: String,
        model: String,
        outcome: String,
        elapsedMs: Long,
    ) {
        add(reservation.day, reservation.user, seconds - reservation.seconds)
        val rounded = String.format(Locale.ROOT, "%.2f", seconds)
        file.appendText("${clock.instant()},${reservation.user},$rounded,$provider,$model,$outcome,$elapsedMs\n")
    }

    private fun add(day: LocalDate, user: String, seconds: Double) {
        used.merge(day to user, seconds, Double::plus)
    }

    private companion object {
        const val COLUMNS = 7
        val TEHRAN: ZoneId = ZoneId.of("Asia/Tehran")
    }
}
