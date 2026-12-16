package com.privacyvault.app.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacyvault.app.data.update.UpdateChecker
import com.privacyvault.app.ui.components.VaultTopBar
import com.privacyvault.app.ui.util.appViewModel
import com.privacyvault.app.ui.util.armGuard

/** Manual update check. The only network request this app makes: one GET to the public GitHub releases API. */
@Composable
fun UpdateScreen(onBack: () -> Unit) {
    val vm = appViewModel<UpdateViewModel>()
    val ctx = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()

    fun open(url: String) {
        ctx.armGuard()
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(ctx, "No browser found", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(topBar = { VaultTopBar("App updates", onBack) }) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.SystemUpdate, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text("Hidex", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("Installed version: ${vm.currentVersion}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }

            when (val s = state) {
                UpdateState.Idle -> Text("Tap the button to see if a newer version has been published.", style = MaterialTheme.typography.bodyMedium)
                UpdateState.Checking -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Text("  Checking GitHub…", style = MaterialTheme.typography.bodyMedium)
                }
                is UpdateState.Failed -> Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Filled.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
                    Text("  ${s.message}", color = MaterialTheme.colorScheme.error)
                }
                is UpdateState.Done -> {
                    val info = s.info
                    if (info.newer) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.FileDownload, null, tint = MaterialTheme.colorScheme.primary)
                            Text("  New version available: ${info.tag}", style = MaterialTheme.typography.titleMedium)
                        }
                        if (info.notes.isNotBlank()) {
                            Text("What's new", style = MaterialTheme.typography.labelLarge)
                            Text(info.notes.take(1200), style = MaterialTheme.typography.bodyMedium)
                        }
                        Button(
                            onClick = { open(info.apkUrl ?: info.pageUrl) },
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        ) {
                            Icon(Icons.Filled.FileDownload, null)
                            Spacer(Modifier.size(8.dp))
                            Text("Download update")
                        }
                        OutlinedButton(onClick = { open(info.pageUrl) }, modifier = Modifier.fillMaxWidth()) { Text("Open release page") }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CheckCircle, null, tint = Color(0xFF43A047))
                            Text("  You have the latest version (${info.tag}).", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }

            Button(
                onClick = { vm.check() }, enabled = state != UpdateState.Checking,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text(if (state is UpdateState.Done) "Check again" else "Check for updates") }

            Text("How updating keeps your data", style = MaterialTheme.typography.titleMedium)
            Text(
                "Download the new APK and open it. Android shows \"Update\" instead of \"Install\" and keeps all your photos, files, notes and settings. " +
                    "This works because every release from version 1.3 onward is signed with the same key. " +
                    "(Updating from a debug build, or from a version older than 1.3, needs one reinstall.)\n\n" +
                    "Tip: make a backup before big updates.",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                "Privacy: checking sends one request to api.github.com for the latest release of ${UpdateChecker.REPO}. " +
                    "No personal data, vault data or identifiers are sent, and nothing is checked automatically in the background.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
