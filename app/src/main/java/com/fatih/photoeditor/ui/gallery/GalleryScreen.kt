package com.fatih.photoeditor.ui.gallery

import com.fatih.photoeditor.ui.components.liquidBackdrop
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.fatih.photoeditor.ui.components.GlassButton as Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.fatih.photoeditor.R
import com.fatih.photoeditor.data.Album
import com.fatih.photoeditor.data.GalleryAccess
import com.fatih.photoeditor.data.MediaPermissions
import com.fatih.photoeditor.data.PhotoItem
import com.fatih.photoeditor.ui.components.IconAction
import com.fatih.photoeditor.ui.components.Pill
import com.fatih.photoeditor.ui.theme.AppColors

@Composable
fun GalleryScreen(
    onBack: () -> Unit,
    onOpenPhoto: (Uri) -> Unit,
    viewModel: GalleryViewModel = viewModel(factory = GalleryViewModel.Factory),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()

    var access by remember { mutableStateOf(MediaPermissions.galleryAccess(context)) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var showAlbums by rememberSaveable { mutableStateOf(false) }
    var albumId by rememberSaveable { mutableStateOf<Long?>(null) }
    var previewUri by rememberSaveable { mutableStateOf<String?>(null) }

    fun refreshAccess() {
        access = MediaPermissions.galleryAccess(context)
        if (access != GalleryAccess.NONE) viewModel.load()
    }
    // Also covers coming back from Settings or from the "select photos" sheet.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refreshAccess() }

    val permissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        refreshAccess()
        denied = access == GalleryAccess.NONE
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {
        if (it != null) onOpenPhoto(it)
    }
    val pickPhoto = {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    BackHandler(enabled = albumId != null) { albumId = null }

    val ready = state as? GalleryUiState.Ready
    val openAlbum = ready?.albums?.firstOrNull { it.id == albumId }
    val unnamed = stringResource(R.string.gallery_unnamed_album)

    Column(modifier = Modifier.fillMaxSize().liquidBackdrop().safeDrawingPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconAction(
                icon = R.drawable.ic_back,
                label = stringResource(R.string.action_back),
                onClick = { if (albumId != null) albumId = null else onBack() },
            )
            Text(
                text = if (openAlbum != null) {
                    openAlbum.name ?: unnamed
                } else {
                    stringResource(R.string.gallery_title)
                },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            IconAction(
                icon = R.drawable.ic_photo,
                label = stringResource(R.string.gallery_use_picker),
                onClick = pickPhoto,
            )
        }

        if (access == GalleryAccess.NONE) {
            PermissionPanel(
                denied = denied,
                onAllow = { permissions.launch(MediaPermissions.readRequest()) },
                onSettings = { openAppSettings(context) },
                onPicker = pickPhoto,
            )
            return@Column
        }

        if (access == GalleryAccess.PARTIAL) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.gallery_partial),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { permissions.launch(MediaPermissions.readRequest()) }) {
                    Text(stringResource(R.string.gallery_partial_manage))
                }
            }
        }

        if (albumId == null) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Pill(
                    text = stringResource(R.string.gallery_tab_recent),
                    selected = !showAlbums,
                    onClick = { showAlbums = false },
                )
                Pill(
                    text = stringResource(R.string.gallery_tab_albums),
                    selected = showAlbums,
                    onClick = { showAlbums = true },
                )
            }
        }

        when (val current = state) {
            GalleryUiState.Loading -> Centered { CircularProgressIndicator() }
            GalleryUiState.Failed -> Centered {
                Text(stringResource(R.string.gallery_error))
                Spacer(Modifier.height(12.dp))
                Button(onClick = viewModel::load) {
                    Text(stringResource(R.string.gallery_retry))
                }
            }
            is GalleryUiState.Ready -> when {
                current.photos.isEmpty() -> Centered {
                    Text(
                        text = stringResource(R.string.gallery_empty),
                        textAlign = TextAlign.Center,
                    )
                }
                albumId != null -> PhotoGrid(
                    photos = current.photos.filter { it.albumId == albumId },
                    onSelect = { previewUri = it.uri.toString() },
                )
                showAlbums -> AlbumGrid(current.albums, unnamed) { albumId = it.id }
                else -> PhotoGrid(current.photos) { previewUri = it.uri.toString() }
            }
        }
    }

    previewUri?.let { selected ->
        PhotoPreview(
            uri = Uri.parse(selected),
            name = ready?.photos?.firstOrNull { it.uri.toString() == selected }?.name.orEmpty(),
            onDismiss = { previewUri = null },
            onEdit = {
                previewUri = null
                onOpenPhoto(Uri.parse(selected))
            },
        )
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        content()
    }
}

@Composable
private fun PermissionPanel(
    denied: Boolean,
    onAllow: () -> Unit,
    onSettings: () -> Unit,
    onPicker: () -> Unit,
) {
    Centered {
        Text(
            text = stringResource(R.string.gallery_permission_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.gallery_permission_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onAllow) { Text(stringResource(R.string.gallery_permission_allow)) }
        // After a permanent denial Android no longer shows the dialog.
        if (denied) {
            TextButton(onClick = onSettings) {
                Text(stringResource(R.string.gallery_permission_settings))
            }
        }
        TextButton(onClick = onPicker) { Text(stringResource(R.string.gallery_use_picker)) }
    }
}

@Composable
private fun PhotoGrid(photos: List<PhotoItem>, onSelect: (PhotoItem) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 108.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(photos, key = { it.id }) { photo ->
            AsyncImage(
                model = photo.uri,
                contentDescription = photo.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .aspectRatio(1f)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(AppColors.PanelRaised)
                    .clickable(role = Role.Button) { onSelect(photo) },
            )
        }
    }
}

@Composable
private fun AlbumGrid(albums: List<Album>, unnamed: String, onSelect: (Album) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 156.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(albums, key = { it.id }) { album ->
            Column(
                modifier = Modifier
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(role = Role.Button) { onSelect(album) },
            ) {
                AsyncImage(
                    model = album.cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(MaterialTheme.shapes.medium)
                        .background(AppColors.PanelRaised),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = album.name ?: unnamed,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = album.count.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PhotoPreview(uri: Uri, name: String, onDismiss: () -> Unit, onEdit: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(modifier = Modifier.fillMaxSize().background(AppColors.Canvas)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconAction(
                    icon = R.drawable.ic_close,
                    label = stringResource(R.string.action_close),
                    onClick = onDismiss,
                )
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    color = AppColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AsyncImage(
                    model = uri,
                    contentDescription = name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Button(onClick = onEdit, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text(stringResource(R.string.gallery_preview_edit))
            }
        }
    }
}

private fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ),
    )
}
