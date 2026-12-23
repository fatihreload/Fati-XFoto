package com.fatih.photoeditor.ui.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.fatih.photoeditor.ui.components.GlassButton as Button
import androidx.compose.material3.MaterialTheme
import com.fatih.photoeditor.ui.components.GlassOutlinedButton as OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fatih.photoeditor.R
import com.fatih.photoeditor.domain.design.DesignDefaults
import com.fatih.photoeditor.domain.design.StickerCatalog
import com.fatih.photoeditor.domain.design.StickerCategory
import com.fatih.photoeditor.domain.design.TextStyle as TextLook
import com.fatih.photoeditor.domain.design.TextStyles
import com.fatih.photoeditor.domain.editor.EditAction
import com.fatih.photoeditor.domain.model.Border
import com.fatih.photoeditor.domain.model.BrushKind
import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.DesignElement
import com.fatih.photoeditor.domain.model.FontFamily
import com.fatih.photoeditor.domain.model.FrameStyle
import com.fatih.photoeditor.domain.model.PlacedElement
import com.fatih.photoeditor.domain.model.Placement
import com.fatih.photoeditor.domain.model.ShapeElement
import com.fatih.photoeditor.domain.model.ShapeKind
import com.fatih.photoeditor.domain.model.StickerElement
import com.fatih.photoeditor.domain.model.TextAlign
import com.fatih.photoeditor.domain.model.TextElement
import com.fatih.photoeditor.domain.model.TextOutline
import com.fatih.photoeditor.domain.model.TextShadow
import com.fatih.photoeditor.domain.model.Watermark
import com.fatih.photoeditor.domain.model.WatermarkPosition
import com.fatih.photoeditor.ui.components.Pill
import com.fatih.photoeditor.ui.theme.AppColors
import kotlin.math.hypot
import kotlin.math.roundToInt

/** The parts of the Desain tab. */
enum class DesignSection { TEXT, STICKER, SHAPE, DRAW, FRAME, WATERMARK }

/** Something to tell the person after a try that did not fit. */
enum class DesignMessage { TOO_MANY_OBJECTS, TOO_MANY_STROKES }

/**
 * What the Desain tab remembers: the open section, the picked element and the brush settings. The values
 * survive turning the screen; the message does not need to.
 */
@Stable
class DesignSelection internal constructor(
    private val sectionState: MutableIntState,
    private val selectedState: MutableState<String>,
    private val brushState: MutableIntState,
    private val colorState: MutableIntState,
    private val sizeState: MutableIntState,
    private val opacityState: MutableIntState,
    private val eraserState: MutableState<Boolean>,
    private val categoryState: MutableIntState,
) {
    var section: DesignSection
        get() = DesignSection.entries[sectionState.intValue.coerceIn(0, DesignSection.entries.lastIndex)]
        set(value) { sectionState.intValue = value.ordinal }

    /** The id of the picked text, sticker or shape; null when none. */
    val selectedId: String? get() = selectedState.value.ifEmpty { null }

    fun select(id: String?) {
        selectedState.value = id ?: ""
    }

    var brush: BrushKind
        get() = BrushKind.entries[brushState.intValue.coerceIn(0, BrushKind.entries.lastIndex)]
        set(value) { brushState.intValue = value.ordinal }

    var brushColor: Int
        get() = colorState.intValue
        set(value) { colorState.intValue = value }

    var brushSize: Int
        get() = sizeState.intValue
        set(value) { sizeState.intValue = value.coerceIn(DesignDefaults.MIN_BRUSH_SIZE, DesignDefaults.MAX_BRUSH_SIZE) }

    var brushOpacity: Int
        get() = opacityState.intValue
        set(value) { opacityState.intValue = value.coerceIn(5, 100) }

    var eraser: Boolean
        get() = eraserState.value
        set(value) { eraserState.value = value }

    var stickerCategory: StickerCategory
        get() = StickerCategory.entries[categoryState.intValue.coerceIn(0, StickerCategory.entries.lastIndex)]
        set(value) { categoryState.intValue = value.ordinal }

    var message: DesignMessage? by mutableStateOf<DesignMessage?>(null)

    /** Whether one finger draws on the picture instead of picking things. */
    val drawing: Boolean get() = section == DesignSection.DRAW

    /** How far the eraser reaches, as a fraction of the picture's shorter side. */
    val eraserRadius: Float get() = 0.02f + brushSize / 100f * 0.06f
}

@Composable
fun rememberDesignSelection(): DesignSelection {
    val section = rememberSaveable { mutableIntStateOf(DesignSection.STICKER.ordinal) }
    val selected = rememberSaveable { mutableStateOf("") }
    val brush = rememberSaveable { mutableIntStateOf(BrushKind.PEN.ordinal) }
    val color = rememberSaveable { mutableIntStateOf(0xFFE63946.toInt()) }
    val size = rememberSaveable { mutableIntStateOf(DesignDefaults.DEFAULT_BRUSH_SIZE) }
    val opacity = rememberSaveable { mutableIntStateOf(100) }
    val eraser = rememberSaveable { mutableStateOf(false) }
    val category = rememberSaveable { mutableIntStateOf(StickerCategory.BASIC.ordinal) }
    return remember(section, selected, brush, color, size, opacity, eraser, category) {
        DesignSelection(section, selected, brush, color, size, opacity, eraser, category)
    }
}

/** The section that edits this kind of element. */
private fun PlacedElement.section(): DesignSection = when (this) {
    is TextElement -> DesignSection.TEXT
    is StickerElement -> DesignSection.STICKER
    is ShapeElement -> DesignSection.SHAPE
}

private enum class ElementAction { DUPLICATE, DELETE, FORWARD, BACKWARD }

/** Changes to the design, kept in one place so every control reports them the same way. */
internal class DesignEditor(val design: Design, val onAction: (EditAction) -> Unit) {
    fun set(next: Design) = onAction(EditAction.SetDesign(next))
    fun live(next: Design) = onAction(EditAction.DesignLive(next))
    fun commit() = onAction(EditAction.DesignCommit)

    inline fun <reified T : PlacedElement> change(id: String, crossinline edit: (T) -> T) =
        set(design.changed(id) { if (it is T) edit(it) else it })

    inline fun <reified T : PlacedElement> changeLive(id: String, crossinline edit: (T) -> T) =
        live(design.changed(id) { if (it is T) edit(it) else it })
}

@Composable
fun DesignPanel(
    selection: DesignSelection,
    design: Design,
    onAction: (EditAction) -> Unit,
    landscape: Boolean,
    maxHeight: Dp,
) {
    val sizing = if (landscape) Modifier.fillMaxSize() else Modifier.heightIn(max = maxHeight)
    val editor = remember(design, onAction) { DesignEditor(design, onAction) }
    val chosen = selection.selectedId?.let { design.findPlaced(it) }

    // An element that is gone (deleted, undone) cannot stay picked.
    LaunchedEffect(design, selection.selectedId) {
        val id = selection.selectedId
        if (id != null && design.findPlaced(id) == null) selection.select(null)
    }
    // Picking something on the photo opens the section it belongs to.
    LaunchedEffect(chosen?.id) {
        chosen?.section()?.let { selection.section = it }
    }
    // Text has a tab of its own, so this tab shows the text controls only for a text that was picked on the photo.
    LaunchedEffect(selection.section, chosen?.id) {
        if (selection.section == DesignSection.TEXT && chosen !is TextElement) selection.section = DesignSection.STICKER
    }

    Column(modifier = sizing.verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 8.dp)) {
        ChipRow(
            items = DesignSection.entries.filter { it != DesignSection.TEXT },
            selected = selection.section,
            label = { it.label() },
            onSelect = { section ->
                selection.section = section
                selection.message = null
                // An element of another kind must not stay picked behind a section that cannot edit it.
                if (chosen != null && chosen.section() != section) selection.select(null)
            },
        )
        when (selection.section) {
            DesignSection.TEXT -> TextSection(selection, editor, chosen as? TextElement)
            DesignSection.STICKER -> StickerSection(selection, editor, chosen as? StickerElement)
            DesignSection.SHAPE -> ShapeSection(selection, editor, chosen as? ShapeElement)
            DesignSection.DRAW -> DrawSection(selection, editor)
            DesignSection.FRAME -> FrameSection(editor)
            DesignSection.WATERMARK -> WatermarkSection(editor)
        }
        selection.message?.let { message ->
            Padded {
                Text(
                    text = stringResource(
                        when (message) {
                            DesignMessage.TOO_MANY_OBJECTS -> R.string.design_message_objects
                            DesignMessage.TOO_MANY_STROKES -> R.string.design_message_strokes
                        },
                        Design.MAX_OBJECTS,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        Padded {
            TextButton(onClick = { onAction(EditAction.ResetDesign) }, enabled = !design.isNone) {
                Text(stringResource(R.string.design_reset_all))
            }
        }
    }
}

/** A block of controls inset from the panel's sides (the chip rows run edge to edge on their own). */
@Composable
internal fun Padded(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        content = content,
    )
}

// ---- shared pieces ---------------------------------------------------------------------------

/** Puts a new element on the photo and picks it, or says why it did not fit. */
private fun add(selection: DesignSelection, editor: DesignEditor, element: DesignElement) {
    if (!editor.design.canAdd(element)) {
        selection.message = DesignMessage.TOO_MANY_OBJECTS
        return
    }
    val next = editor.design.added(element)
    editor.set(next)
    selection.select(next.elements.last().id)
    selection.message = null
}

/** Size and see-through sliders and the duplicate, delete and order buttons for the picked element. */
@Composable
private fun PlacedControls(selection: DesignSelection, editor: DesignEditor, chosen: PlacedElement, sizeMax: Int = 100) {
    val p = chosen.placement
    Padded {
        GradeSlider(
            label = stringResource(R.string.design_size),
            description = stringResource(R.string.design_size),
            value = (p.size * 100).roundToInt().coerceIn(1, sizeMax),
            min = 1,
            max = sizeMax,
            valueText = "${(p.size * 100).roundToInt()}%",
            snapToZero = false,
            onLive = { v -> editor.live(editor.design.changed(chosen.id) { it.withPlacement(it.placement.copy(size = v / 100f)) }) },
            onFinish = editor::commit,
        )
        GradeSlider(
            label = stringResource(R.string.design_opacity),
            description = stringResource(R.string.design_opacity),
            value = p.opacity,
            min = Placement.MIN_OPACITY,
            max = 100,
            valueText = "${p.opacity}%",
            snapToZero = false,
            onLive = { v -> editor.live(editor.design.changed(chosen.id) { it.withPlacement(it.placement.copy(opacity = v)) }) },
            onFinish = editor::commit,
        )
    }
    ChipRowBy(
        items = ElementAction.entries,
        isSelected = { false },
        label = {
            stringResource(
                when (it) {
                    ElementAction.DUPLICATE -> R.string.design_duplicate
                    ElementAction.DELETE -> R.string.design_delete
                    ElementAction.FORWARD -> R.string.design_forward
                    ElementAction.BACKWARD -> R.string.design_backward
                },
            )
        },
        onSelect = { action ->
            when (action) {
                ElementAction.DUPLICATE -> {
                    val next = editor.design.duplicated(chosen.id)
                    if (next == editor.design) {
                        selection.message = DesignMessage.TOO_MANY_OBJECTS
                    } else {
                        editor.set(next)
                        selection.select(next.placed.firstOrNull { it.id !in editor.design.elements.map { e -> e.id } }?.id)
                        selection.message = null
                    }
                }
                ElementAction.DELETE -> {
                    editor.set(editor.design.removed(chosen.id))
                    selection.select(null)
                }
                ElementAction.FORWARD -> editor.set(editor.design.moved(chosen.id, 1))
                ElementAction.BACKWARD -> editor.set(editor.design.moved(chosen.id, -1))
            }
        },
    )
}

@Composable
private fun PickHint() {
    Padded { Hint(stringResource(R.string.design_hint_pick), Modifier.padding(top = 8.dp)) }
}

// ---- text --------------------------------------------------------------------------------------

@Composable
internal fun TextSection(selection: DesignSelection, editor: DesignEditor, chosen: TextElement?) {
    var dialog by rememberSaveable { mutableStateOf(false) }
    Padded {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            Button(onClick = { dialog = true; selection.select(null) }) { Text(stringResource(R.string.design_add_text)) }
            if (chosen != null) {
                OutlinedButton(onClick = { dialog = true }) { Text(stringResource(R.string.design_edit_text)) }
            }
        }
    }
    if (dialog) {
        val editing = chosen != null && selection.selectedId != null
        TextDialog(
            initial = if (editing) chosen!!.text else "",
            editing = editing,
            singleLine = false,
            onConfirm = { text ->
                dialog = false
                if (editing) {
                    editor.change<TextElement>(chosen!!.id) { it.copy(text = text) }
                } else {
                    add(selection, editor, DesignDefaults.text(text))
                }
            },
            onDismiss = { dialog = false },
        )
    }
    if (chosen == null) {
        Padded { Hint(stringResource(R.string.design_hint_pick_text), Modifier.padding(top = 8.dp)) }
        return
    }

    SectionLabel16(stringResource(R.string.design_text_styles))
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        items(TextStyles.all, key = { it.id }) { look ->
            FontChip(look.label(), look.font, selected = false) {
                editor.change<TextElement>(chosen.id) { look.applyTo(it) }
            }
        }
    }
    SectionLabel16(stringResource(R.string.design_font))
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        items(FontFamily.entries) { font ->
            FontChip(font.label(), font, selected = chosen.font == font) {
                editor.change<TextElement>(chosen.id) { it.copy(font = font) }
            }
        }
    }
    val styles = listOf(StyleChip.BOLD, StyleChip.ITALIC, StyleChip.LEFT, StyleChip.CENTER, StyleChip.RIGHT)
    Column(modifier = Modifier.padding(top = 8.dp)) {
        ChipRowBy(
            items = styles,
            isSelected = {
                when (it) {
                    StyleChip.BOLD -> chosen.bold
                    StyleChip.ITALIC -> chosen.italic
                    StyleChip.LEFT -> chosen.align == TextAlign.LEFT
                    StyleChip.CENTER -> chosen.align == TextAlign.CENTER
                    StyleChip.RIGHT -> chosen.align == TextAlign.RIGHT
                }
            },
            label = { stringResource(it.label) },
            onSelect = { chip ->
                editor.change<TextElement>(chosen.id) {
                    when (chip) {
                        StyleChip.BOLD -> it.copy(bold = !it.bold)
                        StyleChip.ITALIC -> it.copy(italic = !it.italic)
                        StyleChip.LEFT -> it.copy(align = TextAlign.LEFT)
                        StyleChip.CENTER -> it.copy(align = TextAlign.CENTER)
                        StyleChip.RIGHT -> it.copy(align = TextAlign.RIGHT)
                    }
                }
            },
        )
    }
    ChipRowBy(
        items = TextToggle.entries,
        isSelected = {
            when (it) {
                TextToggle.UPPERCASE -> chosen.uppercase
                TextToggle.UNDERLINE -> chosen.underline
                TextToggle.STRIKE -> chosen.strikethrough
            }
        },
        label = { stringResource(it.label) },
        onSelect = { toggle ->
            editor.change<TextElement>(chosen.id) {
                when (toggle) {
                    TextToggle.UPPERCASE -> it.copy(uppercase = !it.uppercase)
                    TextToggle.UNDERLINE -> it.copy(underline = !it.underline)
                    TextToggle.STRIKE -> it.copy(strikethrough = !it.strikethrough)
                }
            }
        },
    )
    SectionLabel16(stringResource(R.string.design_color))
    ColorSwatches(selected = chosen.color, allowNone = false, onPick = { color ->
        if (color != null) editor.change<TextElement>(chosen.id) { it.copy(color = color) }
    })
    Padded {
        GradeSlider(
            label = stringResource(R.string.design_letter_spacing),
            description = stringResource(R.string.design_letter_spacing),
            value = (chosen.letterSpacing * 100).roundToInt(),
            min = -10,
            max = 50,
            valueText = "${(chosen.letterSpacing * 100).roundToInt()}%",
            snapToZero = false,
            onLive = { v -> editor.changeLive<TextElement>(chosen.id) { it.copy(letterSpacing = v / 100f) } },
            onFinish = editor::commit,
        )
        GradeSlider(
            label = stringResource(R.string.design_line_spacing),
            description = stringResource(R.string.design_line_spacing),
            value = (chosen.lineSpacing * 100).roundToInt(),
            min = 80,
            max = 250,
            valueText = "${(chosen.lineSpacing * 100).roundToInt()}%",
            snapToZero = false,
            onLive = { v -> editor.changeLive<TextElement>(chosen.id) { it.copy(lineSpacing = v / 100f) } },
            onFinish = editor::commit,
        )
    }

    Padded {
        SwitchRow(stringResource(R.string.design_shadow), chosen.shadow != null) { on ->
            editor.change<TextElement>(chosen.id) { it.copy(shadow = if (on) TextShadow() else null) }
        }
    }
    chosen.shadow?.let { shadow ->
        ColorSwatches(selected = shadow.color, allowNone = false, onPick = { color ->
            if (color != null) editor.change<TextElement>(chosen.id) { it.copy(shadow = shadow.copy(color = color)) }
        })
        Padded {
            val distance = (hypot(shadow.offsetX, shadow.offsetY) * 100).roundToInt()
            GradeSlider(
                label = stringResource(R.string.design_shadow_distance),
                description = stringResource(R.string.design_shadow_distance),
                value = distance,
                min = 0,
                max = 30,
                valueText = "$distance%",
                snapToZero = false,
                onLive = { v ->
                    val offset = v / 100f * HALF_DIAGONAL
                    editor.changeLive<TextElement>(chosen.id) { it.copy(shadow = shadow.copy(offsetX = offset, offsetY = offset).normalized()) }
                },
                onFinish = editor::commit,
            )
            GradeSlider(
                label = stringResource(R.string.design_shadow_blur),
                description = stringResource(R.string.design_shadow_blur),
                value = (shadow.blur * 100).roundToInt(),
                min = 0,
                max = 50,
                valueText = "${(shadow.blur * 100).roundToInt()}%",
                snapToZero = false,
                onLive = { v -> editor.changeLive<TextElement>(chosen.id) { it.copy(shadow = shadow.copy(blur = v / 100f).normalized()) } },
                onFinish = editor::commit,
            )
            GradeSlider(
                label = stringResource(R.string.design_shadow_opacity),
                description = stringResource(R.string.design_shadow_opacity),
                value = shadow.opacity,
                min = 5,
                max = 100,
                valueText = "${shadow.opacity}%",
                snapToZero = false,
                onLive = { v -> editor.changeLive<TextElement>(chosen.id) { it.copy(shadow = shadow.copy(opacity = v)) } },
                onFinish = editor::commit,
            )
        }
    }

    Padded {
        SwitchRow(stringResource(R.string.design_outline), chosen.outline != null) { on ->
            editor.change<TextElement>(chosen.id) { it.copy(outline = if (on) TextOutline() else null) }
        }
    }
    chosen.outline?.let { outline ->
        ColorSwatches(selected = outline.color, allowNone = false, onPick = { color ->
            if (color != null) editor.change<TextElement>(chosen.id) { it.copy(outline = outline.copy(color = color)) }
        })
        Padded {
            GradeSlider(
                label = stringResource(R.string.design_outline_width),
                description = stringResource(R.string.design_outline_width),
                value = (outline.width * 100).roundToInt(),
                min = 1,
                max = 25,
                valueText = "${(outline.width * 100).roundToInt()}%",
                snapToZero = false,
                onLive = { v -> editor.changeLive<TextElement>(chosen.id) { it.copy(outline = outline.copy(width = v / 100f).normalized()) } },
                onFinish = editor::commit,
            )
        }
    }

    Padded {
        SwitchRow(stringResource(R.string.design_backdrop), chosen.backdrop != null) { on ->
            editor.change<TextElement>(chosen.id) { it.copy(backdrop = if (on) DesignDefaults.BLACK else null) }
        }
    }
    chosen.backdrop?.let { backdrop ->
        ColorSwatches(selected = backdrop, allowNone = false, onPick = { color ->
            if (color != null) editor.change<TextElement>(chosen.id) { it.copy(backdrop = color) }
        })
    }
    Padded {
        val turn = chosen.placement.rotation.roundToInt().coerceIn(-180, 180)
        GradeSlider(
            label = stringResource(R.string.design_rotation),
            description = stringResource(R.string.design_rotation),
            value = turn,
            min = -180,
            max = 180,
            valueText = "$turn°",
            snapToZero = true,
            onLive = { v -> editor.live(editor.design.changed(chosen.id) { it.withPlacement(it.placement.copy(rotation = v.toFloat())) }) },
            onFinish = editor::commit,
        )
    }
    SectionLabel16(stringResource(R.string.design_position))
    ChipRowBy(
        items = TextPosition.entries,
        isSelected = { false },
        label = { stringResource(it.label) },
        onSelect = { position ->
            editor.set(editor.design.changed(chosen.id) { it.withPlacement(it.placement.copy(cx = 0.5f, cy = position.cy)) })
        },
    )
    PlacedControls(selection, editor, chosen, sizeMax = 40)
}

private enum class TextToggle(val label: Int) {
    UPPERCASE(R.string.design_uppercase), UNDERLINE(R.string.design_underline), STRIKE(R.string.design_strikethrough),
}

private enum class TextPosition(val label: Int, val cy: Float) {
    TOP(R.string.design_position_top, 0.15f), MIDDLE(R.string.design_position_middle, 0.5f),
    BOTTOM(R.string.design_position_bottom, 0.85f),
}

@Composable
private fun TextLook.label(): String = stringResource(
    when (id) {
        "headline" -> R.string.design_style_headline
        "neon" -> R.string.design_style_neon
        "retro" -> R.string.design_style_retro
        "comic" -> R.string.design_style_comic
        "minimal" -> R.string.design_style_minimal
        "elegant" -> R.string.design_style_elegant
        "cinema" -> R.string.design_style_cinema
        "sticker" -> R.string.design_style_sticker
        "handwriting" -> R.string.design_style_handwriting
        "warning" -> R.string.design_style_warning
        "label" -> R.string.design_style_label
        "underline" -> R.string.design_style_underline
        "soft" -> R.string.design_style_soft
        else -> R.string.design_style_code
    },
)

private enum class StyleChip(val label: Int) {
    BOLD(R.string.design_bold), ITALIC(R.string.design_italic),
    LEFT(R.string.design_align_left), CENTER(R.string.design_align_center), RIGHT(R.string.design_align_right),
}

@Composable
internal fun SectionLabel16(text: String) {
    Box(modifier = Modifier.padding(horizontal = 16.dp)) { SectionLabel(text) }
}

// ---- stickers ----------------------------------------------------------------------------------

@Composable
private fun StickerSection(selection: DesignSelection, editor: DesignEditor, chosen: StickerElement?) {
    var query by rememberSaveable { mutableStateOf("") }
    Column(modifier = Modifier.padding(top = 8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(40) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            singleLine = true,
            label = { Text("Cari stiker") },
            placeholder = { Text("Contoh: hati, kamera, kopi") },
        )
        if (query.isBlank()) {
            ChipRow(
                items = StickerCategory.entries,
                selected = selection.stickerCategory,
                label = { it.label },
                onSelect = { selection.stickerCategory = it },
            )
        } else {
            Padded { Hint("Hasil pencarian stiker") }
        }
    }
    val visibleStickers = remember(query, selection.stickerCategory) {
        val source = if (query.isBlank()) StickerCatalog.inCategory(selection.stickerCategory) else StickerCatalog.all
        if (query.isBlank()) source else source.filter { it.name.contains(query.trim(), ignoreCase = true) || it.id.contains(query.trim(), ignoreCase = true) }
    }
    if (visibleStickers.isEmpty()) {
        Padded { Hint("Stiker tidak ditemukan. Coba kata kunci lain.") }
    }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    ) {
        items(visibleStickers) { sticker ->
            ElementThumb(
                element = StickerElement("E0", Placement(0.5f, 0.5f, 0.86f), sticker.id),
                label = sticker.name,
                selected = chosen?.stickerId == sticker.id,
                onClick = { add(selection, editor, DesignDefaults.sticker(sticker.id)) },
            )
        }
    }
    if (chosen == null) {
        PickHint()
        return
    }
    val art = StickerCatalog.find(chosen.stickerId)
    if (art?.isTintable == true) {
        SectionLabel16(stringResource(R.string.design_tint))
        ColorSwatches(selected = chosen.tint, allowNone = true, onPick = { color ->
            editor.change<StickerElement>(chosen.id) { it.copy(tint = color) }
        })
        Padded { Hint(stringResource(R.string.design_tint_hint)) }
    }
    ChipRowBy(
        items = listOf(true),
        isSelected = { chosen.flipped },
        label = { stringResource(R.string.design_flip) },
        onSelect = { editor.change<StickerElement>(chosen.id) { it.copy(flipped = !it.flipped) } },
    )
    PlacedControls(selection, editor, chosen, sizeMax = 100)
}

// ---- shapes ------------------------------------------------------------------------------------

@Composable
private fun ShapeSection(selection: DesignSelection, editor: DesignEditor, chosen: ShapeElement?) {
    LazyRow(
        modifier = Modifier.padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    ) {
        items(ShapeKind.entries) { kind ->
            val sample = DesignDefaults.shape(kind, NEW_SHAPE_COLOR).let {
                it.copy(placement = Placement(0.5f, 0.5f, 0.8f), strokeWidth = if (kind.isLinear) 0.06f else it.strokeWidth)
            }
            ElementThumb(
                element = sample,
                label = kind.label(),
                selected = chosen?.kind == kind,
                onClick = { add(selection, editor, DesignDefaults.shape(kind, NEW_SHAPE_COLOR)) },
            )
        }
    }
    if (chosen == null) {
        PickHint()
        return
    }
    val linear = chosen.kind.isLinear
    if (!linear) {
        SectionLabel16(stringResource(R.string.design_fill))
        ColorSwatches(selected = chosen.fill, allowNone = true, onPick = { color ->
            editor.change<ShapeElement>(chosen.id) { shape ->
                if (color == null && (shape.stroke == null || shape.strokeWidth <= 0f)) {
                    // Without a fill there has to be an outline, or nothing would be left to see.
                    shape.copy(fill = null, stroke = shape.fill ?: DesignDefaults.WHITE, strokeWidth = maxOf(shape.strokeWidth, 0.01f))
                } else {
                    shape.copy(fill = color)
                }
            }
        })
    }
    SectionLabel16(stringResource(if (linear) R.string.design_color else R.string.design_stroke))
    ColorSwatches(selected = chosen.stroke, allowNone = !linear, onPick = { color ->
        editor.change<ShapeElement>(chosen.id) { shape ->
            if (color == null && shape.fill == null) {
                shape.copy(stroke = null, fill = shape.stroke ?: DesignDefaults.WHITE)
            } else {
                shape.copy(stroke = color, strokeWidth = if (color != null && shape.strokeWidth <= 0f) 0.01f else shape.strokeWidth)
            }
        }
    })
    Padded {
        if (chosen.stroke != null) {
            GradeSlider(
                label = stringResource(R.string.design_stroke_width),
                description = stringResource(R.string.design_stroke_width),
                value = (chosen.strokeWidth * 1000).roundToInt(),
                min = if (chosen.fill == null) 1 else 0,
                max = 60,
                valueText = String.format(java.util.Locale.US, "%.1f%%", chosen.strokeWidth * 100),
                snapToZero = false,
                onLive = { v -> editor.changeLive<ShapeElement>(chosen.id) { it.copy(strokeWidth = v / 1000f).normalized() } },
                onFinish = editor::commit,
            )
        }
        if (!linear) {
            GradeSlider(
                label = stringResource(R.string.design_aspect),
                description = stringResource(R.string.design_aspect),
                value = (chosen.aspect * 100).roundToInt(),
                min = 10,
                max = 300,
                valueText = String.format(java.util.Locale.US, "%.2f", chosen.aspect),
                snapToZero = false,
                onLive = { v -> editor.changeLive<ShapeElement>(chosen.id) { it.copy(aspect = v / 100f).normalized() } },
                onFinish = editor::commit,
            )
        }
        if (chosen.kind == ShapeKind.ROUNDED) {
            GradeSlider(
                label = stringResource(R.string.design_corner),
                description = stringResource(R.string.design_corner),
                value = (chosen.corner * 100).roundToInt(),
                min = 0,
                max = 100,
                valueText = "${(chosen.corner * 100).roundToInt()}%",
                snapToZero = false,
                onLive = { v -> editor.changeLive<ShapeElement>(chosen.id) { it.copy(corner = v / 100f).normalized() } },
                onFinish = editor::commit,
            )
        }
    }
    PlacedControls(selection, editor, chosen, sizeMax = 100)
}

// ---- drawing -----------------------------------------------------------------------------------

@Composable
private fun DrawSection(selection: DesignSelection, editor: DesignEditor) {
    Column(modifier = Modifier.padding(top = 8.dp)) {
        ChipRowBy(
            items = BrushKind.entries,
            isSelected = { !selection.eraser && selection.brush == it },
            label = { it.label() },
            onSelect = {
                selection.brush = it
                selection.eraser = false
            },
        )
    }
    ColorSwatches(selected = selection.brushColor, allowNone = false, onPick = { color ->
        if (color != null) {
            selection.brushColor = color
            selection.eraser = false
        }
    })
    Padded {
        GradeSlider(
            label = stringResource(if (selection.eraser) R.string.design_eraser_size else R.string.design_brush_size),
            description = stringResource(R.string.design_brush_size),
            value = selection.brushSize,
            min = DesignDefaults.MIN_BRUSH_SIZE,
            max = DesignDefaults.MAX_BRUSH_SIZE,
            valueText = "${selection.brushSize}",
            snapToZero = false,
            onLive = { selection.brushSize = it },
            onFinish = {},
        )
        if (!selection.eraser) {
            GradeSlider(
                label = stringResource(R.string.design_opacity),
                description = stringResource(R.string.design_opacity),
                value = selection.brushOpacity,
                min = 5,
                max = 100,
                valueText = "${selection.brushOpacity}%",
                snapToZero = false,
                onLive = { selection.brushOpacity = it },
                onFinish = {},
            )
        }
        SwitchRow(stringResource(R.string.design_eraser), selection.eraser) { selection.eraser = it }
        Hint(stringResource(if (selection.eraser) R.string.design_eraser_hint else R.string.design_draw_hint))
        TextButton(
            onClick = { editor.set(editor.design.withoutStrokes()) },
            enabled = editor.design.strokes.isNotEmpty(),
        ) { Text(stringResource(R.string.design_clear_drawing)) }
    }
}

// ---- frame and border --------------------------------------------------------------------------

@Composable
private fun FrameSection(editor: DesignEditor) {
    val design = editor.design
    val frame = design.frame
    val border = design.border
    Column(modifier = Modifier.padding(top = 8.dp)) {
        ChipRowBy(
            items = listOf<FrameStyle?>(null) + FrameStyle.entries,
            isSelected = { it == frame?.style },
            label = { if (it == null) stringResource(R.string.design_frame_none) else it.label() },
            onSelect = { style ->
                editor.set(design.copy(frame = style?.let { DesignDefaults.frame(it) }))
            },
        )
    }
    if (frame != null) {
        SectionLabel16(stringResource(R.string.design_frame_color))
        ColorSwatches(selected = frame.color, allowNone = false, onPick = { color ->
            if (color != null) editor.set(design.copy(frame = frame.copy(color = color)))
        })
        SectionLabel16(stringResource(R.string.design_frame_accent))
        ColorSwatches(selected = frame.accent, allowNone = false, onPick = { color ->
            if (color != null) editor.set(design.copy(frame = frame.copy(accent = color)))
        })
        Padded {
            GradeSlider(
                label = stringResource(R.string.design_frame_thickness),
                description = stringResource(R.string.design_frame_thickness),
                value = (frame.thickness * 100).roundToInt(),
                min = 2,
                max = 20,
                valueText = "${(frame.thickness * 100).roundToInt()}%",
                snapToZero = false,
                onLive = { v -> editor.live(design.copy(frame = frame.copy(thickness = v / 100f).normalized())) },
                onFinish = editor::commit,
            )
        }
    }
    Padded {
        SwitchRow(stringResource(R.string.design_border), border != null) { on ->
            editor.set(design.copy(border = if (on) DesignDefaults.border() else null))
        }
    }
    if (border != null) {
        ColorSwatches(selected = border.color, allowNone = false, onPick = { color ->
            if (color != null) editor.set(design.copy(border = border.copy(color = color)))
        })
        Padded {
            GradeSlider(
                label = stringResource(R.string.design_border_thickness),
                description = stringResource(R.string.design_border_thickness),
                value = (border.thickness * 1000).roundToInt(),
                // A border needs a band or round corners, or it would be nothing at all.
                min = if (border.radius > 0f) 0 else 1,
                max = (Border.MAX_THICKNESS * 1000).roundToInt(),
                valueText = String.format(java.util.Locale.US, "%.1f%%", border.thickness * 100),
                snapToZero = false,
                onLive = { v -> editor.live(design.copy(border = border.copy(thickness = v / 1000f).normalized())) },
                onFinish = editor::commit,
            )
            GradeSlider(
                label = stringResource(R.string.design_border_radius),
                description = stringResource(R.string.design_border_radius),
                value = (border.radius * 1000).roundToInt(),
                min = if (border.thickness > 0f) 0 else 1,
                max = 150,
                valueText = String.format(java.util.Locale.US, "%.1f%%", border.radius * 100),
                snapToZero = false,
                onLive = { v -> editor.live(design.copy(border = border.copy(radius = v / 1000f).normalized())) },
                onFinish = editor::commit,
            )
        }
    }
}

// ---- watermark ---------------------------------------------------------------------------------

@Composable
private fun WatermarkSection(editor: DesignEditor) {
    val design = editor.design
    val mark = design.watermark
    var dialog by rememberSaveable { mutableStateOf(false) }
    val defaultText = stringResource(R.string.design_watermark_default)
    Padded {
        SwitchRow(stringResource(R.string.design_watermark_on), mark != null) { on ->
            editor.set(design.copy(watermark = if (on) DesignDefaults.watermark(defaultText) else null))
        }
    }
    if (mark == null) {
        Padded { Hint(stringResource(R.string.design_watermark_hint)) }
        return
    }
    Padded {
        OutlinedButton(onClick = { dialog = true }, modifier = Modifier.fillMaxWidth()) {
            Text(text = mark.text, maxLines = 1)
        }
    }
    if (dialog) {
        TextDialog(
            initial = mark.text,
            editing = true,
            singleLine = true,
            maxLength = Watermark.MAX_LENGTH,
            onConfirm = { text ->
                dialog = false
                editor.set(design.copy(watermark = mark.copy(text = text.trim()).normalized()))
            },
            onDismiss = { dialog = false },
        )
    }
    SectionLabel16(stringResource(R.string.design_font))
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        items(FontFamily.entries) { font ->
            FontChip(font.label(), font, selected = mark.font == font) {
                editor.set(design.copy(watermark = mark.copy(font = font)))
            }
        }
    }
    SectionLabel16(stringResource(R.string.design_color))
    ColorSwatches(selected = mark.color, allowNone = false, onPick = { color ->
        if (color != null) editor.set(design.copy(watermark = mark.copy(color = color)))
    })
    Padded {
        SwitchRow(stringResource(R.string.design_watermark_tiled), mark.tiled) { on ->
            editor.set(design.copy(watermark = mark.copy(tiled = on)))
        }
        SwitchRow(stringResource(R.string.design_bold), mark.bold) { on ->
            editor.set(design.copy(watermark = mark.copy(bold = on)))
        }
        if (!mark.tiled) {
            SectionLabel(stringResource(R.string.design_watermark_position))
            PositionGrid(mark.position) { editor.set(design.copy(watermark = mark.copy(position = it))) }
        }
        GradeSlider(
            label = stringResource(R.string.design_size),
            description = stringResource(R.string.design_size),
            value = (mark.size * 1000).roundToInt(),
            min = (Watermark.MIN_SIZE * 1000).roundToInt(),
            max = (Watermark.MAX_SIZE * 1000).roundToInt(),
            valueText = String.format(java.util.Locale.US, "%.1f%%", mark.size * 100),
            snapToZero = false,
            onLive = { v -> editor.live(design.copy(watermark = mark.copy(size = v / 1000f).normalized())) },
            onFinish = editor::commit,
        )
        GradeSlider(
            label = stringResource(R.string.design_opacity),
            description = stringResource(R.string.design_opacity),
            value = mark.opacity,
            min = 5,
            max = 100,
            valueText = "${mark.opacity}%",
            snapToZero = false,
            onLive = { v -> editor.live(design.copy(watermark = mark.copy(opacity = v))) },
            onFinish = editor::commit,
        )
    }
}

/** Nine places on the picture to pick from, drawn as three rows of three dots. */
@Composable
private fun PositionGrid(selected: WatermarkPosition, onPick: (WatermarkPosition) -> Unit) {
    Column(
        modifier = Modifier
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.1f))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val rows = WatermarkPosition.entries.chunked(3)
        for (row in rows) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (position in row) {
                    val isSelected = position == selected
                    val name = position.label()
                    Box(
                        modifier = Modifier
                            .size(width = 52.dp, height = 36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) AppColors.Lime else AppColors.Panel)
                            .border(1.dp, AppColors.Outline, RoundedCornerShape(8.dp))
                            .clickable(role = Role.RadioButton) { onPick(position) }
                            .semantics {
                                contentDescription = name
                                this.selected = isSelected
                            },
                    )
                }
            }
        }
    }
}

// ---- names -------------------------------------------------------------------------------------

private const val HALF_DIAGONAL = 0.70710678f

/** The fill of a shape that was just added: the app's lime, so it stands out on most photos. */
private const val NEW_SHAPE_COLOR = 0xFFC6F135.toInt()

@Composable
private fun DesignSection.label(): String = stringResource(
    when (this) {
        DesignSection.TEXT -> R.string.design_section_text
        DesignSection.STICKER -> R.string.design_section_sticker
        DesignSection.SHAPE -> R.string.design_section_shape
        DesignSection.DRAW -> R.string.design_section_draw
        DesignSection.FRAME -> R.string.design_section_frame
        DesignSection.WATERMARK -> R.string.design_section_watermark
    },
)

@Composable
private fun FontFamily.label(): String = stringResource(
    when (this) {
        FontFamily.SANS -> R.string.font_sans
        FontFamily.LIGHT -> R.string.font_light
        FontFamily.MEDIUM -> R.string.font_medium
        FontFamily.BLACK -> R.string.font_black
        FontFamily.CONDENSED -> R.string.font_condensed
        FontFamily.SERIF -> R.string.font_serif
        FontFamily.MONO -> R.string.font_mono
        FontFamily.CURSIVE -> R.string.font_cursive
        FontFamily.CASUAL -> R.string.font_casual
    },
)

@Composable
private fun ShapeKind.label(): String = stringResource(
    when (this) {
        ShapeKind.RECTANGLE -> R.string.shape_rect
        ShapeKind.ROUNDED -> R.string.shape_round
        ShapeKind.ELLIPSE -> R.string.shape_ellipse
        ShapeKind.TRIANGLE -> R.string.shape_triangle
        ShapeKind.DIAMOND -> R.string.shape_diamond
        ShapeKind.HEXAGON -> R.string.shape_hexagon
        ShapeKind.STAR -> R.string.shape_star
        ShapeKind.HEART -> R.string.shape_heart
        ShapeKind.LINE -> R.string.shape_line
        ShapeKind.ARROW -> R.string.shape_arrow
    },
)

@Composable
private fun BrushKind.label(): String = stringResource(
    when (this) {
        BrushKind.PEN -> R.string.brush_pen
        BrushKind.MARKER -> R.string.brush_marker
        BrushKind.HIGHLIGHTER -> R.string.brush_highlighter
        BrushKind.NEON -> R.string.brush_neon
    },
)

@Composable
private fun FrameStyle.label(): String = stringResource(
    when (this) {
        FrameStyle.POLAROID -> R.string.frame_polaroid
        FrameStyle.FILM -> R.string.frame_film
        FrameStyle.DOUBLE -> R.string.frame_double
        FrameStyle.MAT -> R.string.frame_mat
        FrameStyle.ROUNDED -> R.string.frame_rounded
        FrameStyle.CORNERS -> R.string.frame_corners
        FrameStyle.VINTAGE -> R.string.frame_vintage
        FrameStyle.NEON -> R.string.frame_neon
    },
)

@Composable
private fun WatermarkPosition.label(): String = stringResource(
    when (this) {
        WatermarkPosition.TOP_LEFT -> R.string.position_top_left
        WatermarkPosition.TOP -> R.string.position_top
        WatermarkPosition.TOP_RIGHT -> R.string.position_top_right
        WatermarkPosition.LEFT -> R.string.position_left
        WatermarkPosition.CENTER -> R.string.position_center
        WatermarkPosition.RIGHT -> R.string.position_right
        WatermarkPosition.BOTTOM_LEFT -> R.string.position_bottom_left
        WatermarkPosition.BOTTOM -> R.string.position_bottom
        WatermarkPosition.BOTTOM_RIGHT -> R.string.position_bottom_right
    },
)
