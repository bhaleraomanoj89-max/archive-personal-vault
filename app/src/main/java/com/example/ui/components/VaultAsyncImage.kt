package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.ui.util.ImageFileValidator
import com.example.ui.util.VaultImageTier
import com.example.ui.util.rememberVaultImageRequest

@Composable
fun VaultAsyncImage(
    data: Any?,
    tier: VaultImageTier,
    contentDescription: String?,
    contentScale: ContentScale,
    modifier: Modifier = Modifier,
    imageModifier: Modifier = Modifier.fillMaxSize(),
    placeholderColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    showLoadingIndicator: Boolean = false,
    errorMessage: String? = null,
    errorTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    errorIconSize: Dp = 28.dp,
    onStateChanged: ((isLoading: Boolean, isError: Boolean) -> Unit)? = null
) {
    val effectiveData = remember(data) { ImageFileValidator.resolvePreviewData(data) }
    val request = rememberVaultImageRequest(data = effectiveData, tier = tier)
    var isLoading by remember(effectiveData, tier) { mutableStateOf(effectiveData != null) }
    var isError by remember(effectiveData, tier) { mutableStateOf(effectiveData == null) }

    LaunchedEffect(effectiveData, tier) {
        if (effectiveData == null) {
            onStateChanged?.invoke(false, true)
        }
    }

    Box(
        modifier = modifier.background(placeholderColor),
        contentAlignment = Alignment.Center
    ) {
        if (!isError && effectiveData != null) {
            if (isLoading) {
                Icon(
                    imageVector = Icons.Outlined.Image,
                    contentDescription = null,
                    tint = errorTint.copy(alpha = 0.24f),
                    modifier = Modifier.size(errorIconSize)
                )
            }
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = contentScale,
                onLoading = {
                    isLoading = true
                    isError = false
                    onStateChanged?.invoke(true, false)
                },
                onSuccess = {
                    isLoading = false
                    isError = false
                    onStateChanged?.invoke(false, false)
                },
                onError = {
                    isLoading = false
                    isError = true
                    onStateChanged?.invoke(false, true)
                },
                modifier = imageModifier
            )
            if (isLoading && showLoadingIndicator) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 2.5.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        } else {
            Column(
                modifier = Modifier.padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.BrokenImage,
                    contentDescription = null,
                    tint = errorTint,
                    modifier = Modifier.size(errorIconSize)
                )
                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = errorTint,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
