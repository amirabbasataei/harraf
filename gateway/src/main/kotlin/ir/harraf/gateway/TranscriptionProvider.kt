package ir.harraf.gateway

import kotlinx.coroutines.delay

/** M4A audio. [seconds] is read from the file header. */
class AudioInput(val bytes: ByteArray, val seconds: Double)

/** [text] is empty when nothing was said. */
data class Transcript(val text: String, val audioSeconds: Double)

/** The message goes to the server log, so it must never contain audio or transcript text. */
class ProviderException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** One class per speech-to-text service. Its field names and errors never leave that class. */
interface TranscriptionProvider {
    /** Throws [ProviderException] when the service fails. */
    suspend fun transcribe(audio: AudioInput): Transcript
}

/** For tests and offline work. */
class FakeProvider : TranscriptionProvider {
    override suspend fun transcribe(audio: AudioInput): Transcript {
        delay(600)
        return Transcript("سلام، این یک متن آزمایشی است.", audio.seconds)
    }
}
