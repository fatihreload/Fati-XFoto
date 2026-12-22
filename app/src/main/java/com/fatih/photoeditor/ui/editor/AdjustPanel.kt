package com.fatih.photoeditor.ui.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fatih.photoeditor.R
import com.fatih.photoeditor.domain.editor.EditAction
import com.fatih.photoeditor.domain.model.AdjustmentKind
import com.fatih.photoeditor.domain.model.Adjustments
import com.fatih.photoeditor.domain.model.EffectKind
import com.fatih.photoeditor.domain.model.Effects
import com.fatih.photoeditor.ui.components.Pill
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Within this many steps of zero the slider snaps to exactly zero. */
private const val ZERO_SNAP = 2

@Composable
fun AdjustmentKind.label(): String = stringResource(
    when (this) {
        AdjustmentKind.EXPOSURE -> R.string.adj_exposure
        AdjustmentKind.BRIGHTNESS -> R.string.adj_brightness
        AdjustmentKind.CONTRAST -> R.string.adj_contrast
        AdjustmentKind.HIGHLIGHTS -> R.string.adj_highlights
        AdjustmentKind.SHADOWS -> R.string.adj_shadows
        AdjustmentKind.WHITES -> R.string.adj_whites
        AdjustmentKind.BLACKS -> R.string.adj_blacks
        AdjustmentKind.SATURATION -> R.string.adj_saturation
        AdjustmentKind.VIBRANCE -> R.string.adj_vibrance
        AdjustmentKind.TEMPERATURE -> R.string.adj_temperature
        AdjustmentKind.TINT -> R.string.adj_tint
    },
)

/** "+25", "-10", "0", and for exposure the real stops: "+0.5 EV". */
internal fun formatAdjustment(kind: AdjustmentKind, value: Int): String = when {
    value == 0 -> "0"
    kind == AdjustmentKind.EXPOSURE -> String.format(
        Locale.US,
        "%+.1f EV",
        value / 100f * Adjustments.EXPOSURE_RANGE_EV,
    )
    value > 0 -> "+$value"
    else -> value.toString()
}

/** Strength used by the one-tap button; the slider under Effect > Detail fine-tunes it. */
private const val QUICK_DENOISE = 60

/** One tap turns noise reduction on or off. */
@Composable
private fun DenoisePill(effects: Effects, onAction: (EditAction) -> Unit, modifier: Modifier = Modifier) {
    val on = effects[EffectKind.NOISE_REDUCTION] > 0
    Pill(
        text = stringResource(R.string.fx_noise_reduction),
        selected = on,
        onClick = {
            val amount = if (on) 0 else QUICK_DENOISE
            onAction(EditAction.SetEffects(effects.with(EffectKind.NOISE_REDUCTION, amount)))
        },
        modifier = modifier,
    )
}

/** Portrait: a row of slider names and one big slider for the selected one. */
@Composable
fun AdjustmentPanel(
    adjustments: Adjustments,
    selected: AdjustmentKind,
    onSelect: (AdjustmentKind) -> Unit,
    onAction: (EditAction) -> Unit,
    effects: Effects,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            items(AdjustmentKind.entries) { kind ->
                val value = adjustments[kind]
                Pill(
                    text = if (value == 0) kind.label() else "${kind.label()} ${formatAdjustment(kind, value)}",
                    selected = kind == selected,
                    onClick = { onSelect(kind) },
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ValueLabel(selected, adjustments[selected], onAction)
            Spacer(Modifier.weight(1f))
            DenoisePill(effects, onAction)
            TextButton(
                onClick = { onAction(EditAction.ResetAdjustments) },
                enabled = !adjustments.isNone,
            ) {
                Text(stringResource(R.string.adjust_reset_all))
            }
        }
        AdjustmentSlider(
            kind = selected,
            value = adjustments[selected],
            onAction = onAction,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}

/** Landscape: every slider in a scrolling list. */
@Composable
fun AdjustmentList(adjustments: Adjustments, onAction: (EditAction) -> Unit, effects: Effects) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        DenoisePill(effects, onAction, Modifier.fillMaxWidth())
        for (kind in AdjustmentKind.entries) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = kind.label(),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                ValueLabel(kind, adjustments[kind], onAction)
            }
            AdjustmentSlider(kind, adjustments[kind], onAction)
        }
        TextButton(
            onClick = { onAction(EditAction.ResetAdjustments) },
            enabled = !adjustments.isNone,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.adjust_reset_all))
        }
    }
}

@Composable
private fun AdjustmentSlider(
    kind: AdjustmentKind,
    value: Int,
    onAction: (EditAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = kind.label()
    Slider(
        value = value.toFloat(),
        onValueChange = { raw ->
            val rounded = raw.roundToInt()
            val snapped = if (abs(rounded) <= ZERO_SNAP) 0 else rounded
            if (snapped != value) onAction(EditAction.AdjustLive(kind, snapped))
        },
        onValueChangeFinished = { onAction(EditAction.AdjustCommit) },
        valueRange = Adjustments.MIN.toFloat()..Adjustments.MAX.toFloat(),
        modifier = modifier.semantics { contentDescription = name },
    )
}

/** The current value; tapping it puts this one slider back to zero. */
@Composable
private fun ValueLabel(kind: AdjustmentKind, value: Int, onAction: (EditAction) -> Unit) {
    val resetLabel = stringResource(R.string.adjust_reset_one, kind.label())
    Text(
        text = formatAdjustment(kind, value),
        style = MaterialTheme.typography.labelLarge,
        color = if (value != 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(
                enabled = value != 0,
                onClickLabel = resetLabel,
                role = Role.Button,
                onClick = { onAction(EditAction.ResetAdjustment(kind)) },
            )
            .padding(horizontal = 8.dp, vertical = 8.dp),
    )
}
