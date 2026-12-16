package com.privacyvault.app.ui.media

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.privacyvault.app.domain.Category
import com.privacyvault.app.domain.VaultItem
import com.privacyvault.app.ui.util.formatDate
import com.privacyvault.app.ui.util.formatSize
import com.privacyvault.app.ui.util.vaultApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.min

/** Swipe between photos, pinch/double-tap zoom, rotate, slideshow, favorite, info, export, delete. Decrypted in memory only. */
@Composable
fun ImageViewerScreen(id: String, onBack: () -> Unit, onEdit: (String) -> Unit = {}) {
    val container = LocalContext.current.vaultApp().container
    val loaded by produceState<List<VaultItem>?>(null) {
        value = container.repo.files(container.session.space(), Category.MEDIA).first()
            .filter { !it.isVideo }.sortedByDescending { it.addedAt }
    }
    val list = loaded
    if (list == null) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    } else {
        ViewerContent(list, id, onBack, onEdit)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ViewerContent(initial: List<VaultItem>, startId: String, onBack: () -> Unit, onEdit: (String) -> Unit) {
    val ctx = LocalContext.current
    val container = ctx.vaultApp().container
    val repo = container.repo
    val scope = rememberCoroutineScope()

    var items by remember { mutableStateOf(initial) }
    val start = initial.indexOfFirst { it.id == startId }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = start) { items.size }
    var zoomed by remember { mutableStateOf(false) }
    var chrome by remember { mutableStateOf(true) }
    var slideshow by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val rotations = remember { mutableStateMapOf<String, Int>() }

    LaunchedEffect(items.isEmpty()) { if (items.isEmpty()) onBack() }
    LaunchedEffect(slideshow, pager.currentPage, items.size) {
        if (slideshow && items.size > 1) {
            delay(3000)
            pager.animateScrollToPage((pager.currentPage + 1) % items.size)
        }
    }
    val current = items.getOrNull(pager.currentPage)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (items.isNotEmpty()) {
            HorizontalPager(
                state = pager,
                userScrollEnabled = !zoomed,
                key = { items.getOrNull(it)?.id ?: it },
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val item = items.getOrNull(page)
                if (item != null) {
                    ZoomableImage(
                        id = item.id,
                        rotation = rotations[item.id] ?: 0,
                        onTap = { chrome = !chrome },
                        onZoomChanged = { z -> if (page == pager.currentPage) zoomed = z }
                    )
                }
            }
        }

        AnimatedVisibility(chrome, modifier = Modifier.align(Alignment.TopStart)) {
            Row(
                Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(current?.name ?: "", color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${pager.currentPage + 1} / ${items.size}", color = Color.White.copy(alpha = 0.7f), style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = {
                    val cur = current ?: return@IconButton
                    container.appScope.launch { repo.setFileFavorite(cur.id, !cur.favorite) }
                    items = items.map { if (it.id == cur.id) it.copy(favorite = !it.favorite) else it }
                }) {
                    Icon(
                        if (current?.favorite == true) Icons.Filled.Star else Icons.Filled.StarBorder, "Favorite",
                        tint = if (current?.favorite == true) Color(0xFFFFC107) else Color.White
                    )
                }
                IconButton(onClick = {
                    val cur = current ?: return@IconButton
                    rotations[cur.id] = ((rotations[cur.id] ?: 0) + 90) % 360
                }) { Icon(Icons.Filled.RotateRight, "Rotate", tint = Color.White) }
                IconButton(onClick = { slideshow = !slideshow }) {
                    Icon(if (slideshow) Icons.Filled.Pause else Icons.Filled.Slideshow, "Slideshow", tint = Color.White)
                }
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More", tint = Color.White) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Edit photo") }, leadingIcon = { Icon(Icons.Filled.Edit, null) },
                        onClick = {
                            menu = false
                            current?.let { onEdit(it.id) }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Info") }, leadingIcon = { Icon(Icons.Filled.Info, null) },
                        onClick = { menu = false; showInfo = true }
                    )
                    DropdownMenuItem(
                        text = { Text("Export to Downloads") }, leadingIcon = { Icon(Icons.Filled.FileDownload, null) },
                        onClick = {
                            menu = false
                            val cur = current ?: return@DropdownMenuItem
                            scope.launch {
                                val ok = repo.exportFile(cur)
                                Toast.makeText(ctx, if (ok) "Saved to Downloads/Hidex" else "Export failed", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Move to Bin") }, leadingIcon = { Icon(Icons.Filled.Delete, null) },
                        onClick = {
                            menu = false
                            val cur = current ?: return@DropdownMenuItem
                            container.appScope.launch { repo.trashFile(cur.id) }
                            items = items.filter { it.id != cur.id }
                            Toast.makeText(ctx, "Moved to Bin", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }
    }

    if (showInfo && current != null) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text("Photo info") },
            text = {
                Column {
                    Text("Name: ${current.name}")
                    Text("Size: ${formatSize(current.size)}")
                    Text("Type: ${current.mime}")
                    Text("Added: ${formatDate(current.addedAt)}")
                }
            },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun ZoomableImage(id: String, rotation: Int, onTap: () -> Unit, onZoomChanged: (Boolean) -> Unit) {
    val repo = LocalContext.current.vaultApp().container.repo
    val bmp by produceState<Bitmap?>(null, id) { value = repo.fullImage(id) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(scale) { onZoomChanged(scale > 1f) }

    Box(Modifier.fillMaxSize().onSizeChanged { box = it }, contentAlignment = Alignment.Center) {
        val b = bmp
        if (b == null) {
            CircularProgressIndicator()
        } else {
            // When rotated by 90/270 the picture must be re-fitted so it doesn't get clipped.
            val fit = if (rotation % 180 != 0 && box.width > 0 && box.height > 0) {
                val f = min(box.width / b.width.toFloat(), box.height / b.height.toFloat())
                val w = b.width * f
                val h = b.height * f
                min(box.width / h, box.height / w)
            } else 1f
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { onTap() },
                            onDoubleTap = {
                                if (scale > 1f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else scale = 2.5f
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        // Only grabs touches for pinch (2 fingers) or when already zoomed, so the pager can still swipe.
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.count { it.pressed }
                                if (pressed >= 2 || scale > 1f) {
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    if (zoom != 1f || pan != Offset.Zero) {
                                        scale = (scale * zoom).coerceIn(1f, 6f)
                                        offset = if (scale == 1f) Offset.Zero else offset + pan
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .graphicsLayer(
                        scaleX = scale * fit, scaleY = scale * fit,
                        translationX = offset.x, translationY = offset.y,
                        rotationZ = rotation.toFloat()
                    )
            )
        }
    }
}
