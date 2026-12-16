package com.privacyvault.app.ui.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacyvault.app.logic.ShakeLogic
import com.privacyvault.app.logic.ShakeSensitivity
import com.privacyvault.app.security.BiometricHelper
import com.privacyvault.app.security.IconCatalog
import com.privacyvault.app.ui.components.PinField
import com.privacyvault.app.ui.components.VaultTopBar
import com.privacyvault.app.ui.util.appViewModel
import com.privacyvault.app.ui.util.armGuard
import com.privacyvault.app.ui.util.vaultApp
import kotlinx.coroutines.delay
import kotlin.math.sqrt

private enum class Dlg { NONE, CHANGE_PIN, DECOY, THEME, DELAY, SHAKE }

private val DELAYS = listOf(0 to "Immediately", 15 to "After 15 seconds", 30 to "After 30 seconds", 60 to "After 1 minute", 300 to "After 5 minutes")

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onIntruders: () -> Unit,
    onIcons: () -> Unit,
    onBackup: () -> Unit,
    onUpdate: () -> Unit,
    onAbout: () -> Unit
) {
    val vm = appViewModel<SettingsViewModel>()
    val ctx = LocalContext.current
    val session = ctx.vaultApp().container.session
    val isDecoy by session.decoy.collectAsStateWithLifecycle()
    val bio by vm.prefs.biometric.collectAsStateWithLifecycle()
    val iconMode by vm.prefs.iconMode.collectAsStateWithLifecycle()
    val calcLock by vm.prefs.disguise.collectAsStateWithLifecycle()
    val intruder by vm.prefs.intruder.collectAsStateWithLifecycle()
    val shake by vm.prefs.shake.collectAsStateWithLifecycle()
    val shakeSens by vm.prefs.shakeSensitivity.collectAsStateWithLifecycle()
    val screenshotBlock by vm.prefs.screenshotBlock.collectAsStateWithLifecycle()
    val decoyOn by vm.prefs.decoyEnabled.collectAsStateWithLifecycle()
    val theme by vm.prefs.themeMode.collectAsStateWithLifecycle()
    val delaySec by vm.prefs.lockDelay.collectAsStateWithLifecycle()
    var dlg by remember { mutableStateOf(Dlg.NONE) }
    val bioAvailable = remember { BiometricHelper.isAvailable(ctx) }
    val version = remember {
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "" } catch (e: Exception) { "" }
    }

    val camPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.prefs.setIntruder(granted)
    }

    Scaffold(topBar = { VaultTopBar("Settings", onBack) }) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!isDecoy) {
                Section("Lock & security") {
                    SwitchRow(
                        Icons.Filled.Fingerprint, "Biometric unlock",
                        if (bioAvailable) "Fingerprint or face" else "No biometrics enrolled on this device",
                        bio && bioAvailable, enabled = bioAvailable
                    ) { vm.prefs.setBiometric(it) }
                    ClickRow(Icons.Filled.Password, "Change PIN", "Update your 4–6 digit PIN") { dlg = Dlg.CHANGE_PIN }
                    ClickRow(
                        Icons.Filled.Visibility, "Decoy vault PIN",
                        if (decoyOn) "On · tap to change or remove" else "A second PIN that opens an empty dummy vault"
                    ) { dlg = Dlg.DECOY }
                    ClickRow(
                        Icons.Filled.Timer, "Auto-lock",
                        DELAYS.firstOrNull { it.first == delaySec }?.second ?: "Immediately"
                    ) { dlg = Dlg.DELAY }
                    SwitchRow(
                        Icons.Filled.Vibration, "Shake to lock",
                        "Lock instantly when you shake the phone", shake
                    ) { vm.prefs.setShake(it) }
                    ClickRow(
                        Icons.Filled.Vibration, "Shake sensitivity & test",
                        ShakeSensitivity.fromOrdinal(shakeSens).label + " · tap to test"
                    ) { dlg = Dlg.SHAKE }
                    SwitchRow(
                        Icons.Filled.Block, "Block screenshots",
                        if (screenshotBlock) "On: screenshots, screen recording and the recent-apps preview are blocked"
                        else "Off: screenshots allowed (turn this on again afterwards)",
                        screenshotBlock
                    ) { vm.prefs.setScreenshotBlock(it) }
                }

                Section("Break-in protection") {
                    SwitchRow(
                        Icons.Filled.CameraAlt, "Intruder selfie",
                        "Silent front-camera photo after 3 wrong PINs", intruder
                    ) { on ->
                        if (!on) vm.prefs.setIntruder(false)
                        else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                            vm.prefs.setIntruder(true)
                        } else {
                            ctx.armGuard()
                            camPerm.launch(Manifest.permission.CAMERA)
                        }
                    }
                    ClickRow(Icons.Filled.Shield, "Intruder logs", "See who tried to get in", onIntruders)
                }

                Section("Disguise") {
                    ClickRow(
                        Icons.Filled.Apps, "App icon",
                        IconCatalog.byMode(iconMode).label + if (iconMode == 2) " · dial *#*#7777#*#*" else " · tap to change & preview",
                        onIcons
                    )
                    SwitchRow(
                        Icons.Filled.Calculate, "Calculator lock screen",
                        "Show a working scientific calculator instead of the PIN pad", calcLock
                    ) { vm.prefs.setDisguise(it) }
                }

                Section("Your data") {
                    ClickRow(Icons.Filled.CloudUpload, "Backup & restore", "Encrypted backup file, works with Google Drive", onBackup)
                }
            }

            Section("App") {
                ClickRow(Icons.Filled.SystemUpdate, "App updates", "Version $version · tap to check for a new version", onUpdate)
                ClickRow(Icons.Filled.DarkMode, "Theme", when (theme) { 1 -> "Light"; 2 -> "Dark"; else -> "Follow system" }) { dlg = Dlg.THEME }
                ClickRow(Icons.Filled.Info, "About", "Hidex $version · developer & support", onAbout)
            }
            Text(
                "Everything is stored encrypted on this device only.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp)
            )
        }
    }

    when (dlg) {
        Dlg.CHANGE_PIN -> PinChangeDialog(vm) { dlg = Dlg.NONE }
        Dlg.DECOY -> DecoyDialog(vm, decoyOn) { dlg = Dlg.NONE }
        Dlg.THEME -> ChoiceDialog(
            "Theme", listOf(0 to "Follow system", 1 to "Light", 2 to "Dark"), theme,
            { vm.setTheme(it); dlg = Dlg.NONE }
        ) { dlg = Dlg.NONE }
        Dlg.DELAY -> ChoiceDialog(
            "Auto-lock", DELAYS, delaySec,
            { vm.setLockDelay(it); dlg = Dlg.NONE }
        ) { dlg = Dlg.NONE }
        Dlg.SHAKE -> ShakeDialog(vm, shakeSens) { dlg = Dlg.NONE }
        Dlg.NONE -> {}
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Text(
        title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 12.dp)
    )
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) { Column { content() } }
}

@Composable
private fun ClickRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
private fun SwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange, enabled = enabled) }
    )
}

@Composable
private fun ChoiceDialog(
    title: String,
    options: List<Pair<Int, String>>,
    selected: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    ListItem(
                        headlineContent = { Text(label) },
                        leadingContent = { RadioButton(selected = selected == value, onClick = null) },
                        modifier = Modifier.clickable { onPick(value) }
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

/** Live shake test: shows the force your phone measures, and tells you when a shake would lock the vault. */
@Composable
private fun ShakeDialog(vm: SettingsViewModel, sens: Int, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val session = ctx.vaultApp().container.session
    val logic = remember { ShakeLogic() }
    var g by remember { mutableFloatStateOf(1f) }
    var peak by remember { mutableFloatStateOf(1f) }
    var detected by remember { mutableStateOf(false) }
    logic.sensitivity = ShakeSensitivity.fromOrdinal(sens)

    DisposableEffect(Unit) {
        session.shakeSuspended = true // testing must not lock the vault
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val gx = e.values[0] / SensorManager.GRAVITY_EARTH
                val gy = e.values[1] / SensorManager.GRAVITY_EARTH
                val gz = e.values[2] / SensorManager.GRAVITY_EARTH
                val total = sqrt(gx * gx + gy * gy + gz * gz)
                g = total
                if (total > peak) peak = total
                if (logic.onSample(total, SystemClock.elapsedRealtime())) detected = true
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (accel != null) sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_GAME)
        onDispose {
            sm.unregisterListener(listener)
            session.shakeSuspended = false
        }
    }
    LaunchedEffect(detected) {
        if (detected) {
            delay(1500)
            detected = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Shake sensitivity") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Shake the phone now. Pick the level that triggers reliably without locking by accident.", style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(progress = { (g / 4f).coerceIn(0f, 1f) }, modifier = Modifier.padding(vertical = 4.dp))
                Text("Force now: ${"%.1f".format(g)} g · peak: ${"%.1f".format(peak)} g", style = MaterialTheme.typography.bodySmall)
                Text(
                    if (detected) "✅ Shake detected: the vault would lock" else "Waiting for a shake…",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (detected) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant
                )
                ShakeSensitivity.values().forEach { s ->
                    ListItem(
                        headlineContent = { Text(s.label) },
                        leadingContent = { RadioButton(selected = sens == s.ordinal, onClick = null) },
                        modifier = Modifier.clickable {
                            vm.prefs.setShakeSensitivity(s.ordinal)
                            peak = 1f
                        }
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
private fun PinChangeDialog(vm: SettingsViewModel, onDismiss: () -> Unit) {
    var old by remember { mutableStateOf("") }
    var new1 by remember { mutableStateOf("") }
    var new2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PinField(old, "Current PIN", { old = it })
                PinField(new1, "New PIN", { new1 = it })
                PinField(new2, "Confirm new PIN", { new2 = it })
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (new1 != new2) error = "New PINs don't match"
                else {
                    error = vm.changePin(old, new1)
                    if (error == null) onDismiss()
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun DecoyDialog(vm: SettingsViewModel, enabled: Boolean, onDismiss: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Decoy vault PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Entering this PIN opens a separate, empty vault. Use it if someone forces you to open the app.",
                    style = MaterialTheme.typography.bodyMedium
                )
                PinField(pin, "Decoy PIN (4–6 digits)", { pin = it })
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                error = vm.setDecoy(pin)
                if (error == null) onDismiss()
            }) { Text(if (enabled) "Change" else "Enable") }
        },
        dismissButton = {
            Column {
                if (enabled) TextButton(onClick = { vm.removeDecoy(); onDismiss() }) { Text("Remove") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
