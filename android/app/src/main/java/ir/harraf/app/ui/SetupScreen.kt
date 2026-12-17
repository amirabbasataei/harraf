package ir.harraf.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import ir.harraf.app.R

class SetupActions(
    val requestMic: () -> Unit,
    val saveCode: (String) -> Unit,
    val openAccessibility: () -> Unit,
    val openAppInfo: () -> Unit,
    val openDiagnostics: () -> Unit,
    val openAutostart: () -> Unit,
)

private val Colors = lightColorScheme(
    primary = Color(0xFF0F766E),
    background = Color.White,
    surface = Color.White,
    surfaceVariant = Color(0xFFF1F5F4),
)

/** One card per step. Only the current step is open. */
@Composable
fun SetupScreen(status: SetupStatus, micBlocked: Boolean, device: Device, actions: SetupActions) {
    MaterialTheme(colorScheme = Colors) {
        // The app is in Persian whatever the phone's language is.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(Modifier.fillMaxSize()) {
                Column(
                    Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
                    Text(stringResource(R.string.setup_intro))

                    StepCard(SetupStep.MICROPHONE, R.string.step_mic, status) {
                        MicrophoneStep(micBlocked, actions)
                    }
                    StepCard(SetupStep.CODE, R.string.step_code, status, onChange = { actions.saveCode("") }) {
                        CodeStep(actions)
                    }
                    StepCard(SetupStep.SERVICE, R.string.step_service, status) {
                        ServiceStep(device, actions)
                    }
                    StepCard(SetupStep.TRY, R.string.step_try, status) { TryStep() }
                    if (device.xiaomi && status.current == SetupStep.TRY) XiaomiCard(actions)

                    TextButton(onClick = actions.openDiagnostics) { Text(stringResource(R.string.open_diagnostics)) }
                }
            }
        }
    }
}

@Composable
private fun StepCard(
    step: SetupStep,
    @StringRes title: Int,
    status: SetupStatus,
    onChange: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val current = status.current == step
    val done = status.isDone(step)
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (done) R.string.step_done else R.string.step_open, stringResource(title)),
                    Modifier.weight(1f),
                    color = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                    style = MaterialTheme.typography.titleMedium,
                )
                if (done && onChange != null) {
                    TextButton(onClick = onChange) { Text(stringResource(R.string.change)) }
                }
            }
            if (current) content()
        }
    }
}

@Composable
private fun MicrophoneStep(blocked: Boolean, actions: SetupActions) {
    Text(stringResource(R.string.mic_text))
    Button(onClick = actions.requestMic) { Text(stringResource(R.string.mic_button)) }
    if (blocked) {
        Text(stringResource(R.string.mic_blocked))
        OutlinedButton(onClick = actions.openAppInfo) { Text(stringResource(R.string.open_app_info)) }
    }
}

@Composable
private fun CodeStep(actions: SetupActions) {
    var code by rememberSaveable { mutableStateOf("") }
    Text(stringResource(R.string.code_text))
    OutlinedTextField(
        value = code,
        onValueChange = { code = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(stringResource(R.string.code_label)) },
        textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
        ),
    )
    Button(onClick = { actions.saveCode(code) }, enabled = code.isNotBlank()) {
        Text(stringResource(R.string.code_button))
    }
}

@Composable
private fun ServiceStep(device: Device, actions: SetupActions) {
    // Only true after a visit to the settings that did not switch the service on.
    var tried by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(R.string.service_why))
    Text(stringResource(R.string.service_privacy))
    Text(stringResource(if (device.xiaomi) R.string.service_how_xiaomi else R.string.service_how))
    Button(onClick = {
        tried = true
        actions.openAccessibility()
    }) { Text(stringResource(R.string.open_accessibility)) }
    if (tried && device.mayBeRestricted) {
        Text(stringResource(R.string.restricted_title), fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.restricted_steps))
        OutlinedButton(onClick = actions.openAppInfo) { Text(stringResource(R.string.open_app_info)) }
    }
}

/** Without these, Xiaomi phones stop the service after a while. */
@Composable
private fun XiaomiCard(actions: SetupActions) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.xiaomi_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.xiaomi_autostart))
            OutlinedButton(onClick = actions.openAutostart) { Text(stringResource(R.string.xiaomi_autostart_button)) }
            Text(stringResource(R.string.xiaomi_battery))
            OutlinedButton(onClick = actions.openAppInfo) { Text(stringResource(R.string.open_app_info)) }
        }
    }
}

@Composable
private fun TryStep() {
    var text by rememberSaveable { mutableStateOf("") }
    Text(stringResource(R.string.try_text))
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        modifier = Modifier.fillMaxWidth(),
        minLines = 3,
        placeholder = { Text(stringResource(R.string.try_hint)) },
    )
    Text(stringResource(R.string.try_next))
}
