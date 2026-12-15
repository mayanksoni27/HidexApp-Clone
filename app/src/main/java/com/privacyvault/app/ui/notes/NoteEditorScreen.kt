package com.privacyvault.app.ui.notes

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.privacyvault.app.ui.util.appViewModel
import com.privacyvault.app.ui.util.formatDate

private data class EditItem(val key: Long, val text: String, val checked: Boolean)

/**
 * Keep-style editor. A note is either normal text or a checklist (real checkboxes).
 * It saves by itself when you go back or leave the app, and only when something changed.
 * noteId: 0 = new note, [NEW_CHECKLIST_ID] = new checklist, otherwise an existing note.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorScreen(noteId: Long, onBack: () -> Unit) {
    val vm = appViewModel<NotesViewModel>()
    val ctx = LocalContext.current
    val startId = if (noteId > 0L) noteId else 0L
    val holder = remember { NoteIdHolder(startId) }
    val items = remember { mutableStateListOf<EditItem>() }
    var nextKey by remember { mutableLongStateOf(1L) }
    var loaded by remember { mutableStateOf(startId == 0L) }
    var title by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var checklist by remember { mutableStateOf(noteId == NEW_CHECKLIST_ID) }
    var color by remember { mutableIntStateOf(0) }
    var pinned by remember { mutableStateOf(false) }
    var archived by remember { mutableStateOf(false) }
    var editedAt by remember { mutableLongStateOf(0L) }
    var showColors by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showDone by remember { mutableStateOf(true) }
    var focusKey by remember { mutableLongStateOf(-1L) }
    var savedKey by remember { mutableStateOf<String?>(null) }

    fun newKey(): Long {
        val k = nextKey
        nextKey = k + 1
        return k
    }

    fun currentBody(): String =
        if (checklist) serializeChecklist(items.map { CheckLine(it.text, it.checked) }) else text

    fun stateKey(): String = "$title\u0000${currentBody()}\u0000$color\u0000$pinned"

    fun persist() {
        if (!loaded) return
        val body = currentBody()
        if (title.isBlank() && body.isBlank()) return
        val k = stateKey()
        if (k == savedKey) return
        savedKey = k
        vm.save(holder, title, body, color, pinned)
    }

    fun updateItem(k: Long, change: (EditItem) -> EditItem) {
        val i = items.indexOfFirst { it.key == k }
        if (i >= 0) items[i] = change(items[i])
    }

    /** Adds an item after [afterKey] (or at the end) and returns its key. */
    fun addItem(afterKey: Long?, itemText: String): Long {
        val nk = newKey()
        val at = if (afterKey == null) items.size else items.indexOfFirst { it.key == afterKey } + 1
        items.add(at.coerceIn(0, items.size), EditItem(nk, itemText, false))
        return nk
    }

    fun toggleChecklistMode() {
        if (checklist) {
            val ordered = items.filter { !it.checked } + items.filter { it.checked }
            text = ordered.map { it.text }.filter { it.isNotBlank() }.joinToString("\n")
            items.clear()
            checklist = false
        } else {
            items.clear()
            textToChecklist(text).forEach { items.add(EditItem(newKey(), it.text, it.checked)) }
            if (items.isEmpty()) focusKey = addItem(null, "")
            text = ""
            checklist = true
        }
    }

    // Load an existing note (or start an empty checklist).
    LaunchedEffect(startId) {
        if (startId != 0L) {
            val n = vm.get(startId)
            if (n != null) {
                title = n.title
                color = n.color
                pinned = n.pinned
                archived = n.archived
                editedAt = n.updatedAt
                val parsed = parseChecklist(n.body)
                if (parsed != null) {
                    checklist = true
                    items.clear()
                    parsed.forEach { items.add(EditItem(newKey(), it.text, it.checked)) }
                } else {
                    text = n.body
                }
            }
            loaded = true
            savedKey = stateKey()
        } else if (noteId == NEW_CHECKLIST_ID && items.isEmpty()) {
            focusKey = addItem(null, "")
        }
    }

    // Save when the app goes to the background, so nothing is lost.
    val latestPersist by rememberUpdatedState<() -> Unit>({ persist() })
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) latestPersist()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun saveAndExit() {
        persist()
        onBack()
    }

    BackHandler { saveAndExit() }

    val (bg, fg) = noteColors(color)
    val fieldColors = TextFieldDefaults.colors(
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        focusedTextColor = fg,
        unfocusedTextColor = fg,
        cursorColor = fg,
        focusedPlaceholderColor = fg.copy(alpha = 0.5f),
        unfocusedPlaceholderColor = fg.copy(alpha = 0.5f)
    )

    Scaffold(
        containerColor = bg,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = { saveAndExit() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    IconButton(onClick = {
                        pinned = !pinned
                        if (pinned) archived = false
                    }) {
                        Icon(if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, if (pinned) "Unpin" else "Pin")
                    }
                    IconButton(onClick = {
                        vm.archiveFromEditor(holder, title, currentBody(), color, pinned, !archived)
                        Toast.makeText(ctx, if (archived) "Unarchived" else "Archived", Toast.LENGTH_SHORT).show()
                        onBack()
                    }) {
                        Icon(if (archived) Icons.Filled.Unarchive else Icons.Filled.Archive, if (archived) "Unarchive" else "Archive")
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                                text = { Text("Make a copy") },
                                onClick = {
                                    showMenu = false
                                    persist()
                                    if (title.isNotBlank() || currentBody().isNotBlank()) {
                                        vm.copyFromEditor(holder)
                                        Toast.makeText(ctx, "Copy created", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(if (checklist) Icons.Filled.TextFields else Icons.Filled.CheckBox, null) },
                                text = { Text(if (checklist) "Hide checkboxes" else "Show checkboxes") },
                                onClick = { showMenu = false; toggleChecklistMode() }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Filled.Delete, null) },
                                text = { Text("Delete") },
                                onClick = {
                                    showMenu = false
                                    vm.trashFromEditor(holder)
                                    Toast.makeText(ctx, "Moved to Bin", Toast.LENGTH_SHORT).show()
                                    onBack()
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = bg,
                    scrolledContainerColor = bg,
                    navigationIconContentColor = fg,
                    actionIconContentColor = fg,
                    titleContentColor = fg
                )
            )
        },
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { showColors = true }) { Icon(Icons.Filled.Palette, "Colour", tint = fg) }
                IconButton(onClick = { toggleChecklistMode() }) {
                    Icon(if (checklist) Icons.Filled.TextFields else Icons.Filled.CheckBox,
                        if (checklist) "Hide checkboxes" else "Show checkboxes", tint = fg)
                }
                Spacer(Modifier.weight(1f))
                if (editedAt > 0L) {
                    Text("Edited ${formatDate(editedAt)}", style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.75f))
                }
                Spacer(Modifier.width(16.dp))
            }
        }
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            TextField(
                value = title,
                onValueChange = { title = it },
                placeholder = { Text("Title", style = MaterialTheme.typography.headlineSmall) },
                textStyle = MaterialTheme.typography.headlineSmall,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            if (checklist) {
                val open = items.filter { !it.checked }
                val done = items.filter { it.checked }
                open.forEach { item ->
                    key(item.key) {
                        ChecklistRow(
                            item = item, bg = bg, fg = fg, fieldColors = fieldColors,
                            wantsFocus = focusKey == item.key,
                            onFocusHandled = { if (focusKey == item.key) focusKey = -1L },
                            onText = { v -> updateItem(item.key) { it.copy(text = v) } },
                            onEnter = { v ->
                                updateItem(item.key) { it.copy(text = v.substringBefore('\n')) }
                                focusKey = addItem(item.key, v.substringAfter('\n').replace('\n', ' '))
                            },
                            onToggle = { updateItem(item.key) { it.copy(checked = true) } },
                            onRemove = { items.removeAll { it.key == item.key } },
                            onBackspaceEmpty = {
                                val idx = items.indexOfFirst { it.key == item.key }
                                val prev = items.take(maxOf(idx, 0)).lastOrNull { !it.checked }
                                items.removeAll { it.key == item.key }
                                if (prev != null) focusKey = prev.key
                            }
                        )
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { focusKey = addItem(null, "") }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Add, null, tint = fg.copy(alpha = 0.7f))
                    Spacer(Modifier.width(20.dp))
                    Text("Add item", style = MaterialTheme.typography.bodyLarge, color = fg.copy(alpha = 0.7f))
                }
                if (done.isNotEmpty()) {
                    Box(
                        Modifier
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(fg.copy(alpha = 0.25f))
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { showDone = !showDone }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(if (showDone) Icons.Filled.ExpandMore else Icons.Filled.ChevronRight, null, tint = fg)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "${done.size} Completed item${if (done.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.titleSmall,
                            color = fg
                        )
                    }
                    if (showDone) {
                        done.forEach { item ->
                            key(item.key) {
                                ChecklistRow(
                                    item = item, bg = bg, fg = fg, fieldColors = fieldColors,
                                    wantsFocus = false,
                                    onFocusHandled = {},
                                    onText = { v -> updateItem(item.key) { it.copy(text = v) } },
                                    onEnter = { v -> updateItem(item.key) { it.copy(text = v.substringBefore('\n')) } },
                                    onToggle = { updateItem(item.key) { it.copy(checked = false) } },
                                    onRemove = { items.removeAll { it.key == item.key } },
                                    onBackspaceEmpty = { items.removeAll { it.key == item.key } }
                                )
                            }
                        }
                    }
                }
            } else {
                TextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("Note") },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 320.dp)
                )
            }
            Spacer(Modifier.height(80.dp))
        }
    }

    if (showColors) {
        ModalBottomSheet(onDismissRequest = { showColors = false }) {
            Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
                Text("Colour", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(16.dp))
                NoteColorPicker(selected = color) { color = it }
            }
        }
    }
}

@Composable
private fun ChecklistRow(
    item: EditItem,
    bg: Color,
    fg: Color,
    fieldColors: TextFieldColors,
    wantsFocus: Boolean,
    onFocusHandled: () -> Unit,
    onText: (String) -> Unit,
    onEnter: (String) -> Unit,
    onToggle: () -> Unit,
    onRemove: () -> Unit,
    onBackspaceEmpty: () -> Unit
) {
    val requester = remember { FocusRequester() }
    var hasFocus by remember { mutableStateOf(false) }

    LaunchedEffect(wantsFocus) {
        if (wantsFocus) {
            withFrameNanos { }
            try {
                requester.requestFocus()
            } catch (e: IllegalStateException) {
                // the field was not on screen yet - ignore
            }
            onFocusHandled()
        }
    }

    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked = item.checked,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(
                checkedColor = fg.copy(alpha = 0.75f),
                uncheckedColor = fg.copy(alpha = 0.75f),
                checkmarkColor = bg
            )
        )
        TextField(
            value = item.text,
            onValueChange = { v -> if ('\n' in v) onEnter(v) else onText(v) },
            placeholder = { Text("List item") },
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None,
                color = if (item.checked) fg.copy(alpha = 0.55f) else fg
            ),
            colors = fieldColors,
            modifier = Modifier
                .weight(1f)
                .focusRequester(requester)
                .onFocusChanged { hasFocus = it.isFocused }
                .onPreviewKeyEvent { e ->
                    if (e.key == Key.Backspace && e.type == KeyEventType.KeyDown && item.text.isEmpty()) {
                        onBackspaceEmpty()
                        true
                    } else {
                        false
                    }
                }
        )
        if (hasFocus) {
            IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, "Remove item", tint = fg.copy(alpha = 0.7f)) }
        }
    }
}
