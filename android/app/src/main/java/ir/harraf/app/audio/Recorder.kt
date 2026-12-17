package ir.harraf.app.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.io.File

data class Recording(
    /** The caller deletes it as soon as it is no longer needed. */
    val file: File,
    val durationMs: Long,
    /** 0 to 32767. Zero means Android delivered silence, which is how blocked background recording looks. */
    val peakAmplitude: Int,
    /** Android reported that it muted us. Only known on Android 10+. */
    val silencedBySystem: Boolean,
)

/** Records M4A (AAC, 16 kHz, mono). Use from the main thread. */
class Recorder(private val context: Context) {
    private val handler = Handler(Looper.getMainLooper())
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L
    private var peak = 0
    private var silenced = false

    private val poll = object : Runnable {
        override fun run() {
            sample()
            handler.postDelayed(this, 100)
        }
    }

    /** Throws if the microphone cannot be opened. */
    fun start() {
        check(recorder == null) { "already recording" }
        val new = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        // A new file each time: a cancelled clip may still be uploading.
        val output = File.createTempFile(PREFIX, ".m4a", context.cacheDir)
        try {
            new.setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            new.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            new.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            new.setAudioChannels(1)
            new.setAudioSamplingRate(16_000)
            new.setAudioEncodingBitRate(32_000)
            new.setOutputFile(output.path)
            new.prepare()
            new.start()
        } catch (e: Exception) {
            new.release()
            output.delete()
            throw e
        }
        recorder = new
        file = output
        startedAt = SystemClock.elapsedRealtime()
        peak = 0
        silenced = false
        handler.postDelayed(poll, 100)
    }

    /** Returns null when the recording was too short to contain anything. */
    fun stop(): Recording? {
        val current = recorder ?: return null
        val output = file ?: return null
        handler.removeCallbacks(poll)
        sample()
        recorder = null
        val duration = SystemClock.elapsedRealtime() - startedAt
        return try {
            current.stop()
            Recording(output, duration, peak, silenced)
        } catch (_: RuntimeException) {
            // MediaRecorder throws when it is stopped before any audio arrived.
            output.delete()
            null
        } finally {
            current.release()
        }
    }

    private fun sample() {
        val current = recorder ?: return
        peak = maxOf(peak, current.maxAmplitude)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            current.activeRecordingConfiguration?.isClientSilenced == true
        ) {
            silenced = true
        }
    }

    /** Removes clips left behind when the app was killed. */
    fun deleteLeftovers() {
        context.cacheDir.listFiles { file -> file.name.startsWith(PREFIX) }?.forEach { it.delete() }
    }

    private companion object {
        const val PREFIX = "recording"
    }
}
