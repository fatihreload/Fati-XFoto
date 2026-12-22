package com.fatih.photoeditor.ui.editor

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fatih.photoeditor.R
import com.fatih.photoeditor.domain.editor.EditAction
import com.fatih.photoeditor.domain.filter.EffectPreset
import com.fatih.photoeditor.domain.filter.EffectPresetCatalog
import com.fatih.photoeditor.domain.filter.FilterCatalog
import com.fatih.photoeditor.domain.filter.FilterGroup
import com.fatih.photoeditor.domain.filter.FilterPreset
import com.fatih.photoeditor.domain.model.EffectKind
import com.fatih.photoeditor.domain.model.Effects
import com.fatih.photoeditor.domain.model.FilterSelection
import com.fatih.photoeditor.domain.model.Overlay
import com.fatih.photoeditor.domain.model.OverlayKind
import com.fatih.photoeditor.engine.FilterThumbnails
import kotlin.random.Random

enum class EffectsSection { FILTER, EFFECT, DETAIL, VIGNETTE, GRAIN, PRESET, OVERLAY, EID, ROMANTIC, HAPPY, SAD, KIDS, SCENERY }

/** What the Filter tab holds: the filters, nothing else. */
val FILTER_TAB_SECTIONS = listOf(EffectsSection.FILTER)

/** What the Effect tab holds: overlays (snow, rain and so on), ready-made effects, the creative effects, then detail, vignette and grain. */
val EFFECTS_TAB_SECTIONS = listOf(
    EffectsSection.OVERLAY, EffectsSection.EID, EffectsSection.ROMANTIC, EffectsSection.HAPPY, EffectsSection.SAD,
    EffectsSection.KIDS, EffectsSection.SCENERY, EffectsSection.PRESET, EffectsSection.EFFECT, EffectsSection.DETAIL, EffectsSection.VIGNETTE, EffectsSection.GRAIN,
)

/** Which section of the Effect tab is open; kept across rotation. */
class EffectsSelection internal constructor(
    private val sectionState: MutableIntState,
    private val groupState: MutableIntState,
) {
    var section: EffectsSection
        get() = EffectsSection.entries[sectionState.intValue.coerceIn(0, EffectsSection.entries.lastIndex)]
        set(value) { sectionState.intValue = value.ordinal }

    /** The category of the Filter tab the person opened, or null while none was: then the chosen filter's own shows. */
    var filterGroup: FilterGroup?
        get() = FilterGroup.entries.getOrNull(groupState.intValue)
        set(value) { groupState.intValue = value?.ordinal ?: NO_GROUP }
}

private const val NO_GROUP = -1

@Composable
fun rememberEffectsSelection(): EffectsSelection {
    val section = rememberSaveable { mutableIntStateOf(0) }
    val group = rememberSaveable { mutableIntStateOf(NO_GROUP) }
    return remember(section, group) { EffectsSelection(section, group) }
}

private val DETAIL_KINDS = listOf(
    EffectKind.CLARITY, EffectKind.TEXTURE, EffectKind.DEHAZE, EffectKind.SHARPNESS, EffectKind.NOISE_REDUCTION,
)
private val VIGNETTE_KINDS = listOf(EffectKind.VIGNETTE, EffectKind.VIGNETTE_MIDPOINT, EffectKind.VIGNETTE_FEATHER)
private val GRAIN_KINDS = listOf(EffectKind.GRAIN, EffectKind.GRAIN_SIZE)

/** The creative effects; the hue only shapes the duotone, so it comes right after it. */
private val EFFECT_KINDS = listOf(
    EffectKind.GLOW, EffectKind.BLUR, EffectKind.RGB_SPLIT, EffectKind.FADE, EffectKind.DUOTONE, EffectKind.DUOTONE_HUE,
)

/** Only these count as "an effect is on"; the hue alone changes nothing. */
private val EFFECT_AMOUNTS = EFFECT_KINDS - EffectKind.DUOTONE_HUE

/** Width of a filter card in the portrait strip. */
private val CARD_WIDTH = 76.dp

/** Filter cards per row in the landscape side panel. */
private const val LANDSCAPE_COLUMNS = 3

/**
 * The Filter tab ([FILTER_TAB_SECTIONS]) and the Effect tab ([EFFECTS_TAB_SECTIONS]). Portrait: at most [maxHeight] tall
 * and scrolling inside, so it never takes the photo's space. Landscape: fills the side panel.
 *
 * @param effects what the sliders show (a value being dragged included)
 * @param filter the chosen filter with the strength being dragged, or null
 * @param thumbnails small pictures of every filter; null while they are made, then cards show names only
 * @param overlay the overlay with the amount being dragged
 * @param sections the sections this tab shows; a chip row appears only when there are several
 */
@Composable
fun EffectsPanel(
    effects: Effects,
    filter: FilterSelection?,
    thumbnails: FilterThumbnails?,
    selection: EffectsSelection,
    onAction: (EditAction) -> Unit,
    landscape: Boolean,
    maxHeight: Dp,
    sections: List<EffectsSection> = EffectsSection.entries,
    overlay: Overlay = Overlay.None,
) {
    val sizing = if (landscape) Modifier.fillMaxSize() else Modifier.heightIn(max = maxHeight)
    val current = if (selection.section in sections) selection.section else sections.first()
    Column(modifier = sizing.verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 8.dp)) {
        if (sections.size > 1) ChipRow(
            items = sections,
            selected = current,
            label = { section ->
                val edited = when (section) {
                    EffectsSection.FILTER -> filter != null
                    EffectsSection.EFFECT -> EFFECT_AMOUNTS.any { effects[it] != 0 }
                    EffectsSection.DETAIL -> DETAIL_KINDS.any { effects[it] != it.default }
                    EffectsSection.VIGNETTE -> effects[EffectKind.VIGNETTE] != 0
                    EffectsSection.GRAIN -> effects[EffectKind.GRAIN] != 0
                    EffectsSection.PRESET -> EffectPresetCatalog.all.any { it.effects == effects }
                    EffectsSection.OVERLAY -> overlay.kind?.let { it !in EID_KINDS && it !in ROMANTIC_KINDS && it !in HAPPY_KINDS && it !in SAD_KINDS && it !in KIDS_KINDS && it !in SCENERY_KINDS } == true
                    EffectsSection.EID -> overlay.kind?.let { it in EID_KINDS } == true
                    EffectsSection.ROMANTIC -> overlay.kind?.let { it in ROMANTIC_KINDS } == true
                    EffectsSection.HAPPY -> overlay.kind?.let { it in HAPPY_KINDS } == true
                    EffectsSection.SAD -> overlay.kind?.let { it in SAD_KINDS } == true
                    EffectsSection.KIDS -> overlay.kind?.let { it in KIDS_KINDS } == true
                    EffectsSection.SCENERY -> overlay.kind?.let { it in SCENERY_KINDS } == true
                }
                if (edited) "${section.label()} •" else section.label()
            },
            onSelect = { selection.section = it },
        )
        Spacer(Modifier.size(4.dp))
        when (current) {
            EffectsSection.FILTER -> FilterSection(
                filter, thumbnails, selection.filterGroup, { selection.filterGroup = it }, onAction, landscape,
            )
            EffectsSection.EFFECT ->
                EffectSliders(effects, EFFECT_KINDS, hint = stringResource(R.string.fx_effect_hint), onAction = onAction)
            EffectsSection.DETAIL -> EffectSliders(effects, DETAIL_KINDS, hint = null, onAction = onAction)
            EffectsSection.VIGNETTE ->
                EffectSliders(effects, VIGNETTE_KINDS, hint = stringResource(R.string.fx_vignette_hint), onAction = onAction)
            EffectsSection.GRAIN -> EffectSliders(effects, GRAIN_KINDS, hint = null, onAction = onAction)
            EffectsSection.PRESET -> PresetSection(effects, onAction, landscape)
            EffectsSection.OVERLAY -> OverlaySection(overlay, onAction, landscape, GENERAL_OVERLAY_KINDS)
            EffectsSection.EID -> OverlaySection(overlay, onAction, landscape, EID_OVERLAY_KINDS)
            EffectsSection.ROMANTIC -> OverlaySection(overlay, onAction, landscape, ROMANTIC_OVERLAY_KINDS)
            EffectsSection.HAPPY -> OverlaySection(overlay, onAction, landscape, HAPPY_OVERLAY_KINDS)
            EffectsSection.SAD -> OverlaySection(overlay, onAction, landscape, SAD_OVERLAY_KINDS)
            EffectsSection.KIDS -> OverlaySection(overlay, onAction, landscape, KIDS_OVERLAY_KINDS)
            EffectsSection.SCENERY -> OverlaySection(overlay, onAction, landscape, SCENERY_OVERLAY_KINDS)
        }
    }
}

// ---- Filters ---------------------------------------------------------------------------------

@Composable
private fun FilterSection(
    filter: FilterSelection?,
    thumbnails: FilterThumbnails?,
    openedGroup: FilterGroup?,
    onSelectGroup: (FilterGroup) -> Unit,
    onAction: (EditAction) -> Unit,
    landscape: Boolean,
) {
    // A new filter keeps the strength already chosen, so filters can be compared at the same strength.
    val choose: (String?) -> Unit = { id ->
        val next = id?.let { FilterSelection(it, filter?.strength ?: FilterSelection.MAX_STRENGTH) }
        onAction(EditAction.SetFilter(next))
    }
    // Until the person opens a category, the one holding the chosen filter shows, so a saved filter is in sight.
    val chosenGroup = filter?.let { FilterCatalog.find(it.id)?.group }
    val group = openedGroup ?: chosenGroup ?: FilterGroup.entries.first()
    // "No filter" stays in every category, so the filter can be taken off from wherever the person is.
    val cards: List<FilterPreset?> = listOf<FilterPreset?>(null) + FilterCatalog.all.filter { it.group == group }

    val strengthControl: @Composable () -> Unit = {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            if (filter != null) {
                GradeSlider(
                    label = stringResource(R.string.filter_strength),
                    description = stringResource(R.string.filter_strength),
                    value = filter.strength,
                    min = 0,
                    max = FilterSelection.MAX_STRENGTH,
                    valueText = "${filter.strength}%",
                    snapToZero = false,
                    onLive = { onAction(EditAction.FilterStrengthLive(it)) },
                    onFinish = { onAction(EditAction.FilterStrengthCommit) },
                )
            }
        }
    }
    val cardFor: @Composable (FilterPreset?, Modifier) -> Unit = { preset, modifier ->
        FilterCard(
            name = preset?.let { filterLabel(it.id) } ?: stringResource(R.string.filter_none),
            thumbnail = if (preset == null) thumbnails?.original else thumbnails?.byId?.get(preset.id),
            selected = if (preset == null) filter == null else filter?.id == preset.id,
            onClick = { choose(preset?.id) },
            modifier = modifier,
        )
    }

    // The categories, shown like the sections of the Effect tab; a dot marks the one holding the chosen filter.
    Box(modifier = Modifier.testTag(FILTER_GROUPS_TAG)) {
        ChipRow(
            items = FilterGroup.entries,
            selected = group,
            label = { item -> if (item == chosenGroup) "${item.label()} •" else item.label() },
            onSelect = onSelectGroup,
        )
    }
    Spacer(Modifier.size(4.dp))

    if (landscape) {
        strengthControl()
        Column(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (row in cards.chunked(LANDSCAPE_COLUMNS)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (preset in row) cardFor(preset, Modifier.weight(1f))
                    repeat(LANDSCAPE_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Hint(stringResource(R.string.filter_note), Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
    } else {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) {
            items(cards, key = { it?.id ?: NO_FILTER_KEY }) { preset ->
                cardFor(preset, Modifier.width(CARD_WIDTH))
            }
        }
        strengthControl()
        Hint(stringResource(R.string.filter_note), Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
    }
}

private const val NO_FILTER_KEY = "no-filter"

/** Test tag of the row of filter categories. */
const val FILTER_GROUPS_TAG = "filter-groups"

@Composable
private fun FilterCard(
    name: String,
    thumbnail: Bitmap?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .background(colors.background)
                .border(
                    border = if (selected) BorderStroke(2.dp, colors.primary) else BorderStroke(0.dp, colors.background),
                    shape = shape,
                ),
        ) {
            if (thumbnail != null) {
                val image = remember(thumbnail) { thumbnail.asImageBitmap() }
                Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) colors.primary else colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ---- Ready-made effects ----------------------------------------------------------------------

/** Two colours that suggest each preset on its card, by preset id. */
private val PRESET_SWATCHES: Map<String, Pair<Color, Color>> = mapOf(
    "dreamy" to (Color(0xFFF6D5F7) to Color(0xFFFBE9E7)),
    "soft-glow" to (Color(0xFFFFE9A8) to Color(0xFFFFF7E0)),
    "pastel-dream" to (Color(0xFFCDE7FF) to Color(0xFFFFD6E8)),
    "soft-portrait" to (Color(0xFFFFD9C7) to Color(0xFFFFF0E8)),
    "matte" to (Color(0xFF6E6A66) to Color(0xFFA9A39C)),
    "old-film" to (Color(0xFF8C6B3E) to Color(0xFF3A2E22)),
    "vintage-lens" to (Color(0xFFB08A5B) to Color(0xFF52432F)),
    "rough-grain" to (Color(0xFF7D7D7D) to Color(0xFF2B2B2B)),
    "retro-rgb" to (Color(0xFFFF3B6B) to Color(0xFF3B8BFF)),
    "glitch" to (Color(0xFF00E5FF) to Color(0xFFFF1744)),
    "center-focus" to (Color(0xFFBDBDBD) to Color(0xFF424242)),
    "night-cinema" to (Color(0xFF0F3D4A) to Color(0xFFE0883A)),
    "duo-blue" to (Color(0xFF0A2A6B) to Color(0xFF9CC8FF)),
    "duo-red" to (Color(0xFF6B0A1E) to Color(0xFFFF9CA8)),
    "duo-green" to (Color(0xFF0A4A2A) to Color(0xFFA8F0C0)),
    "duo-purple" to (Color(0xFF3A0A6B) to Color(0xFFD2A8FF)),
    "duo-gold" to (Color(0xFF6B4A0A) to Color(0xFFFFE08A)),
    "hd-sharp" to (Color(0xFF263238) to Color(0xFFECEFF1)),
    "dehaze" to (Color(0xFF90A4AE) to Color(0xFF1B5E8A)),
    "dramatic" to (Color(0xFF111111) to Color(0xFFD7B56D)),
    "dark-vignette" to (Color(0xFF9E9E9E) to Color(0xFF000000)),
    "light-vignette" to (Color(0xFFFFFFFF) to Color(0xFFBDBDBD)),
)

private val PRESET_NAMES: Map<String, Int> = mapOf(
    "dreamy" to R.string.fxp_dreamy,
    "soft-glow" to R.string.fxp_soft_glow,
    "pastel-dream" to R.string.fxp_pastel_dream,
    "soft-portrait" to R.string.fxp_soft_portrait,
    "matte" to R.string.fxp_matte,
    "old-film" to R.string.fxp_old_film,
    "vintage-lens" to R.string.fxp_vintage_lens,
    "rough-grain" to R.string.fxp_rough_grain,
    "retro-rgb" to R.string.fxp_retro_rgb,
    "glitch" to R.string.fxp_glitch,
    "center-focus" to R.string.fxp_center_focus,
    "night-cinema" to R.string.fxp_night_cinema,
    "duo-blue" to R.string.fxp_duo_blue,
    "duo-red" to R.string.fxp_duo_red,
    "duo-green" to R.string.fxp_duo_green,
    "duo-purple" to R.string.fxp_duo_purple,
    "duo-gold" to R.string.fxp_duo_gold,
    "hd-sharp" to R.string.fxp_hd_sharp,
    "dehaze" to R.string.fxp_dehaze,
    "dramatic" to R.string.fxp_dramatic,
    "dark-vignette" to R.string.fxp_dark_vignette,
    "light-vignette" to R.string.fxp_light_vignette,
)

/** One tap sets every effect slider to the preset; the sliders can still be adjusted afterwards. */
@Composable
private fun PresetSection(effects: Effects, onAction: (EditAction) -> Unit, landscape: Boolean) {
    val cards: List<EffectPreset?> = listOf<EffectPreset?>(null) + EffectPresetCatalog.all
    val cardFor: @Composable (EffectPreset?, Modifier) -> Unit = { preset, modifier ->
        val swatch = preset?.let { PRESET_SWATCHES[it.id] }
        PresetCard(
            name = preset?.let { PRESET_NAMES[it.id]?.let { res -> stringResource(res) } ?: it.id }
                ?: stringResource(R.string.fxp_none),
            from = swatch?.first,
            to = swatch?.second,
            selected = if (preset == null) effects.isNone else effects == preset.effects,
            onClick = { onAction(EditAction.SetEffects(preset?.effects ?: Effects.None)) },
            modifier = modifier,
        )
    }
    if (landscape) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (row in cards.chunked(LANDSCAPE_COLUMNS)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (preset in row) cardFor(preset, Modifier.weight(1f))
                    repeat(LANDSCAPE_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    } else {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) {
            items(cards, key = { it?.id ?: NO_FILTER_KEY }) { preset ->
                cardFor(preset, Modifier.width(CARD_WIDTH))
            }
        }
    }
    Hint(stringResource(R.string.fxp_note), Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
}

@Composable
private fun PresetCard(
    name: String,
    from: Color?,
    to: Color?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .background(
                    if (from != null && to != null) Brush.linearGradient(listOf(from, to)) else Brush.linearGradient(listOf(colors.background, colors.background)),
                )
                .border(
                    border = if (selected) BorderStroke(2.dp, colors.primary) else BorderStroke(0.dp, colors.background),
                    shape = shape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) Text(text = icon, style = MaterialTheme.typography.headlineSmall)
        }
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) colors.primary else colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ---- Overlays: snow, rain and so on ----------------------------------------------------------

private class OverlayLook(val icon: String, val name: Int, val from: Color, val to: Color)

private val OVERLAY_LOOKS: Map<OverlayKind, OverlayLook> = mapOf(
    OverlayKind.SNOW to OverlayLook("❄️", R.string.fxo_snow, Color(0xFF1E3A5F), Color(0xFF8EB8E6)),
    OverlayKind.BLIZZARD to OverlayLook("🌨️", R.string.fxo_blizzard, Color(0xFF2B3A4A), Color(0xFFB8C6D6)),
    OverlayKind.RAIN to OverlayLook("🌧️", R.string.fxo_rain, Color(0xFF1F2F40), Color(0xFF5E7C99)),
    OverlayKind.STORM to OverlayLook("⛈️", R.string.fxo_storm, Color(0xFF12181F), Color(0xFF45566B)),
    OverlayKind.FIREFLIES to OverlayLook("🌌", R.string.fxo_fireflies, Color(0xFF0B1F14), Color(0xFF5E7F2E)),
    OverlayKind.SPARKLE to OverlayLook("✨", R.string.fxo_sparkle, Color(0xFF2A2140), Color(0xFFB79CD9)),
    OverlayKind.BOKEH to OverlayLook("🔮", R.string.fxo_bokeh, Color(0xFF3A2A1A), Color(0xFFE0B070)),
    OverlayKind.HEARTS to OverlayLook("💗", R.string.fxo_hearts, Color(0xFF5A1A30), Color(0xFFF08FAE)),
    OverlayKind.CONFETTI to OverlayLook("🎉", R.string.fxo_confetti, Color(0xFF2A1A4A), Color(0xFFFF8F6B)),
    OverlayKind.PETALS to OverlayLook("🌸", R.string.fxo_petals, Color(0xFF5A2A3A), Color(0xFFFFC1D6)),
    OverlayKind.LEAVES to OverlayLook("🍂", R.string.fxo_leaves, Color(0xFF4A2A10), Color(0xFFE08A30)),
    OverlayKind.BUBBLES to OverlayLook("💭", R.string.fxo_bubbles, Color(0xFF123A4A), Color(0xFF7FD0E8)),
    OverlayKind.DUST to OverlayLook("🌟", R.string.fxo_dust, Color(0xFF3A2E10), Color(0xFFE8C860)),
    OverlayKind.FOG to OverlayLook("🌫️", R.string.fxo_fog, Color(0xFF4A5560), Color(0xFFD5DCE3)),
    OverlayKind.STARS to OverlayLook("⭐", R.string.fxo_stars, Color(0xFF0B1030), Color(0xFF3A4A8A)),
    OverlayKind.METEOR to OverlayLook("🌠", R.string.fxo_meteor, Color(0xFF0D1030), Color(0xFF5A4A9A)),
    OverlayKind.LIGHTNING to OverlayLook("⚡", R.string.fxo_lightning, Color(0xFF0E1420), Color(0xFF3A5A8A)),
    OverlayKind.RAINBOW to OverlayLook("🌈", R.string.fxo_rainbow, Color(0xFF2A4A7A), Color(0xFFE8A0C0)),
    OverlayKind.RAYS to OverlayLook("🌤️", R.string.fxo_rays, Color(0xFF3A5A7A), Color(0xFFF5D88A)),
    OverlayKind.FLARE to OverlayLook("🔆", R.string.fxo_flare, Color(0xFF2A2030), Color(0xFFFFB870)),
    OverlayKind.FIREWORKS to OverlayLook("🎆", R.string.fxo_fireworks, Color(0xFF0A0A24), Color(0xFF7A3A9A)),
    OverlayKind.BALLOONS to OverlayLook("🎈", R.string.fxo_balloons, Color(0xFF1A3A6A), Color(0xFFFF8A8A)),
    OverlayKind.BUTTERFLIES to OverlayLook("🦋", R.string.fxo_butterflies, Color(0xFF1A4A3A), Color(0xFF7FD0E8)),
    OverlayKind.FEATHERS to OverlayLook("🕊️", R.string.fxo_feathers, Color(0xFF3A4A6A), Color(0xFFE8EEF8)),
    OverlayKind.CLOUDS to OverlayLook("☁️", R.string.fxo_clouds, Color(0xFF2A5A9A), Color(0xFFC8DCF2)),
    OverlayKind.CRYSTALS to OverlayLook("🧊", R.string.fxo_crystals, Color(0xFF1A3A5A), Color(0xFFA8D8F0)),
    OverlayKind.NOTES to OverlayLook("🎵", R.string.fxo_notes, Color(0xFF2A2A4A), Color(0xFFE8A0D0)),
    OverlayKind.LANTERNS to OverlayLook("🏮", R.string.fxo_lanterns, Color(0xFF3A0A10), Color(0xFFE8602A)),
    OverlayKind.CRESCENTS to OverlayLook("🌙", R.string.fxo_crescents, Color(0xFF0F2A4A), Color(0xFFE8C040)),
    OverlayKind.KETUPAT to OverlayLook("🎋", R.string.fxo_ketupat, Color(0xFF14401E), Color(0xFF8CC63F)),
    OverlayKind.MOSQUE to OverlayLook("🕌", R.string.fxo_mosque, Color(0xFF0E1A2E), Color(0xFFE8A040)),
    OverlayKind.FANOUS to OverlayLook("🕯️", R.string.fxo_fanous, Color(0xFF0A3A3A), Color(0xFFF0B040)),
    OverlayKind.EID_GARLAND to OverlayLook("🎊", R.string.fxo_eid_garland, Color(0xFF1B5E3A), Color(0xFFF2D060)),
    OverlayKind.HEART_FRAME to OverlayLook("💞", R.string.fxo_heart_frame, Color(0xFF5A1A3A), Color(0xFFFF8FAF)),
    OverlayKind.LOVE_SPARKLE to OverlayLook("💖", R.string.fxo_love_sparkle, Color(0xFF4A1A4A), Color(0xFFFFB3D9)),
    OverlayKind.HEART_RAIN to OverlayLook("💕", R.string.fxo_heart_rain, Color(0xFF5A1A30), Color(0xFFFF6B9A)),
    OverlayKind.HEART_BALLOONS to OverlayLook("❤️", R.string.fxo_heart_balloons, Color(0xFF3A1030), Color(0xFFFF4D6D)),
    OverlayKind.HEART_BOKEH to OverlayLook("💓", R.string.fxo_heart_bokeh, Color(0xFF3A1A3A), Color(0xFFFFC1D6)),
    OverlayKind.ROSE_PETALS to OverlayLook("🥀", R.string.fxo_rose_petals, Color(0xFF3A0A14), Color(0xFFD32F2F)),
    OverlayKind.ROSES to OverlayLook("🌹", R.string.fxo_roses, Color(0xFF2A0A14), Color(0xFFE53935)),
    OverlayKind.CUPID to OverlayLook("💘", R.string.fxo_cupid, Color(0xFF4A1A3A), Color(0xFFFF8FAF)),
    OverlayKind.PINK_GLOW to OverlayLook("💝", R.string.fxo_pink_glow, Color(0xFF6A2A5A), Color(0xFFFFA06F)),
    OverlayKind.POPPER to OverlayLook("🥳", R.string.fxo_popper, Color(0xFF2A1A5A), Color(0xFFFF8F6B)),
    OverlayKind.STREAMERS to OverlayLook("🎀", R.string.fxo_streamers, Color(0xFF1A2A5A), Color(0xFFE07BD0)),
    OverlayKind.SMILEYS to OverlayLook("😄", R.string.fxo_smileys, Color(0xFF3A3A10), Color(0xFFFFD740)),
    OverlayKind.SUN to OverlayLook("🌞", R.string.fxo_sun, Color(0xFF2A5A9A), Color(0xFFFFD54F)),
    OverlayKind.FLOWERS to OverlayLook("🌼", R.string.fxo_flowers, Color(0xFF1A4A2A), Color(0xFFF5A0C0)),
    OverlayKind.CANDY to OverlayLook("🍭", R.string.fxo_candy, Color(0xFF4A1A5A), Color(0xFFFF80AB)),
    OverlayKind.COINS to OverlayLook("💰", R.string.fxo_coins, Color(0xFF3A2A0A), Color(0xFFFFC107)),
    OverlayKind.PARTY_HATS to OverlayLook("🎂", R.string.fxo_party_hats, Color(0xFF2A1A4A), Color(0xFF40C4FF)),
    OverlayKind.SMILE_STARS to OverlayLook("🤩", R.string.fxo_smile_stars, Color(0xFF1A1A4A), Color(0xFFFFD740)),
    OverlayKind.TEARS to OverlayLook("😢", R.string.fxo_tears, Color(0xFF1A2A4A), Color(0xFF7FA8D0)),
    OverlayKind.WINDOW_RAIN to OverlayLook("💧", R.string.fxo_window_rain, Color(0xFF1F2F40), Color(0xFF8AA0B8)),
    OverlayKind.BLUE_MOOD to OverlayLook("😔", R.string.fxo_blue_mood, Color(0xFF0E1830), Color(0xFF4A6088)),
    OverlayKind.DARK_CLOUDS to OverlayLook("🌩️", R.string.fxo_dark_clouds, Color(0xFF1A2230), Color(0xFF5A6678)),
    OverlayKind.WILTED_PETALS to OverlayLook("🌾", R.string.fxo_wilted_petals, Color(0xFF2A2420), Color(0xFF8D7A6A)),
    OverlayKind.BROKEN_HEART to OverlayLook("💔", R.string.fxo_broken_heart, Color(0xFF1A1424), Color(0xFF8E4A5A)),
    OverlayKind.UMBRELLAS to OverlayLook("☂️", R.string.fxo_umbrellas, Color(0xFF1F2A3A), Color(0xFF6A7FA8)),
    OverlayKind.DIM_BOKEH to OverlayLook("🌃", R.string.fxo_dim_bokeh, Color(0xFF0A1226), Color(0xFF4A5A90)),
    OverlayKind.DARK_FOG to OverlayLook("🌁", R.string.fxo_dark_fog, Color(0xFF1A2028), Color(0xFF7A8798)),
    OverlayKind.BEARS to OverlayLook("🧸", R.string.fxo_bears, Color(0xFF3A2A1A), Color(0xFFD7A86E)),
    OverlayKind.CATS to OverlayLook("🐱", R.string.fxo_cats, Color(0xFF3A2A4A), Color(0xFFFFA726)),
    OverlayKind.DUCKS to OverlayLook("🐥", R.string.fxo_ducks, Color(0xFF1A3A5A), Color(0xFFFFD740)),
    OverlayKind.LADYBUGS to OverlayLook("🐞", R.string.fxo_ladybugs, Color(0xFF1A3A1A), Color(0xFFE53935)),
    OverlayKind.BEES to OverlayLook("🐝", R.string.fxo_bees, Color(0xFF3A3A10), Color(0xFFFFD740)),
    OverlayKind.FISH to OverlayLook("🐠", R.string.fxo_fish, Color(0xFF0A3A5A), Color(0xFF4FC3F7)),
    OverlayKind.ICE_CREAM to OverlayLook("🍦", R.string.fxo_ice_cream, Color(0xFF4A2A4A), Color(0xFFFF8FAF)),
    OverlayKind.PLANETS to OverlayLook("🚀", R.string.fxo_planets, Color(0xFF0A0E2A), Color(0xFF6A5ACD)),
    OverlayKind.DOODLES to OverlayLook("🖍️", R.string.fxo_doodles, Color(0xFF1A2A4A), Color(0xFFFF9100)),
    OverlayKind.MOUNTAINS to OverlayLook("🏔️", R.string.fxo_mountains, Color(0xFF2A3A5A), Color(0xFF9FB4D8)),
    OverlayKind.SUNSET to OverlayLook("🌇", R.string.fxo_sunset, Color(0xFF5A2A5A), Color(0xFFFF9A5A)),
    OverlayKind.FULL_MOON to OverlayLook("🌕", R.string.fxo_full_moon, Color(0xFF0A1630), Color(0xFFEFE6B0)),
    OverlayKind.BEACH to OverlayLook("🏖️", R.string.fxo_beach, Color(0xFF0A5A8A), Color(0xFFF1DFB0)),
    OverlayKind.PALMS to OverlayLook("🌴", R.string.fxo_palms, Color(0xFF14303A), Color(0xFF4FA8A0)),
    OverlayKind.PINE_FOREST to OverlayLook("🌲", R.string.fxo_pine_forest, Color(0xFF0E2A1E), Color(0xFF3E8A5E)),
    OverlayKind.RICE_FIELD to OverlayLook("🌾", R.string.fxo_rice_field, Color(0xFF3E6A1E), Color(0xFFD4C84A)),
    OverlayKind.CITY_NIGHT to OverlayLook("🌃", R.string.fxo_city_night, Color(0xFF0A1022), Color(0xFFE8B040)),
    OverlayKind.AURORA to OverlayLook("🌌", R.string.fxo_aurora, Color(0xFF0A1830), Color(0xFF4AD0A0)),
    OverlayKind.FLOWER_FIELD to OverlayLook("🌷", R.string.fxo_flower_field, Color(0xFF2A5A2A), Color(0xFFF08FB0)),
)

/** The overlays made for Idul Fitri, romance, joy, sadness, children and landscapes, and what those sections list (some general ones too). */
private val EID_KINDS: Set<OverlayKind> = OverlayKind.entries.filter { it.isEid }.toSet()
private val EID_OVERLAY_KINDS: List<OverlayKind> = listOf(
    OverlayKind.EID_GARLAND, OverlayKind.CRESCENTS, OverlayKind.KETUPAT, OverlayKind.MOSQUE, OverlayKind.FANOUS,
    OverlayKind.FIREWORKS, OverlayKind.LANTERNS, OverlayKind.STARS, OverlayKind.DUST,
)
private val ROMANTIC_KINDS: Set<OverlayKind> = OverlayKind.entries.filter { it.isRomantic }.toSet()
private val ROMANTIC_OVERLAY_KINDS: List<OverlayKind> = listOf(
    OverlayKind.HEART_FRAME, OverlayKind.LOVE_SPARKLE, OverlayKind.HEART_RAIN, OverlayKind.HEART_BALLOONS,
    OverlayKind.HEART_BOKEH, OverlayKind.ROSE_PETALS, OverlayKind.ROSES, OverlayKind.CUPID, OverlayKind.PINK_GLOW,
    OverlayKind.HEARTS, OverlayKind.PETALS, OverlayKind.BOKEH, OverlayKind.SPARKLE, OverlayKind.FIREFLIES,
    OverlayKind.DUST,
)
private val HAPPY_KINDS: Set<OverlayKind> = OverlayKind.entries.filter { it.isHappy }.toSet()
private val HAPPY_OVERLAY_KINDS: List<OverlayKind> = listOf(
    OverlayKind.POPPER, OverlayKind.STREAMERS, OverlayKind.SMILEYS, OverlayKind.SUN, OverlayKind.FLOWERS,
    OverlayKind.CANDY, OverlayKind.COINS, OverlayKind.PARTY_HATS, OverlayKind.SMILE_STARS, OverlayKind.CONFETTI,
    OverlayKind.BALLOONS, OverlayKind.SPARKLE, OverlayKind.RAINBOW, OverlayKind.BUTTERFLIES, OverlayKind.NOTES,
    OverlayKind.BUBBLES, OverlayKind.FIREWORKS,
)
private val SAD_KINDS: Set<OverlayKind> = OverlayKind.entries.filter { it.isSad }.toSet()
private val SAD_OVERLAY_KINDS: List<OverlayKind> = listOf(
    OverlayKind.TEARS, OverlayKind.WINDOW_RAIN, OverlayKind.BLUE_MOOD, OverlayKind.DARK_CLOUDS,
    OverlayKind.WILTED_PETALS, OverlayKind.BROKEN_HEART, OverlayKind.UMBRELLAS, OverlayKind.DIM_BOKEH,
    OverlayKind.DARK_FOG, OverlayKind.RAIN, OverlayKind.STORM, OverlayKind.SNOW, OverlayKind.LEAVES,
    OverlayKind.FOG,
)
private val KIDS_KINDS: Set<OverlayKind> = OverlayKind.entries.filter { it.isKids }.toSet()
private val KIDS_OVERLAY_KINDS: List<OverlayKind> = listOf(
    OverlayKind.BEARS, OverlayKind.CATS, OverlayKind.DUCKS, OverlayKind.LADYBUGS, OverlayKind.BEES,
    OverlayKind.FISH, OverlayKind.ICE_CREAM, OverlayKind.PLANETS, OverlayKind.DOODLES, OverlayKind.CONFETTI,
    OverlayKind.BALLOONS, OverlayKind.BUBBLES, OverlayKind.RAINBOW, OverlayKind.BUTTERFLIES, OverlayKind.CANDY,
    OverlayKind.STREAMERS, OverlayKind.FLOWERS, OverlayKind.SMILE_STARS, OverlayKind.CLOUDS,
)
private val SCENERY_KINDS: Set<OverlayKind> = OverlayKind.entries.filter { it.isScenery }.toSet()
private val SCENERY_OVERLAY_KINDS: List<OverlayKind> = listOf(
    OverlayKind.MOUNTAINS, OverlayKind.SUNSET, OverlayKind.FULL_MOON, OverlayKind.BEACH, OverlayKind.PALMS,
    OverlayKind.PINE_FOREST, OverlayKind.RICE_FIELD, OverlayKind.CITY_NIGHT, OverlayKind.AURORA,
    OverlayKind.FLOWER_FIELD, OverlayKind.RAINBOW, OverlayKind.CLOUDS, OverlayKind.STARS, OverlayKind.METEOR,
    OverlayKind.RAYS, OverlayKind.FOG, OverlayKind.FIREFLIES,
)
private val GENERAL_OVERLAY_KINDS: List<OverlayKind> =
    OverlayKind.entries.filter { !it.isEid && !it.isRomantic && !it.isHappy && !it.isSad && !it.isKids && !it.isScenery }

/**
 * Overlays that fall or float over the finished photo. One tap picks one, the slider says how much of it,
 * and the shuffle button lets the flakes fall somewhere else.
 */
@Composable
private fun OverlaySection(
    overlay: Overlay,
    onAction: (EditAction) -> Unit,
    landscape: Boolean,
    choices: List<OverlayKind>,
) {
    val kinds: List<OverlayKind?> = listOf<OverlayKind?>(null) + choices
    val choose: (OverlayKind?) -> Unit = { kind ->
        val next = if (kind == null) {
            Overlay.None
        } else {
            Overlay(kind, if (overlay.isNone) Overlay.DEFAULT_AMOUNT else overlay.amount, overlay.seed)
        }
        onAction(EditAction.SetOverlay(next))
    }
    val cardFor: @Composable (OverlayKind?, Modifier) -> Unit = { kind, modifier ->
        val look = kind?.let { OVERLAY_LOOKS[it] }
        PresetCard(
            name = look?.let { stringResource(it.name) } ?: stringResource(R.string.fxp_none),
            from = look?.from,
            to = look?.to,
            icon = look?.icon,
            selected = overlay.kind == kind,
            onClick = { choose(kind) },
            modifier = modifier,
        )
    }
    if (landscape) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (row in kinds.chunked(LANDSCAPE_COLUMNS)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (kind in row) cardFor(kind, Modifier.weight(1f))
                    repeat(LANDSCAPE_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    } else {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) {
            items(kinds, key = { it?.id ?: NO_FILTER_KEY }) { kind ->
                cardFor(kind, Modifier.width(CARD_WIDTH))
            }
        }
    }
    if (!overlay.isNone) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            GradeSlider(
                label = stringResource(R.string.fxo_amount),
                description = stringResource(R.string.fxo_amount_description),
                value = overlay.amount,
                min = Overlay.MIN_AMOUNT,
                max = Overlay.MAX_AMOUNT,
                valueText = overlay.amount.toString(),
                snapToZero = false,
                onLive = { onAction(EditAction.OverlayLive(overlay.copy(amount = it))) },
                onFinish = { onAction(EditAction.OverlayCommit) },
            )
            TextButton(
                onClick = { onAction(EditAction.SetOverlay(overlay.copy(seed = Random.nextInt()))) },
            ) {
                Text(stringResource(R.string.fxo_shuffle))
            }
        }
    }
    Hint(stringResource(R.string.fxo_note), Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
}

// ---- Sliders ---------------------------------------------------------------------------------

@Composable
private fun EffectSliders(
    effects: Effects,
    kinds: List<EffectKind>,
    hint: String?,
    onAction: (EditAction) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        for (kind in kinds) {
            val value = effects[kind]
            GradeSlider(
                label = kind.label(),
                description = kind.description(),
                value = value,
                min = kind.min,
                max = kind.max,
                valueText = when {
                    kind == EffectKind.DUOTONE_HUE -> "$value°"
                    kind.min < 0 -> signed(value)
                    else -> value.toString()
                },
                // Only sliders that are centred on zero snap to it.
                snapToZero = kind.min < 0,
                onLive = { onAction(EditAction.EffectLive(kind, it)) },
                onFinish = { onAction(EditAction.EffectCommit) },
            )
        }
        if (hint != null) Hint(hint, Modifier.padding(top = 4.dp))
        ResetButton(enabled = kinds.any { effects[it] != it.default }) {
            onAction(EditAction.SetEffects(kinds.fold(effects) { result, kind -> result.with(kind, kind.default) }))
        }
    }
}

// ---- Labels ----------------------------------------------------------------------------------

@Composable
private fun EffectsSection.label(): String = stringResource(
    when (this) {
        EffectsSection.FILTER -> R.string.fx_section_filter
        EffectsSection.EFFECT -> R.string.fx_section_effect
        EffectsSection.DETAIL -> R.string.fx_section_detail
        EffectsSection.VIGNETTE -> R.string.fx_section_vignette
        EffectsSection.GRAIN -> R.string.fx_section_grain
        EffectsSection.PRESET -> R.string.fx_section_preset
        EffectsSection.OVERLAY -> R.string.fx_section_overlay
        EffectsSection.EID -> R.string.fx_section_eid
        EffectsSection.ROMANTIC -> R.string.fx_section_romantic
        EffectsSection.HAPPY -> R.string.fx_section_happy
        EffectsSection.SAD -> R.string.fx_section_sad
        EffectsSection.KIDS -> R.string.fx_section_kids
        EffectsSection.SCENERY -> R.string.fx_section_scenery
    },
)

@Composable
private fun EffectKind.label(): String = stringResource(
    when (this) {
        EffectKind.CLARITY -> R.string.fx_clarity
        EffectKind.TEXTURE -> R.string.fx_texture
        EffectKind.DEHAZE -> R.string.fx_dehaze
        EffectKind.SHARPNESS -> R.string.fx_sharpness
        EffectKind.NOISE_REDUCTION -> R.string.fx_noise_reduction
        EffectKind.VIGNETTE -> R.string.fx_vignette_amount
        EffectKind.VIGNETTE_MIDPOINT -> R.string.fx_vignette_midpoint
        EffectKind.VIGNETTE_FEATHER -> R.string.fx_vignette_feather
        EffectKind.GRAIN -> R.string.fx_grain_amount
        EffectKind.GRAIN_SIZE -> R.string.fx_grain_size
        EffectKind.GLOW -> R.string.fx_glow
        EffectKind.BLUR -> R.string.fx_blur
        EffectKind.RGB_SPLIT -> R.string.fx_rgb_split
        EffectKind.FADE -> R.string.fx_fade
        EffectKind.DUOTONE -> R.string.fx_duotone
        EffectKind.DUOTONE_HUE -> R.string.fx_duotone_hue
    },
)

/** What a screen reader says: the shared names ("Jumlah") would be ambiguous between sections. */
@Composable
private fun EffectKind.description(): String = stringResource(
    when (this) {
        EffectKind.CLARITY -> R.string.fx_clarity
        EffectKind.TEXTURE -> R.string.fx_texture
        EffectKind.DEHAZE -> R.string.fx_dehaze
        EffectKind.SHARPNESS -> R.string.fx_sharpness
        EffectKind.NOISE_REDUCTION -> R.string.fx_noise_reduction
        EffectKind.VIGNETTE -> R.string.fx_vignette_amount_description
        EffectKind.VIGNETTE_MIDPOINT -> R.string.fx_vignette_midpoint_description
        EffectKind.VIGNETTE_FEATHER -> R.string.fx_vignette_feather_description
        EffectKind.GRAIN -> R.string.fx_grain_amount_description
        EffectKind.GRAIN_SIZE -> R.string.fx_grain_size_description
        EffectKind.GLOW -> R.string.fx_glow
        EffectKind.BLUR -> R.string.fx_blur
        EffectKind.RGB_SPLIT -> R.string.fx_rgb_split
        EffectKind.FADE -> R.string.fx_fade
        EffectKind.DUOTONE -> R.string.fx_duotone
        EffectKind.DUOTONE_HUE -> R.string.fx_duotone_hue
    },
)

@Composable
private fun FilterGroup.label(): String = stringResource(
    when (this) {
        FilterGroup.CINEMATIC -> R.string.filter_group_cinematic
        FilterGroup.PORTRAIT -> R.string.filter_group_portrait
        FilterGroup.BEAUTY -> R.string.filter_group_beauty
        FilterGroup.OBJECT -> R.string.filter_group_object
        FilterGroup.VINTAGE -> R.string.filter_group_vintage
        FilterGroup.FILM -> R.string.filter_group_film
        FilterGroup.BLACK_WHITE -> R.string.filter_group_bw
        FilterGroup.LANDSCAPE -> R.string.filter_group_landscape
        FilterGroup.HDR -> R.string.filter_group_hdr
        FilterGroup.WARM -> R.string.filter_group_warm
        FilterGroup.COOL -> R.string.filter_group_cool
        FilterGroup.MATTE -> R.string.filter_group_matte
        FilterGroup.PROFESSIONAL -> R.string.filter_group_professional
    },
)

/** The display name of a filter; an id this version does not know (from a newer save) shows as it is. */
@Composable
internal fun filterLabel(id: String): String {
    val res = FilterLabels.resFor(id)
    return if (res != null) stringResource(res) else id
}

/** Display names of the filters, by id. Every filter of [FilterCatalog] must be listed. */
internal object FilterLabels {
    private val names: Map<String, Int> = mapOf(
        "cinematic" to R.string.filter_cinematic,
        "teal-orange" to R.string.filter_teal_orange,
        "portrait" to R.string.filter_portrait,
        "portrait-glow" to R.string.filter_portrait_glow,
        "vintage" to R.string.filter_vintage,
        "faded-film" to R.string.filter_faded_film,
        "film" to R.string.filter_film,
        "film-cool" to R.string.filter_film_cool,
        "bw" to R.string.filter_bw,
        "bw-contrast" to R.string.filter_bw_contrast,
        "bw-soft" to R.string.filter_bw_soft,
        "landscape" to R.string.filter_landscape,
        "landscape-deep" to R.string.filter_landscape_deep,
        "hdr" to R.string.filter_hdr,
        "hdr-soft" to R.string.filter_hdr_soft,
        "warm" to R.string.filter_warm,
        "golden-hour" to R.string.filter_golden_hour,
        "cool" to R.string.filter_cool,
        "arctic" to R.string.filter_arctic,
        "matte" to R.string.filter_matte,
        "matte-warm" to R.string.filter_matte_warm,
        "clean-pro" to R.string.filter_clean_pro,
        "bright-airy" to R.string.filter_bright_airy,
        "moody" to R.string.filter_moody,
        "urban" to R.string.filter_urban,
        "food" to R.string.filter_food,
        "neon-night" to R.string.filter_neon_night,
        "cyberpunk" to R.string.filter_cyberpunk,
        "dreamy" to R.string.filter_dreamy,
        "soft-skin" to R.string.filter_soft_skin,
        "wedding" to R.string.filter_wedding,
        "pastel" to R.string.filter_pastel,
        "sunset-glow" to R.string.filter_sunset_glow,
        "desert" to R.string.filter_desert,
        "autumn" to R.string.filter_autumn,
        "aqua" to R.string.filter_aqua,
        "emerald" to R.string.filter_emerald,
        "spring" to R.string.filter_spring,
        "winter" to R.string.filter_winter,
        "noir" to R.string.filter_noir,
        "dramatic" to R.string.filter_dramatic,
        "instant-film" to R.string.filter_instant_film,
        "polaroid" to R.string.filter_polaroid,
        "retro-80s" to R.string.filter_retro_80s,
        "bleach-bypass" to R.string.filter_bleach_bypass,
        "teal-shadow" to R.string.filter_teal_shadow,
        "studio" to R.string.filter_studio,
        "product-clean" to R.string.filter_product_clean,
        "macro-detail" to R.string.filter_macro_detail,
        "soft-bloom-look" to R.string.filter_soft_bloom_look,
        "film-grain" to R.string.filter_film_grain,
        "vignette-focus" to R.string.filter_vignette_focus,
        "crisp-detail" to R.string.filter_crisp_detail,
        "porcelain" to R.string.filter_porcelain,
        "rosy-glow" to R.string.filter_rosy_glow,
        "sun-kissed" to R.string.filter_sun_kissed,
        "glass-skin" to R.string.filter_glass_skin,
        "natural-beauty" to R.string.filter_natural_beauty,
        "peach-blush" to R.string.filter_peach_blush,
        "radiant" to R.string.filter_radiant,
        "soft-korea" to R.string.filter_soft_korea,
        "portrait-pop" to R.string.filter_portrait_pop,
        "flower-bloom" to R.string.filter_flower_bloom,
        "sweet-dessert" to R.string.filter_sweet_dessert,
        "fresh-fruit" to R.string.filter_fresh_fruit,
        "coffee-cozy" to R.string.filter_coffee_cozy,
        "gem-sparkle" to R.string.filter_gem_sparkle,
        "luxury-gold" to R.string.filter_luxury_gold,
        "sky-blue" to R.string.filter_sky_blue,
        "ocean-blue" to R.string.filter_ocean_blue,
        "pet-fur" to R.string.filter_pet_fur,
        "vivid-pop" to R.string.filter_vivid_pop,
        "crystal-clear" to R.string.filter_crystal_clear,
        "warm-sparkle" to R.string.filter_warm_sparkle,
        "subject-spotlight" to R.string.filter_subject_spotlight,
    )

    fun resFor(id: String): Int? = names[id]
}
