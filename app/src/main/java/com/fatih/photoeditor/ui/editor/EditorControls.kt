package com.fatih.photoeditor.ui.editor

import com.fatih.photoeditor.ui.components.liquidGlass
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import com.fatih.photoeditor.ui.components.GlassButton as Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalDensity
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
enum class EditorTab { TRANSFORM, TEXT, ADJUST, COLOR, FILTER, EFFECTS, RETOUCH, LAYERS, DESIGN, AI }

private data class TabSpec(val tab: EditorTab, val icon: Int, val label: Int)

private val tabSpecs = listOf(
    TabSpec(EditorTab.TRANSFORM, R.drawable.ic_crop, R.string.tab_transform),
    TabSpec(EditorTab.TEXT, R.drawable.ic_text, R.string.tab_text),
    TabSpec(EditorTab.ADJUST, R.drawable.ic_adjust, R.string.tab_adjust),
    TabSpec(EditorTab.COLOR, R.drawable.ic_color, R.string.tab_color),
    TabSpec(EditorTab.FILTER, R.drawable.ic_filter, R.string.tab_filter),
    TabSpec(EditorTab.EFFECTS, R.drawable.ic_effects, R.string.tab_effects),
    TabSpec(EditorTab.RETOUCH, R.drawable.ic_retouch, R.string.tab_retouch),
    TabSpec(EditorTab.LAYERS, R.drawable.ic_layers, R.string.tab_layers),
    TabSpec(EditorTab.DESIGN, R.drawable.ic_design, R.string.tab_design),
    TabSpec(EditorTab.AI, R.drawable.ic_ai, R.string.tab_ai),
)

/** The narrowest a tab may get; when they do not all fit, the row scrolls sideways. */
private val MIN_TAB_WIDTH = 56.dp

@Composable
fun EditorTabs(selected: EditorTab, onSelect: (EditorTab) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val fits = maxWidth - 24.dp >= MIN_TAB_WIDTH * tabSpecs.size
        val scroll = rememberScrollState()
        val tabPx = with(LocalDensity.current) { MIN_TAB_WIDTH.toPx() }
        // A tab chosen before a turn of the screen may sit out of sight; bring it back.
        LaunchedEffect(selected, fits) {
            if (!fits) scroll.animateScrollTo((tabSpecs.indexOfFirst { it.tab == selected } * tabPx).toInt())
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (fits) Modifier else Modifier.horizontalScroll(scroll))
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .liquidGlass(MaterialTheme.shapes.extraLarge, strength = 0.06f)
                .padding(4.dp),
        ) {
            for (spec in tabSpecs) {
                TabButton(
                    icon = spec.icon,
                    label = stringResource(spec.label),
                    selected = selected == spec.tab,
                    onClick = { onSelect(spec.tab) },
                    modifier = if (fits) Modifier.weight(1f) else Modifier.width(MIN_TAB_WIDTH),
                )
            }
        }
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
    // Icon above the label, so seven tabs stay narrow; the row scrolls where they still do not fit.
    Column(
        modifier = modifier
            .then(if (selected) Modifier.liquidGlass(MaterialTheme.shapes.large, strength = 0.14f) else Modifier)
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
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
