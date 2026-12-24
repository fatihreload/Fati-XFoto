package com.fatih.photoeditor.ui.editor

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.BoxWithConstraints
import com.fatih.photoeditor.data.LutCategory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import com.fatih.photoeditor.ui.components.GlassButton as Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fatih.photoeditor.R
import com.fatih.photoeditor.data.LutInfo
import com.fatih.photoeditor.domain.editor.EditAction
import com.fatih.photoeditor.domain.model.BalanceAxis
import com.fatih.photoeditor.domain.model.BalanceRange
import com.fatih.photoeditor.domain.model.ColorGrading
import com.fatih.photoeditor.domain.model.Curve
import com.fatih.photoeditor.domain.model.CurveChannel
import com.fatih.photoeditor.domain.model.HslBand
import com.fatih.photoeditor.domain.model.HslChannel
import com.fatih.photoeditor.domain.model.HslSettings
import com.fatih.photoeditor.domain.model.LutSelection
import com.fatih.photoeditor.domain.model.TonalRange
import com.fatih.photoeditor.domain.model.Wheel
import com.fatih.photoeditor.domain.model.WheelRange
import com.fatih.photoeditor.ui.components.Pill
import com.fatih.photoeditor.ui.theme.AppColors
import kotlin.math.abs
import kotlin.math.roundToInt

/** Within this many steps of zero a slider snaps to exactly zero. */
private const val ZERO_SNAP = 2

enum class ColorSection { HSL, CURVES, WHEELS, BALANCE, LUT, SELECTIVE_COLOR, SPLIT_TONING }

/** Which section, band, curve, wheel and tonal range are selected; kept across rotation. */
class ColorSelection internal constructor(
    private val sectionState: MutableIntState,
    private val bandState: MutableIntState,
    private val curveState: MutableIntState,
    private val wheelState: MutableIntState,
    private val tonalState: MutableIntState,
) {
    var section: ColorSection
        get() = ColorSection.entries[sectionState.intValue.coerceIn(0, ColorSection.entries.lastIndex)]
        set(value) { sectionState.intValue = value.ordinal }

    var band: HslBand
        get() = HslBand.entries[bandState.intValue.coerceIn(0, HslBand.entries.lastIndex)]
        set(value) { bandState.intValue = value.ordinal }

    var curve: CurveChannel
        get() = CurveChannel.entries[curveState.intValue.coerceIn(0, CurveChannel.entries.lastIndex)]
        set(value) { curveState.intValue = value.ordinal }

    var wheel: WheelRange
        get() = WheelRange.entries[wheelState.intValue.coerceIn(0, WheelRange.entries.lastIndex)]
        set(value) { wheelState.intValue = value.ordinal }

    var tonal: TonalRange
        get() = TonalRange.entries[tonalState.intValue.coerceIn(0, TonalRange.entries.lastIndex)]
        set(value) { tonalState.intValue = value.ordinal }
}

@Composable
fun rememberColorSelection(): ColorSelection {
    val section = rememberSaveable { mutableIntStateOf(0) }
    val band = rememberSaveable { mutableIntStateOf(0) }
    val curve = rememberSaveable { mutableIntStateOf(0) }
    val wheel = rememberSaveable { mutableIntStateOf(0) }
    val tonal = rememberSaveable { mutableIntStateOf(0) }
    return remember(section, band, curve, wheel, tonal) { ColorSelection(section, band, curve, wheel, tonal) }
}

/** Everything the LUT section needs from outside: the list, import/delete, and the last error. */
class LutController(
    val choices: List<LutInfo> = emptyList(),
    val message: LutMessage? = null,
    val onImport: (Uri) -> Unit = {},
    val onRemove: (String) -> Unit = {},
    val onDismissMessage: () -> Unit = {},
    val onCategory: (String, LutCategory) -> Unit = { _, _ -> },
) {
    companion object {
        val None = LutController()
    }
}

/**
 * The Colour tab. Portrait: at most [maxHeight] tall and scrolling inside, so it never
 * takes the photo's space. Landscape: fills the side panel.
 */
@Composable
fun ColorPanel(
    grading: ColorGrading,
    selection: ColorSelection,
    luts: LutController,
    onAction: (EditAction) -> Unit,
    landscape: Boolean,
    maxHeight: Dp,
) {
    val sizing = if (landscape) Modifier.fillMaxSize() else Modifier.heightIn(max = maxHeight)
    Column(modifier = sizing.verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 8.dp)) {
        ChipRow(ColorSection.entries, selection.section, { it.label() }) { selection.section = it }
        Spacer(Modifier.size(4.dp))
        when (selection.section) {
            ColorSection.HSL -> HslSection(grading, selection, onAction)
            ColorSection.CURVES -> CurvesSection(grading, selection, onAction, landscape)
            ColorSection.WHEELS -> WheelsSection(grading, selection, onAction, landscape)
            ColorSection.BALANCE -> BalanceSection(grading, selection, onAction)
            ColorSection.LUT -> LutSection(grading, luts, onAction)
            // Named workflow aliases expose the existing HSL and tonal-wheel editors directly.
            ColorSection.SELECTIVE_COLOR -> HslSection(grading, selection, onAction)
            ColorSection.SPLIT_TONING -> WheelsSection(grading, selection, onAction, landscape)
        }
    }
}

// ---- HSL ---------------------------------------------------------------------------------

@Composable
private fun HslSection(grading: ColorGrading, selection: ColorSelection, onAction: (EditAction) -> Unit) {
    val band = selection.band
    ChipRow(
        items = HslBand.entries,
        selected = band,
        label = { b ->
            val changed = HslChannel.entries.any { grading.hsl[b, it] != 0 }
            if (changed) "${b.label()} •" else b.label()
        },
        onSelect = { selection.band = it },
    )
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        for (channel in HslChannel.entries) {
            val name = channel.label()
            GradeSlider(
                label = name,
                description = stringResource(R.string.hsl_slider_description, band.label(), name),
                value = grading.hsl[band, channel],
                min = HslSettings.MIN,
                max = HslSettings.MAX,
                valueText = signed(grading.hsl[band, channel]),
                snapToZero = true,
                onLive = { v ->
                    onAction(EditAction.GradeLive(grading.copy(hsl = grading.hsl.with(band, channel, v))))
                },
                onFinish = { onAction(EditAction.GradeCommit) },
            )
        }
        ResetButton(enabled = !grading.hsl.isNone) {
            onAction(EditAction.SetGrading(grading.copy(hsl = HslSettings.None)))
        }
    }
}

// ---- Curves ------------------------------------------------------------------------------

private fun channelColor(channel: CurveChannel): Color = when (channel) {
    CurveChannel.MASTER -> AppColors.TextPrimary
    CurveChannel.RED -> Color(0xFFFF6B5E)
    CurveChannel.GREEN -> Color(0xFF6BE575)
    CurveChannel.BLUE -> Color(0xFF5E9BFF)
}

@Composable
private fun CurvesSection(
    grading: ColorGrading,
    selection: ColorSelection,
    onAction: (EditAction) -> Unit,
    landscape: Boolean,
) {
    val channel = selection.curve
    val curve = grading.curves[channel]
    val editor: @Composable (Dp) -> Unit = { editorSize ->
        CurveEditor(
            curve = curve,
            color = channelColor(channel),
            description = stringResource(R.string.curve_description, channel.label(), curve.points.size),
            onChange = { c -> onAction(EditAction.GradeLive(grading.copy(curves = grading.curves.with(channel, c)))) },
            onFinish = { onAction(EditAction.GradeCommit) },
            modifier = Modifier.size(editorSize),
        )
    }
    val reset: @Composable () -> Unit = {
        TextButton(
            onClick = {
                onAction(EditAction.SetGrading(grading.copy(curves = grading.curves.with(channel, Curve.Identity))))
            },
            enabled = !curve.isIdentity,
        ) { Text(stringResource(R.string.curve_reset)) }
    }
    if (landscape) {
        ChipRow(CurveChannel.entries, channel, { it.label() }) { selection.curve = it }
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            editor(220.dp)
            Hint(stringResource(R.string.curve_hint))
            reset()
        }
    } else {
        Row(modifier = Modifier.padding(horizontal = 16.dp)) {
            editor(168.dp)
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (entry in CurveChannel.entries) {
                    Pill(
                        text = entry.label(),
                        selected = entry == channel,
                        onClick = { selection.curve = entry },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                reset()
            }
        }
        Hint(stringResource(R.string.curve_hint), Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
    }
}

// ---- Wheels ------------------------------------------------------------------------------

@Composable
private fun WheelsSection(
    grading: ColorGrading,
    selection: ColorSelection,
    onAction: (EditAction) -> Unit,
    landscape: Boolean,
) {
    val range = selection.wheel
    val wheel = grading.wheels[range]
    ChipRow(WheelRange.entries, range, { it.label() }) { selection.wheel = it }
    val picker: @Composable (Dp) -> Unit = { wheelSize ->
        ColorWheel(
            wheel = wheel,
            description = stringResource(R.string.wheel_description, range.label()),
            onChange = { w -> onAction(EditAction.GradeLive(grading.copy(wheels = grading.wheels.with(range, w)))) },
            onFinish = { onAction(EditAction.GradeCommit) },
            modifier = Modifier.size(wheelSize),
        )
    }
    val controls: @Composable () -> Unit = {
        Text(
            text = stringResource(R.string.wheel_values, wheel.hue, wheel.saturation),
            style = MaterialTheme.typography.labelLarge,
            color = if (wheel.saturation > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        GradeSlider(
            label = stringResource(R.string.wheel_luminance),
            description = "${range.label()}, ${stringResource(R.string.wheel_luminance)}",
            value = wheel.luminance,
            min = Wheel.MIN_LUMINANCE,
            max = Wheel.MAX_LUMINANCE,
            valueText = signed(wheel.luminance),
            snapToZero = true,
            onLive = { v ->
                onAction(EditAction.GradeLive(grading.copy(wheels = grading.wheels.with(range, wheel.copy(luminance = v)))))
            },
            onFinish = { onAction(EditAction.GradeCommit) },
        )
        ResetButton(enabled = !wheel.isNone) {
            onAction(EditAction.SetGrading(grading.copy(wheels = grading.wheels.with(range, Wheel.None))))
        }
    }
    if (landscape) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            picker(200.dp)
            controls()
        }
    } else {
        Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            picker(150.dp)
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) { controls() }
        }
    }
}

// ---- Balance -----------------------------------------------------------------------------

@Composable
private fun BalanceSection(grading: ColorGrading, selection: ColorSelection, onAction: (EditAction) -> Unit) {
    val range = selection.tonal
    val values = grading.balance[range]
    ChipRow(TonalRange.entries, range, { it.label() }) { selection.tonal = it }
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        for (axis in BalanceAxis.entries) {
            val name = axis.label()
            GradeSlider(
                label = name,
                description = "${range.label()}, $name",
                value = values[axis],
                min = -100,
                max = 100,
                valueText = signed(values[axis]),
                snapToZero = true,
                onLive = { v ->
                    onAction(
                        EditAction.GradeLive(
                            grading.copy(balance = grading.balance.with(range, values.with(axis, v))),
                        ),
                    )
                },
                onFinish = { onAction(EditAction.GradeCommit) },
            )
        }
        val preserveText = stringResource(R.string.balance_preserve)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = preserveText,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = grading.balance.preserveLuminosity,
                onCheckedChange = { keep ->
                    onAction(EditAction.SetGrading(grading.copy(balance = grading.balance.copy(preserveLuminosity = keep))))
                },
                modifier = Modifier.semantics { contentDescription = preserveText },
            )
        }
        ResetButton(enabled = !grading.balance.isNone) {
            onAction(
                EditAction.SetGrading(
                    grading.copy(
                        balance = grading.balance.copy(
                            shadows = BalanceRange(),
                            midtones = BalanceRange(),
                            highlights = BalanceRange(),
                        ),
                    ),
                ),
            )
        }
    }
}

// ---- LUT ---------------------------------------------------------------------------------

@Composable
private fun LutSection(grading: ColorGrading, luts: LutController, onAction: (EditAction) -> Unit) {
    val chosen = grading.lut
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) luts.onImport(uri)
    }
    // Null shows every category.
    var category by rememberSaveable { mutableStateOf<LutCategory?>(null) }
    val shown = luts.choices.filter { category == null || it.category == category }
    fun choose(info: LutInfo?) {
        val next = info?.let { LutSelection(it.id, chosen?.strength ?: LutSelection.DEFAULT_STRENGTH) }
        onAction(EditAction.SetGrading(grading.copy(lut = next)))
    }

    ChipRow(
        items = listOf<LutCategory?>(null) + LutCategory.entries,
        selected = category,
        label = { it?.label ?: "Semua" },
        onSelect = { category = it },
    )
    Spacer(Modifier.height(8.dp))

    // Import and "no LUT" stay put; only the looks scroll.
    val fixed: @Composable () -> Unit = {
        Button(
            onClick = {
                category = null
                picker.launch(arrayOf("*/*"))
            },
            contentPadding = PaddingValues(horizontal = 14.dp),
        ) { Text(stringResource(R.string.lut_import)) }
        Pill(text = stringResource(R.string.lut_none), selected = chosen == null, onClick = { choose(null) })
    }
    val looks: @Composable (Modifier) -> Unit = { modifier ->
        LazyRow(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 16.dp),
        ) {
            items(shown, key = { it.id }) { info ->
                Pill(text = info.label(), selected = info.id == chosen?.id, onClick = { choose(info) })
            }
        }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // The landscape side panel is too narrow for all three side by side.
        if (maxWidth < 320.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(start = 16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { fixed() }
                looks(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp),
            ) {
                fixed()
                looks(Modifier.weight(1f))
            }
        }
    }
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        if (chosen != null) {
            GradeSlider(
                label = stringResource(R.string.lut_strength),
                description = stringResource(R.string.lut_strength),
                value = chosen.strength,
                min = 0,
                max = LutSelection.MAX_STRENGTH,
                valueText = "${chosen.strength}%",
                snapToZero = false,
                onLive = { v -> onAction(EditAction.GradeLive(grading.copy(lut = chosen.copy(strength = v)))) },
                onFinish = { onAction(EditAction.GradeCommit) },
            )
        }
        val imported = luts.choices.firstOrNull { it.id == chosen?.id && !it.builtIn }
        if (imported != null) {
            Hint("Kategori LUT ini")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                items(LutCategory.entries) { entry ->
                    Pill(
                        text = entry.label,
                        selected = entry == imported.category,
                        onClick = {
                            category = null
                            luts.onCategory(imported.id, entry)
                        },
                    )
                }
            }
            TextButton(onClick = { luts.onRemove(imported.id) }) { Text(stringResource(R.string.lut_remove)) }
        }
        luts.message?.let { message ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = message.text(),
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.Error,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = luts.onDismissMessage) { Text(stringResource(R.string.action_close)) }
            }
        }
    }
}

// ---- shared pieces -------------------------------------------------------------------------

@Composable
internal fun <T> ChipRow(items: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    ChipRowBy(items, { it == selected }, label, onSelect)
}

/** Like [ChipRow], but several chips or none can count as selected. */
@Composable
internal fun <T> ChipRowBy(
    items: List<T>,
    isSelected: (T) -> Boolean,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        items(items) { item ->
            Pill(text = label(item), selected = isSelected(item), onClick = { onSelect(item) })
        }
    }
}

@Composable
internal fun GradeSlider(
    label: String,
    description: String,
    value: Int,
    min: Int,
    max: Int,
    valueText: String,
    snapToZero: Boolean,
    onLive: (Int) -> Unit,
    onFinish: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(text = label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = if (value != 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { raw ->
                val rounded = raw.roundToInt()
                val snapped = if (snapToZero && abs(rounded) <= ZERO_SNAP) 0 else rounded
                if (snapped != value) onLive(snapped)
            },
            onValueChangeFinished = onFinish,
            valueRange = min.toFloat()..max.toFloat(),
            modifier = Modifier.semantics { contentDescription = description },
        )
    }
}

@Composable
internal fun ResetButton(enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled) { Text(stringResource(R.string.color_reset_section)) }
}

@Composable
internal fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

internal fun signed(value: Int): String = when {
    value == 0 -> "0"
    value > 0 -> "+$value"
    else -> value.toString()
}

@Composable
private fun LutMessage.text(): String = when (this) {
    is LutMessage.Invalid -> stringResource(R.string.lut_error_invalid, reason)
    LutMessage.Unreadable -> stringResource(R.string.lut_error_unreadable)
    LutMessage.TooLarge -> stringResource(R.string.lut_error_too_large)
}

@Composable
private fun ColorSection.label(): String = stringResource(
    when (this) {
        ColorSection.HSL -> R.string.color_section_hsl
        ColorSection.CURVES -> R.string.color_section_curves
        ColorSection.WHEELS -> R.string.color_section_wheels
        ColorSection.BALANCE -> R.string.color_section_balance
        ColorSection.LUT -> R.string.color_section_lut
        ColorSection.SELECTIVE_COLOR -> R.string.color_section_selective
        ColorSection.SPLIT_TONING -> R.string.color_section_split_toning
    },
)

@Composable
private fun HslBand.label(): String = stringResource(
    when (this) {
        HslBand.RED -> R.string.hsl_red
        HslBand.ORANGE -> R.string.hsl_orange
        HslBand.YELLOW -> R.string.hsl_yellow
        HslBand.GREEN -> R.string.hsl_green
        HslBand.AQUA -> R.string.hsl_aqua
        HslBand.BLUE -> R.string.hsl_blue
        HslBand.PURPLE -> R.string.hsl_purple
        HslBand.MAGENTA -> R.string.hsl_magenta
    },
)

@Composable
private fun HslChannel.label(): String = stringResource(
    when (this) {
        HslChannel.HUE -> R.string.hsl_channel_hue
        HslChannel.SATURATION -> R.string.hsl_channel_saturation
        HslChannel.LUMINANCE -> R.string.hsl_channel_luminance
    },
)

@Composable
private fun CurveChannel.label(): String = stringResource(
    when (this) {
        CurveChannel.MASTER -> R.string.curve_master
        CurveChannel.RED -> R.string.curve_red
        CurveChannel.GREEN -> R.string.curve_green
        CurveChannel.BLUE -> R.string.curve_blue
    },
)

@Composable
private fun WheelRange.label(): String = stringResource(
    when (this) {
        WheelRange.SHADOWS -> R.string.tone_shadows
        WheelRange.MIDTONES -> R.string.tone_midtones
        WheelRange.HIGHLIGHTS -> R.string.tone_highlights
        WheelRange.GLOBAL -> R.string.tone_global
    },
)

@Composable
private fun TonalRange.label(): String = stringResource(
    when (this) {
        TonalRange.SHADOWS -> R.string.tone_shadows
        TonalRange.MIDTONES -> R.string.tone_midtones
        TonalRange.HIGHLIGHTS -> R.string.tone_highlights
    },
)

@Composable
private fun BalanceAxis.label(): String = stringResource(
    when (this) {
        BalanceAxis.CYAN_RED -> R.string.balance_cyan_red
        BalanceAxis.MAGENTA_GREEN -> R.string.balance_magenta_green
        BalanceAxis.YELLOW_BLUE -> R.string.balance_yellow_blue
    },
)

@Composable
private fun LutInfo.label(): String {
    if (!builtIn) return name
    return when (id) {
        "builtin:cinematic" -> stringResource(R.string.lut_builtin_cinematic)
        "builtin:warm-film" -> stringResource(R.string.lut_builtin_warm_film)
        "builtin:cool-matte" -> stringResource(R.string.lut_builtin_cool_matte)
        "builtin:faded" -> stringResource(R.string.lut_builtin_faded)
        "builtin:punchy" -> stringResource(R.string.lut_builtin_punchy)
        "builtin:mono" -> stringResource(R.string.lut_builtin_mono)
        "builtin:iphone-vivid" -> stringResource(R.string.lut_builtin_iphone_vivid)
        "builtin:iphone-vivid-warm" -> stringResource(R.string.lut_builtin_iphone_vivid_warm)
        "builtin:iphone-dramatic" -> stringResource(R.string.lut_builtin_iphone_dramatic)
        "builtin:iphone-silvertone" -> stringResource(R.string.lut_builtin_iphone_silvertone)
        "builtin:gcam-hdr" -> stringResource(R.string.lut_builtin_gcam_hdr)
        "builtin:gcam-natural" -> stringResource(R.string.lut_builtin_gcam_natural)
        "builtin:gcam-night" -> stringResource(R.string.lut_builtin_gcam_night)
        "builtin:gcam-portrait" -> stringResource(R.string.lut_builtin_gcam_portrait)
        "builtin:samsung-vivid" -> stringResource(R.string.lut_builtin_samsung_vivid)
        "builtin:samsung-warm" -> stringResource(R.string.lut_builtin_samsung_warm)
        "builtin:samsung-bright" -> stringResource(R.string.lut_builtin_samsung_bright)
        "builtin:samsung-cool" -> stringResource(R.string.lut_builtin_samsung_cool)
        "builtin:teal-orange" -> stringResource(R.string.lut_builtin_teal_orange)
        "builtin:blockbuster" -> stringResource(R.string.lut_builtin_blockbuster)
        "builtin:noir-blue" -> stringResource(R.string.lut_builtin_noir_blue)
        "builtin:golden" -> stringResource(R.string.lut_builtin_golden)
        "builtin:matrix" -> stringResource(R.string.lut_builtin_matrix)
        "builtin:bleach" -> stringResource(R.string.lut_builtin_bleach)
        "builtin:portra" -> stringResource(R.string.lut_builtin_portra)
        "builtin:gold200" -> stringResource(R.string.lut_builtin_gold200)
        "builtin:superia" -> stringResource(R.string.lut_builtin_superia)
        "builtin:chrome" -> stringResource(R.string.lut_builtin_chrome)
        "builtin:cine800" -> stringResource(R.string.lut_builtin_cine800)
        "builtin:vintage70" -> stringResource(R.string.lut_builtin_vintage70)
        "builtin:vibrant" -> stringResource(R.string.lut_builtin_vibrant)
        "builtin:pastel" -> stringResource(R.string.lut_builtin_pastel)
        "builtin:sunset" -> stringResource(R.string.lut_builtin_sunset)
        "builtin:ocean" -> stringResource(R.string.lut_builtin_ocean)
        "builtin:forest" -> stringResource(R.string.lut_builtin_forest)
        "builtin:sakura" -> stringResource(R.string.lut_builtin_sakura)
        "builtin:mono-contrast" -> stringResource(R.string.lut_builtin_mono_contrast)
        "builtin:mono-soft" -> stringResource(R.string.lut_builtin_mono_soft)
        "builtin:mono-red" -> stringResource(R.string.lut_builtin_mono_red)
        "builtin:mono-green" -> stringResource(R.string.lut_builtin_mono_green)
        "builtin:sepia" -> stringResource(R.string.lut_builtin_sepia)
        "builtin:selenium" -> stringResource(R.string.lut_builtin_selenium)
        else -> id.removePrefix("builtin:")
    }
}
