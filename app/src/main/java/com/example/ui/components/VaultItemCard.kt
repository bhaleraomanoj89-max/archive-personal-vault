package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.entity.VaultItemType
import com.example.data.local.entity.VaultItemWithDetails
import com.example.domain.util.UrlDetector
import com.example.ui.util.VaultImageTier
import com.example.ui.util.formatRelativeTimestamp
import com.example.ui.util.formatShortCaptureDate
import com.example.ui.util.parseHexColor
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VaultItemCard(
    itemWithDetails: VaultItemWithDetails,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    compactPinnedMode: Boolean = false,
    showTypeIndicator: Boolean = false,
    showFullCaptureDate: Boolean = false
) {
    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val borderWidth = if (isSelected) 1.8.dp else 1.dp

    val clickActionLabel = stringResource(
        when {
            selectionMode && isSelected -> R.string.cd_action_deselect_item
            selectionMode -> R.string.cd_action_select_item
            else -> R.string.cd_action_open_item
        }
    )
    val longClickActionLabel = if (onLongClick != null && !selectionMode) {
        stringResource(R.string.cd_action_select_multiple)
    } else {
        null
    }

    val cardModifier = modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .semantics(mergeDescendants = true) {
            if (selectionMode) {
                selected = isSelected
            }
        }
        .combinedClickable(
            onClick = onClick,
            onClickLabel = clickActionLabel,
            onLongClick = onLongClick,
            onLongClickLabel = longClickActionLabel
        )
        .testTag("vault_card_${itemWithDetails.item.id}")

    Surface(
        modifier = cardModifier,
        shape = RoundedCornerShape(18.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(borderWidth, borderColor)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            when (itemWithDetails.item.type) {
                VaultItemType.IMAGE -> ImageVaultCardContent(
                    itemWithDetails = itemWithDetails,
                    compactPinnedMode = compactPinnedMode,
                    showTypeIndicator = showTypeIndicator,
                    showFullCaptureDate = showFullCaptureDate
                )

                VaultItemType.LINK -> LinkVaultCardContent(
                    itemWithDetails = itemWithDetails,
                    compactPinnedMode = compactPinnedMode,
                    showTypeIndicator = showTypeIndicator,
                    showFullCaptureDate = showFullCaptureDate
                )

                VaultItemType.TEXT -> TextVaultCardContent(
                    itemWithDetails = itemWithDetails,
                    compactPinnedMode = compactPinnedMode,
                    showTypeIndicator = showTypeIndicator,
                    showFullCaptureDate = showFullCaptureDate
                )
            }

            if (selectionMode) {
                SelectionCheckOverlay(
                    isSelected = isSelected,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                )
            }
        }
    }
}

@Composable
private fun SelectionCheckOverlay(
    isSelected: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.size(26.dp),
        shape = CircleShape,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.background.copy(alpha = 0.78f)
        },
        border = BorderStroke(
            width = 1.5.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    ) {
        if (isSelected) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ImageVaultCardContent(
    itemWithDetails: VaultItemWithDetails,
    compactPinnedMode: Boolean,
    showTypeIndicator: Boolean,
    showFullCaptureDate: Boolean
) {
    val item = itemWithDetails.item
    val imageFile = remember(item.imagePath) { item.imagePath?.takeIf { it.isNotBlank() }?.let(::File) }
    val hasFooterText = item.title.isNotBlank() || item.caption.isNotBlank()
    val imageTier = if (compactPinnedMode) VaultImageTier.PINNED_THUMBNAIL else VaultImageTier.CARD_THUMBNAIL
    val imageBoxModifier = if (compactPinnedMode) {
        Modifier
            .fillMaxWidth()
            .height(140.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .aspectRatio(4f / 3f)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = imageBoxModifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            VaultAsyncImage(
                data = imageFile,
                tier = imageTier,
                contentDescription = if (!showTypeIndicator && hasFooterText) {
                    stringResource(R.string.item_label_image)
                } else {
                    null
                },
                contentScale = ContentScale.Crop,
                errorMessage = stringResource(R.string.item_image_unavailable),
                errorIconSize = 28.dp,
                modifier = Modifier.fillMaxSize(),
                imageModifier = Modifier.fillMaxSize()
            )

            if (item.isPinned) {
                PinOverlayBadge(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                )
            }
        }

        HorizontalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (showTypeIndicator) {
                ItemTypeBadge(type = VaultItemType.IMAGE)
            }
            if (item.title.isNotBlank()) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (item.caption.isNotBlank()) {
                Text(
                    text = item.caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!hasFooterText && !showTypeIndicator) {
                Text(
                    text = stringResource(R.string.item_label_image),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            CardMetadataRow(
                itemWithDetails = itemWithDetails,
                showFullCaptureDate = showFullCaptureDate
            )
        }
    }
}

@Composable
private fun LinkVaultCardContent(
    itemWithDetails: VaultItemWithDetails,
    compactPinnedMode: Boolean,
    showTypeIndicator: Boolean,
    showFullCaptureDate: Boolean
) {
    val item = itemWithDetails.item
    val preview = remember(item.content, item.title) {
        UrlDetector.buildOfflinePreview(item.content, item.title)
    }
    val domainLabel = preview.displayHost.ifBlank {
        stringResource(R.string.item_link_invalid_badge)
    }
    val displayTitle = preview.displayTitle.ifBlank { domainLabel }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        if (showTypeIndicator) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ItemTypeBadge(type = VaultItemType.LINK)
                if (item.isPinned) {
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = stringResource(R.string.cd_pin_indicator),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (preview.isValid) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Link,
                        contentDescription = null,
                        tint = if (preview.isValid) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(15.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = domainLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (preview.isValid) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!compactPinnedMode && !preview.compactPath.isNullOrBlank()) {
                        Text(
                            text = preview.compactPath,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!showTypeIndicator && item.isPinned) {
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = stringResource(R.string.cd_pin_indicator),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                } else if (preview.isValid) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }

        Text(
            text = displayTitle,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = if (compactPinnedMode) 2 else 3,
            overflow = TextOverflow.Ellipsis
        )

        if (item.caption.isNotBlank()) {
            Text(
                text = item.caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        CardMetadataRow(
            itemWithDetails = itemWithDetails,
            showFullCaptureDate = showFullCaptureDate
        )
    }
}

@Composable
private fun TextVaultCardContent(
    itemWithDetails: VaultItemWithDetails,
    compactPinnedMode: Boolean,
    showTypeIndicator: Boolean,
    showFullCaptureDate: Boolean
) {
    val item = itemWithDetails.item
    val bodyPreview = item.content.ifBlank { item.caption }
    val accentBarColor = if (item.isPinned) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(
                    color = accentBarColor,
                    size = androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height)
                )
            }
            .padding(start = 17.dp, top = 14.dp, end = 14.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (showTypeIndicator) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ItemTypeBadge(type = VaultItemType.TEXT)
                if (item.isPinned) {
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = stringResource(R.string.cd_pin_indicator),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        if (item.title.isNotBlank() || (!showTypeIndicator && item.isPinned)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = item.title.ifBlank { stringResource(R.string.item_label_note) },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (!showTypeIndicator && item.isPinned) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = stringResource(R.string.cd_pin_indicator),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        if (bodyPreview.isNotBlank()) {
            Text(
                text = bodyPreview,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (compactPinnedMode) 4 else 6,
                overflow = TextOverflow.Ellipsis
            )
        }

        CardMetadataRow(
            itemWithDetails = itemWithDetails,
            showFullCaptureDate = showFullCaptureDate
        )
    }
}

@Composable
fun ItemTypeBadge(
    type: VaultItemType,
    modifier: Modifier = Modifier
) {
    val (icon, label, tint) = when (type) {
        VaultItemType.LINK -> Triple(
            Icons.Outlined.Link,
            stringResource(R.string.item_type_link_badge),
            MaterialTheme.colorScheme.primary
        )
        VaultItemType.IMAGE -> Triple(
            Icons.Outlined.Image,
            stringResource(R.string.item_type_image_badge),
            MaterialTheme.colorScheme.secondary
        )
        VaultItemType.TEXT -> Triple(
            Icons.Outlined.Description,
            stringResource(R.string.item_type_text_badge),
            MaterialTheme.colorScheme.tertiary
        )
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(7.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint
            )
        }
    }
}

@Composable
private fun PinOverlayBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Icon(
            imageVector = Icons.Filled.PushPin,
            contentDescription = stringResource(R.string.cd_pin_indicator),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(6.dp)
                .size(13.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardMetadataRow(
    itemWithDetails: VaultItemWithDetails,
    showFullCaptureDate: Boolean
) {
    val item = itemWithDetails.item
    val timestamp = remember(item.createdAt, showFullCaptureDate) {
        if (showFullCaptureDate) {
            formatShortCaptureDate(item.createdAt)
        } else {
            formatRelativeTimestamp(item.createdAt)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (itemWithDetails.collection != null || itemWithDetails.tags.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemWithDetails.collection?.let { collection ->
                    MetadataPill(
                        label = collection.name,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                itemWithDetails.tags.take(3).forEach { tag ->
                    TagMetadataPill(
                        name = tag.name,
                        dotColor = parseHexColor(tag.color, MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = timestamp,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (!item.isOrganized && !showFullCaptureDate) {
                Spacer(modifier = Modifier.width(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Text(
                        text = stringResource(R.string.item_label_unsorted),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun MetadataPill(
    label: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = containerColor
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun TagMetadataPill(
    name: String,
    dotColor: Color
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = "#$name",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
