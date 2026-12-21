package com.fatih.photoeditor.ui.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fatih.photoeditor.R
import com.fatih.photoeditor.domain.editor.EditAction
import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.TextElement

/**
 * The Teks tab, next to Transform: add words to the photo and set them up. It works on the text elements
 * of the same design the Desain tab edits, so both tabs see the same picture and one undo history. On the
 * photo a text is picked, moved, turned and resized with the fingers.
 */
@Composable
fun TextPanel(
    selection: DesignSelection,
    design: Design,
    onAction: (EditAction) -> Unit,
    landscape: Boolean,
    maxHeight: Dp,
) {
    val sizing = if (landscape) Modifier.fillMaxSize() else Modifier.heightIn(max = maxHeight)
    val editor = remember(design, onAction) { DesignEditor(design, onAction) }
    val texts = design.placed.filterIsInstance<TextElement>()
    val chosen = selection.selectedId?.let { design.findPlaced(it) } as? TextElement

    // This tab takes one finger as picking and moving, never as drawing.
    LaunchedEffect(Unit) {
        selection.section = DesignSection.TEXT
        selection.message = null
    }
    // Only a text can stay picked here, and one that is gone (deleted, undone) cannot.
    LaunchedEffect(design, selection.selectedId) {
        val id = selection.selectedId
        if (id != null && design.findPlaced(id) !is TextElement) selection.select(null)
    }

    Column(modifier = sizing.verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 8.dp)) {
        if (texts.size > 1) {
            SectionLabel16(stringResource(R.string.text_list))
            ChipRowBy(
                items = texts,
                isSelected = { it.id == chosen?.id },
                label = { it.text.lineSequence().first().take(LIST_LABEL_LENGTH) },
                onSelect = { selection.select(it.id) },
            )
        }
        TextSection(selection, editor, chosen)
        selection.message?.let {
            Padded {
                Text(
                    text = stringResource(R.string.design_message_objects, Design.MAX_OBJECTS),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        Padded {
            TextButton(
                onClick = {
                    editor.set(texts.fold(design) { acc, text -> acc.removed(text.id) })
                    selection.select(null)
                },
                enabled = texts.isNotEmpty(),
            ) {
                Text(stringResource(R.string.text_remove_all))
            }
        }
    }
}

private const val LIST_LABEL_LENGTH = 14
