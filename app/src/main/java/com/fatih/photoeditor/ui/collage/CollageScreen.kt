package com.fatih.photoeditor.ui.collage

import androidx.compose.ui.graphics.Color
import com.fatih.photoeditor.ui.components.liquidGlass
import com.fatih.photoeditor.ui.components.liquidBackdrop
import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.fatih.photoeditor.ui.components.GlassAlertDialog as AlertDialog
import com.fatih.photoeditor.ui.components.GlassButton as Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.fatih.photoeditor.ui.components.GlassOutlinedButton as OutlinedButton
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fatih.photoeditor.R
import com.fatih.photoeditor.data.MediaPermissions
import com.fatih.photoeditor.domain.collage.CollageAspect
import com.fatih.photoeditor.domain.collage.CollageLayout
import com.fatih.photoeditor.domain.collage.CollageLayouts
import com.fatih.photoeditor.domain.collage.CollageMath
import com.fatih.photoeditor.domain.collage.CollageQuality
import com.fatih.photoeditor.ui.components.IconAction
import com.fatih.photoeditor.ui.editor.ChipRow
import com.fatih.photoeditor.ui.editor.ChipRowBy
import com.fatih.photoeditor.ui.editor.ColorSwatches
import com.fatih.photoeditor.ui.editor.GradeSlider
import com.fatih.photoeditor.ui.editor.Hint
import com.fatih.photoeditor.ui.editor.SectionLabel
import com.fatih.photoeditor.ui.theme.AppColors
import kotlin.math.roundToInt

@Composable
fun CollageScreen(
    onBack: () -> Unit,
    onOpenEditor: (Uri) -> Unit,
    viewModel: CollageViewModel = viewModel(factory = CollageViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Opened from here so that the chooser still answers after the screen is turned.
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(CollageLayouts.MAX_PHOTOS),
    ) { picked -> viewModel.addPhotos(picked) }
    var permissionDenied by remember { mutableStateOf(false) }
    val writePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> if (granted) viewModel.save() else permissionDenied = true }

    CollageContent(
        state = state,
        viewModel = viewModel,
        onBack = onBack,
        onAdd = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onSave = {
            if (MediaPermissions.needsWritePermission(context)) {
                writePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                viewModel.save()
            }
        },
    )

    if (state.saving) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.collage_saving)) },
            text = {
                val (done, total) = state.progress
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LinearProgressIndicator(
                        progress = { if (total == 0) 0f else done / total.toFloat() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = stringResource(R.string.collage_saving_progress, done, total),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = viewModel::cancelSave) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    state.saved?.let { saved ->
        AlertDialog(
            onDismissRequest = viewModel::dismissSaved,
            title = { Text(stringResource(R.string.export_done_title)) },
            text = {
                Text(stringResource(R.string.export_done_body, saved.fileName, saved.folder, saved.width, saved.height))
            },
            confirmButton = {
                Button(onClick = { viewModel.dismissSaved(); onOpenEditor(saved.uri) }) {
                    Text(stringResource(R.string.collage_open_editor))
                }
            },
            dismissButton = { TextButton(onClick = viewModel::dismissSaved) { Text(stringResource(R.string.action_done)) } },
        )
    }

    state.error?.let { error ->
        AlertDialog(
            onDismissRequest = viewModel::dismissError,
            text = {
                Text(
                    stringResource(
                        when (error) {
                            CollageError.READ -> R.string.collage_error_read
                            CollageError.MEMORY -> R.string.collage_error_memory
                            CollageError.SAVE -> R.string.export_failed
                        },
                    ),
                )
            },
            confirmButton = { TextButton(onClick = viewModel::dismissError) { Text(stringResource(R.string.action_close)) } },
        )
    }

    state.notice?.let { notice ->
        AlertDialog(
            onDismissRequest = viewModel::dismissNotice,
            text = {
                Text(
                    when (notice) {
                        CollageNotice.LIMIT_REACHED -> stringResource(R.string.collage_notice_limit, CollageLayouts.MAX_PHOTOS)
                        CollageNotice.SOME_SKIPPED -> stringResource(R.string.collage_notice_skipped)
                    },
                )
            },
            confirmButton = { TextButton(onClick = viewModel::dismissNotice) { Text(stringResource(R.string.action_close)) } },
        )
    }

    if (permissionDenied) {
        AlertDialog(
            onDismissRequest = { permissionDenied = false },
            text = { Text(stringResource(R.string.export_permission_denied)) },
            confirmButton = { TextButton(onClick = { permissionDenied = false }) { Text(stringResource(R.string.action_close)) } },
        )
    }
}

@Composable
private fun CollageContent(
    state: CollageUiState,
    viewModel: CollageViewModel,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onSave: () -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().liquidBackdrop().safeDrawingPadding(),
    ) {
        val screenHeight = maxHeight
        val landscape = maxWidth > screenHeight
        if (state.photos.isEmpty()) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopBar(state, onBack, onSave)
                EmptyState(loading = state.loading, onAdd = onAdd, modifier = Modifier.weight(1f).fillMaxWidth())
            }
        } else if (landscape) {
            Row(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    TopBar(state, onBack, onSave)
                    CanvasArea(state, viewModel, Modifier.weight(1f).fillMaxWidth())
                }
                Box(modifier = Modifier.width(320.dp).fillMaxHeight().liquidGlass(RoundedCornerShape(topStart = 32.dp, bottomStart = 32.dp))) {
                    Panel(state, viewModel, onAdd, Modifier.fillMaxSize())
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                TopBar(state, onBack, onSave)
                CanvasArea(state, viewModel, Modifier.weight(1f).fillMaxWidth())
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)),
                ) {
                    Panel(state, viewModel, onAdd, Modifier.heightIn(max = (screenHeight * 0.45f).coerceAtLeast(220.dp)))
                }
            }
        }
    }
}

@Composable
private fun CanvasArea(state: CollageUiState, viewModel: CollageViewModel, modifier: Modifier) {
    CollageCanvas(
        state = state,
        onTapCell = viewModel::tapCell,
        onClearSelection = viewModel::clearSelection,
        onPan = viewModel::panCell,
        onZoom = viewModel::zoomCell,
        modifier = modifier.background(AppColors.Canvas).padding(12.dp),
    )
}

@Composable
private fun TopBar(state: CollageUiState, onBack: () -> Unit, onSave: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        IconAction(icon = R.drawable.ic_back, label = stringResource(R.string.action_back), onClick = onBack)
        Text(
            text = stringResource(R.string.collage_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        Button(
            onClick = onSave,
            enabled = state.canSave,
            contentPadding = PaddingValues(horizontal = 16.dp),
            modifier = Modifier.padding(end = 4.dp),
        ) {
            Text(stringResource(R.string.collage_save))
        }
    }
}

@Composable
private fun EmptyState(loading: Boolean, onAdd: () -> Unit, modifier: Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_collage),
            contentDescription = null,
            tint = AppColors.Lime,
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.collage_empty_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.collage_empty_hint, CollageLayouts.MIN_PHOTOS, CollageLayouts.MAX_PHOTOS),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onAdd, enabled = !loading) {
            Text(stringResource(if (loading) R.string.collage_loading else R.string.collage_pick))
        }
    }
}

private enum class CellAction { SWAP, RESET, REMOVE }

@Composable
private fun Panel(state: CollageUiState, viewModel: CollageViewModel, onAdd: () -> Unit, modifier: Modifier) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 12.dp),
    ) {
        // What can be done with the picked photo, or how to pick one.
        val selected = state.selected
        if (selected != null) {
            ChipRowBy(
                items = CellAction.entries,
                isSelected = { it == CellAction.SWAP && state.swapping },
                label = {
                    stringResource(
                        when (it) {
                            CellAction.SWAP -> R.string.collage_swap
                            CellAction.RESET -> R.string.collage_reset_cell
                            CellAction.REMOVE -> R.string.collage_remove
                        },
                    )
                },
                onSelect = {
                    when (it) {
                        CellAction.SWAP -> viewModel.toggleSwap()
                        CellAction.RESET -> viewModel.resetCell(selected)
                        CellAction.REMOVE -> viewModel.removeCell(selected)
                    }
                },
            )
            Padded {
                Hint(
                    text = stringResource(if (state.swapping) R.string.collage_swap_hint else R.string.collage_cell_hint),
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        } else {
            Padded { Hint(stringResource(R.string.collage_pick_hint)) }
        }

        Padded { SectionLabel(stringResource(R.string.collage_section_layout)) }
        if (state.layouts.isEmpty()) {
            Padded { Hint(stringResource(R.string.collage_need_more)) }
        } else {
            val layouts = state.layouts
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            ) {
                items(layouts) { layout ->
                    LayoutThumb(layout, layouts.indexOf(layout) + 1, selected = layout.id == state.layoutId) {
                        viewModel.selectLayout(layout.id)
                    }
                }
            }
        }

        Padded { SectionLabel(stringResource(R.string.collage_section_shape)) }
        ChipRow(
            items = CollageAspect.entries,
            selected = state.aspect,
            label = { it.id },
            onSelect = viewModel::selectAspect,
        )

        Padded {
            GradeSlider(
                label = stringResource(R.string.collage_gap),
                description = stringResource(R.string.collage_gap),
                value = (state.gap / CollageMath.MAX_GAP * 100).roundToInt(),
                min = 0,
                max = 100,
                valueText = "${(state.gap / CollageMath.MAX_GAP * 100).roundToInt()}%",
                snapToZero = false,
                onLive = { viewModel.setGap(it / 100f * CollageMath.MAX_GAP) },
                onFinish = {},
            )
            GradeSlider(
                label = stringResource(R.string.collage_corner),
                description = stringResource(R.string.collage_corner),
                value = (state.corner / CollageMath.MAX_CORNER * 100).roundToInt(),
                min = 0,
                max = 100,
                valueText = "${(state.corner / CollageMath.MAX_CORNER * 100).roundToInt()}%",
                snapToZero = false,
                onLive = { viewModel.setCorner(it / 100f * CollageMath.MAX_CORNER) },
                onFinish = {},
            )
            SectionLabel(stringResource(R.string.collage_background))
        }
        ColorSwatches(selected = state.background, allowNone = false, onPick = { color -> if (color != null) viewModel.setBackground(color) })

        Padded { SectionLabel(stringResource(R.string.collage_quality)) }
        ChipRow(
            items = CollageQuality.entries,
            selected = state.quality,
            label = {
                stringResource(
                    when (it) {
                        CollageQuality.SMALL -> R.string.collage_quality_small
                        CollageQuality.MEDIUM -> R.string.collage_quality_medium
                        CollageQuality.LARGE -> R.string.collage_quality_large
                    },
                    it.longEdge,
                )
            },
            onSelect = viewModel::selectQuality,
        )

        Padded {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.collage_count, state.photos.size, CollageLayouts.MAX_PHOTOS),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = onAdd, enabled = state.canAdd) {
                    Text(stringResource(if (state.loading) R.string.collage_loading else R.string.collage_add))
                }
            }
        }
    }
}

/** A block inset from the panel's sides (the chip rows run edge to edge on their own). */
@Composable
private fun Padded(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { content() }
}

/** A small drawing of a layout, as a button. */
@Composable
private fun LayoutThumb(layout: CollageLayout, number: Int, selected: Boolean, onClick: () -> Unit) {
    val name = stringResource(R.string.collage_layout_item, number)
    Canvas(
        modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.1f))
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) AppColors.Lime else AppColors.Outline,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = name
                this.selected = selected
            },
    ) {
        val inset = size.width * 0.16f
        val side = size.width - inset * 2
        val gap = 1.5.dp.toPx()
        for (cell in layout.cells) {
            drawRoundRect(
                color = if (selected) AppColors.Lime else AppColors.TextSecondary,
                topLeft = Offset(inset + cell.left * side + gap, inset + cell.top * side + gap),
                size = Size((cell.width * side - gap * 2).coerceAtLeast(1f), (cell.height * side - gap * 2).coerceAtLeast(1f)),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )
        }
    }
}
