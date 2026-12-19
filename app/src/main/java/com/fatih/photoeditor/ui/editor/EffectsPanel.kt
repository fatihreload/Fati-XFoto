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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fatih.photoeditor.R
import com.fatih.photoeditor.domain.editor.EditAction
import com.fatih.photoeditor.domain.filter.FilterCatalog
import com.fatih.photoeditor.domain.filter.FilterPreset
import com.fatih.photoeditor.domain.model.EffectKind
import com.fatih.photoeditor.domain.model.Effects
import com.fatih.photoeditor.domain.model.FilterSelection
import com.fatih.photoeditor.engine.FilterThumbnails

enum class EffectsSection { FILTER, EFFECT, DETAIL, VIGNETTE, GRAIN }

/** What the Filter tab holds: the filters, nothing else. */
val FILTER_TAB_SECTIONS = listOf(EffectsSection.FILTER)

/** What the Effect tab holds: the creative effects, then detail, vignette and grain. */
val EFFECTS_TAB_SECTIONS = listOf(
    EffectsSection.EFFECT, EffectsSection.DETAIL, EffectsSection.VIGNETTE, EffectsSection.GRAIN,
)

/** Which section of the Effect tab is open; kept across rotation. */
class EffectsSelection internal constructor(private val sectionState: MutableIntState) {
    var section: EffectsSection
        get() = EffectsSection.entries[sectionState.intValue.coerceIn(0, EffectsSection.entries.lastIndex)]
        set(value) { sectionState.intValue = value.ordinal }
}

@Composable
fun rememberEffectsSelection(): EffectsSelection {
    val section = rememberSaveable { mutableIntStateOf(0) }
    return remember(section) { EffectsSelection(section) }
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
                }
                if (edited) "${section.label()} •" else section.label()
            },
            onSelect = { selection.section = it },
        )
        Spacer(Modifier.size(4.dp))
        when (current) {
            EffectsSection.FILTER -> FilterSection(filter, thumbnails, onAction, landscape)
            EffectsSection.EFFECT ->
                EffectSliders(effects, EFFECT_KINDS, hint = stringResource(R.string.fx_effect_hint), onAction = onAction)
            EffectsSection.DETAIL -> EffectSliders(effects, DETAIL_KINDS, hint = null, onAction = onAction)
            EffectsSection.VIGNETTE ->
                EffectSliders(effects, VIGNETTE_KINDS, hint = stringResource(R.string.fx_vignette_hint), onAction = onAction)
            EffectsSection.GRAIN -> EffectSliders(effects, GRAIN_KINDS, hint = null, onAction = onAction)
        }
    }
}

// ---- Filters ---------------------------------------------------------------------------------

@Composable
private fun FilterSection(
    filter: FilterSelection?,
    thumbnails: FilterThumbnails?,
    onAction: (EditAction) -> Unit,
    landscape: Boolean,
) {
    // A new filter keeps the strength already chosen, so filters can be compared at the same strength.
    val choose: (String?) -> Unit = { id ->
        val next = id?.let { FilterSelection(it, filter?.strength ?: FilterSelection.MAX_STRENGTH) }
        onAction(EditAction.SetFilter(next))
    }
    val cards: List<FilterPreset?> = listOf<FilterPreset?>(null) + FilterCatalog.all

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
    )

    fun resFor(id: String): Int? = names[id]
}
