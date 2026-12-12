package com.fatih.photoeditor.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fatih.photoeditor.R
import com.fatih.photoeditor.domain.editor.EditAction
import com.fatih.photoeditor.domain.model.AspectRatio
import com.fatih.photoeditor.ui.components.Pill
import com.fatih.photoeditor.ui.components.ToolButton

private data class Tool(val icon: Int, val label: Int, val action: EditAction)

private val tools = listOf(
    Tool(R.drawable.ic_crop, R.string.tool_crop, EditAction.StartCrop),
    Tool(R.drawable.ic_rotate_left, R.string.tool_rotate_left, EditAction.RotateLeft),
    Tool(R.drawable.ic_rotate_right, R.string.tool_rotate_right, EditAction.RotateRight),
    Tool(R.drawable.ic_flip_horizontal, R.string.tool_flip_horizontal, EditAction.FlipHorizontal),
    Tool(R.drawable.ic_flip_vertical, R.string.tool_flip_vertical, EditAction.FlipVertical),
)

/** Portrait toolbar: one row under the photo. */
@Composable
fun ToolRow(onAction: (EditAction) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
        for (tool in tools) {
            ToolButton(
                icon = tool.icon,
                label = stringResource(tool.label),
                onClick = { onAction(tool.action) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Landscape toolbar: two columns beside the photo. */
@Composable
fun ToolColumns(onAction: (EditAction) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        for (pair in tools.chunked(2)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (tool in pair) {
                    ToolButton(
                        icon = tool.icon,
                        label = stringResource(tool.label),
                        onClick = { onAction(tool.action) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun aspectLabel(aspect: AspectRatio): String = when (aspect) {
    AspectRatio.FREE -> stringResource(R.string.aspect_free)
    AspectRatio.ORIGINAL -> stringResource(R.string.aspect_original)
    else -> "${aspect.widthUnits}:${aspect.heightUnits}"
}

@Composable
fun CropBar(selected: AspectRatio, onAction: (EditAction) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            items(AspectRatio.entries) { aspect ->
                Pill(
                    text = aspectLabel(aspect),
                    selected = aspect == selected,
                    onClick = { onAction(EditAction.SelectAspect(aspect)) },
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = { onAction(EditAction.CancelCrop) }) {
                Text(stringResource(R.string.action_cancel))
            }
            TextButton(onClick = { onAction(EditAction.ResetCrop) }) {
                Text(stringResource(R.string.crop_reset))
            }
            ApplyButton(onAction)
        }
    }
}

@Composable
fun CropColumn(selected: AspectRatio, onAction: (EditAction) -> Unit) {
    Column(modifier = Modifier.fillMaxHeight().padding(8.dp)) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (pair in AspectRatio.entries.chunked(2)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (aspect in pair) {
                        Pill(
                            text = aspectLabel(aspect),
                            selected = aspect == selected,
                            onClick = { onAction(EditAction.SelectAspect(aspect)) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            TextButton(
                onClick = { onAction(EditAction.ResetCrop) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.crop_reset))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = { onAction(EditAction.CancelCrop) }) {
                Text(stringResource(R.string.action_cancel))
            }
            ApplyButton(onAction)
        }
    }
}

@Composable
private fun ApplyButton(onAction: (EditAction) -> Unit) {
    Button(onClick = { onAction(EditAction.ApplyCrop) }) {
        Icon(
            painter = painterResource(R.drawable.ic_check),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.action_apply),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/** The groups of tools. The order is the order of the tab buttons. */
enum class EditorTab { TRANSFORM, ADJUST, COLOR, EFFECTS }

@Composable
fun EditorTabs(selected: EditorTab, onSelect: (EditorTab) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        TabButton(
            icon = R.drawable.ic_crop,
            label = stringResource(R.string.tab_transform),
            selected = selected == EditorTab.TRANSFORM,
            onClick = { onSelect(EditorTab.TRANSFORM) },
            modifier = Modifier.weight(1f),
        )
        TabButton(
            icon = R.drawable.ic_adjust,
            label = stringResource(R.string.tab_adjust),
            selected = selected == EditorTab.ADJUST,
            onClick = { onSelect(EditorTab.ADJUST) },
            modifier = Modifier.weight(1f),
        )
        TabButton(
            icon = R.drawable.ic_color,
            label = stringResource(R.string.tab_color),
            selected = selected == EditorTab.COLOR,
            onClick = { onSelect(EditorTab.COLOR) },
            modifier = Modifier.weight(1f),
        )
        TabButton(
            icon = R.drawable.ic_effects,
            label = stringResource(R.string.tab_effects),
            selected = selected == EditorTab.EFFECTS,
            onClick = { onSelect(EditorTab.EFFECTS) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TabButton(
    icon: Int,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val color = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    // Icon above the label: four tabs have to fit the 260 dp side panel in landscape.
    Column(
        modifier = modifier
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
