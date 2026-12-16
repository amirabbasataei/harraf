package ir.harraf.app.audio

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.WindowManager
import ir.harraf.app.R

/** The three ways to get microphone access while another app is on screen. See PLAN.md, Phase 0. */
enum class RecordMode { DIRECT, FOREGROUND_SERVICE, ACTIVITY }

object MicAccess {
    private var pending: ((Throwable?) -> Unit)? = null

    /** Calls [onReady] on the main thread, with an error if Android refused. */
    fun acquire(context: Context, mode: RecordMode, onReady: (Throwable?) -> Unit) {
        if (mode == RecordMode.DIRECT) {
            onReady(null)
            return
        }
        pending = onReady
        try {
            if (mode == RecordMode.FOREGROUND_SERVICE) {
                startService(context)
            } else {
                context.startActivity(
                    Intent(context, MicLauncherActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
                )
            }
        } catch (e: Exception) {
            finish(e)
        }
    }

    fun release(context: Context) {
        pending = null
        context.stopService(Intent(context, MicForegroundService::class.java))
    }

    // startService, not startForegroundService: the latter crashes the app if startForeground is refused.
    internal fun startService(context: Context) {
        context.startService(Intent(context, MicForegroundService::class.java))
    }

    internal fun finish(error: Throwable?) {
        val callback = pending
        pending = null
        callback?.invoke(error)
    }
}

/** Does no work itself. While it is in the foreground, this process may use the microphone. */
class MicForegroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(1, notification())
            }
            MicAccess.finish(null)
        } catch (e: Exception) {
            stopSelf()
            MicAccess.finish(e)
        }
        return START_NOT_STICKY
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW),
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notification_text))
            .setOngoing(true)
            .build()
    }

    private companion object {
        const val CHANNEL = "recording"
    }
}

/** Invisible. Makes the app briefly visible so that Android allows the microphone service to start. */
class MicLauncherActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Leave focus, and so the keyboard, with the app underneath.
        window.addFlags(
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
        )
    }

    override fun onResume() {
        super.onResume()
        try {
            MicAccess.startService(this)
        } catch (e: Exception) {
            MicAccess.finish(e)
        }
        Handler(Looper.getMainLooper()).postDelayed({ finish() }, 500)
    }
}
