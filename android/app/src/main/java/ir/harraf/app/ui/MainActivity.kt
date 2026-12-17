package ir.harraf.app.ui

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import ir.harraf.app.Settings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Takes a new tester from install to the first dictated sentence. */
class MainActivity : ComponentActivity() {
    private lateinit var settings: Settings
    private var status by mutableStateOf(SetupStatus(micGranted = false, codeSaved = false, serviceOn = false))

    /** Android no longer shows the permission dialog, so only the app's settings page can help. */
    private var micBlocked by mutableStateOf(false)

    private val micRequest = registerForActivityResult(RequestPermission()) { granted ->
        micBlocked = !granted && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
        status = readStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        status = readStatus()
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)

        lifecycleScope.launch {
            // The service can be switched on or off without any callback to this screen.
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    status = readStatus()
                    delay(500)
                }
            }
        }

        val actions = SetupActions(
            requestMic = { micRequest.launch(Manifest.permission.RECORD_AUDIO) },
            saveCode = {
                settings.accessToken = it
                status = readStatus()
            },
            openAccessibility = { startActivity(Intent(ACTION_ACCESSIBILITY_SETTINGS)) },
            openAppInfo = ::openAppInfo,
            openDiagnostics = { startActivity(Intent(this, DiagnosticsActivity::class.java)) },
            openAutostart = ::openXiaomiAutostart,
        )
        val device = Device.of(Build.VERSION.SDK_INT, Build.MANUFACTURER)
        setContent { SetupScreen(status, micBlocked, device, actions) }
    }

    /** The page is not part of Android and has moved between versions, so fall back to the app's page. */
    private fun openXiaomiAutostart() {
        val autostart = Intent().setClassName(
            "com.miui.securitycenter",
            "com.miui.permcenter.autostart.AutoStartManagementActivity",
        )
        try {
            startActivity(autostart)
        } catch (_: ActivityNotFoundException) {
            openAppInfo()
        } catch (_: SecurityException) {
            openAppInfo()
        }
    }

    private fun openAppInfo() =
        startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))

    private fun readStatus() = SetupStatus(
        micGranted = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
        codeSaved = settings.accessToken.isNotEmpty(),
        serviceOn = getSystemService(AccessibilityManager::class.java)
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == packageName },
    )
}
