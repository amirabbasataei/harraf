package ir.harraf.app.ui

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import ir.harraf.app.DiagLog
import ir.harraf.app.R
import ir.harraf.app.Settings
import ir.harraf.app.audio.RecordMode
import ir.harraf.app.audio.Recorder
import ir.harraf.app.insertion.InsertMethod

/** Phase 0 test screen: permissions, test fields, method switches and the log. */
class MainActivity : Activity() {
    private var player: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        val settings = Settings(this)

        onClick(R.id.open_accessibility) { startActivity(Intent(ACTION_ACCESSIBILITY_SETTINGS)) }
        onClick(R.id.open_app_info) {
            startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
        onClick(R.id.grant_mic) { requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1) }
        onClick(R.id.play_last) { playLastRecording() }
        onClick(R.id.copy_log) {
            getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText(null, DiagLog.text()))
        }
        onClick(R.id.clear_log) { DiagLog.clear() }

        radios(
            R.id.record_group,
            listOf(
                RecordMode.DIRECT to R.string.record_direct,
                RecordMode.FOREGROUND_SERVICE to R.string.record_foreground,
                RecordMode.ACTIVITY to R.string.record_activity,
            ),
            settings.recordMode,
        ) { settings.recordMode = it }

        radios(
            R.id.insert_group,
            listOf(
                null to R.string.insert_auto,
                InsertMethod.INPUT_METHOD to R.string.insert_input_method,
                InsertMethod.SET_TEXT to R.string.insert_set_text,
                InsertMethod.PASTE to R.string.insert_paste,
                InsertMethod.COPY to R.string.insert_copy,
            ),
            settings.insertMethod,
        ) { settings.insertMethod = it }
    }

    override fun onResume() {
        super.onResume()
        showStatus()
        val log = findViewById<TextView>(R.id.log)
        log.text = DiagLog.text()
        DiagLog.onChange = {
            log.text = DiagLog.text()
            showStatus()
        }
    }

    override fun onPause() {
        DiagLog.onChange = null
        super.onPause()
    }

    override fun onDestroy() {
        player?.release()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        showStatus()
    }

    private fun showStatus() {
        val serviceOn = getSystemService(AccessibilityManager::class.java)
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == packageName }
        val micOn = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        findViewById<TextView>(R.id.service_status)
            .setText(if (serviceOn) R.string.status_service_on else R.string.status_service_off)
        findViewById<TextView>(R.id.mic_status)
            .setText(if (micOn) R.string.status_mic_on else R.string.status_mic_off)
    }

    private fun playLastRecording() {
        val file = Recorder.lastRecording(this)
        player?.release()
        player = null
        if (!file.exists()) {
            Toast.makeText(this, R.string.no_recording, Toast.LENGTH_SHORT).show()
            return
        }
        try {
            player = MediaPlayer().apply {
                setDataSource(file.path)
                prepare()
                start()
            }
        } catch (e: Exception) {
            DiagLog.add("playback FAILED, $e")
        }
    }

    private fun onClick(id: Int, action: () -> Unit) = findViewById<View>(id).setOnClickListener { action() }

    private fun <T> radios(groupId: Int, options: List<Pair<T, Int>>, selected: T, onSelect: (T) -> Unit) {
        val group = findViewById<RadioGroup>(groupId)
        options.forEach { (value, label) ->
            val radio = RadioButton(this).apply {
                id = View.generateViewId()
                setText(label)
                setOnClickListener { onSelect(value) }
            }
            group.addView(radio)
            if (value == selected) group.check(radio.id)
        }
    }
}
