package ir.harraf.app.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.view.View
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import ir.harraf.app.DiagLog
import ir.harraf.app.R
import ir.harraf.app.Settings
import ir.harraf.app.audio.RecordMode
import ir.harraf.app.insertion.InsertMethod

/** For testing on new phones: test fields, method switches and the log. */
class DiagnosticsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_diagnostics)
        val settings = Settings(this)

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
        val log = findViewById<TextView>(R.id.log)
        log.text = DiagLog.text()
        DiagLog.onChange = { log.text = DiagLog.text() }
    }

    override fun onPause() {
        DiagLog.onChange = null
        super.onPause()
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
