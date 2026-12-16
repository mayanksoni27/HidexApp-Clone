package com.privacyvault.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacyvault.app.security.BiometricHelper
import com.privacyvault.app.ui.components.PinField
import com.privacyvault.app.ui.util.appViewModel
import com.privacyvault.app.ui.util.findActivity
import com.privacyvault.app.ui.util.vaultApp

@Composable
fun LockScreen() {
    val ctx = LocalContext.current
    val activity = ctx.findActivity()
    val container = ctx.vaultApp().container
    val vm = appViewModel<AuthViewModel>()
    val bioEnabled by container.prefs.biometric.collectAsStateWithLifecycle()
    val bioAvailable = remember { BiometricHelper.isAvailable(ctx) }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var showForgot by remember { mutableStateOf(false) }

    fun promptBio() {
        activity?.let { BiometricHelper.authenticate(it) { vm.biometricUnlock() } }
    }

    LaunchedEffect(bioEnabled) {
        if (bioEnabled && bioAvailable) promptBio()
    }

    fun submit() {
        if (pin.length < 4) {
            error = "Enter at least 4 digits"
            return
        }
        val result = vm.attempt(pin)
        if (result is AuthResult.Wrong) {
            error = "Wrong PIN"
            pin = ""
            if (result.captureIntruder && activity != null) container.intruder.capture(activity)
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Filled.Lock, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        Text("Hidex", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Enter your PIN to unlock",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        PinDots(pin.length)
        Spacer(Modifier.height(8.dp))
        Text(error ?: " ", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        Keypad(
            onDigit = { if (pin.length < 6) { pin += it; error = null } },
            onBackspace = { pin = pin.dropLast(1) },
            onOk = { submit() }
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (bioEnabled && bioAvailable) {
                TextButton(onClick = { promptBio() }) {
                    Icon(Icons.Filled.Fingerprint, null)
                    Spacer(Modifier.size(6.dp))
                    Text("Biometrics")
                }
            }
            TextButton(onClick = { showForgot = true }) { Text("Forgot PIN?") }
        }
    }
    if (showForgot) RecoveryDialog(vm) { showForgot = false }
}

@Composable
fun PinDots(count: Int, max: Int = 6) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(max) { i ->
            Surface(
                modifier = Modifier.size(14.dp),
                shape = CircleShape,
                color = if (i < count) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
            ) {}
        }
    }
}

@Composable
fun Keypad(onDigit: (String) -> Unit, onBackspace: () -> Unit, onOk: () -> Unit) {
    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
    Column(verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                row.forEach { d -> KeyButton(label = d, onClick = { onDigit(d) }) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            KeyButton(icon = Icons.AutoMirrored.Filled.Backspace, onClick = onBackspace)
            KeyButton(label = "0", onClick = { onDigit("0") })
            KeyButton(icon = Icons.Filled.Check, filled = true, onClick = onOk)
        }
    }
}

@Composable
private fun KeyButton(
    label: String? = null,
    icon: ImageVector? = null,
    filled: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (filled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(72.dp)
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (label != null) Text(label, style = MaterialTheme.typography.headlineSmall)
            if (icon != null) Icon(icon, null)
        }
    }
}

@Composable
fun RecoveryDialog(vm: AuthViewModel, onDismiss: () -> Unit) {
    var answer by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reset PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (done) {
                    Text("PIN updated. You can now unlock with your new PIN.")
                } else {
                    Text(vm.question().ifBlank { "Security question" })
                    OutlinedTextField(
                        value = answer, onValueChange = { answer = it }, label = { Text("Answer") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    PinField(newPin, "New PIN (4–6 digits)", { newPin = it })
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            if (done) {
                TextButton(onClick = onDismiss) { Text("OK") }
            } else {
                TextButton(onClick = {
                    if (vm.recover(answer, newPin)) done = true
                    else error = "Wrong answer, or the new PIN is invalid"
                }) { Text("Reset") }
            }
        },
        dismissButton = { if (!done) TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
