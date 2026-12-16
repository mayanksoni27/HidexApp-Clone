package com.privacyvault.app.ui.media

import android.net.Uri
import java.io.File
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.privacyvault.app.di.AppContainer
import com.privacyvault.app.domain.Category
import com.privacyvault.app.domain.VaultItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SortMode(val label: String) {
    DATE_NEW("Date · newest first"),
    DATE_OLD("Date · oldest first"),
    NAME_AZ("Name · A to Z"),
    NAME_ZA("Name · Z to A"),
    SIZE_BIG("Size · largest first"),
    SIZE_SMALL("Size · smallest first"),
    TYPE("File type")
}

enum class FileFilter(val label: String) {
    ALL("All"), PHOTOS("Photos"), VIDEOS("Videos"), PDF("PDF"), OFFICE("Docs"),
    ARCHIVES("Archives"), AUDIO("Audio"), APK("APK"), OTHER("Other"), FAVORITES("★ Favorites")
}

private val OFFICE_EXT = setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "odt", "ods", "csv", "rtf", "md")
private val ARCHIVE_EXT = setOf("zip", "rar", "7z", "tar", "gz")

private fun VaultItem.ext(): String = name.substringAfterLast('.', "").lowercase()

fun FileFilter.matches(i: VaultItem): Boolean = when (this) {
    FileFilter.ALL -> true
    FileFilter.PHOTOS -> !i.isVideo && i.mime.startsWith("image/")
    FileFilter.VIDEOS -> i.isVideo
    FileFilter.FAVORITES -> i.favorite
    FileFilter.PDF -> i.mime.contains("pdf") || i.ext() == "pdf"
    FileFilter.OFFICE -> i.ext() in OFFICE_EXT
    FileFilter.ARCHIVES -> i.ext() in ARCHIVE_EXT || i.mime.contains("zip")
    FileFilter.AUDIO -> i.mime.startsWith("audio/")
    FileFilter.APK -> i.ext() == "apk"
    FileFilter.OTHER -> !(FileFilter.PDF.matches(i) || FileFilter.OFFICE.matches(i) ||
        FileFilter.ARCHIVES.matches(i) || FileFilter.AUDIO.matches(i) || FileFilter.APK.matches(i))
}

@OptIn(ExperimentalCoroutinesApi::class)
open class FilesViewModel(private val c: AppContainer, private val category: Int) : ViewModel() {

    val isMedia = category == Category.MEDIA
    val filters: List<FileFilter> =
        if (isMedia) listOf(FileFilter.ALL, FileFilter.PHOTOS, FileFilter.VIDEOS, FileFilter.FAVORITES)
        else listOf(
            FileFilter.ALL, FileFilter.PDF, FileFilter.OFFICE, FileFilter.ARCHIVES,
            FileFilter.AUDIO, FileFilter.APK, FileFilter.OTHER, FileFilter.FAVORITES
        )

    val query = MutableStateFlow("")
    val sort = MutableStateFlow(SortMode.DATE_NEW)
    val filter = MutableStateFlow(FileFilter.ALL)
    val selected = MutableStateFlow<Set<String>>(emptySet())
    val busy = MutableStateFlow(false)
    val message = MutableStateFlow<String?>(null)
    val canUndo = MutableStateFlow(false)
    val pendingOriginals = MutableStateFlow<List<Uri>>(emptyList())
    private var lastTrashed: List<String> = emptyList()

    /** Media: 0 = grid 4, 1 = grid 3, 2 = grid 2, 3 = list.  Docs: 0 = grid, 1 = list. */
    val viewMode: StateFlow<Int> = if (isMedia) c.prefs.mediaView else c.prefs.docsView

    val items: StateFlow<List<VaultItem>> = c.session.decoy
        .flatMapLatest { d -> c.repo.files(if (d) 1 else 0, category) }
        .combine(query) { list, q ->
            if (q.isBlank()) list else list.filter { it.name.contains(q.trim(), ignoreCase = true) }
        }
        .combine(filter) { list, f -> list.filter { f.matches(it) } }
        .combine(sort) { list, s ->
            when (s) {
                SortMode.DATE_NEW -> list.sortedByDescending { it.addedAt }
                SortMode.DATE_OLD -> list.sortedBy { it.addedAt }
                SortMode.NAME_AZ -> list.sortedBy { it.name.lowercase() }
                SortMode.NAME_ZA -> list.sortedByDescending { it.name.lowercase() }
                SortMode.SIZE_BIG -> list.sortedByDescending { it.size }
                SortMode.SIZE_SMALL -> list.sortedBy { it.size }
                SortMode.TYPE -> list.sortedBy { it.name.substringAfterLast('.', "").lowercase() }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun cycleView() {
        if (isMedia) c.prefs.setMediaView((c.prefs.mediaView.value + 1) % 4)
        else c.prefs.setDocsView((c.prefs.docsView.value + 1) % 2)
    }

    // ---- selection ----
    fun toggleSelect(id: String) {
        val cur = selected.value
        selected.value = if (id in cur) cur - id else cur + id
    }

    fun selectAll() {
        selected.value = items.value.map { it.id }.toSet()
    }

    fun clearSelection() {
        selected.value = emptySet()
    }

    // ---- import ----
    fun importUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        busy.value = true
        c.appScope.launch {
            val space = c.session.space()
            val ok = mutableListOf<Uri>()
            uris.forEach { if (c.repo.importUri(it, space, category)) ok += it }
            busy.value = false
            toast("Encrypted ${ok.size} of ${uris.size} file(s) into the vault")
            pendingOriginals.value = ok
        }
    }

    /** Photo/video taken with the private camera: import it, then delete the temporary file. */
    fun importCaptured(uri: Uri, file: File) {
        busy.value = true
        c.appScope.launch {
            val ok = c.repo.importUri(uri, c.session.space(), category)
            file.delete()
            busy.value = false
            toast(if (ok) "Saved straight into the vault ✓" else "Could not save the capture")
        }
    }

    fun say(msg: String) = toast(msg)

    fun finishPending(msg: String) {
        pendingOriginals.value = emptyList()
        toast(msg)
    }

    // ---- bin / undo ----
    fun trash(item: VaultItem) = trashIds(listOf(item.id))

    fun trashSelected() {
        trashIds(selected.value.toList())
        clearSelection()
    }

    private fun trashIds(ids: List<String>) {
        if (ids.isEmpty()) return
        c.appScope.launch {
            ids.forEach { c.repo.trashFile(it) }
            lastTrashed = ids
            canUndo.value = true
            message.value = "Moved ${ids.size} item(s) to Bin"
        }
    }

    fun undo() {
        val ids = lastTrashed
        lastTrashed = emptyList()
        canUndo.value = false
        c.appScope.launch { ids.forEach { c.repo.restoreFile(it) } }
    }

    // ---- export / favorite / rename ----
    fun export(item: VaultItem) {
        c.appScope.launch {
            val ok = c.repo.exportFile(item)
            toast(if (ok) "Saved to Downloads/Hidex" else "Export failed")
        }
    }

    fun exportSelected() {
        val chosen = items.value.filter { it.id in selected.value }
        clearSelection()
        c.appScope.launch {
            var ok = 0
            chosen.forEach { if (c.repo.exportFile(it)) ok++ }
            toast("Exported $ok of ${chosen.size} to Downloads/Hidex")
        }
    }

    fun toggleFavorite(item: VaultItem) {
        c.appScope.launch { c.repo.setFileFavorite(item.id, !item.favorite) }
    }

    fun favoriteSelected() {
        val chosen = items.value.filter { it.id in selected.value }
        val makeFav = chosen.any { !it.favorite }
        clearSelection()
        c.appScope.launch { chosen.forEach { c.repo.setFileFavorite(it.id, makeFav) } }
    }

    fun rename(item: VaultItem, newName: String) {
        if (newName.isBlank()) return
        c.appScope.launch { c.repo.renameFile(item.id, newName.trim()) }
    }

    private fun toast(msg: String) {
        canUndo.value = false
        message.value = msg
    }

    fun clearMessage() {
        message.value = null
    }
}

class PhotosViewModel(c: AppContainer) : FilesViewModel(c, Category.MEDIA)
class DocsViewModel(c: AppContainer) : FilesViewModel(c, Category.DOCS)
