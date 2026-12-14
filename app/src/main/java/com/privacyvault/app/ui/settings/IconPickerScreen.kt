package com.privacyvault.app.ui.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacyvault.app.security.IconCatalog
import com.privacyvault.app.security.IconOption
import com.privacyvault.app.ui.components.VaultTopBar
import com.privacyvault.app.ui.util.appViewModel

/** A launcher-style icon tile (rounded square) drawn from the same vector used by the real launcher icon. */
@Composable
fun AppIconTile(option: IconOption, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.27f)).background(Color(option.background)),
        contentAlignment = Alignment.Center
    ) {
        if (option.foreground != 0) {
            Image(painterResource(option.foreground), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        } else {
            Icon(Icons.Filled.VisibilityOff, null, tint = Color.White, modifier = Modifier.size(size * 0.5f))
        }
    }
}

@Composable
fun IconPickerScreen(onBack: () -> Unit) {
    val vm = appViewModel<SettingsViewModel>()
    val ctx = LocalContext.current
    val current by vm.prefs.iconMode.collectAsStateWithLifecycle()
    var selected by remember { mutableIntStateOf(current) }
    var confirmHidden by remember { mutableStateOf(false) }
    val option = IconCatalog.byMode(selected)

    fun apply(mode: Int) {
        vm.setIconMode(mode)
        Toast.makeText(ctx, "Icon changed. Some launchers take a few seconds to refresh.", Toast.LENGTH_LONG).show()
    }

    Scaffold(topBar = { VaultTopBar("App icon", onBack) }) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ---- live preview: how it will look on the home screen ----
            Text("Preview", style = MaterialTheme.typography.titleMedium)
            Box(
                Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(28.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF283593), Color(0xFF6A1B9A), Color(0xFFAD1457)))),
                contentAlignment = Alignment.Center
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.Top) {
                    FakeApp("Phone", Color(0xFF2E7D32))
                    FakeApp("Messages", Color(0xFF1565C0))
                    if (option.mode == 2) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.size(width = 64.dp, height = 90.dp)) {
                            Box(
                                Modifier.size(58.dp).clip(RoundedCornerShape(16.dp))
                                    .background(Color.White.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) { Icon(Icons.Filled.VisibilityOff, null, tint = Color.White.copy(alpha = 0.7f)) }
                            Text("(no icon)", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.size(width = 64.dp, height = 90.dp)) {
                            AppIconTile(option, 58.dp)
                            Text(
                                option.label, color = Color.White, style = MaterialTheme.typography.labelSmall,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                    FakeApp("Camera", Color(0xFF455A64))
                }
            }
            Text(
                if (option.mode == 2) "The icon will disappear completely. Open the vault by dialing *#*#7777#*#* in your phone's dialer."
                else "This is how \"${option.label}\" will look on your home screen and in the app drawer. The app's real name stays Privacy Vault inside Settings > Apps.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // ---- choices ----
            Text("Choose an icon", style = MaterialTheme.typography.titleMedium)
            IconCatalog.options.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { o ->
                        val isSel = o.mode == selected
                        Surface(
                            onClick = { selected = o.mode },
                            shape = RoundedCornerShape(20.dp),
                            color = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = if (isSel) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(contentAlignment = Alignment.TopEnd) {
                                    AppIconTile(o, 64.dp)
                                    if (o.mode == current) {
                                        Icon(Icons.Filled.CheckCircle, "Current", tint = Color(0xFF43A047), modifier = Modifier.size(20.dp).background(Color.White, RoundedCornerShape(50)))
                                    }
                                }
                                Text(o.label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp), maxLines = 1)
                                Text(
                                    if (o.mode == current) "Current" else o.subtitle, style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }

            Button(
                onClick = { if (selected == 2) confirmHidden = true else apply(selected) },
                enabled = selected != current,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text(if (selected == current) "Already using this icon" else "Apply icon") }
        }
    }

    if (confirmHidden) {
        AlertDialog(
            onDismissRequest = { confirmHidden = false },
            title = { Text("Hide the app icon?") },
            text = {
                Text(
                    "The icon disappears from your launcher completely. To open the vault, open your phone's dialer and type " +
                        "*#*#7777#*#* (it opens instantly, no call is made).\n\n" +
                        "Write this code down first. Some phones block this shortcut; if yours does, you would not be able to open the app " +
                        "without reinstalling it (which erases the vault). Test with dummy data first, and make a backup."
                )
            },
            confirmButton = { TextButton(onClick = { confirmHidden = false; apply(2) }) { Text("Hide icon") } },
            dismissButton = { TextButton(onClick = { confirmHidden = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun FakeApp(label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.size(width = 64.dp, height = 90.dp)) {
        Box(Modifier.size(58.dp).clip(RoundedCornerShape(16.dp)).background(color))
        Text(label, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp), maxLines = 1)
    }
}
