package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.entity.CollectionEntity
import com.example.data.local.entity.TagEntity
import com.example.data.local.entity.VaultItemWithDetails
import com.example.domain.util.UnsortedFilter
import com.example.domain.util.VaultDashboardHelpers
import com.example.ui.components.BulkCollectionSheet
import com.example.ui.components.BulkOrganizeActionBar
import com.example.ui.components.BulkTagsSheet
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.VaultItemCard
import com.example.ui.components.VaultScreenHeader

@Composable
fun UnsortedScreen(
    items: List<VaultItemWithDetails>,
    allCollections: List<CollectionEntity>,
    allTags: List<TagEntity>,
    onItemClick: (VaultItemWithDetails) -> Unit,
    onOpenTriage: () -> Unit,
    onCreateCollection: (String, String) -> Unit,
    onCreateTagInline: (String, (TagEntity) -> Unit) -> Unit,
    onBulkAddTags: (Set<Long>, Set<Long>) -> Unit,
    onBulkRemoveTags: (Set<Long>, Set<Long>) -> Unit,
    onBulkAssignCollection: (Set<Long>, Long?, String?) -> Unit,
    onBulkMarkOrganized: (Set<Long>) -> Unit,
    onBulkSetPinned: (Set<Long>, Boolean) -> Unit,
    onBulkDelete: (Set<Long>) -> Unit,
    modifier: Modifier = Modifier
) {
    var isOrganizeMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showBulkTagsSheet by remember { mutableStateOf(false) }
    var showBulkCollectionSheet by remember { mutableStateOf(false) }
    var showBulkDeleteDialog by remember { mutableStateOf(false) }

    var activeFilter by rememberSaveable { mutableStateOf(UnsortedFilter.ALL) }
    var sortOldestFirst by rememberSaveable { mutableStateOf(false) }

    val displayedItems = remember(items, activeFilter, sortOldestFirst) {
        VaultDashboardHelpers.filterAndSortUnsorted(
            items = items,
            filter = activeFilter,
            sortOldestFirst = sortOldestFirst
        )
    }

    // Keep selection & filter synced with live Room items
    LaunchedEffect(items) {
        val validIds = items.map { it.item.id }.toSet()
        selectedIds = selectedIds.intersect(validIds)
        if (items.isEmpty()) {
            isOrganizeMode = false
            activeFilter = UnsortedFilter.ALL
        }
    }

    BackHandler(enabled = isOrganizeMode) {
        isOrganizeMode = false
        selectedIds = emptySet()
    }

    val selectedItems = remember(items, selectedIds) {
        items.filter { it.item.id in selectedIds }
    }
    val allSelectedPinned = remember(selectedItems) {
        selectedItems.isNotEmpty() && selectedItems.all { it.item.isPinned }
    }

    if (showBulkTagsSheet && selectedIds.isNotEmpty()) {
        BulkTagsSheet(
            selectedItemCount = selectedIds.size,
            allTags = allTags,
            onDismiss = { showBulkTagsSheet = false },
            onCreateTagInline = onCreateTagInline,
            onApplyAddTags = { tagIds ->
                onBulkAddTags(selectedIds, tagIds)
                selectedIds = emptySet()
                isOrganizeMode = false
            },
            onApplyRemoveTags = { tagIds ->
                onBulkRemoveTags(selectedIds, tagIds)
            }
        )
    }

    if (showBulkCollectionSheet && selectedIds.isNotEmpty()) {
        val count = selectedIds.size
        BulkCollectionSheet(
            title = pluralStringResource(R.plurals.bulk_move_items_title, count, count),
            collections = allCollections,
            onDismiss = { showBulkCollectionSheet = false },
            onSelectCollection = { chosen ->
                onBulkAssignCollection(selectedIds, chosen?.id, chosen?.name)
                selectedIds = emptySet()
                isOrganizeMode = false
            },
            onCreateCollection = onCreateCollection,
            onMarkOrganizedWithoutCollection = {
                onBulkMarkOrganized(selectedIds)
                selectedIds = emptySet()
                isOrganizeMode = false
            }
        )
    }

    if (showBulkDeleteDialog && selectedIds.isNotEmpty()) {
        val count = selectedIds.size
        ConfirmDestructiveDialog(
            title = pluralStringResource(R.plurals.delete_items_confirm_title, count, count),
            body = stringResource(R.string.delete_confirm_body),
            onDismiss = { showBulkDeleteDialog = false },
            onConfirm = {
                showBulkDeleteDialog = false
                onBulkDelete(selectedIds)
                selectedIds = emptySet()
                isOrganizeMode = false
            }
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val columns = if (maxWidth >= 720.dp) 3 else 2

        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(columns),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = if (isOrganizeMode) 112.dp else 104.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalItemSpacing = 12.dp,
            modifier = Modifier
                .fillMaxSize()
                .testTag("unsorted_feed_grid")
        ) {
            item(span = StaggeredGridItemSpan.FullLine, key = "unsorted_header") {
                AnimatedContent(
                    targetState = isOrganizeMode,
                    label = "unsorted_header_mode"
                ) { organizeActive ->
                    if (organizeActive) {
                        val allVisibleSelected = displayedItems.isNotEmpty() &&
                            displayedItems.all { it.item.id in selectedIds }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.unsorted_selected_count, selectedIds.size),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.unsorted_organize_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                TextButton(
                                    onClick = {
                                        val visibleIds = displayedItems.map { it.item.id }.toSet()
                                        selectedIds = if (allVisibleSelected) {
                                            selectedIds - visibleIds
                                        } else {
                                            selectedIds + visibleIds
                                        }
                                    },
                                    enabled = displayedItems.isNotEmpty(),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("unsorted_select_all_button")
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (allVisibleSelected) R.string.action_clear else R.string.action_select_all
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Surface(
                                    onClick = {
                                        isOrganizeMode = false
                                        selectedIds = emptySet()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("unsorted_organize_done_button")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.action_done),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        val unsortedItemsCd = pluralStringResource(R.plurals.items_count, items.size, items.size)
                        val countBadgeText = if (activeFilter == UnsortedFilter.ALL) {
                            items.size.toString()
                        } else {
                            stringResource(
                                R.string.unsorted_filtered_count_format,
                                displayedItems.size,
                                items.size
                            )
                        }

                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(bottom = 2.dp)
                        ) {
                            VaultScreenHeader(
                                title = stringResource(R.string.unsorted_title),
                                subtitle = stringResource(R.string.unsorted_subtitle),
                                trailingContent = {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.semantics(mergeDescendants = true) {
                                            contentDescription = unsortedItemsCd
                                        }
                                    ) {
                                        Text(
                                            text = countBadgeText,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            )

                            if (items.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        onClick = { isOrganizeMode = true },
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("unsorted_organize_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Checklist,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.action_organize),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 2,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }

                                    Surface(
                                        onClick = onOpenTriage,
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("unsorted_triage_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.AutoAwesomeMotion,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.action_triage),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                maxLines = 2,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }

                                val sortToggleCd = stringResource(R.string.cd_unsorted_sort_order)
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("unsorted_filter_sort_row")
                                ) {
                                    item(key = "sort_order") {
                                        FilterChip(
                                            selected = sortOldestFirst,
                                            onClick = { sortOldestFirst = !sortOldestFirst },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Outlined.SwapVert,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = stringResource(
                                                        if (sortOldestFirst) {
                                                            R.string.unsorted_sort_oldest
                                                        } else {
                                                            R.string.unsorted_sort_newest
                                                        }
                                                    ),
                                                    style = MaterialTheme.typography.labelLarge
                                                )
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                                selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = sortOldestFirst,
                                                borderColor = MaterialTheme.colorScheme.outlineVariant,
                                                selectedBorderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                                            ),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .semantics { contentDescription = sortToggleCd }
                                                .testTag("unsorted_sort_toggle")
                                        )
                                    }

                                    items(
                                        items = UnsortedFilter.entries,
                                        key = { it.key },
                                        contentType = { "unsorted_filter_chip" }
                                    ) { filter ->
                                        val selected = activeFilter == filter
                                        FilterChip(
                                            selected = selected,
                                            onClick = { activeFilter = filter },
                                            label = {
                                                Text(
                                                    text = stringResource(unsortedFilterLabelRes(filter)),
                                                    style = MaterialTheme.typography.labelLarge
                                                )
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = selected,
                                                borderColor = MaterialTheme.colorScheme.outlineVariant,
                                                selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                            ),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("unsorted_filter_${filter.key.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (items.isEmpty()) {
                item(span = StaggeredGridItemSpan.FullLine, key = "unsorted_empty") {
                    EmptyStateCard(
                        icon = Icons.Outlined.Inbox,
                        title = stringResource(R.string.unsorted_empty_title),
                        body = stringResource(R.string.unsorted_empty_body),
                        modifier = Modifier.padding(top = 24.dp)
                    )
                }
            } else if (displayedItems.isEmpty()) {
                item(span = StaggeredGridItemSpan.FullLine, key = "unsorted_filtered_empty") {
                    EmptyStateCard(
                        icon = Icons.Outlined.Inbox,
                        title = stringResource(R.string.unsorted_filtered_empty_title),
                        body = stringResource(R.string.unsorted_filtered_empty_body),
                        ctaLabel = stringResource(R.string.unsorted_show_all_cta),
                        onCtaClick = { activeFilter = UnsortedFilter.ALL },
                        ctaTestTag = "unsorted_show_all_button",
                        ctaIcon = Icons.Filled.Close,
                        modifier = Modifier.padding(top = 20.dp)
                    )
                }
            } else {
                items(
                    items = displayedItems,
                    key = { "unsorted_${it.item.id}" },
                    contentType = { it.item.type }
                ) { item ->
                    val isSelected = item.item.id in selectedIds
                    VaultItemCard(
                        itemWithDetails = item,
                        selectionMode = isOrganizeMode,
                        isSelected = isSelected,
                        showTypeIndicator = true,
                        showFullCaptureDate = true,
                        onClick = {
                            if (isOrganizeMode) {
                                selectedIds = if (isSelected) {
                                    selectedIds - item.item.id
                                } else {
                                    selectedIds + item.item.id
                                }
                            } else {
                                onItemClick(item)
                            }
                        },
                        onLongClick = {
                            if (!isOrganizeMode) {
                                isOrganizeMode = true
                                selectedIds = setOf(item.item.id)
                            } else {
                                selectedIds = if (isSelected) {
                                    selectedIds - item.item.id
                                } else {
                                    selectedIds + item.item.id
                                }
                            }
                        }
                    )
                }
            }
        }

        // Sticky Bulk Action Bar during Organize Mode
        AnimatedVisibility(
            visible = isOrganizeMode,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            BulkOrganizeActionBar(
                selectedCount = selectedIds.size,
                allSelectedPinned = allSelectedPinned,
                onTagsClick = { showBulkTagsSheet = true },
                onCollectionClick = { showBulkCollectionSheet = true },
                onTogglePinClick = {
                    onBulkSetPinned(selectedIds, !allSelectedPinned)
                },
                onDeleteClick = { showBulkDeleteDialog = true }
            )
        }
    }
}

@StringRes
private fun unsortedFilterLabelRes(filter: UnsortedFilter): Int = when (filter) {
    UnsortedFilter.ALL -> R.string.unsorted_filter_all
    UnsortedFilter.LINKS -> R.string.unsorted_filter_links
    UnsortedFilter.IMAGES -> R.string.unsorted_filter_images
    UnsortedFilter.TEXT -> R.string.unsorted_filter_text
}
