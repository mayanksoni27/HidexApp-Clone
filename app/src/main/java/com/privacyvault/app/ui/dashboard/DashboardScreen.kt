package com.privacyvault.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacyvault.app.ui.components.VaultThumb
import com.privacyvault.app.ui.components.VaultTopBar
import com.privacyvault.app.ui.navigation.Routes
import com.privacyvault.app.ui.util.appViewModel
import com.privacyvault.app.ui.util.formatSize
import com.privacyvault.app.ui.util.vaultApp


@Composable
fun DashboardScreen(onNavigate: (String) -> Unit) {
    val vm = appViewModel<DashboardViewModel>()
    val s by vm.state.collectAsStateWithLifecycle()
    val container = LocalContext.current.vaultApp().container
    val session = container.session
    val isDecoy by session.decoy.collectAsStateWithLifecycle()
    val lastBackup by container.prefs.lastBackup.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme

    Scaffold(
        topBar = {
            VaultTopBar(
                title = "Privacy Vault",
                actions = {
                    IconButton(onClick = { session.lock() }) {
                        Icon(Icons.Filled.Lock, "Lock now")
                    }
                    IconButton(onClick = { onNavigate(Routes.SETTINGS) }) {
                        Icon(Icons.Filled.Settings, "Settings")
                    }
                }
            )
        }
    ) { pad ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.padding(pad),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = scheme.primaryContainer
                    ),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Shield,
                            null,
                            Modifier.size(44.dp),
                            tint = scheme.onPrimaryContainer
                        )
                        Spacer(Modifier.size(16.dp))
                        Column {
                            val total = s.media + s.docs + s.contacts + s.notes
                            Text(
                                "Your vault is locked down",
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onPrimaryContainer
                            )
                            Text(
                                "$total protected item${if (total == 1) "" else "s"} · ${formatSize(s.bytes)} encrypted",
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            if (!isDecoy &&
                lastBackup == 0L &&
                (s.media + s.docs + s.contacts + s.notes) > 0
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Card(
                        onClick = { onNavigate(Routes.BACKUP) },
                        colors = CardDefaults.cardColors(
                            containerColor = scheme.tertiaryContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.CloudUpload,
                                null,
                                tint = scheme.onTertiaryContainer
                            )
                            Spacer(Modifier.size(12.dp))
                            Column {
                                Text(
                                    "Back up your vault",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = scheme.onTertiaryContainer
                                )
                                Text(
                                    "If you lose or reset this phone, your files are gone. Make an encrypted backup (Google Drive works).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }
            }

            if (s.recent.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Text("Recent", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(s.recent, key = { it.id }) { item ->
                                VaultThumb(
                                    item.id,
                                    item.isVideo,
                                    item.hasThumb,
                                    Modifier
                                        .size(84.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            onNavigate(
                                                if (item.isVideo) {
                                                    "video/${item.id}"
                                                } else {
                                                    "image/${item.id}"
                                                }
                                            )
                                        }
                                )
                            }
                        }
                    }
                }
            }

            item {
                CategoryCard(
                    "Photos & Videos",
                    s.media,
                    Icons.Filled.Image,
                    scheme.primaryContainer,
                    scheme.onPrimaryContainer
                ) {
                    onNavigate(Routes.PHOTOS)
                }
            }

            item {
                CategoryCard(
                    "Documents",
                    s.docs,
                    Icons.Filled.Description,
                    scheme.secondaryContainer,
                    scheme.onSecondaryContainer
                ) {
                    onNavigate(Routes.DOCS)
                }
            }

            item {
                CategoryCard(
                    "Contacts",
                    s.contacts,
                    Icons.Filled.People,
                    scheme.tertiaryContainer,
                    scheme.onTertiaryContainer
                ) {
                    onNavigate(Routes.CONTACTS)
                }
            }

            item {
                CategoryCard(
                    "Secure Notes",
                    s.notes,
                    Icons.Filled.StickyNote2,
                    scheme.surfaceVariant,
                    scheme.onSurfaceVariant
                ) {
                    onNavigate(Routes.NOTES)
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                Card(
                    onClick = { onNavigate(Routes.BIN) },
                    colors = CardDefaults.cardColors(
                        containerColor = scheme.surfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            null,
                            Modifier.size(28.dp),
                            tint = scheme.onSurfaceVariant
                        )
                        Spacer(Modifier.size(16.dp))
                        Column {
                            Text(
                                "Bin",
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurfaceVariant
                            )
                            Text(
                                if (s.bin == 0) {
                                    "Empty · items are deleted after 30 days"
                                } else {
                                    "${s.bin} item(s) · auto-deleted after 30 days"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

        }
    }
}

@Composable
private fun CategoryCard(
    title: String,
    count: Int,
    icon: ImageVector,
    container: Color,
    content: Color,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = container
        ),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Box(
                Modifier
                    .size(44.dp)
                    .background(content.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = content)
            }
            Spacer(Modifier.height(24.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = content
            )
            Text(
                "$count item${if (count == 1) "" else "s"}",
                style = MaterialTheme.typography.bodySmall,
                color = content
            )
        }
    }
}
