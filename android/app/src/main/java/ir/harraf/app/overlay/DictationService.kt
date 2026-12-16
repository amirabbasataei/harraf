package ir.harraf.app.overlay

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Point
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import ir.harraf.app.DiagLog
import ir.harraf.app.R
import ir.harraf.app.Settings
import ir.harraf.app.audio.MicAccess
import ir.harraf.app.audio.Recorder
import ir.harraf.app.insertion.InsertOutcome
import ir.harraf.app.insertion.TextInserter
import ir.harraf.app.transcription.FakeTranscriber
import ir.harraf.app.transcription.Transcriber
import ir.harraf.app.ui.MainActivity
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Shows the button next to focused text fields, and runs record -> transcribe -> insert. */
class DictationService : AccessibilityService() {
    private enum class State { IDLE, STARTING, RECORDING, PROCESSING }

    private val main = Handler(Looper.getMainLooper())
    private val transcriber: Transcriber = FakeTranscriber()
    private var worker: ExecutorService? = null
    private lateinit var settings: Settings
    private lateinit var button: FloatingButton
    private lateinit var recorder: Recorder
    private lateinit var inserter: TextInserter
    private var state = State.IDLE

    private val refresh = Runnable { refreshButton() }
    private val stopAtLimit = Runnable { finishRecording() }
    private val startTimeout = Runnable { failStart("timed out") }

    override fun onServiceConnected() {
        settings = Settings(this)
        button = FloatingButton(this, ::onTap)
        recorder = Recorder(this)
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
            toast(R.string.toast_need_mic)
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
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

    private fun failStart(reason: String) {
        DiagLog.add("record FAILED, $reason")
        toast(R.string.toast_record_failed)
        reset()
    }

    private fun finishRecording() {
        if (state != State.RECORDING) return
        main.removeCallbacks(stopAtLimit)
        val recording = recorder.stop()
        MicAccess.release(this)

        if (recording == null) {
            DiagLog.add("record too short")
            toast(R.string.toast_too_short)
            reset()
            return
        }
        DiagLog.add(
            "recorded ${recording.durationMs} ms, ${recording.file.length() / 1024} KB, " +
                "peak ${recording.peakAmplitude}, silenced ${recording.silencedBySystem}",
        )
        if (recording.peakAmplitude == 0) {
            toast(R.string.toast_silence)
            reset()
            return
        }

        state = State.PROCESSING
        button.setLook(FloatingButton.Look.PROCESSING)
        worker?.execute {
            val outcome = try {
                val text = transcriber.transcribe(recording.file)
                // Focus may have moved to a password field in the meantime.
                if (focusedField().password) InsertOutcome.FAILED else inserter.insert(text, settings.insertMethod)
            } catch (_: InterruptedException) {
                return@execute
            } catch (e: Exception) {
                DiagLog.add("dictation FAILED, $e")
                InsertOutcome.FAILED
            }
            main.post {
                when (outcome) {
                    InsertOutcome.COPIED -> toast(R.string.toast_copied)
                    InsertOutcome.FAILED -> toast(R.string.toast_insert_failed)
                    InsertOutcome.VERIFIED, InsertOutcome.UNVERIFIED -> Unit
                }
                reset()
            }
        }
    }

    /** Drops a recording in progress. Text already being processed is left to finish. */
    private fun cancel() {
        if (state != State.STARTING && state != State.RECORDING) return
        DiagLog.add("record cancelled")
        recorder.stop()
        reset()
    }

    private fun reset() {
        main.removeCallbacks(startTimeout)
        main.removeCallbacks(stopAtLimit)
        MicAccess.release(this)
        state = State.IDLE
        button.setLook(FloatingButton.Look.IDLE)
        main.removeCallbacks(refresh)
        main.post(refresh)
    }

    private fun toast(message: Int) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private companion object {
        const val MAX_RECORDING_MS = 60_000L
    }
}
