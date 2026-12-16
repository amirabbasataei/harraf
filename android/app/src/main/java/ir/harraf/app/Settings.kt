package ir.harraf.app

import android.content.Context
import ir.harraf.app.audio.RecordMode
import ir.harraf.app.insertion.InsertMethod

/** Phase 0 test switches. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var recordMode: RecordMode
        get() = RecordMode.entries.find { it.name == prefs.getString("record", null) } ?: RecordMode.DIRECT
        set(value) = prefs.edit().putString("record", value.name).apply()

    /** Null means automatic: try every method in order. */
    var insertMethod: InsertMethod?
        get() = InsertMethod.entries.find { it.name == prefs.getString("insert", null) }
        set(value) = prefs.edit().putString("insert", value?.name).apply()
}
