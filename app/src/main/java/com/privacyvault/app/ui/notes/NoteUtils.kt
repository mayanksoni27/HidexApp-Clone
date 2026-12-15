package com.privacyvault.app.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/** Pass this as the note id to open the editor with a new, empty checklist. */
const val NEW_CHECKLIST_ID = -1L

// ------------------------------------------------------------------ colours

private class NoteTone(val light: Color, val dark: Color)

val NoteInk = Color(0xFF1B1B1B)
private val NoteInkDark = Color(0xFFE8EAED)

/**
 * Index 0 = no colour. 1..6 keep the old order, so existing notes keep their colour family.
 * Every colour has a soft pastel for light mode and a deep tone for dark mode.
 */
private val NoteTones = listOf(
    NoteTone(Color(0xFFFFF59D), Color(0xFF7C4A03)), // 1 yellow
    NoteTone(Color(0xFFA5D6A7), Color(0xFF264D3B)), // 2 green
    NoteTone(Color(0xFF90CAF9), Color(0xFF256377)), // 3 blue
    NoteTone(Color(0xFFF48FB1), Color(0xFF6C394F)), // 4 pink
    NoteTone(Color(0xFFCE93D8), Color(0xFF472E5B)), // 5 purple
    NoteTone(Color(0xFFFFCC80), Color(0xFF692B17)), // 6 orange
    NoteTone(Color(0xFFF28B82), Color(0xFF77172E)), // 7 red
    NoteTone(Color(0xFF80CBC4), Color(0xFF0C625D)), // 8 teal
    NoteTone(Color(0xFFAECBFA), Color(0xFF284255)), // 9 dark blue
    NoteTone(Color(0xFFE6C9A8), Color(0xFF4B443A)), // 10 brown
    NoteTone(Color(0xFFD5D8DC), Color(0xFF3C3F43))  // 11 gray
)

val NOTE_COLOR_COUNT: Int = NoteTones.size + 1

/** Returns (background, text colour) for a note colour index, adapted to light / dark theme. */
@Composable
fun noteColors(index: Int): Pair<Color, Color> {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (index in 1..NoteTones.size) {
        val t = NoteTones[index - 1]
        if (dark) t.dark to NoteInkDark else t.light to NoteInk
    } else {
        MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
}

/** Rows of colour dots. [selected] = -1 when nothing should be highlighted. */
@Composable
fun NoteColorPicker(selected: Int, onPick: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        (0 until NOTE_COLOR_COUNT).chunked(6).forEach { rowIndexes ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                rowIndexes.forEach { i ->
                    val (bg, fg) = noteColors(i)
                    val isSel = i == selected
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(bg)
                            .border(
                                width = if (isSel) 3.dp else 1.dp,
                                color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            )
                            .clickable { onPick(i) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSel) Icon(Icons.Filled.Check, contentDescription = "Selected", tint = fg, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- checklists
// A checklist is stored as plain text, one item per line: "☐ item" or "☑ item".
// This keeps old notes and backups working - no database change needed.

private const val BOX_OPEN = "☐ "
private const val BOX_DONE = "☑ "

class CheckLine(val text: String, val checked: Boolean)

/** Returns the items if this body is a checklist (its first non-blank line starts with a box), otherwise null. */
fun parseChecklist(body: String): List<CheckLine>? {
    val lines = body.split('\n')
    val first = lines.firstOrNull { it.isNotBlank() } ?: return null
    if (!first.startsWith(BOX_OPEN) && !first.startsWith(BOX_DONE)) return null
    return lines.filter { it.isNotBlank() }.map { line ->
        when {
            line.startsWith(BOX_DONE) -> CheckLine(line.drop(BOX_DONE.length), true)
            line.startsWith(BOX_OPEN) -> CheckLine(line.drop(BOX_OPEN.length), false)
            else -> CheckLine(line, false)
        }
    }
}

/** Unticked items first, then ticked ones. Blank items are dropped. */
fun serializeChecklist(items: List<CheckLine>): String =
    (items.filter { !it.checked } + items.filter { it.checked })
        .filter { it.text.isNotBlank() }
        .joinToString("\n") { (if (it.checked) BOX_DONE else BOX_OPEN) + it.text }

/** Turns normal text into checklist items (one per non-blank line). */
fun textToChecklist(body: String): List<CheckLine> =
    body.split('\n').filter { it.isNotBlank() }.map { line ->
        when {
            line.startsWith(BOX_DONE) -> CheckLine(line.drop(BOX_DONE.length), true)
            line.startsWith(BOX_OPEN) -> CheckLine(line.drop(BOX_OPEN.length), false)
            else -> CheckLine(line, false)
        }
    }
