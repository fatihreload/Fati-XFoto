package com.fatih.photoeditor.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.fatih.photoeditor.ui.theme.AppColors

/** Light catching the edge of the glass: bright top-left, faint middle, soft bottom-right. */
private val Rim = Brush.linearGradient(
    0f to Color.White.copy(alpha = 0.50f),
    0.35f to Color.White.copy(alpha = 0.10f),
    0.7f to Color.White.copy(alpha = 0.05f),
    1f to Color.White.copy(alpha = 0.26f),
)

/** A translucent pane with a sheen and a lit rim. [tint] colours the glass. */
fun Modifier.liquidGlass(shape: Shape, tint: Color = Color.White, strength: Float = 0.08f): Modifier =
    clip(shape)
        .background(tint.copy(alpha = strength))
        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.09f), Color.Transparent)))
        .border(1.dp, Rim, shape)

/** Soft colour pools behind the menus, so that the glass has something to let through. */
fun Modifier.liquidBackdrop(): Modifier = background(AppColors.Background).drawBehind {
    fun pool(color: Color, x: Float, y: Float) {
        val center = Offset(size.width * x, size.height * y)
        val radius = size.maxDimension * 0.45f
        drawCircle(Brush.radialGradient(listOf(color, Color.Transparent), center, radius), radius, center)
    }
    pool(Color(0x553D8BFF), 0f, 0.1f)
    pool(Color(0x40B6F23C), 1f, 0.55f)
    pool(Color(0x408A5CFF), 0.15f, 1f)
}

@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Lime.copy(alpha = 0.88f)),
        border = if (enabled) BorderStroke(1.dp, Rim) else null,
        contentPadding = contentPadding,
        content = content,
    )
}

@Composable
fun GlassOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White.copy(alpha = 0.08f)),
        border = BorderStroke(1.dp, Rim),
        content = content,
    )
}

@Composable
fun GlassAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    properties: DialogProperties = DialogProperties(),
) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(32.dp)
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier.border(1.dp, Rim, shape),
        dismissButton = dismissButton,
        title = title,
        text = text,
        shape = shape,
        containerColor = Color(0xE62A2F38),
        properties = properties,
    )
}
