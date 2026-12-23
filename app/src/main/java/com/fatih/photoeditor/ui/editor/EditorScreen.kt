package com.fatih.photoeditor.ui.editor

import com.fatih.photoeditor.ui.components.liquidGlass
import com.fatih.photoeditor.ui.components.liquidBackdrop
import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import com.fatih.photoeditor.ui.components.GlassAlertDialog as AlertDialog
import com.fatih.photoeditor.ui.components.GlassButton as Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fatih.photoeditor.R
import com.fatih.photoeditor.data.MediaPermissions
import com.fatih.photoeditor.domain.editor.CropDraft
import com.fatih.photoeditor.domain.editor.EditAction
import com.fatih.photoeditor.domain.model.AdjustmentKind
import com.fatih.photoeditor.engine.FilterThumbnails
import com.fatih.photoeditor.ui.components.IconAction
import com.fatih.photoeditor.ui.theme.AppColors

@Composable
fun EditorScreen(
    onBack: () -> Unit,
    viewModel: EditorViewModel = viewModel(factory = EditorViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val export by viewModel.export.collectAsStateWithLifecycle()
    val settings by viewModel.exportSettings.collectAsStateWithLifecycle()
    val lutChoices by viewModel.lutList.collectAsStateWithLifecycle()
    val lutMessage by viewModel.lutMessage.collectAsStateWithLifecycle()
    val filterThumbnails by viewModel.filterThumbnails.collectAsStateWithLifecycle()
    val retouchBusy by viewModel.retouchBusy.collectAsStateWithLifecycle()
    val retouchMessage by viewModel.retouchMessage.collectAsStateWithLifecycle()
    val selectedLayer by viewModel.selectedLayer.collectAsStateWithLifecycle()
    val maskView by viewModel.maskView.collectAsStateWithLifecycle()
    val layerBusy by viewModel.layerBusy.collectAsStateWithLifecycle()
    val layerMessage by viewModel.layerMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // The picture chooser is opened from here so that it still answers after the screen is turned.
    val layerPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { picked -> if (picked != null) viewModel.addLayerFromUri(picked) }

    val layers = remember(selectedLayer, maskView, layerBusy, layerMessage, viewModel) {
        LayerController(
            selectedId = selectedLayer,
            maskView = maskView,
            busy = layerBusy,
            message = layerMessage,
            onSelect = viewModel::selectLayer,
            onAddPicture = {
                layerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onAddPhotoCopy = viewModel::addPhotoCopy,
            onDuplicate = viewModel::duplicateSelectedLayer,
            onDelete = viewModel::deleteSelectedLayer,
            onMove = viewModel::moveSelectedLayer,
            onMaskView = viewModel::setMaskView,
            onStroke = viewModel::onLayerMaskStroke,
            onSelection = viewModel::onLayerSelection,
            onColorRange = viewModel::onLayerColorRange,
            onPickColor = viewModel::pickLayerColor,
            thumbnail = viewModel::layerThumbnail,
            onDismissMessage = viewModel::dismissLayerMessage,
        )
    }

    val retouch = remember(retouchBusy, retouchMessage, viewModel) {
        RetouchController(
            busy = retouchBusy,
            message = retouchMessage,
            onStroke = viewModel::onRetouchStroke,
            onFaces = viewModel::onRetouchFaces,
            onDismissMessage = viewModel::dismissRetouchMessage,
        )
    }

    val luts = remember(lutChoices, lutMessage, viewModel) {
        LutController(
            choices = lutChoices,
            message = lutMessage,
            // A table that was just imported is applied at once; the person asked for it.
            onImport = { uri -> viewModel.importLut(uri) { info -> viewModel.selectLut(info.id) } },
            onRemove = viewModel::removeLut,
            onCategory = viewModel::setLutCategory,
            onDismissMessage = viewModel::dismissLutMessage,
        )
    }

    var permissionDenied by remember { mutableStateOf(false) }
    val writePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) viewModel.openExport() else permissionDenied = true
    }

    val cropping = (state as? EditorUiState.Ready)?.document?.isCropping == true
    BackHandler(enabled = cropping) { viewModel.onAction(EditAction.CancelCrop) }

    EditorContent(
        state = state,
        onAction = viewModel::onAction,
        onBack = onBack,
        onRetry = viewModel::load,
        onExport = {
            if (MediaPermissions.needsWritePermission(context)) {
                writePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                viewModel.openExport()
            }
        },
        luts = luts,
        filterThumbnails = filterThumbnails,
        retouch = retouch,
        layers = layers,
        aiActions = AiActions(addAsLayer = viewModel::addLayerFromBitmap, replaceMainPhoto = viewModel::replaceBasePhoto),
    )

    ExportDialog(
        state = export,
        settings = settings,
        onSettingsChange = viewModel::updateExportSettings,
        onConfirm = viewModel::startExport,
        onDismiss = viewModel::closeExport,
    )

    if (permissionDenied) {
        AlertDialog(
            onDismissRequest = { permissionDenied = false },
            text = { Text(stringResource(R.string.export_permission_denied)) },
            confirmButton = {
                TextButton(onClick = { permissionDenied = false }) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }
}

/** The editor without any ViewModel, so it can be tested on its own. */
@Composable
fun EditorContent(
    state: EditorUiState,
    onAction: (EditAction) -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onExport: () -> Unit,
    luts: LutController = LutController.None,
    filterThumbnails: FilterThumbnails? = null,
    retouch: RetouchController = RetouchController.None,
    layers: LayerController = LayerController.None,
    aiActions: AiActions = AiActions.None,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .liquidBackdrop()
            .safeDrawingPadding(),
    ) {
        val landscape = maxWidth > maxHeight
        val roomForTitle = maxWidth >= 480.dp
        when (state) {
            EditorUiState.Loading -> Message(onBack) {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.editor_loading))
            }
            is EditorUiState.Failed -> Message(onBack) {
                Text(
                    text = stringResource(
                        when (state.reason) {
                            LoadFailure.UNSUPPORTED -> R.string.error_unsupported
                            LoadFailure.NO_ACCESS -> R.string.error_no_access
                            LoadFailure.OUT_OF_MEMORY -> R.string.error_memory
                        },
                    ),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onRetry) { Text(stringResource(R.string.gallery_retry)) }
            }
            is EditorUiState.Ready -> ReadyEditor(
                state = state,
                landscape = landscape,
                roomForTitle = roomForTitle,
                onAction = onAction,
                onBack = onBack,
                onExport = onExport,
                luts = luts,
                filterThumbnails = filterThumbnails,
                retouch = retouch,
                layers = layers,
                aiActions = aiActions,
                // The colour and effects panels scroll inside this, so the photo always keeps most of the screen.
                panelMaxHeight = (maxHeight * 0.42f).coerceAtLeast(200.dp),
            )
        }
    }
}

@Composable
private fun ReadyEditor(
    state: EditorUiState.Ready,
    landscape: Boolean,
    roomForTitle: Boolean,
    onAction: (EditAction) -> Unit,
    onBack: () -> Unit,
    onExport: () -> Unit,
    luts: LutController,
    filterThumbnails: FilterThumbnails?,
    retouch: RetouchController,
    layers: LayerController,
    aiActions: AiActions,
    panelMaxHeight: Dp,
) {
    // Kept as plain ints so they survive rotation without a custom saver.
    var tabIndex by rememberSaveable { mutableIntStateOf(EditorTab.TRANSFORM.ordinal) }
    var kindIndex by rememberSaveable { mutableIntStateOf(AdjustmentKind.EXPOSURE.ordinal) }
    val colorSelection = rememberColorSelection()
    val effectsSelection = rememberEffectsSelection()
    val retouchSelection = rememberRetouchSelection()
    val layerSelection = rememberLayerSelection()
    val designSelection = rememberDesignSelection()
    val tab = EditorTab.entries[tabIndex.coerceIn(0, EditorTab.entries.lastIndex)]
    val kind = AdjustmentKind.entries[kindIndex.coerceIn(0, AdjustmentKind.entries.lastIndex)]
    val cropping = state.document.isCropping
    // Only while the Retus tab is open does the photo take brush strokes.
    val painting = tab == EditorTab.RETOUCH && !cropping
    // Likewise the Layer tab: the photo then moves layers and takes mask strokes.
    val layering = tab == EditorTab.LAYERS && !cropping
    // And the Desain tab: the photo then picks, moves and draws design elements.
    val designing = (tab == EditorTab.DESIGN || tab == EditorTab.TEXT) && !cropping

    // Nothing stays picked once the tab is left, so no frame is left hanging on the photo.
    LaunchedEffect(designing) {
        if (!designing) designSelection.select(null)
    }

    // The red tint over what a mask hides is for painting it; it never stays on once the tab is left.
    LaunchedEffect(layering) {
        if (!layering && layers.maskView) layers.onMaskView(false)
    }

    layers.message?.let { message ->
        AlertDialog(
            onDismissRequest = layers.onDismissMessage,
            text = { Text(message.text()) },
            confirmButton = {
                TextButton(onClick = layers.onDismissMessage) { Text(stringResource(R.string.action_close)) }
            },
        )
    }

    retouch.message?.let { message ->
        AlertDialog(
            onDismissRequest = retouch.onDismissMessage,
            text = { Text(message.text()) },
            confirmButton = {
                TextButton(onClick = retouch.onDismissMessage) { Text(stringResource(R.string.action_close)) }
            },
        )
    }

    if (landscape) {
        Row(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                TopBar(state, roomForTitle, onAction, onBack, onExport)
                PreviewArea(
                    state, onAction, Modifier.weight(1f).fillMaxWidth(),
                    if (painting) retouchSelection else null, retouch,
                    if (layering) layerSelection else null, layers,
                    if (designing) designSelection else null,
                )
            }
            Column(
                modifier = Modifier
                    .width(260.dp)
                    .fillMaxHeight()
                    .liquidGlass(RoundedCornerShape(topStart = 32.dp, bottomStart = 32.dp)),
            ) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Controls(
                        state, tab, kind, { kindIndex = it.ordinal }, colorSelection, luts,
                        effectsSelection, filterThumbnails, retouchSelection, retouch, layerSelection, layers,
                        designSelection, onAction, aiActions,
                        landscape = true, panelMaxHeight = panelMaxHeight,
                    )
                }
                if (!cropping) {
                    EditorTabs(tab, { tabIndex = it.ordinal })
                }
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            TopBar(state, roomForTitle, onAction, onBack, onExport)
            PreviewArea(
                state, onAction, Modifier.weight(1f).fillMaxWidth(),
                if (painting) retouchSelection else null, retouch,
                if (layering) layerSelection else null, layers,
                if (designing) designSelection else null,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)),
            ) {
                Controls(
                    state, tab, kind, { kindIndex = it.ordinal }, colorSelection, luts,
                    effectsSelection, filterThumbnails, retouchSelection, retouch, layerSelection, layers,
                    designSelection, onAction, aiActions,
                    landscape = false, panelMaxHeight = panelMaxHeight,
                )
                if (!cropping) {
                    EditorTabs(tab, { tabIndex = it.ordinal })
                }
            }
        }
    }
}

@Composable
private fun Message(onBack: () -> Unit, content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize()) {
        IconAction(
            icon = R.drawable.ic_back,
            label = stringResource(R.string.action_back),
            onClick = onBack,
            modifier = Modifier.padding(4.dp),
        )
        Column(
            modifier = Modifier.align(Alignment.Center).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            content()
        }
    }
}

@Composable
private fun TopBar(
    state: EditorUiState.Ready,
    showTitle: Boolean,
    onAction: (EditAction) -> Unit,
    onBack: () -> Unit,
    onExport: () -> Unit,
) {
    val document = state.document
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
            .liquidGlass(androidx.compose.foundation.shape.CircleShape).height(52.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        IconAction(
            icon = R.drawable.ic_back,
            label = stringResource(R.string.action_back),
            onClick = { if (document.isCropping) onAction(EditAction.CancelCrop) else onBack() },
        )
        if (document.isCropping) {
            Text(
                text = stringResource(R.string.crop_title),
                style = MaterialTheme.typography.titleLarge,
            )
        } else {
            Text(
                text = if (showTitle) state.info.displayName else "",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconAction(
                icon = R.drawable.ic_undo,
                label = stringResource(R.string.action_undo),
                onClick = { onAction(EditAction.Undo) },
                enabled = document.history.canUndo,
            )
            IconAction(
                icon = R.drawable.ic_redo,
                label = stringResource(R.string.action_redo),
                onClick = { onAction(EditAction.Redo) },
                enabled = document.history.canRedo,
            )
            IconAction(
                icon = R.drawable.ic_reset,
                label = stringResource(R.string.action_reset),
                onClick = { onAction(EditAction.Reset) },
                // Also counts a slider that is being dragged right now.
                enabled = !document.effectiveState.isOriginal,
            )
            Button(
                onClick = onExport,
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier.padding(end = 4.dp),
            ) {
                Text(stringResource(R.string.action_export))
            }
        }
    }
}

@Composable
private fun PreviewArea(
    state: EditorUiState.Ready,
    onAction: (EditAction) -> Unit,
    modifier: Modifier,
    /** Non-null while the Retus tab is open: the photo then takes brush strokes. */
    retouchSelection: RetouchSelection?,
    retouch: RetouchController,
    /** Non-null while the Layer tab is open: the photo then moves layers and takes mask strokes. */
    layerSelection: LayerSelection?,
    layers: LayerController,
    /** Non-null while the Desain tab is open: the photo then picks, moves and draws design elements. */
    designSelection: DesignSelection?,
) {
    val document = state.document
    Box(modifier = modifier.background(AppColors.Canvas)) {
        Crossfade(targetState = document.isCropping, label = "preview") { cropping ->
            if (designSelection != null && !cropping) {
                DesignCanvas(
                    bitmap = state.display,
                    logicalWidth = state.preview.width,
                    logicalHeight = state.preview.height,
                    version = state.displayVersion,
                    state = document.state,
                    design = document.effectiveDesign,
                    overlay = document.effectiveOverlay,
                    selection = designSelection,
                    onAction = onAction,
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                )
            } else if (layerSelection != null && !cropping) {
                LayerCanvas(
                    bitmap = state.display,
                    logicalWidth = state.preview.width,
                    logicalHeight = state.preview.height,
                    version = state.displayVersion,
                    orientation = document.state.orientation,
                    layers = document.effectiveState.layers,
                    selection = layerSelection,
                    controller = layers,
                    onAction = onAction,
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                )
            } else if (retouchSelection != null && !cropping) {
                RetouchCanvas(
                    bitmap = state.display,
                    logicalWidth = state.preview.width,
                    logicalHeight = state.preview.height,
                    version = state.displayVersion,
                    orientation = document.state.orientation,
                    selection = retouchSelection,
                    onStroke = retouch.onStroke,
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                )
            } else if (cropping) {
                CropCanvas(
                    bitmap = state.display,
                    logicalWidth = state.preview.width,
                    logicalHeight = state.preview.height,
                    version = state.displayVersion,
                    orientation = document.state.orientation,
                    // Falls back to the applied crop while this layer fades out.
                    draft = document.cropDraft ?: CropDraft(document.state.crop),
                    onDrag = { start, handle, dx, dy ->
                        onAction(EditAction.DragCrop(start, handle, dx, dy))
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                PhotoCanvas(
                    bitmap = state.display,
                    logicalWidth = state.preview.width,
                    logicalHeight = state.preview.height,
                    version = state.displayVersion,
                    state = document.state,
                    design = document.effectiveDesign,
                    overlay = document.effectiveOverlay,
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                )
            }
        }
        val banner = when {
            state.previewWarning -> R.string.adjust_preview_failed
            state.lutMissing -> R.string.lut_missing
            state.missingLayers.isNotEmpty() -> R.string.layer_missing
            else -> null
        }
        if (banner != null) {
            Text(
                text = stringResource(banner),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

private enum class PanelMode { CROP, TRANSFORM, TEXT, ADJUST, COLOR, FILTER, EFFECTS, RETOUCH, LAYERS, DESIGN, AI }

@Composable
private fun Controls(
    state: EditorUiState.Ready,
    tab: EditorTab,
    selectedKind: AdjustmentKind,
    onSelectKind: (AdjustmentKind) -> Unit,
    colorSelection: ColorSelection,
    luts: LutController,
    effectsSelection: EffectsSelection,
    filterThumbnails: FilterThumbnails?,
    retouchSelection: RetouchSelection,
    retouch: RetouchController,
    layerSelection: LayerSelection,
    layers: LayerController,
    designSelection: DesignSelection,
    onAction: (EditAction) -> Unit,
    aiActions: AiActions,
    landscape: Boolean,
    panelMaxHeight: Dp,
) {
    val document = state.document
    val draft = document.cropDraft
    val mode = when {
        draft != null -> PanelMode.CROP
        tab == EditorTab.TEXT -> PanelMode.TEXT
        tab == EditorTab.ADJUST -> PanelMode.ADJUST
        tab == EditorTab.COLOR -> PanelMode.COLOR
        tab == EditorTab.FILTER -> PanelMode.FILTER
        tab == EditorTab.EFFECTS -> PanelMode.EFFECTS
        tab == EditorTab.RETOUCH -> PanelMode.RETOUCH
        tab == EditorTab.LAYERS -> PanelMode.LAYERS
        tab == EditorTab.DESIGN -> PanelMode.DESIGN
        tab == EditorTab.AI -> PanelMode.AI
        else -> PanelMode.TRANSFORM
    }
    AnimatedContent(
        targetState = mode,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "controls",
    ) { panel ->
        when (panel) {
            PanelMode.CROP -> {
                val aspect = draft?.aspect ?: CropDraft(document.state.crop).aspect
                if (landscape) CropColumn(aspect, onAction) else CropBar(aspect, onAction)
            }
            PanelMode.TRANSFORM -> if (landscape) ToolColumns(onAction) else ToolRow(onAction)
            PanelMode.ADJUST -> if (landscape) {
                AdjustmentList(document.effectiveAdjustments, onAction, document.effectiveEffects)
            } else {
                AdjustmentPanel(document.effectiveAdjustments, selectedKind, onSelectKind, onAction, document.effectiveEffects)
            }
            PanelMode.COLOR -> ColorPanel(
                grading = document.effectiveGrading,
                selection = colorSelection,
                luts = luts,
                onAction = onAction,
                landscape = landscape,
                maxHeight = panelMaxHeight,
            )
            PanelMode.FILTER -> EffectsPanel(
                effects = document.effectiveEffects,
                filter = document.effectiveFilter,
                overlay = document.effectiveOverlay,
                thumbnails = filterThumbnails,
                selection = effectsSelection,
                onAction = onAction,
                landscape = landscape,
                maxHeight = panelMaxHeight,
                sections = FILTER_TAB_SECTIONS,
            )
            PanelMode.EFFECTS -> EffectsPanel(
                effects = document.effectiveEffects,
                filter = document.effectiveFilter,
                overlay = document.effectiveOverlay,
                thumbnails = filterThumbnails,
                selection = effectsSelection,
                onAction = onAction,
                landscape = landscape,
                maxHeight = panelMaxHeight,
                sections = EFFECTS_TAB_SECTIONS,
            )
            PanelMode.RETOUCH -> RetouchPanel(
                selection = retouchSelection,
                retouch = document.state.retouch,
                controller = retouch,
                onAction = onAction,
                landscape = landscape,
                maxHeight = panelMaxHeight,
            )
            PanelMode.LAYERS -> LayerPanel(
                selection = layerSelection,
                layers = document.effectiveState.layers,
                missing = state.missingLayers,
                controller = layers,
                onAction = onAction,
                landscape = landscape,
                maxHeight = panelMaxHeight,
            )
            PanelMode.TEXT -> TextPanel(
                selection = designSelection,
                design = document.effectiveDesign,
                onAction = onAction,
                landscape = landscape,
                maxHeight = panelMaxHeight,
            )
            PanelMode.DESIGN -> DesignPanel(
                selection = designSelection,
                design = document.effectiveDesign,
                onAction = onAction,
                landscape = landscape,
                maxHeight = panelMaxHeight,
            )
            PanelMode.AI -> AiPanel(source = state.display, landscape = landscape, actions = aiActions)
        }
    }
}
