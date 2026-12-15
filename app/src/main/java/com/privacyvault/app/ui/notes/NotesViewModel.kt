package com.privacyvault.app.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.privacyvault.app.di.AppContainer
import com.privacyvault.app.domain.Note
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class NoteSort(val label: String) {
    CUSTOM("My order"), UPDATED("Last edited"), CREATED("Date created"), TITLE("Title (A–Z)")
}

/** Remembers the id of the note being edited, so repeated saves update one note instead of creating many. */
class NoteIdHolder(@Volatile var id: Long)

@OptIn(ExperimentalCoroutinesApi::class)
class NotesViewModel(private val c: AppContainer) : ViewModel() {

    val query = MutableStateFlow("")

    /** "My order" is the default: new notes go on top and you can move notes up / down yourself. */
    val sort = MutableStateFlow(NoteSort.CUSTOM)

    /** 0 = grid, 1 = list */
    val viewMode: StateFlow<Int> = c.prefs.notesView

    // Every note operation goes through this queue, so they always run in the order they were requested
    // (e.g. "save" is guaranteed to finish before "archive" or "copy" that follows it).
    private val ops = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        c.appScope.launch {
            for (op in ops) {
                runCatching { op() }
            }
        }
    }

    private fun enqueue(op: suspend () -> Unit) {
        ops.trySend(op)
    }

    override fun onCleared() {
        ops.close()
        super.onCleared()
    }

    private val sorted: StateFlow<List<Note>> = c.session.decoy
        .flatMapLatest { d -> c.repo.notes(if (d) 1 else 0) }
        .combine(query) { list, q ->
            if (q.isBlank()) list else list.filter {
                it.title.contains(q.trim(), true) || it.body.contains(q.trim(), true)
            }
        }
        .combine(sort) { list, s ->
            when (s) {
                NoteSort.CUSTOM -> list.sortedWith(compareBy<Note> { it.position }.thenByDescending { it.updatedAt })
                NoteSort.UPDATED -> list.sortedByDescending { it.updatedAt }
                NoteSort.CREATED -> list.sortedByDescending { it.createdAt }
                NoteSort.TITLE -> list.sortedBy { it.title.lowercase() }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Notes in the main list (pinned and others are split by the screen, order is kept). */
    val notes: StateFlow<List<Note>> = sorted
        .map { list -> list.filter { !it.archived } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val archivedNotes: StateFlow<List<Note>> = sorted
        .map { list -> list.filter { it.archived } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun cycleView() {
        c.prefs.setNotesView(if (c.prefs.notesView.value == 0) 1 else 0)
    }

    suspend fun get(id: Long): Note? = c.repo.getNote(id)

    // ------------------------------------------------------------ list actions
    fun pin(ids: List<Long>, pinned: Boolean) {
        enqueue { c.repo.setNotesPinned(ids, pinned) }
    }

    fun archive(ids: List<Long>, archived: Boolean) {
        enqueue { c.repo.setNotesArchived(ids, archived) }
    }

    fun color(ids: List<Long>, color: Int) {
        enqueue { c.repo.setNotesColor(ids, color) }
    }

    fun trash(ids: List<Long>) {
        enqueue { c.repo.trashNotes(ids) }
    }

    fun restore(ids: List<Long>) {
        enqueue { c.repo.restoreNotes(ids) }
    }

    /** Ticks / unticks one item of a checklist note straight from its card. */
    fun toggleItem(noteId: Long, itemIndex: Int) {
        enqueue {
            val note = c.repo.getNote(noteId) ?: return@enqueue
            val items = parseChecklist(note.body) ?: return@enqueue
            if (itemIndex !in items.indices) return@enqueue
            val flipped = items.mapIndexed { i, line -> if (i == itemIndex) CheckLine(line.text, !line.checked) else line }
            c.repo.setNoteBody(noteId, serializeChecklist(flipped))
        }
    }

    /**
     * Moves one note a step up / down inside its section (Pinned or Others).
     * Switches to "My order" first and keeps the order you currently see, so nothing jumps around.
     */
    fun move(id: Long, up: Boolean) {
        val list = if (notes.value.any { it.id == id }) notes.value else archivedNotes.value
        val me = list.firstOrNull { it.id == id } ?: return
        val section = list.filter { it.pinned == me.pinned }.map { it.id }.toMutableList()
        val other = list.filter { it.pinned != me.pinned }.map { it.id }
        val i = section.indexOf(id)
        val j = if (up) i - 1 else i + 1
        if (i < 0 || j !in section.indices) return
        val tmp = section[i]
        section[i] = section[j]
        section[j] = tmp
        sort.value = NoteSort.CUSTOM
        enqueue {
            c.repo.setNotePositions(section)
            c.repo.setNotePositions(other)
        }
    }

    // ----------------------------------------------------------- editor actions
    /** Saves (creates or updates) the note. Saves are queued so the id is always correct. */
    fun save(holder: NoteIdHolder, title: String, body: String, color: Int, pinned: Boolean) {
        if (title.isBlank() && body.isBlank()) return
        enqueue {
            holder.id = c.repo.saveNote(holder.id, c.session.space(), title.trim(), body, color, pinned)
        }
    }

    fun archiveFromEditor(holder: NoteIdHolder, title: String, body: String, color: Int, pinned: Boolean, archive: Boolean) {
        enqueue {
            if (!(title.isBlank() && body.isBlank())) {
                holder.id = c.repo.saveNote(holder.id, c.session.space(), title.trim(), body, color, pinned)
            }
            if (holder.id > 0L) c.repo.setNotesArchived(listOf(holder.id), archive)
        }
    }

    fun trashFromEditor(holder: NoteIdHolder) {
        enqueue { if (holder.id > 0L) c.repo.trashNotes(listOf(holder.id)) }
    }

    fun copyFromEditor(holder: NoteIdHolder) {
        enqueue { if (holder.id > 0L) c.repo.copyNote(holder.id) }
    }
}
