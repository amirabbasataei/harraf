package ir.harraf.app.overlay

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Point
import android.graphics.Rect
import android.net.ConnectivityManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import ir.harraf.app.BuildConfig
import ir.harraf.app.DiagLog
import ir.harraf.app.R
import ir.harraf.app.Settings
import ir.harraf.app.audio.MicAccess
import ir.harraf.app.audio.Recorder
import ir.harraf.app.insertion.InsertOutcome
import ir.harraf.app.insertion.TextInserter
import ir.harraf.app.transcription.FailureReason
import ir.harraf.app.transcription.GatewayClient
import ir.harraf.app.transcription.Transcriber
import ir.harraf.app.transcription.TranscriptionException
import ir.harraf.app.ui.MainActivity
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Shows the button next to focused text fields, and runs record -> transcribe -> insert. */
class DictationService : AccessibilityService() {
    private enum class State { IDLE, STARTING, RECORDING, PROCESSING }

    private val main = Handler(Looper.getMainLooper())
    private var worker: ExecutorService? = null
    private lateinit var settings: Settings
    private lateinit var button: FloatingButton
    private lateinit var recorder: Recorder
    private lateinit var inserter: TextInserter
    private lateinit var transcriber: Transcriber
    private var state = State.IDLE

    /** Changes when a dictation is cancelled, so that its late result is dropped. */
    @Volatile
    private var job = 0

    private val refresh = Runnable { refreshButton() }
    private val stopAtLimit = Runnable { finishRecording() }
    private val startTimeout = Runnable { failStart("timed out") }
    private val clearError = Runnable { button.setLook(FloatingButton.Look.IDLE) }

    override fun onServiceConnected() {
        settings = Settings(this)
        button = FloatingButton(this, ::onTap, ::cancel)
        recorder = Recorder(this).apply { deleteLeftovers() }
        transcriber = GatewayClient(BuildConfig.GATEWAY_URL) { settings.accessToken }
        inserter = TextInserter(this)
        worker = Executors.newSingleThreadExecutor()
        DiagLog.add("service connected, ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
        refreshButton()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        // Focus and the keyboard settle a little after the event that announces them.
        main.removeCallbacks(refresh)
        main.postDelayed(refresh, 120)
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        if (worker != null) {
            cancel()
            button.hide()
            worker?.shutdownNow()
            worker = null
            DiagLog.add("service disconnected")
        }
        main.removeCallbacksAndMessages(null)
        return super.onUnbind(intent)
    }

    private fun refreshButton() {
        if (worker == null) return
        val field = focusedField()
        if (field.password) {
            cancel()
            button.hide()
            return
        }
        val keyboardTop = keyboardTop()
        if (keyboardTop != null && (field.editable || state != State.IDLE)) {
            button.showAbove(keyboardTop, screenHeight())
        } else if (state == State.IDLE) {
            button.hide()
        }
        // Otherwise a dictation is running: leave the button where it is, so it can be stopped.
    }

    private fun focusedField(): FieldInfo {
        val node = findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        val editorType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            inputMethod?.takeIf { it.currentInputStarted }?.currentInputEditorInfo?.inputType ?: 0
        } else {
            0
        }
        return FieldInfo(
            editable = node?.isEditable == true || editorType != 0,
            password = node?.isPassword == true || isPasswordInputType(editorType),
        )
    }

    private fun keyboardTop(): Int? {
        val keyboard = windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } ?: return null
        return Rect().also(keyboard::getBoundsInScreen).top
    }

    private fun screenHeight(): Int {
        val manager = getSystemService(WindowManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return manager.maximumWindowMetrics.bounds.height()
        @Suppress("DEPRECATION")
        return Point().also(manager.defaultDisplay::getRealSize).y
    }

    private fun onTap() {
        when (state) {
            State.IDLE -> startRecording()
            State.RECORDING -> finishRecording()
            State.STARTING, State.PROCESSING -> Unit
        }
    }

    private fun startRecording() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            openSetup(R.string.toast_need_mic)
            return
        }
        if (settings.accessToken.isEmpty()) {
            openSetup(R.string.toast_need_code)
            return
        }
        main.removeCallbacks(clearError)
        val mode = settings.recordMode
        DiagLog.add("record start, mode $mode, app ${rootInActiveWindow?.packageName}")
        state = State.STARTING
        main.postDelayed(startTimeout, 3_000)
        MicAccess.acquire(this, mode) { error ->
            if (state != State.STARTING) return@acquire
            if (error != null) {
                failStart("refused: $error")
                return@acquire
            }
            try {
                recorder.start()
            } catch (e: Exception) {
                failStart("recorder: $e")
                return@acquire
            }
            main.removeCallbacks(startTimeout)
            state = State.RECORDING
            button.setLook(FloatingButton.Look.RECORDING)
            main.postDelayed(stopAtLimit, MAX_RECORDING_MS)
        }
    }

    private fun openSetup(message: Int) {
        toast(message)
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun failStart(reason: String) {
        DiagLog.add("record FAILED, $reason")
        fail(R.string.toast_record_failed)
    }

    private fun finishRecording() {
        if (state != State.RECORDING) return
        main.removeCallbacks(stopAtLimit)
        val recording = recorder.stop()
        MicAccess.release(this)

        if (recording == null) {
            DiagLog.add("record too short")
            fail(R.string.toast_too_short)
            return
        }
        DiagLog.add(
            "recorded ${recording.durationMs} ms, ${recording.file.length() / 1024} KB, " +
                "peak ${recording.peakAmplitude}, silenced ${recording.silencedBySystem}",
        )
        if (recording.peakAmplitude == 0) {
            recording.file.delete()
            fail(R.string.toast_silence)
            return
        }

        state = State.PROCESSING
        button.setLook(FloatingButton.Look.PROCESSING)
        val current = job
        worker?.execute {
            val error = try {
                transcribeAndInsert(recording.file, current)
            } catch (_: InterruptedException) {
                return@execute
            } catch (e: TranscriptionException) {
                if (job == current) DiagLog.add("transcribe FAILED, ${e.reason}")
                message(e.reason)
            } catch (e: Exception) {
                // Only the type: the message could quote the text.
                DiagLog.add("insert FAILED, ${e.javaClass.simpleName}")
                R.string.toast_insert_failed
            } finally {
                recording.file.delete()
            }
            main.post {
                if (job != current) return@post
                if (error == null) reset() else fail(error)
            }
        }
    }

    /** Runs on the worker. Returns the message to show when the text was not inserted, or null. */
    private fun transcribeAndInsert(audio: File, current: Int): Int? {
        val startedAt = SystemClock.elapsedRealtime()
        val text = transcriber.transcribe(audio)
        DiagLog.add("transcribed in ${SystemClock.elapsedRealtime() - startedAt} ms")
        if (job != current) return null
        // Focus may have moved to a password field in the meantime.
        if (focusedField().password) return R.string.toast_insert_failed
        return when (inserter.insert(text, settings.insertMethod)) {
            InsertOutcome.VERIFIED, InsertOutcome.UNVERIFIED -> null
            InsertOutcome.COPIED -> R.string.toast_copied
            InsertOutcome.FAILED -> R.string.toast_insert_failed
        }
    }

    private fun message(reason: FailureReason): Int = when (reason) {
        FailureReason.UNREACHABLE -> {
            val online = getSystemService(ConnectivityManager::class.java).activeNetwork != null
            if (online) R.string.toast_unreachable else R.string.toast_no_internet
        }
        FailureReason.UNAUTHORIZED -> R.string.toast_unauthorized
        FailureReason.NO_SPEECH -> R.string.toast_silence
        FailureReason.AUDIO_TOO_LONG -> R.string.toast_too_long
        FailureReason.QUOTA_EXCEEDED -> R.string.toast_quota
        FailureReason.SERVER_ERROR -> R.string.toast_server_error
    }

    /** Drops the dictation in progress, whether it is being recorded or transcribed. */
    private fun cancel() {
        if (state == State.IDLE) return
        DiagLog.add("cancelled while $state")
        job++
        recorder.stop()?.file?.delete()
        transcriber.cancel()
        reset()
    }

    private fun fail(message: Int) {
        reset()
        toast(message)
        button.setLook(FloatingButton.Look.ERROR)
        main.postDelayed(clearError, ERROR_LOOK_MS)
    }

    private fun reset() {
        main.removeCallbacks(startTimeout)
        main.removeCallbacks(stopAtLimit)
        main.removeCallbacks(clearError)
        MicAccess.release(this)
        state = State.IDLE
        button.setLook(FloatingButton.Look.IDLE)
        main.removeCallbacks(refresh)
        main.post(refresh)
    }

    private fun toast(message: Int) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private companion object {
        const val MAX_RECORDING_MS = 60_000L
        const val ERROR_LOOK_MS = 3_000L
    }
}
