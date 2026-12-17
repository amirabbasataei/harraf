package ir.harraf.app.transcription

import java.io.File

/** Turns recorded audio into text. */
interface Transcriber {
    /** Blocks, so call it off the main thread. Throws [TranscriptionException] on failure. */
    fun transcribe(audio: File): String

    /** Makes a running [transcribe] fail at once. May be called from any thread. */
    fun cancel()
}

enum class FailureReason { UNREACHABLE, UNAUTHORIZED, NO_SPEECH, AUDIO_TOO_LONG, QUOTA_EXCEEDED, SERVER_ERROR }

/** Has no message or cause on purpose: those can quote the server's reply, and so the user's text. */
class TranscriptionException(val reason: FailureReason) : Exception(reason.name)
