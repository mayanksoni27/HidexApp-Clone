@file:OptIn(
    androidx.media3.common.util.UnstableApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class
)

package com.privacyvault.app.ui.media

import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.privacyvault.app.domain.Category
import com.privacyvault.app.domain.VaultItem
import com.privacyvault.app.ui.util.findActivity
import com.privacyvault.app.ui.util.vaultApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.io.File
import kotlin.math.roundToInt

private val SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f)
private val RESIZE_MODES = listOf(
    AspectRatioFrameLayout.RESIZE_MODE_FIT,
    AspectRatioFrameLayout.RESIZE_MODE_FILL,
    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
)
private val RESIZE_LABELS = listOf("Fit", "Stretch", "Crop to fill")
private val ZOOM_STEPS = listOf(1f, 1.5f, 2f, 3f)

private fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

/**
 * Secure video player. The video is decrypted into the app-private cache (wiped on close / lock / app start).
 * Features: play/pause, ±10 s (double-tap), hold = 2x speed, seek bar, speed 0.25x–3x, rotate screen, aspect/zoom modes,
 * pinch zoom, loop, mute, brightness (left swipe) + volume (right swipe), screen lock, previous/next video.
 */
@Composable
fun VideoPlayerScreen(id: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val activity = ctx.findActivity()
    val container = ctx.vaultApp().container
    val repo = container.repo

    val playlist by produceState<List<VaultItem>>(emptyList()) {
        value = repo.files(container.session.space(), Category.MEDIA).first()
            .filter { it.isVideo }.sortedByDescending { it.addedAt }
    }
    var currentId by rememberSaveable { mutableStateOf(id) }
    val index = playlist.indexOfFirst { it.id == currentId }
    val title = playlist.getOrNull(index)?.name ?: ""

    val tempFiles = remember { mutableListOf<File>() }
    val loaded by produceState<Pair<Boolean, File?>>(false to null, currentId) {
        value = false to null
        val f = repo.decryptVideo(currentId)
        if (f != null) tempFiles += f
        value = true to f
    }

    val player = remember { ExoPlayer.Builder(ctx).build() }
    var isPlaying by remember { mutableStateOf(false) }
    var duration by remember { mutableLongStateOf(0L) }
    var position by remember { mutableLongStateOf(0L) }

    var showControls by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var speedIdx by remember { mutableIntStateOf(3) }
    var loop by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var resizeIdx by remember { mutableIntStateOf(0) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var orientIdx by remember { mutableIntStateOf(0) }
    var hud by remember { mutableStateOf<String?>(null) }
    var speedMenu by remember { mutableStateOf(false) }
    var seeking by remember { mutableStateOf(false) }
    var boost by remember { mutableStateOf(false) } // finger held on the video = 2x speed
    val scope = rememberCoroutineScope()
    var seekValue by remember { mutableFloatStateOf(0f) }

    val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVol = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC) / maxVol.toFloat()) }
    var brightness by remember { mutableFloatStateOf(0.5f) }
    var dragLeft by remember { mutableStateOf(true) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
            tempFiles.forEach { it.delete() }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.window?.let { w ->
                val a = w.attributes
                a.screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                w.attributes = a
            }
        }
    }

    LaunchedEffect(loaded) {
        val f = loaded.second
        if (f != null) {
            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(f)))
            player.prepare()
            player.playWhenReady = true
            // delete the previous video's temp copy
            tempFiles.removeAll { if (it != f) { it.delete(); true } else false }
        }
    }
    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition
            duration = player.duration.coerceAtLeast(0L)
            delay(250)
        }
    }
    LaunchedEffect(speedIdx, boost) { player.setPlaybackSpeed(if (boost) 2f else SPEEDS[speedIdx]) }
    LaunchedEffect(loop) { player.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF }
    LaunchedEffect(muted) { player.volume = if (muted) 0f else 1f }
    LaunchedEffect(orientIdx) {
        activity?.requestedOrientation = when (orientIdx % 3) {
            1 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            2 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    LaunchedEffect(showControls, isPlaying) {
        if (showControls && isPlaying) {
            delay(3500)
            showControls = false
        }
    }
    LaunchedEffect(hud) {
        if (hud != null) {
            delay(900)
            hud = null
        }
    }

    val transformState = rememberTransformableState { z, _, _ -> zoom = (zoom * z).coerceIn(1f, 4f) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val file = loaded.second
        when {
            !loaded.first -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            file == null -> Text("Couldn't open this video", color = Color.White, modifier = Modifier.align(Alignment.Center))
            else -> AndroidView(
                modifier = Modifier.fillMaxSize().graphicsLayer(scaleX = zoom, scaleY = zoom),
                factory = { c ->
                    PlayerView(c).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        useController = false
                        this.player = player
                    }
                },
                update = { it.resizeMode = RESIZE_MODES[resizeIdx] }
            )
        }

        // gesture layer: tap = show/hide controls, double-tap = ±10 s, vertical swipe = brightness / volume, pinch = zoom
        Box(
            Modifier.fillMaxSize()
                .transformable(state = transformState, canPan = { false }, enabled = !locked)
                .pointerInput(locked) {
                    detectTapGestures(
                        onPress = {
                            if (!locked) {
                                // hold the finger on the video -> 2x speed, release -> back to normal
                                val holdJob = scope.launch {
                                    delay(viewConfiguration.longPressTimeoutMillis)
                                    boost = true
                                    showControls = false
                                }
                                tryAwaitRelease()
                                holdJob.cancel()
                                boost = false
                            }
                        },
                        onLongPress = { }, // consumes the long press so releasing a hold doesn't toggle the controls
                        onTap = { showControls = !showControls },
                        onDoubleTap = { off ->
                            if (!locked) {
                                if (off.x < size.width / 2f) {
                                    player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0))
                                    hud = "⏪ 10s"
                                } else {
                                    val end = if (player.duration > 0) player.duration else Long.MAX_VALUE
                                    player.seekTo((player.currentPosition + 10_000).coerceAtMost(end))
                                    hud = "10s ⏩"
                                }
                            }
                        }
                    )
                }
                .pointerInput(locked) {
                    if (!locked) {
                        detectVerticalDragGestures(
                            onDragStart = { dragLeft = it.x < size.width / 2f },
                            onVerticalDrag = { change, dy ->
                                change.consume()
                                val delta = -dy / size.height.toFloat() * 1.3f
                                if (dragLeft) {
                                    brightness = (brightness + delta).coerceIn(0.02f, 1f)
                                    activity?.window?.let { w ->
                                        val a = w.attributes
                                        a.screenBrightness = brightness
                                        w.attributes = a
                                    }
                                    hud = "☀ Brightness ${(brightness * 100).roundToInt()}%"
                                } else {
                                    volume = (volume + delta).coerceIn(0f, 1f)
                                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, (volume * maxVol).roundToInt(), 0)
                                    hud = "🔊 Volume ${(volume * 100).roundToInt()}%"
                                }
                            }
                        )
                    }
                }
        )

        // on-screen message (brightness, volume, seek, speed ...)
        hud?.let {
            Text(
                it, color = Color.White,
                modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        // hold-to-2x indicator
        if (boost) {
            Row(
                Modifier.align(Alignment.TopCenter).padding(top = 28.dp)
                    .clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.FastForward, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("2x", color = Color.White, fontWeight = FontWeight.Medium)
            }
        }

        // top bar: back arrow + title (+ position in playlist)
        AnimatedVisibility(showControls && !locked && !boost, modifier = Modifier.align(Alignment.TopStart)) {
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(28.dp))
                }
                Text(
                    title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 12.dp)
                )
                if (playlist.size > 1 && index >= 0) {
                    Text(
                        "${index + 1} / ${playlist.size}", color = Color.White.copy(alpha = 0.7f),
                        fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        }

        // lock / unlock button (always reachable while locked)
        if (locked && showControls) {
            IconButton(
                onClick = { locked = false },
                modifier = Modifier.align(Alignment.CenterStart).padding(12.dp)
                    .clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.6f))
            ) { Icon(Icons.Outlined.LockOpen, "Unlock controls", tint = Color.White) }
        }

        // centre: previous | play / pause | next
        AnimatedVisibility(showControls && !locked && !boost, modifier = Modifier.align(Alignment.Center)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                val hasPrev = index > 0
                val hasNext = index >= 0 && index < playlist.size - 1
                IconButton(enabled = hasPrev, onClick = { currentId = playlist[index - 1].id }, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Filled.SkipPrevious, "Previous", tint = if (hasPrev) Color.White else Color.Gray, modifier = Modifier.size(40.dp))
                }
                IconButton(onClick = { if (isPlaying) player.pause() else player.play() }, modifier = Modifier.size(72.dp)) {
                    Icon(if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Play / pause", tint = Color.White, modifier = Modifier.size(64.dp))
                }
                IconButton(enabled = hasNext, onClick = { currentId = playlist[index + 1].id }, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Filled.SkipNext, "Next", tint = if (hasNext) Color.White else Color.Gray, modifier = Modifier.size(40.dp))
                }
            }
        }

        // bottom: time + speed + rotate, seek bar, then the icon row
        AnimatedVisibility(showControls && !locked && !boost, modifier = Modifier.align(Alignment.BottomCenter)) {
            Column(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))))
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${fmt(if (seeking) (seekValue * duration).toLong() else position)} / ${fmt(duration)}",
                        color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            Text(
                                SPEEDS[speedIdx].toString(), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { speedMenu = true }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                            DropdownMenu(expanded = speedMenu, onDismissRequest = { speedMenu = false }) {
                                SPEEDS.forEachIndexed { i, s ->
                                    DropdownMenuItem(
                                        text = { Text(if (i == speedIdx) "✓ ${s}x" else "${s}x") },
                                        onClick = { speedIdx = i; speedMenu = false; hud = "Speed ${s}x" }
                                    )
                                }
                            }
                        }
                        IconButton(onClick = {
                            orientIdx++
                            hud = when (orientIdx % 3) { 1 -> "Landscape"; 2 -> "Portrait"; else -> "Auto-rotate" }
                        }) { Icon(Icons.Outlined.ScreenRotation, "Rotate screen", tint = Color.White, modifier = Modifier.size(28.dp)) }
                    }
                }
                Slider(
                    value = if (seeking) seekValue else if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f,
                    onValueChange = { seeking = true; seekValue = it },
                    onValueChangeFinished = {
                        player.seekTo((seekValue * duration).toLong())
                        seeking = false
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color(0xFF9FB4F8),
                        inactiveTrackColor = Color.White.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { locked = true; showControls = false; hud = "Controls locked" }) {
                        Icon(Icons.Outlined.Lock, "Lock controls", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    IconButton(onClick = {
                        resizeIdx = (resizeIdx + 1) % RESIZE_MODES.size
                        hud = RESIZE_LABELS[resizeIdx]
                    }) { Icon(Icons.Outlined.AspectRatio, "Aspect ratio", tint = Color.White, modifier = Modifier.size(28.dp)) }
                    IconButton(onClick = {
                        val i = ZOOM_STEPS.indexOfFirst { it >= zoom - 0.01f }.let { if (it < 0) 0 else it }
                        zoom = ZOOM_STEPS[(i + 1) % ZOOM_STEPS.size]
                        hud = "Zoom ${zoom}x"
                    }) { Icon(Icons.Outlined.ZoomIn, "Zoom", tint = Color.White, modifier = Modifier.size(28.dp)) }
                    IconButton(onClick = { loop = !loop; hud = if (loop) "Repeat on" else "Repeat off" }) {
                        Icon(
                            if (loop) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat, "Repeat",
                            tint = if (loop) Color(0xFF9FB4F8) else Color.White, modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(onClick = { muted = !muted; hud = if (muted) "Muted" else "Sound on" }) {
                        Icon(
                            if (muted) Icons.Outlined.VolumeOff else Icons.Outlined.VolumeUp, "Mute",
                            tint = Color.White, modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }
}
