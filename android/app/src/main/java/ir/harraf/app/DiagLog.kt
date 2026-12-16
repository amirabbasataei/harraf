package ir.harraf.app

import android.os.Handler
import android.os.Looper
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** In-memory log shown on the main screen. Never add user text, field content or audio to it. */
object DiagLog {
    private const val MAX_LINES = 200
    private val main = Handler(Looper.getMainLooper())
    private val lines = ArrayDeque<String>()

    /** Called on the main thread after each change. */
    var onChange: (() -> Unit)? = null

    fun add(message: String) {
        Log.d("Harraf", message)
        val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        main.post {
            lines.addLast("$time $message")
            if (lines.size > MAX_LINES) lines.removeFirst()
            onChange?.invoke()
        }
    }

    fun text(): String = lines.joinToString("\n")

    fun clear() {
        lines.clear()
        onChange?.invoke()
    }
}
