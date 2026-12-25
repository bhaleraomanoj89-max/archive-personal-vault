package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.entity.CollectionWithCount
import com.example.data.local.entity.VaultItemWithDetails
import com.example.data.repository.SearchFilter
import com.example.ui.components.VaultItemCard
import com.example.ui.components.VaultScreenHeader
import com.example.ui.viewmodel.HomeUiState

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onSearchClick: () -> Unit,
    onOpenSearchWithFilter: (SearchFilter) -> Unit,
    onQuickAddClick: () -> Unit,
    onUnsortedClick: () -> Unit,
    onCollectionsClick: () -> Unit,
    onCollectionClick: (Long) -> Unit,
    onItemClick: (VaultItemWithDetails) -> Unit,
    modifier: Modifier = Modifier
) {
    val accentGlow = MaterialTheme.colorScheme.primary.copy(alpha = 0.055f)
    val bgColor = MaterialTheme.colorScheme.background

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(accentGlow, bgColor.copy(alpha = 0f)),
                        center = Offset(size.width * 0.85f, 0f),
                        radius = size.width * 0.9f
                    )
                )
            }
    ) {
        val columns = if (maxWidth >= 720.dp) 3 else 2

        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(columns),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 104.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalItemSpacing = 12.dp,
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_feed_grid")
        ) {
            // App Title + Quick Add Header
            item(span = StaggeredGridItemSpan.FullLine, key = "header") {
                HomeHeader(
                    totalCount = uiState.totalItemCount,
                    onQuickAddClick = onQuickAddClick
                )
            }

            // Compact Search Bar
            item(span = StaggeredGridItemSpan.FullLine, key = "search_bar") {
                CompactSearchBar(onClick = onSearchClick)
            }

            // Vault Type Breakdown Quick Pills (only when vault has items)
            if (uiState.totalItemCount > 0) {
                item(span = StaggeredGridItemSpan.FullLine, key = "type_breakdown") {
                    VaultTypeBreakdownRow(
                        linkCount = uiState.linkCount,
                        imageCount = uiState.imageCount,
                        textCount = uiState.textCount,
                        onOpenTypeFilter = onOpenSearchWithFilter
                    )
                }
            }

            // Unsorted Count & Collections Shortcut Row
            item(span = StaggeredGridItemSpan.FullLine, key = "shortcuts") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    VaultShortcutCard(
                        title = stringResource(R.string.home_shortcut_unsorted),
                        subtitle = if (uiState.unsortedCount == 0) {
                            stringResource(R.string.home_unsorted_subtitle_empty)
                        } else {
                            pluralStringResource(
                                R.plurals.home_unsorted_waiting,
                                uiState.unsortedCount,
                                uiState.unsortedCount
                            )
                        },
                        count = uiState.unsortedCount,
                        icon = Icons.Outlined.Inbox,
                        highlightCount = uiState.unsortedCount > 0,
                        onClick = onUnsortedClick,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_unsorted_shortcut")
                    )

                    VaultShortcutCard(
                        title = stringResource(R.string.home_shortcut_collections),
                        subtitle = if (uiState.collectionCount == 0) {
                            stringResource(R.string.home_collections_subtitle_empty)
                        } else {
                            pluralStringResource(
                                R.plurals.home_collections_count,
                                uiState.collectionCount,
                                uiState.collectionCount
                            )
                        },
                        count = uiState.collectionCount,
                        icon = Icons.Outlined.Folder,
                        highlightCount = false,
                        onClick = onCollectionsClick,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_collections_shortcut")
                    )
                }
            }

            // Active Collections Quick-Jump Strip
            if (uiState.topCollections.isNotEmpty()) {
                item(span = StaggeredGridItemSpan.FullLine, key = "collections_header") {
                    SectionLabelRow(
                        title = stringResource(R.string.home_section_collections),
                        count = uiState.collectionCount,
                        showPinIcon = false,
                        actionLabel = stringResource(R.string.home_see_all),
                        onActionClick = onCollectionsClick,
                        actionTestTag = "home_collections_see_all",
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }

                item(span = StaggeredGridItemSpan.FullLine, key = "collections_row") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_active_collections_row")
                    ) {
                        items(
                            items = uiState.topCollections,
                            key = { "home_col_${it.collection.id}" },
                            contentType = { "collection_summary" }
                        ) { entry ->
                            HomeCollectionQuickCard(
                                item = entry,
                                onClick = { onCollectionClick(entry.collection.id) }
                            )
                        }
                    }
                }
            }

            // Pinned Section (never duplicated in Recently Saved)
            if (uiState.pinnedItems.isNotEmpty()) {
                item(span = StaggeredGridItemSpan.FullLine, key = "pinned_header") {
                    SectionLabelRow(
                        title = stringResource(R.string.home_section_pinned),
                        count = uiState.pinnedItems.size,
                        showPinIcon = true,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }

                item(span = StaggeredGridItemSpan.FullLine, key = "pinned_row") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_pinned_carousel")
                    ) {
                        items(
                            items = uiState.pinnedItems,
                            key = { "pinned_${it.item.id}" },
                            contentType = { it.item.type }
                        ) { pinnedItem ->
                            VaultItemCard(
                                itemWithDetails = pinnedItem,
                                onClick = { onItemClick(pinnedItem) },
                                compactPinnedMode = true,
                                modifier = Modifier.width(224.dp)
                            )
                        }
                    }
                }
            }

            // Loading, Empty, or Recently Saved Section
            if (!uiState.isLoaded) {
                item(span = StaggeredGridItemSpan.FullLine, key = "loading_vault") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 2.4.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            } else if (uiState.pinnedItems.isEmpty() && uiState.recentItems.isEmpty()) {
                item(span = StaggeredGridItemSpan.FullLine, key = "empty_vault") {
                    VaultEmptyState(
                        onCaptureClick = onQuickAddClick,
                        modifier = Modifier.padding(top = 24.dp)
                    )
                }
            } else if (uiState.recentItems.isNotEmpty()) {
                item(span = StaggeredGridItemSpan.FullLine, key = "recent_header") {
                    SectionLabelRow(
                        title = stringResource(R.string.home_section_recent),
                        count = uiState.recentItems.size,
                        showPinIcon = false,
                        actionLabel = stringResource(R.string.home_browse_all),
                        onActionClick = { onOpenSearchWithFilter(SearchFilter.ALL) },
                        actionTestTag = "home_recent_browse_all",
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }

                items(
                    items = uiState.recentItems,
                    key = { "recent_${it.item.id}" },
                    contentType = { it.item.type }
                ) { recentItem ->
                    VaultItemCard(
                        itemWithDetails = recentItem,
                        onClick = { onItemClick(recentItem) }
                    )
                }
            }
        }
    }
}

@Composable
private fun VaultTypeBreakdownRow(
    linkCount: Int,
    imageCount: Int,
    textCount: Int,
    onOpenTypeFilter: (SearchFilter) -> Unit
) {
    val entries = buildList {
        if (linkCount > 0) {
            add(
                Triple(
                    SearchFilter.LINKS,
                    Icons.Outlined.Link,
                    stringResource(R.string.home_type_links_label, linkCount)
                )
            )
        }
        if (imageCount > 0) {
            add(
                Triple(
                    SearchFilter.IMAGES,
                    Icons.Outlined.Image,
                    stringResource(R.string.home_type_images_label, imageCount)
                )
            )
        }
        if (textCount > 0) {
            add(
                Triple(
                    SearchFilter.TEXT,
                    Icons.Outlined.Description,
                    stringResource(R.string.home_type_notes_label, textCount)
                )
            )
        }
    }

    if (entries.isEmpty()) return

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_type_breakdown_row")
    ) {
        items(entries, key = { it.first.key }) { (filter, icon, label) ->
            val iconTint = when (filter) {
                SearchFilter.LINKS -> MaterialTheme.colorScheme.primary
                SearchFilter.IMAGES -> MaterialTheme.colorScheme.secondary
                else -> MaterialTheme.colorScheme.tertiary
            }
            VaultTypeStatPill(
                icon = icon,
                iconTint = iconTint,
                label = label,
                onClick = { onOpenTypeFilter(filter) },
                modifier = Modifier.testTag("home_type_pill_${filter.key.lowercase()}")
            )
        }
    }
}

@Composable
private fun VaultTypeStatPill(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HomeCollectionQuickCard(
    item: CollectionWithCount,
    onClick: () -> Unit
) {
    val countLabel = pluralStringResource(R.plurals.items_count, item.itemCount, item.itemCount)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .widthIn(min = 132.dp, max = 210.dp)
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "${item.collection.name}, $countLabel"
            }
            .testTag("home_collection_card_${item.collection.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = item.collection.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = countLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun HomeHeader(
    totalCount: Int,
    onQuickAddClick: () -> Unit
) {
    val subtitle = if (totalCount == 0) {
        stringResource(R.string.app_tagline)
    } else {
        pluralStringResource(R.plurals.home_total_items_subtitle, totalCount, totalCount)
    }

    VaultScreenHeader(
        title = stringResource(R.string.app_name),
        subtitle = subtitle,
        subtitleStyle = MaterialTheme.typography.labelMedium,
        trailingContent = {
            Surface(
                onClick = onQuickAddClick,
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("home_quick_add_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.home_quick_add),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    )
}

@Composable
private fun CompactSearchBar(onClick: () -> Unit) {
    val openSearchLabel = stringResource(R.string.cd_open_search)
    val searchPlaceholder = stringResource(R.string.home_search_placeholder)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "$openSearchLabel. $searchPlaceholder"
            }
            .testTag("home_search_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = searchPlaceholder,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun VaultShortcutCard(
    title: String,
    subtitle: String,
    count: Int,
    icon: ImageVector,
    highlightCount: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "$title, $subtitle"
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (highlightCount) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (highlightCount) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.titleLarge,
                        color = if (highlightCount) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SectionLabelRow(
    title: String,
    count: Int,
    showPinIcon: Boolean,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    actionTestTag: String? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) { heading() }
        ) {
            if (showPinIcon) {
                Icon(
                    imageVector = Icons.Filled.PushPin,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }

        if (actionLabel != null && onActionClick != null) {
            TextButton(
                onClick = onActionClick,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .then(if (actionTestTag != null) Modifier.testTag(actionTestTag) else Modifier)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun VaultEmptyState(
    onCaptureClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val border = MaterialTheme.colorScheme.outlineVariant
    val surfaceElevated = MaterialTheme.colorScheme.surfaceContainerHigh

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Minimalist geometric archival motif
            Canvas(modifier = Modifier.size(72.dp)) {
                val w = size.width
                val h = size.height
                drawRoundRect(
                    color = surfaceElevated,
                    topLeft = Offset(w * 0.14f, h * 0.22f),
                    size = Size(w * 0.72f, h * 0.56f),
                    cornerRadius = CornerRadius(18f, 18f)
                )
                drawRoundRect(
                    color = border,
                    topLeft = Offset(w * 0.14f, h * 0.22f),
                    size = Size(w * 0.72f, h * 0.56f),
                    cornerRadius = CornerRadius(18f, 18f),
                    style = Stroke(width = 2.5f)
                )
                drawRoundRect(
                    color = accent.copy(alpha = 0.24f),
                    topLeft = Offset(w * 0.26f, h * 0.12f),
                    size = Size(w * 0.48f, h * 0.16f),
                    cornerRadius = CornerRadius(10f, 10f)
                )
                drawLine(
                    color = accent,
                    start = Offset(w * 0.32f, h * 0.45f),
                    end = Offset(w * 0.68f, h * 0.45f),
                    strokeWidth = 3f
                )
                drawLine(
                    color = border,
                    start = Offset(w * 0.32f, h * 0.59f),
                    end = Offset(w * 0.56f, h * 0.59f),
                    strokeWidth = 3f
                )
            }

            Text(
                text = stringResource(R.string.home_empty_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Text(
                text = stringResource(R.string.home_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = onCaptureClick,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("home_empty_capture_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.home_empty_cta),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
