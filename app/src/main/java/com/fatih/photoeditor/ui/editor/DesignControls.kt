package com.fatih.photoeditor.ui.editor

import com.fatih.photoeditor.ui.components.liquidGlass
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.fatih.photoeditor.ui.components.GlassAlertDialog as AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fatih.photoeditor.R
import com.fatih.photoeditor.domain.design.DesignDefaults
import com.fatih.photoeditor.domain.design.DesignScene
import com.fatih.photoeditor.domain.model.DesignElement
import com.fatih.photoeditor.domain.model.FontFamily as DesignFont
import com.fatih.photoeditor.domain.model.TextElement
import com.fatih.photoeditor.engine.AndroidTextMeasurer
import com.fatih.photoeditor.engine.DesignDrawer
import com.fatih.photoeditor.engine.Typefaces
import com.fatih.photoeditor.ui.theme.AppColors

/** The small round colour buttons of the design tools. [allowNone] adds a first button for "no colour". */
@Composable
internal fun ColorSwatches(
    selected: Int?,
    allowNone: Boolean,
    onPick: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    ) {
        val choices: List<Int?> = if (allowNone) listOf<Int?>(null) + DesignDefaults.PALETTE else DesignDefaults.PALETTE
        items(choices) { color ->
            val isSelected = color == selected
            val name = if (color == null) {
                stringResource(R.string.design_color_none)
            } else {
                stringResource(R.string.design_color_item, String.format("%06X", color and 0xFFFFFF))
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (color == null) AppColors.PanelRaised else Color(color))
                    .border(
                        width = if (isSelected) 3.dp else 1.dp,
                        color = if (isSelected) AppColors.Lime else AppColors.Outline,
                        shape = CircleShape,
                    )
                    .clickable(role = Role.RadioButton) { onPick(color) }
                    .semantics {
                        contentDescription = name
                        this.selected = isSelected
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (color == null) {
                    // A slash through the circle: "none".
                    Canvas(modifier = Modifier.size(36.dp)) {
                        drawLine(AppColors.TextSecondary, Offset(size.width * 0.22f, size.height * 0.78f), Offset(size.width * 0.78f, size.height * 0.22f), strokeWidth = 3f)
                    }
                }
            }
        }
    }
}

/** A picture of one element (a sticker, a shape) as a button in a strip. */
@Composable
internal fun ElementThumb(
    element: DesignElement,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    size: Dp = 56.dp,
) {
    val drawer = remember { DesignDrawer() }
    val ops = remember(element) { DesignScene.element(element, THUMB_UNITS, THUMB_UNITS, AndroidTextMeasurer) }
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.1f))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) AppColors.Lime else AppColors.Outline,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                this.selected = selected
            },
    ) {
        Canvas(modifier = Modifier.size(size).padding(6.dp)) {
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                val checkpoint = native.save()
                val scale = this.size.width / THUMB_UNITS
                native.scale(scale, scale)
                drawer.draw(native, ops)
                native.restoreToCount(checkpoint)
            }
        }
    }
}

/** A chip that shows its own label in the font it stands for. */
@Composable
internal fun FontChip(label: String, font: DesignFont, selected: Boolean, onClick: () -> Unit) {
    val family = remember(font) { FontFamily(Typefaces.of(font, bold = false, italic = false)) }
    Box(
        modifier = Modifier
            .liquidGlass(
                CircleShape,
                tint = if (selected) MaterialTheme.colorScheme.primary else Color.White,
                strength = if (selected) 0.88f else 0.08f,
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .heightIn(min = 40.dp)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = family,
            style = MaterialTheme.typography.titleSmall,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A row with a label and a switch. The whole row is the switch, so the label can be tapped too. */
@Composable
internal fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
internal fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
    )
}

/**
 * Asks for the words of a text element. [initial] is empty for a new one. Cannot be confirmed while the text is
 * blank (the confirm button is off, and the dialog says so). With [singleLine] no line break can be typed (the
 * watermark is one line); [maxLength] caps the text.
 */
@Composable
internal fun TextDialog(
    initial: String,
    editing: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    singleLine: Boolean = false,
    maxLength: Int = TextElement.MAX_LENGTH,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    val blank = text.isBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (editing) R.string.design_text_dialog_edit else R.string.design_text_dialog_new)) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        val fits = it.length <= maxLength && it.lines().size <= TextElement.MAX_LINES &&
                            !(singleLine && '\n' in it)
                        if (fits) text = it
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.design_text_hint)) },
                    singleLine = singleLine,
                    minLines = if (singleLine) 1 else 2,
                    maxLines = if (singleLine) 1 else 6,
                )
                if (blank) Hint(stringResource(R.string.design_text_empty), Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }, enabled = !blank) {
                Text(stringResource(if (editing) R.string.design_action_save else R.string.design_action_add))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

private const val THUMB_UNITS = 100
