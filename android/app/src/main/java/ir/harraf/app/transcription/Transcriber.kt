package ir.harraf.app.transcription

import java.io.File

/** Turns recorded audio into text. Blocks, so call it off the main thread. */
interface Transcriber {
    fun transcribe(audio: File): String
}

/** Phase 0 stand-in. Phase 1 replaces it with the gateway client. */
class FakeTranscriber : Transcriber {
    override fun transcribe(audio: File): String {
        Thread.sleep(600)
        return "سلام، این یک متن آزمایشی است."
    }
}
