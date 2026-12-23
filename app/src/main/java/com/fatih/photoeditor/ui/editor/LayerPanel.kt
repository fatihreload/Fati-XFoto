package com.fatih.photoeditor.ui.editor

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.fatih.photoeditor.ui.components.GlassButton as Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.fatih.photoeditor.ui.components.GlassOutlinedButton as OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fatih.photoeditor.R
import com.fatih.photoeditor.domain.editor.EditAction
import com.fatih.photoeditor.domain.model.BlendMode
import com.fatih.photoeditor.domain.model.Layer
import com.fatih.photoeditor.domain.model.LayerMask
import com.fatih.photoeditor.domain.model.LayerSource
import com.fatih.photoeditor.domain.model.Layers
import com.fatih.photoeditor.domain.model.MaskMode
import com.fatih.photoeditor.domain.model.MaskOp
import com.fatih.photoeditor.domain.model.RetouchPoint
import com.fatih.photoeditor.ui.components.Pill
import com.fatih.photoeditor.ui.theme.AppColors

/** What the pointer does on the picture while the Layer tab is open. */
enum class LayerMode { ARRANGE, BRUSH, ERASER, SELECT }

/** The kinds of selection that can be filled into a mask. */
enum class SelectShape { RECTANGLE, ELLIPSE, FREEHAND, COLOR }

/**
 * What the Layer tab remembers: the chosen mode, the brush and the selection settings (kept across
 * rotation), and the selection being made (not kept: it belongs to the way the picture is turned now).
 */
class LayerSelection internal constructor(
    private val modeState: MutableIntState,
    private val sizeState: MutableIntState,
    private val hardnessState: MutableIntState,
    private val strengthState: MutableIntState,
    private val shapeState: MutableIntState,
    private val featherState: MutableIntState,
    private val toleranceState: MutableIntState,
    private val softnessState: MutableIntState,
) {
    var mode: LayerMode
        get() = LayerMode.entries[modeState.intValue.coerceIn(0, LayerMode.entries.lastIndex)]
        private set(value) { modeState.intValue = value.ordinal }

    /** Brush radius in thousandths of the photo's long side. */
    var sizePermille: Int
        get() = sizeState.intValue.coerceIn(MIN_SIZE, MAX_SIZE)
        set(value) { sizeState.intValue = value.coerceIn(MIN_SIZE, MAX_SIZE) }

    var hardness: Int
        get() = hardnessState.intValue.coerceIn(0, 100)
        set(value) { hardnessState.intValue = value.coerceIn(0, 100) }

    var strength: Int
        get() = strengthState.intValue.coerceIn(1, 100)
        set(value) { strengthState.intValue = value.coerceIn(1, 100) }

    var shape: SelectShape
        get() = SelectShape.entries[shapeState.intValue.coerceIn(0, SelectShape.entries.lastIndex)]
        private set(value) { shapeState.intValue = value.ordinal }

    /** How far the edge of a selection fades, in thousandths of the layer's long side. */
    var featherPermille: Int
        get() = featherState.intValue.coerceIn(0, MAX_FEATHER)
        set(value) { featherState.intValue = value.coerceIn(0, MAX_FEATHER) }

    var tolerance: Int
        get() = toleranceState.intValue.coerceIn(0, 100)
        set(value) { toleranceState.intValue = value.coerceIn(0, 100) }

    var softness: Int
        get() = softnessState.intValue.coerceIn(0, 100)
        set(value) { softnessState.intValue = value.coerceIn(0, 100) }

    /** Select everything outside the shape (or every colour except the chosen one). */
    var invert by mutableStateOf(false)

    /** The outline of the selection being made, as fractions of the picture as seen; empty when there is none. */
    var outline by mutableStateOf<List<Offset>>(emptyList())

    /** The colour picked for a colour selection, and where on the picture it was picked. */
    var pickedColor by mutableStateOf<Int?>(null)
    var pickedAt by mutableStateOf<Offset?>(null)

    val brushRadius: Float get() = sizePermille / 1000f

    val hasPending: Boolean get() = outline.size >= 3 || pickedColor != null

    fun select(next: LayerMode) {
        if (next == mode) return
        clearPending()
        mode = next
    }

    fun selectShape(next: SelectShape) {
        if (next == shape) return
        clearPending()
        shape = next
    }

    fun clearPending() {
        outline = emptyList()
        pickedColor = null
        pickedAt = null
    }

    companion object {
        const val MIN_SIZE = 5
        const val MAX_SIZE = 150
        const val MAX_FEATHER = 200
        const val DEFAULT_SIZE = 40
        const val DEFAULT_FEATHER = 20
        const val DEFAULT_TOLERANCE = 30
        const val DEFAULT_SOFTNESS = 30
    }
}

@Composable
fun rememberLayerSelection(): LayerSelection {
    val mode = rememberSaveable { mutableIntStateOf(LayerMode.ARRANGE.ordinal) }
    val size = rememberSaveable { mutableIntStateOf(LayerSelection.DEFAULT_SIZE) }
    val hardness = rememberSaveable { mutableIntStateOf(60) }
    val strength = rememberSaveable { mutableIntStateOf(100) }
    val shape = rememberSaveable { mutableIntStateOf(SelectShape.RECTANGLE.ordinal) }
    val feather = rememberSaveable { mutableIntStateOf(LayerSelection.DEFAULT_FEATHER) }
    val tolerance = rememberSaveable { mutableIntStateOf(LayerSelection.DEFAULT_TOLERANCE) }
    val softness = rememberSaveable { mutableIntStateOf(LayerSelection.DEFAULT_SOFTNESS) }
    return remember(mode, size, hardness, strength, shape, feather, tolerance, softness) {
        LayerSelection(mode, size, hardness, strength, shape, feather, tolerance, softness)
    }
}

/**
 * What the layers need from the editor: which layer is chosen, how to add, change and paint on layers,
 * and what to say. [None] does nothing, for tests of the screen on its own.
 */
class LayerController(
    val selectedId: String? = null,
    val maskView: Boolean = false,
    val busy: Boolean = false,
    val message: LayerMessage? = null,
    val onSelect: (String?) -> Unit = {},
    /** Opens the phone's picture chooser; the picture picked comes back through the editor. */
    val onAddPicture: () -> Unit = {},
    val onAddPhotoCopy: () -> Unit = {},
    val onDuplicate: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onMove: (Int) -> Unit = {},
    val onMaskView: (Boolean) -> Unit = {},
    val onStroke: (String, MaskMode, List<RetouchPoint>, Float, Int, Int) -> Unit = { _, _, _, _, _, _ -> },
    val onSelection: (String, List<RetouchPoint>, MaskMode, Float, Boolean) -> Unit = { _, _, _, _, _ -> },
    val onColorRange: (String, Int, MaskMode, Int, Int, Boolean) -> Unit = { _, _, _, _, _, _ -> },
    val onPickColor: (String, RetouchPoint, (Int) -> Unit) -> Unit = { _, _, _ -> },
    val thumbnail: suspend (String) -> Bitmap? = { null },
    val onDismissMessage: () -> Unit = {},
) {
    companion object {
        val None = LayerController()
    }
}

/** The Layer tab: the list of layers, what can be done to the chosen one, and its mask. */
@Composable
fun LayerPanel(
    selection: LayerSelection,
    layers: Layers,
    missing: Set<String>,
    controller: LayerController,
    onAction: (EditAction) -> Unit,
    landscape: Boolean,
    maxHeight: Dp,
) {
    val sizing = if (landscape) Modifier.fillMaxSize() else Modifier.heightIn(max = maxHeight)
    val chosen = controller.selectedId?.let { layers.find(it) }
    Column(modifier = sizing.verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 8.dp)) {
        LayerStrip(layers, chosen?.id, missing, controller, onAction)
        LayerButtons(layers, chosen, controller)
        if (chosen == null) {
            Hint(
                text = stringResource(if (layers.isNone) R.string.layer_hint_none else R.string.layer_hint_photo),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        } else {
            ChipRow(
                items = LayerMode.entries,
                selected = selection.mode,
                label = { it.label() },
                onSelect = { selection.select(it) },
            )
            LayerPanelPadded { Hint(stringResource(selection.mode.hint()), Modifier.padding(top = 8.dp)) }
            when (selection.mode) {
                LayerMode.ARRANGE -> ArrangeControls(chosen, onAction)
                LayerMode.BRUSH, LayerMode.ERASER -> LayerPanelPadded { BrushControls(selection) }
                LayerMode.SELECT -> SelectControls(selection, chosen, controller)
            }
            LayerPanelPadded {
                MaskControls(chosen, controller, onAction)
                if (chosen.id in missing) {
                    Text(
                        text = stringResource(R.string.layer_picture_missing),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        if (controller.busy) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(
                    text = stringResource(R.string.layer_working),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

/** A block of controls inset from the panel's sides (the chip rows run edge to edge on their own). */
@Composable
private fun LayerPanelPadded(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        content = content,
    )
}

// ---- the list of layers ------------------------------------------------------------------

@Composable
private fun LayerStrip(
    layers: Layers,
    selectedId: String?,
    missing: Set<String>,
    controller: LayerController,
    onAction: (EditAction) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        item(key = "photo") {
            LayerCard(
                name = stringResource(R.string.layer_photo),
                status = null,
                selected = selectedId == null,
                thumbnailOf = null,
                fallbackIcon = R.drawable.ic_photo,
                visible = null,
                onClick = { controller.onSelect(null) },
                onToggleVisible = {},
            )
        }
        items(layers.items, key = { it.id }) { layer ->
            val name = when (layer.source) {
                is LayerSource.Image -> stringResource(R.string.layer_name_image, layer.number)
                LayerSource.BaseCopy -> stringResource(R.string.layer_name_copy, layer.number)
            }
            val status = when {
                !layer.visible -> stringResource(R.string.layer_status_hidden)
                layer.id in missing -> stringResource(R.string.layer_status_missing)
                layer.mask?.isPlain == false -> stringResource(R.string.layer_status_masked, layer.opacity)
                else -> stringResource(R.string.layer_status_opacity, layer.opacity)
            }
            LayerCard(
                name = name,
                status = status,
                selected = layer.id == selectedId,
                thumbnailOf = (layer.source as? LayerSource.Image)?.assetId,
                fallbackIcon = R.drawable.ic_layers,
                visible = layer.visible,
                onClick = { controller.onSelect(layer.id) },
                onToggleVisible = { onAction(EditAction.SetLayerVisible(layer.id, !layer.visible)) },
                loadThumbnail = controller.thumbnail,
            )
        }
    }
}

@Composable
private fun LayerCard(
    name: String,
    status: String?,
    selected: Boolean,
    thumbnailOf: String?,
    fallbackIcon: Int,
    visible: Boolean?,
    onClick: () -> Unit,
    onToggleVisible: () -> Unit,
    loadThumbnail: suspend (String) -> Bitmap? = { null },
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    val thumbnail by produceState<ImageBitmap?>(initialValue = null, thumbnailOf) {
        value = thumbnailOf?.let { loadThumbnail(it)?.asImageBitmap() }
    }
    Column(
        modifier = Modifier.width(CARD_WIDTH),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            modifier = Modifier
                .size(CARD_WIDTH)
                .clip(shape)
                .background(colors.surfaceVariant)
                .border(
                    border = if (selected) BorderStroke(2.dp, colors.primary) else BorderStroke(1.dp, AppColors.Outline),
                    shape = shape,
                )
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = name },
            contentAlignment = Alignment.Center,
        ) {
            val image = thumbnail
            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    painter = painterResource(fallbackIcon),
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                )
            }
            if (visible != null) {
                val label = stringResource(if (visible) R.string.layer_hide else R.string.layer_show)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(3.dp)
                        .size(30.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(AppColors.Panel.copy(alpha = 0.8f))
                        .clickable(role = Role.Button, onClick = onToggleVisible)
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(if (visible) R.drawable.ic_eye else R.drawable.ic_eye_off),
                        contentDescription = null,
                        tint = if (visible) colors.onSurface else colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) colors.primary else colors.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        if (status != null) {
            Text(
                text = status,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun LayerButtons(layers: Layers, chosen: Layer?, controller: LayerController) {
    val room = layers.canAddLayer
    val index = chosen?.let { c -> layers.items.indexOfFirst { it.id == c.id } } ?: -1
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        item {
            TextButton(onClick = controller.onAddPicture, enabled = room && !controller.busy) {
                Text(stringResource(R.string.layer_add_picture))
            }
        }
        item {
            TextButton(onClick = controller.onAddPhotoCopy, enabled = room) {
                Text(stringResource(R.string.layer_add_copy))
            }
        }
        item {
            TextButton(onClick = controller.onDuplicate, enabled = chosen != null && room) {
                Text(stringResource(R.string.layer_duplicate))
            }
        }
        item {
            TextButton(onClick = { controller.onMove(1) }, enabled = chosen != null && index < layers.items.lastIndex) {
                Text(stringResource(R.string.layer_up))
            }
        }
        item {
            TextButton(onClick = { controller.onMove(-1) }, enabled = chosen != null && index > 0) {
                Text(stringResource(R.string.layer_down))
            }
        }
        item {
            TextButton(onClick = controller.onDelete, enabled = chosen != null) {
                Text(stringResource(R.string.layer_delete), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

// ---- what can be done to the chosen layer --------------------------------------------------

@Composable
private fun ArrangeControls(layer: Layer, onAction: (EditAction) -> Unit) {
    LayerPanelPadded {
        ArrangeSliders(layer, onAction)
    }
    ChipRow(
        items = BlendMode.entries,
        selected = layer.blend,
        label = { it.label() },
        onSelect = { onAction(EditAction.SetLayerBlend(layer.id, it)) },
    )
    LayerPanelPadded {
        ArrangeButtons(layer, onAction)
    }
}

@Composable
private fun ArrangeSliders(layer: Layer, onAction: (EditAction) -> Unit) {
    GradeSlider(
        label = stringResource(R.string.layer_opacity),
        description = stringResource(R.string.layer_opacity_description),
        value = layer.opacity,
        min = 0,
        max = 100,
        valueText = "${layer.opacity}%",
        snapToZero = false,
        onLive = { onAction(EditAction.LayerOpacityLive(layer.id, it)) },
        onFinish = { onAction(EditAction.LayerCommit) },
    )
    Text(
        text = stringResource(R.string.layer_blend),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun ArrangeButtons(layer: Layer, onAction: (EditAction) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(onClick = { onAction(EditAction.FlipLayer(layer.id, horizontal = true)) }) {
            Icon(painterResource(R.drawable.ic_flip_horizontal), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.layer_flip_horizontal))
        }
        OutlinedButton(onClick = { onAction(EditAction.FlipLayer(layer.id, horizontal = false)) }) {
            Icon(painterResource(R.drawable.ic_flip_vertical), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.layer_flip_vertical))
        }
    }
    TextButton(onClick = { onAction(EditAction.ResetLayerTransform(layer.id)) }) {
        Text(stringResource(R.string.layer_reset_position))
    }
}

@Composable
private fun BrushControls(selection: LayerSelection) {
    GradeSlider(
        label = stringResource(R.string.retouch_size),
        description = stringResource(R.string.retouch_size_description),
        value = selection.sizePermille,
        min = LayerSelection.MIN_SIZE,
        max = LayerSelection.MAX_SIZE,
        valueText = "%.1f%%".format(java.util.Locale.US, selection.sizePermille / 10f),
        snapToZero = false,
        onLive = { selection.sizePermille = it },
        onFinish = {},
    )
    GradeSlider(
        label = stringResource(R.string.layer_hardness),
        description = stringResource(R.string.layer_hardness_description),
        value = selection.hardness,
        min = 0,
        max = 100,
        valueText = selection.hardness.toString(),
        snapToZero = false,
        onLive = { selection.hardness = it },
        onFinish = {},
    )
    GradeSlider(
        label = stringResource(R.string.layer_strength),
        description = stringResource(R.string.layer_strength_description),
        value = selection.strength,
        min = 1,
        max = 100,
        valueText = selection.strength.toString(),
        snapToZero = false,
        onLive = { selection.strength = it },
        onFinish = {},
    )
}

@Composable
private fun SelectControls(selection: LayerSelection, layer: Layer, controller: LayerController) {
    ChipRow(
        items = SelectShape.entries,
        selected = selection.shape,
        label = { it.label() },
        onSelect = { selection.selectShape(it) },
    )
    LayerPanelPadded {
        SelectSettings(selection, layer, controller)
    }
}

@Composable
private fun SelectSettings(selection: LayerSelection, layer: Layer, controller: LayerController) {
    if (selection.shape == SelectShape.COLOR) {
        GradeSlider(
            label = stringResource(R.string.layer_tolerance),
            description = stringResource(R.string.layer_tolerance_description),
            value = selection.tolerance,
            min = 0,
            max = 100,
            valueText = selection.tolerance.toString(),
            snapToZero = false,
            onLive = { selection.tolerance = it },
            onFinish = {},
        )
        GradeSlider(
            label = stringResource(R.string.layer_softness),
            description = stringResource(R.string.layer_softness_description),
            value = selection.softness,
            min = 0,
            max = 100,
            valueText = selection.softness.toString(),
            snapToZero = false,
            onLive = { selection.softness = it },
            onFinish = {},
        )
    } else {
        GradeSlider(
            label = stringResource(R.string.layer_feather),
            description = stringResource(R.string.layer_feather_description),
            value = selection.featherPermille,
            min = 0,
            max = LayerSelection.MAX_FEATHER,
            valueText = "%.1f%%".format(java.util.Locale.US, selection.featherPermille / 10f),
            snapToZero = false,
            onLive = { selection.featherPermille = it },
            onFinish = {},
        )
    }
    val invertText = stringResource(R.string.layer_invert_selection)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(text = invertText, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        Switch(
            checked = selection.invert,
            onCheckedChange = { selection.invert = it },
            modifier = Modifier.semantics { contentDescription = invertText },
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            onClick = { selection.fill(layer.id, MaskMode.REVEAL, controller) },
            enabled = selection.hasPending && !controller.busy,
        ) {
            Text(stringResource(R.string.layer_fill_reveal))
        }
        OutlinedButton(
            onClick = { selection.fill(layer.id, MaskMode.HIDE, controller) },
            enabled = selection.hasPending && !controller.busy,
        ) {
            Text(stringResource(R.string.layer_fill_hide))
        }
        TextButton(onClick = { selection.clearPending() }, enabled = selection.hasPending) {
            Text(stringResource(R.string.layer_selection_cancel))
        }
    }
}

/** Puts the selection being made into the mask of [layerId], then forgets it. */
private fun LayerSelection.fill(layerId: String, mode: MaskMode, controller: LayerController) {
    val color = pickedColor
    if (shape == SelectShape.COLOR) {
        if (color != null) controller.onColorRange(layerId, color, mode, tolerance, softness, invert)
    } else if (outline.size >= 3) {
        controller.onSelection(
            layerId,
            outline.map { RetouchPoint(it.x, it.y) },
            mode,
            featherPermille / 1000f,
            invert,
        )
    }
    clearPending()
}

@Composable
private fun MaskControls(layer: Layer, controller: LayerController, onAction: (EditAction) -> Unit) {
    val mask = layer.mask
    Text(
        text = stringResource(R.string.layer_mask),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = 8.dp),
    )
    if (mask == null) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onAction(EditAction.AddMask(layer.id, hideAll = false)) }) {
                Text(stringResource(R.string.layer_mask_add))
            }
            OutlinedButton(onClick = { onAction(EditAction.AddMask(layer.id, hideAll = true)) }) {
                Text(stringResource(R.string.layer_mask_hide_all))
            }
        }
    } else {
        val steps = mask.ops.size
        Text(
            text = stringResource(R.string.layer_mask_steps, steps, LayerMask.MAX_OPS),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onAction(EditAction.AddMaskOp(layer.id, MaskOp.Invert)) }) {
                Text(stringResource(R.string.layer_mask_invert))
            }
            TextButton(onClick = { onAction(EditAction.RemoveMask(layer.id)) }) {
                Text(stringResource(R.string.layer_mask_remove), color = MaterialTheme.colorScheme.error)
            }
        }
        val viewText = stringResource(R.string.layer_mask_view)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(text = viewText, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Switch(
                checked = controller.maskView,
                onCheckedChange = controller.onMaskView,
                enabled = !mask.isPlain,
                modifier = Modifier.semantics { contentDescription = viewText },
            )
        }
    }
}

// ---- texts --------------------------------------------------------------------------------

@Composable
private fun LayerMode.label(): String = stringResource(
    when (this) {
        LayerMode.ARRANGE -> R.string.layer_mode_arrange
        LayerMode.BRUSH -> R.string.layer_mode_brush
        LayerMode.ERASER -> R.string.layer_mode_eraser
        LayerMode.SELECT -> R.string.layer_mode_select
    },
)

private fun LayerMode.hint(): Int = when (this) {
    LayerMode.ARRANGE -> R.string.layer_hint_arrange
    LayerMode.BRUSH -> R.string.layer_hint_brush
    LayerMode.ERASER -> R.string.layer_hint_eraser
    LayerMode.SELECT -> R.string.layer_hint_select
}

@Composable
private fun SelectShape.label(): String = stringResource(
    when (this) {
        SelectShape.RECTANGLE -> R.string.layer_shape_rectangle
        SelectShape.ELLIPSE -> R.string.layer_shape_ellipse
        SelectShape.FREEHAND -> R.string.layer_shape_freehand
        SelectShape.COLOR -> R.string.layer_shape_color
    },
)

@Composable
private fun BlendMode.label(): String = stringResource(
    when (this) {
        BlendMode.NORMAL -> R.string.blend_normal
        BlendMode.DARKEN -> R.string.blend_darken
        BlendMode.MULTIPLY -> R.string.blend_multiply
        BlendMode.COLOR_BURN -> R.string.blend_color_burn
        BlendMode.LIGHTEN -> R.string.blend_lighten
        BlendMode.SCREEN -> R.string.blend_screen
        BlendMode.COLOR_DODGE -> R.string.blend_color_dodge
        BlendMode.OVERLAY -> R.string.blend_overlay
        BlendMode.SOFT_LIGHT -> R.string.blend_soft_light
        BlendMode.HARD_LIGHT -> R.string.blend_hard_light
        BlendMode.DIFFERENCE -> R.string.blend_difference
        BlendMode.EXCLUSION -> R.string.blend_exclusion
        BlendMode.HUE -> R.string.blend_hue
        BlendMode.SATURATION -> R.string.blend_saturation
        BlendMode.COLOR -> R.string.blend_color
        BlendMode.LUMINOSITY -> R.string.blend_luminosity
    },
)

/** The message for [LayerMessage], shown in a dialog by the editor. */
@Composable
fun LayerMessage.text(): String = stringResource(
    when (this) {
        LayerMessage.UNREADABLE -> R.string.layer_error_unreadable
        LayerMessage.UNSUPPORTED -> R.string.layer_error_unsupported
        LayerMessage.OUT_OF_MEMORY -> R.string.layer_error_memory
        LayerMessage.TOO_MANY_LAYERS -> R.string.layer_error_limit
        LayerMessage.MASK_FULL -> R.string.layer_error_mask_full
        LayerMessage.PICK_FAILED -> R.string.layer_error_pick
    },
)

private val CARD_WIDTH = 84.dp
