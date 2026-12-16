package com.privacyvault.app.ui.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacyvault.app.domain.Note
import com.privacyvault.app.ui.components.EmptyState
import com.privacyvault.app.ui.components.SearchField
import com.privacyvault.app.ui.components.VaultTopBar
import com.privacyvault.app.ui.util.appViewModel
import kotlinx.coroutines.launch

/**
 * Keep-style notes list. With [archive] = true the same screen shows the archived notes.
 * Long-press a note to select it: then you can pin, colour, archive, delete or move it up / down.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    onArchive: () -> Unit = {},
    archive: Boolean = false
) {
    val vm = appViewModel<NotesViewModel>()
    val active by vm.notes.collectAsStateWithLifecycle()
    val archived by vm.archivedNotes.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val mode by vm.viewMode.collectAsStateWithLifecycle()
    val notes = if (archive) archived else active

    var menu by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var colorDialog by remember { mutableStateOf(false) }
    var fabMenu by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val selecting = selected.isNotEmpty()

    BackHandler(enabled = selecting) { selected = emptySet() }
    BackHandler(enabled = fabMenu) { fabMenu = false }

    // Forget selected notes that are gone (deleted / archived / filtered out).
    LaunchedEffect(notes) {
        if (selected.isNotEmpty()) selected = selected.filter { id -> notes.any { it.id == id } }.toSet()
    }

    fun undoable(message: String, undo: () -> Unit) {
        scope.launch {
            snack.currentSnackbarData?.dismiss()
            val result = snack.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) undo()
        }
    }

    Scaffold(
        topBar = {
            if (selecting) {
                val chosen = notes.filter { it.id in selected }
                val allPinned = chosen.isNotEmpty() && chosen.all { it.pinned }
                TopAppBar(
                    title = { Text("${selected.size}") },
                    navigationIcon = {
                        IconButton(onClick = { selected = emptySet() }) { Icon(Icons.Filled.Close, "Cancel selection") }
                    },
                    actions = {
                        if (selected.size == 1 && query.isBlank()) {
                            val id = selected.first()
                            IconButton(onClick = { vm.move(id, up = true) }) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
                            IconButton(onClick = { vm.move(id, up = false) }) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
                        }
                        if (!archive) {
                            IconButton(onClick = {
                                vm.pin(selected.toList(), !allPinned)
                                selected = emptySet()
                            }) {
                                Icon(if (allPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, if (allPinned) "Unpin" else "Pin")
                            }
                        }
                        IconButton(onClick = { colorDialog = true }) { Icon(Icons.Filled.Palette, "Colour") }
                        IconButton(onClick = {
                            val ids = selected.toList()
                            vm.archive(ids, !archive)
                            selected = emptySet()
                            undoable(if (archive) "Unarchived" else "Archived") { vm.archive(ids, archive) }
                        }) {
                            Icon(if (archive) Icons.Filled.Unarchive else Icons.Filled.Archive, if (archive) "Unarchive" else "Archive")
                        }
                        IconButton(onClick = {
                            val ids = selected.toList()
                            vm.trash(ids)
                            selected = emptySet()
                            undoable(if (ids.size == 1) "Moved to Bin" else "${ids.size} notes moved to Bin") { vm.restore(ids) }
                        }) { Icon(Icons.Filled.Delete, "Delete") }
                    }
                )
            } else {
                VaultTopBar(if (archive) "Archive" else "Secure Notes", onBack, actions = {
                    IconButton(onClick = {
                        searching = !searching
                        if (!searching) vm.query.value = ""
                    }) { Icon(Icons.Filled.Search, "Search") }
                    IconButton(onClick = { vm.cycleView() }) {
                        Icon(if (mode == 0) Icons.Filled.ViewList else Icons.Filled.GridView, "Change view")
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (!archive) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Filled.Archive, null) },
                                    text = { Text("Archive") },
                                    onClick = { menu = false; onArchive() }
                                )
                            }
                            Text(
                                "Sort by",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                            NoteSort.values().forEach { s ->
                                DropdownMenuItem(
                                    text = { Text(if (s == sort) "✓ ${s.label}" else s.label) },
                                    onClick = { vm.sort.value = s; menu = false }
                                )
                            }
                        }
                    }
                })
            }
        },
        snackbarHost = { SnackbarHost(snack) },
        floatingActionButton = {
            if (!archive && !selecting) {
                // Tap = new text note. Hold = menu with Text / Checklist (like Google Keep).
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .size(64.dp)
                        .combinedClickable(
                            onClick = { if (fabMenu) fabMenu = false else onOpen(0L) },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                fabMenu = true
                            }
                        )
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(if (fabMenu) Icons.Filled.Close else Icons.Filled.Add, if (fabMenu) "Close" else "New note", Modifier.size(28.dp))
                    }
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (searching || query.isNotBlank()) {
                SearchField(query, { vm.query.value = it }, "Search notes")
            }
            if (notes.isEmpty()) {
                EmptyState(
                    if (archive) Icons.Filled.Archive else Icons.Filled.StickyNote2,
                    when {
                        query.isNotBlank() -> "No matches"
                        archive -> "Nothing archived"
                        else -> "No notes yet"
                    },
                    if (archive) "Notes you archive stay here, safe and out of the way."
                    else "Notes are encrypted. Pin important ones, add checklists and colours."
                )
            } else {
                val pinned = notes.filter { it.pinned }
                val others = notes.filter { !it.pinned }
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(if (mode == 0) 2 else 1),
                    contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 88.dp),
                    verticalItemSpacing = 8.dp,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (pinned.isNotEmpty()) {
                        item(key = "label_pinned", span = StaggeredGridItemSpan.FullLine) { SectionLabel("PINNED") }
                        items(pinned, key = { it.id }) { n ->
                            NoteCard(n, mode, n.id in selected, selecting,
                                onClick = {
                                    if (selecting) selected = toggled(selected, n.id) else onOpen(n.id)
                                },
                                onLongClick = { selected = toggled(selected, n.id) },
                                onTick = { idx -> vm.toggleItem(n.id, idx) })
                        }
                        if (others.isNotEmpty()) {
                            item(key = "label_others", span = StaggeredGridItemSpan.FullLine) { SectionLabel("OTHERS") }
                        }
                    }
                    items(others, key = { it.id }) { n ->
                        NoteCard(n, mode, n.id in selected, selecting,
                            onClick = {
                                if (selecting) selected = toggled(selected, n.id) else onOpen(n.id)
                            },
                            onLongClick = { selected = toggled(selected, n.id) },
                            onTick = { idx -> vm.toggleItem(n.id, idx) })
                    }
                }
            }
        }
        if (fabMenu && !archive && !selecting) {
            // dim the notes; tap anywhere outside to close
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { fabMenu = false }
            )
            Column(
                Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 16.dp + 64.dp + 12.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FabOption(Icons.Filled.CheckBox, "Checklist") { fabMenu = false; onOpen(NEW_CHECKLIST_ID) }
                FabOption(Icons.Filled.TextFields, "Text") { fabMenu = false; onOpen(0L) }
            }
        }
        }
    }

    if (colorDialog) {
        AlertDialog(
            onDismissRequest = { colorDialog = false },
            title = { Text("Colour") },
            text = {
                NoteColorPicker(selected = -1) { color ->
                    vm.color(selected.toList(), color)
                    colorDialog = false
                    selected = emptySet()
                }
            },
            confirmButton = { TextButton(onClick = { colorDialog = false }) { Text("Close") } }
        )
    }
}

private fun toggled(set: Set<Long>, id: Long): Set<Long> = if (id in set) set - id else set + id

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 2.dp)
    )
}

@Composable
private fun FabOption(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shadowElevation = 4.dp,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            Modifier.height(56.dp).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null)
            Spacer(Modifier.width(14.dp))
            Text(label, style = MaterialTheme.typography.titleMedium)
        }
    }
}

private const val MAX_OPEN_ITEMS = 6

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteCard(
    n: Note,
    mode: Int,
    selected: Boolean,
    selecting: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onTick: (Int) -> Unit
) {
    val (bg, fg) = noteColors(n.color)
    val checklist = remember(n.body) { parseChecklist(n.body) }
    Box(Modifier.fillMaxWidth()) {
        Card(
            colors = CardDefaults.cardColors(containerColor = bg, contentColor = fg),
            border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
        ) {
            Column(Modifier.padding(14.dp)) {
                if (n.title.isNotBlank() || n.pinned) {
                    Row(verticalAlignment = Alignment.Top) {
                        Text(
                            n.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (n.pinned) {
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Filled.PushPin, "Pinned", Modifier.size(16.dp), tint = fg.copy(alpha = 0.8f))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                if (checklist != null) {
                    val open = checklist.withIndex().filter { !it.value.checked }
                    val doneCount = checklist.count { it.checked }
                    open.take(MAX_OPEN_ITEMS).forEach { (idx, line) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.CheckBoxOutlineBlank, "Tick",
                                Modifier
                                    .size(28.dp)
                                    .clickable(enabled = !selecting) { onTick(idx) }
                                    .padding(4.dp),
                                tint = fg
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(line.text, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (open.size > MAX_OPEN_ITEMS) {
                        Text(
                            "+ ${open.size - MAX_OPEN_ITEMS} more",
                            style = MaterialTheme.typography.labelMedium,
                            color = fg.copy(alpha = 0.7f),
                            modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                        )
                    }
                    if (doneCount > 0) {
                        Text(
                            "+ $doneCount completed item${if (doneCount == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = fg.copy(alpha = 0.7f),
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                        )
                    }
                } else if (n.body.isNotBlank()) {
                    Text(
                        n.body,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = if (mode == 0) 8 else 5,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (selected) {
            Icon(
                Icons.Filled.CheckCircle, "Selected",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(24.dp)
                    .background(MaterialTheme.colorScheme.surface, CircleShape)
            )
        }
    }
}
