package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.VaultAsyncImage
import com.example.ui.util.VaultImageTier
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun FullScreenImageViewer(
    imagePath: String,
    title: String,
    onClose: () -> Unit,
    onShare: (() -> Unit)? = null,
    onSaveToDevice: (() -> Unit)? = null
) {
    BackHandler(onBack = onClose)

    val file = remember(imagePath) { imagePath.takeIf { it.isNotBlank() }?.let(::File) }
    var loadFailed by remember(imagePath) { mutableStateOf(file == null) }

    var scale by remember(imagePath) { mutableFloatStateOf(1f) }
    var offset by remember(imagePath) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var controlsVisible by remember(imagePath) { mutableStateOf(true) }
    val coroutineScope = rememberCoroutineScope()
    var zoomJob by remember { mutableStateOf<Job?>(null) }

    fun animateZoomTo(targetScale: Float) {
        zoomJob?.cancel()
        val startScale = scale
        val startOffset = offset
        zoomJob = coroutineScope.launch {
            animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) { fraction, _ ->
                scale = startScale + (targetScale - startScale) * fraction
                if (targetScale <= 1.01f) {
                    offset = Offset(
                        x = startOffset.x * (1f - fraction),
                        y = startOffset.y * (1f - fraction)
                    )
                }
            }
            if (targetScale <= 1.01f) {
                scale = 1f
                offset = Offset.Zero
            }
        }
    }

    val topScrimBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xD90A0B0D),
                Color(0x880A0B0D),
                Color.Transparent
            )
        )
    }
    val bottomScrimBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                Color(0x880A0B0D),
                Color(0xD90A0B0D)
            )
        )
    }
    val pillBorder = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0B0D))
            .onSizeChanged { containerSize = it }
            .pointerInput(loadFailed) {
                detectTapGestures(
                    onTap = { controlsVisible = !controlsVisible },
                    onDoubleTap = {
                        if (loadFailed) return@detectTapGestures
                        if (scale > 1.1f) {
                            animateZoomTo(1f)
                        } else {
                            animateZoomTo(2.5f)
                        }
                    }
                )
            }
            .pointerInput(loadFailed) {
                if (loadFailed) return@pointerInput
                detectTransformGestures { _, pan, zoom, _ ->
                    zoomJob?.cancel()
                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                    if (newScale <= 1.01f) {
                        scale = 1f
                        offset = Offset.Zero
                    } else {
                        val maxX = ((containerSize.width * (newScale - 1f)) / 2f).coerceAtLeast(0f)
                        val maxY = ((containerSize.height * (newScale - 1f)) / 2f).coerceAtLeast(0f)
                        scale = newScale
                        offset = Offset(
                            x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                            y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                        )
                    }
                }
            }
            .testTag("fullscreen_image_viewer")
    ) {
        VaultAsyncImage(
            data = file,
            tier = VaultImageTier.FULLSCREEN,
            contentDescription = title.ifBlank { stringResource(R.string.cd_saved_image) },
            contentScale = ContentScale.Fit,
            placeholderColor = Color(0xFF0A0B0D),
            showLoadingIndicator = true,
            errorMessage = stringResource(R.string.item_detail_viewer_image_missing),
            errorTint = Color.White.copy(alpha = 0.85f),
            errorIconSize = 44.dp,
            onStateChanged = { _, isError -> loadFailed = isError },
            modifier = Modifier.fillMaxSize(),
            imageModifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(topScrimBrush)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0x8814171D),
                        border = pillBorder
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("fullscreen_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_close),
                                tint = Color.White
                            )
                        }
                    }

                    if (scale > 1.05f) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0x9914171D),
                            border = pillBorder
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.1fx", scale),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (scale > 1.05f) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0x8814171D),
                            border = pillBorder
                        ) {
                            IconButton(
                                onClick = { animateZoomTo(1f) },
                                modifier = Modifier.testTag("fullscreen_reset_zoom_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CenterFocusStrong,
                                    contentDescription = stringResource(R.string.cd_reset_zoom),
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    if (!loadFailed && onSaveToDevice != null) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0x8814171D),
                            border = pillBorder
                        ) {
                            IconButton(
                                onClick = onSaveToDevice,
                                modifier = Modifier.testTag("fullscreen_save_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Download,
                                    contentDescription = stringResource(R.string.action_save_to_device),
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    if (!loadFailed && onShare != null) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0x8814171D),
                            border = pillBorder
                        ) {
                            IconButton(
                                onClick = onShare,
                                modifier = Modifier.testTag("fullscreen_share_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = stringResource(R.string.action_share),
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = controlsVisible && title.isNotBlank(),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bottomScrimBrush)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
