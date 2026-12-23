package com.fatih.photoeditor.ui.home

import com.fatih.photoeditor.ui.components.liquidGlass
import com.fatih.photoeditor.ui.components.liquidBackdrop
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.fatih.photoeditor.R
import com.fatih.photoeditor.domain.session.EditSession
import com.fatih.photoeditor.ui.components.IconAction
import com.fatih.photoeditor.ui.theme.AppColors

@Composable
fun HomeScreen(
    onOpenPhoto: (Uri) -> Unit,
    onOpenGallery: () -> Unit,
    onOpenCollage: () -> Unit,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {
        if (it != null) onOpenPhoto(it)
    }
    val pickPhoto = {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().liquidBackdrop().safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val wide = maxWidth >= 600.dp
        Column(
            modifier = Modifier
                .widthIn(max = 880.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = if (wide) 16.dp else 32.dp),
        ) {
            Header()
            Spacer(Modifier.height(if (wide) 20.dp else 32.dp))
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OpenPhotoCard(pickPhoto, Modifier.weight(1f))
                    GalleryCard(onOpenGallery, Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                CollageCard(onOpenCollage, Modifier.fillMaxWidth())
            } else {
                OpenPhotoCard(pickPhoto, Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                GalleryCard(onOpenGallery, Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                CollageCard(onOpenCollage, Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(32.dp))
            Text(
                text = stringResource(R.string.home_recent),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(12.dp))
            if (recent.isEmpty()) {
                Text(
                    text = stringResource(R.string.home_recent_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(recent, key = { it.uri }) { session ->
                        RecentCard(
                            session = session,
                            onOpen = { onOpenPhoto(Uri.parse(session.uri)) },
                            onRemove = { viewModel.remove(session) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Header() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .liquidGlass(MaterialTheme.shapes.large),
            contentAlignment = Alignment.Center,
        ) {
            // The adaptive layer has generous margins, so draw it larger than the tile.
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.requiredSize(96.dp),
            )
        }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(
                text = stringResource(R.string.home_title_line_1),
                style = MaterialTheme.typography.headlineLarge,
            )
            Text(
                text = stringResource(R.string.home_title_line_2),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    Text(
        text = stringResource(R.string.home_tagline),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun OpenPhotoCard(onClick: () -> Unit, modifier: Modifier) {
    ActionCard(
        icon = R.drawable.ic_photo,
        title = stringResource(R.string.home_open_photo),
        hint = stringResource(R.string.home_open_photo_hint),
        container = AppColors.Lime,
        content = AppColors.OnLime,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
private fun GalleryCard(onClick: () -> Unit, modifier: Modifier) {
    ActionCard(
        icon = R.drawable.ic_gallery,
        title = stringResource(R.string.home_browse_gallery),
        hint = stringResource(R.string.home_browse_gallery_hint),
        container = Color.White,
        content = AppColors.TextPrimary,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
private fun CollageCard(onClick: () -> Unit, modifier: Modifier) {
    ActionCard(
        icon = R.drawable.ic_collage,
        title = stringResource(R.string.home_collage),
        hint = stringResource(R.string.home_collage_hint),
        container = Color.White,
        content = AppColors.TextPrimary,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
private fun ActionCard(
    @DrawableRes icon: Int,
    title: String,
    hint: String,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    Row(
        modifier = modifier
            .liquidGlass(
                MaterialTheme.shapes.extraLarge,
                tint = container,
                strength = if (container == AppColors.Lime) 0.88f else 0.08f,
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(32.dp),
        )
        Spacer(Modifier.width(18.dp))
        Column {
            Text(text = title, style = MaterialTheme.typography.titleLarge, color = content)
            Text(
                text = hint,
                style = MaterialTheme.typography.bodyMedium,
                color = content.copy(alpha = 0.72f),
            )
        }
    }
}

@Composable
private fun RecentCard(session: EditSession, onOpen: () -> Unit, onRemove: () -> Unit) {
    Column(modifier = Modifier.width(132.dp)) {
        Box {
            AsyncImage(
                model = Uri.parse(session.uri),
                contentDescription = session.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(132.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(AppColors.PanelRaised)
                    .clickable(role = Role.Button, onClick = onOpen),
            )
            IconAction(
                icon = R.drawable.ic_close,
                label = stringResource(R.string.home_remove_recent, session.displayName),
                onClick = onRemove,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(AppColors.Canvas.copy(alpha = 0.7f)),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = session.displayName,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
