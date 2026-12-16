package com.fatih.photoeditor.ui.editor

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.fatih.photoeditor.R
import com.fatih.photoeditor.domain.export.ExportFormat
import com.fatih.photoeditor.domain.export.ExportSettings
import com.fatih.photoeditor.export.ExportSize
import com.fatih.photoeditor.export.ExportStep
import com.fatih.photoeditor.ui.components.Pill
import kotlin.math.roundToInt

@Composable
fun ExportDialog(
    state: ExportUiState,
    settings: ExportSettings,
    onSettingsChange: (ExportSettings) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    when (state) {
        ExportUiState.Hidden -> Unit
        is ExportUiState.Configuring -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.export_title)) },
            text = { ExportOptions(state.size, settings, onSettingsChange) },
            confirmButton = {
                Button(onClick = onConfirm) { Text(stringResource(R.string.export_save)) }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            },
        )
        is ExportUiState.Running -> AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
            ),
            title = { Text(stringResource(R.string.export_title)) },
            text = { ExportProgress(state.step) },
            confirmButton = {},
        )
        is ExportUiState.Done -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.export_done_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(
                            R.string.export_done_body,
                            state.result.fileName,
                            state.result.folder,
                            state.result.width,
                            state.result.height,
                        ),
                    )
                    if (state.result.reducedForMemory) {
                        Text(stringResource(R.string.export_resolution_reduced))
                    }
                }
            },
            confirmButton = {
                Button(onClick = onDismiss) { Text(stringResource(R.string.action_done)) }
            },
        )
        is ExportUiState.Failed -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.export_title)) },
            text = {
                Text(
                    stringResource(
                        if (state.outOfMemory) R.string.error_memory else R.string.export_failed,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
            },
        )
    }
}

@Composable
private fun ExportOptions(
    size: ExportSize,
    settings: ExportSettings,
    onSettingsChange: (ExportSettings) -> Unit,
) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.export_format),
            style = MaterialTheme.typography.labelLarge,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (format in ExportFormat.entries) {
                Pill(
                    text = format.name,
                    selected = settings.format == format,
                    onClick = { onSettingsChange(settings.copy(format = format)) },
                )
            }
        }
        if (settings.format.hasQuality) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.export_quality),
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    text = settings.quality.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Slider(
                value = settings.quality.toFloat(),
                onValueChange = { onSettingsChange(settings.copy(quality = it.roundToInt())) },
                valueRange = ExportSettings.MIN_QUALITY.toFloat()..
                    ExportSettings.MAX_QUALITY.toFloat(),
            )
        } else {
            Text(text = stringResource(R.string.export_png_note), color = secondary)
        }
        Text(text = stringResource(R.string.export_resolution, size.width, size.height))
        if (size.reducedForMemory) {
            Text(
                text = stringResource(R.string.export_resolution_reduced),
                color = MaterialTheme.colorScheme.error,
            )
        }
        Text(
            text = stringResource(R.string.export_original_safe),
            style = MaterialTheme.typography.bodyMedium,
            color = secondary,
        )
    }
}

@Composable
private fun ExportProgress(step: ExportStep) {
    val (label, target) = when (step) {
        ExportStep.DECODING -> R.string.export_step_decoding to 0.2f
        ExportStep.RETOUCHING -> R.string.export_step_retouching to 0.35f
        ExportStep.LAYERING -> R.string.export_step_layers to 0.42f
        ExportStep.RENDERING -> R.string.export_step_rendering to 0.5f
        ExportStep.ADJUSTING -> R.string.export_step_adjusting to 0.7f
        ExportStep.DESIGNING -> R.string.export_step_design to 0.8f
        ExportStep.SAVING -> R.string.export_step_saving to 0.9f
    }
    val progress by animateFloatAsState(targetValue = target, label = "export")
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        Text(stringResource(label))
    }
}
