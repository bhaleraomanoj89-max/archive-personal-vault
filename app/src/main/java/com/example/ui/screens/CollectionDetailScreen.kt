package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.entity.CollectionEntity
import com.example.data.local.entity.TagEntity
import com.example.data.local.entity.VaultItemWithDetails
import com.example.domain.util.UnsortedFilter
import com.example.domain.util.VaultTaxonomyHelper
import com.example.ui.components.BulkCollectionSheet
import com.example.ui.components.BulkOrganizeActionBar
import com.example.ui.components.BulkTagsSheet
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.VaultItemCard
import com.example.ui.util.parseHexColor

@Composable
fun CollectionDetailScreen(
    collection: CollectionEntity?,
    items: List<VaultItemWithDetails>,
    allCollections: List<CollectionEntity>,
    allTags: List<TagEntity>,
    onBack: () -> Unit,
    onItemClick: (VaultItemWithDetails) -> Unit,
    onUpdateCollection: (Long, String, String) -> Unit,
    onCreateCollection: (String, String) -> Unit,
    onCreateTagInline: (String, (TagEntity) -> Unit) -> Unit,
    onBulkAddTags: (Set<Long>, Set<Long>) -> Unit,
    onBulkRemoveTags: (Set<Long>, Set<Long>) -> Unit,
    onBulkAssignCollection: (Set<Long>, Long?, String?) -> Unit,
    onBulkSetPinned: (Set<Long>, Boolean) -> Unit,
    onBulkDelete: (Set<Long>) -> Unit
) {
    var showEditDialog by remember { mutableStateOf(false) }

    if (showEditDialog && collection != null) {
        CollectionEditorDialog(
            title = stringResource(R.string.collections_edit),
            confirmLabel = stringResource(R.string.action_save),
            initialName = collection.name,
            initialDescription = collection.description,
            existingCollections = allCollections,
            editingCollectionId = collection.id,
            onDismiss = { showEditDialog = false },
            onConfirm = { name, desc ->
                onUpdateCollection(collection.id, name, desc)
                showEditDialog = false
            }
        )
    }

    val countLabel = pluralStringResource(R.plurals.saved_items_count, items.size, items.size)
    val descriptionText = collection?.description?.takeIf { it.isNotBlank() }
    val subtitle = if (descriptionText == null) {
        countLabel
    } else {
        "$countLabel · $descriptionText"
    }

    ScopedItemsListScreen(
        title = collection?.name ?: stringResource(R.string.collection_default_title),
        subtitle = subtitle,
        accentDotColor = null,
        items = items,
        allCollections = allCollections,
        allTags = allTags,
        currentCollectionId = collection?.id,
        onBack = onBack,
        onEditScopeClick = if (collection != null) ({ showEditDialog = true }) else null,
        onItemClick = onItemClick,
        onCreateCollection = onCreateCollection,
        onCreateTagInline = onCreateTagInline,
        onBulkAddTags = onBulkAddTags,
        onBulkRemoveTags = onBulkRemoveTags,
        onBulkAssignCollection = onBulkAssignCollection,
        onBulkSetPinned = onBulkSetPinned,
        onBulkDelete = onBulkDelete
    )
}

@Composable
fun TagDetailScreen(
    tag: TagEntity?,
    items: List<VaultItemWithDetails>,
    allCollections: List<CollectionEntity>,
    allTags: List<TagEntity>,
    onBack: () -> Unit,
    onItemClick: (VaultItemWithDetails) -> Unit,
    onUpdateTag: (Long, String, String) -> Unit,
    onCreateCollection: (String, String) -> Unit,
    onCreateTagInline: (String, (TagEntity) -> Unit) -> Unit,
    onBulkAddTags: (Set<Long>, Set<Long>) -> Unit,
    onBulkRemoveTags: (Set<Long>, Set<Long>) -> Unit,
    onBulkAssignCollection: (Set<Long>, Long?, String?) -> Unit,
    onBulkSetPinned: (Set<Long>, Boolean) -> Unit,
    onBulkDelete: (Set<Long>) -> Unit
) {
    var showEditDialog by remember { mutableStateOf(false) }

    if (showEditDialog && tag != null) {
        TagEditorDialog(
            title = stringResource(R.string.tags_edit),
            confirmLabel = stringResource(R.string.action_save),
            initialName = tag.name,
            initialColor = tag.color,
            existingTags = allTags,
            editingTagId = tag.id,
            onDismiss = { showEditDialog = false },
            onConfirm = { name, color ->
                onUpdateTag(tag.id, name, color)
                showEditDialog = false
            }
        )
    }

    ScopedItemsListScreen(
        title = tag?.let { "#${it.name}" } ?: stringResource(R.string.tag_default_title),
        subtitle = pluralStringResource(R.plurals.tagged_items_count, items.size, items.size),
        accentDotColor = tag?.let { parseHexColor(it.color) },
        items = items,
        allCollections = allCollections,
        allTags = allTags,
        currentCollectionId = null,
        onBack = onBack,
        onEditScopeClick = if (tag != null) ({ showEditDialog = true }) else null,
        onItemClick = onItemClick,
        onCreateCollection = onCreateCollection,
        onCreateTagInline = onCreateTagInline,
        onBulkAddTags = onBulkAddTags,
        onBulkRemoveTags = onBulkRemoveTags,
        onBulkAssignCollection = onBulkAssignCollection,
        onBulkSetPinned = onBulkSetPinned,
        onBulkDelete = onBulkDelete
    )
}

@Composable
private fun ScopedItemsListScreen(
    title: String,
    subtitle: String,
    accentDotColor: Color?,
    items: List<VaultItemWithDetails>,
    allCollections: List<CollectionEntity>,
    allTags: List<TagEntity>,
    currentCollectionId: Long?,
    onBack: () -> Unit,
    onEditScopeClick: (() -> Unit)?,
    onItemClick: (VaultItemWithDetails) -> Unit,
    onCreateCollection: (String, String) -> Unit,
    onCreateTagInline: (String, (TagEntity) -> Unit) -> Unit,
    onBulkAddTags: (Set<Long>, Set<Long>) -> Unit,
    onBulkRemoveTags: (Set<Long>, Set<Long>) -> Unit,
    onBulkAssignCollection: (Set<Long>, Long?, String?) -> Unit,
    onBulkSetPinned: (Set<Long>, Boolean) -> Unit,
    onBulkDelete: (Set<Long>) -> Unit
) {
    var isOrganizeMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var activeTypeFilter by rememberSaveable { mutableStateOf(UnsortedFilter.ALL) }
    var showBulkTagsSheet by remember { mutableStateOf(false) }
    var showBulkCollectionSheet by remember { mutableStateOf(false) }
    var showBulkDeleteDialog by remember { mutableStateOf(false) }

    val visibleItems = remember(items, activeTypeFilter) {
        VaultTaxonomyHelper.filterScopedItems(items, activeTypeFilter)
    }

    LaunchedEffect(items) {
        val validIds = items.map { it.item.id }.toSet()
        selectedIds = selectedIds.intersect(validIds)
        if (items.isEmpty()) {
            isOrganizeMode = false
            activeTypeFilter = UnsortedFilter.ALL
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
            currentCollectionId = currentCollectionId,
            onDismiss = { showBulkCollectionSheet = false },
            onSelectCollection = { chosen ->
                onBulkAssignCollection(selectedIds, chosen?.id, chosen?.name)
                selectedIds = emptySet()
                isOrganizeMode = false
            },
            onCreateCollection = onCreateCollection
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
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val columns = if (maxWidth >= 720.dp) 3 else 2

        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = {
                            if (isOrganizeMode) {
                                isOrganizeMode = false
                                selectedIds = emptySet()
                            } else {
                                onBack()
                            }
                        },
                        modifier = Modifier.testTag("scoped_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (isOrganizeMode) {
                        Text(
                            text = stringResource(R.string.unsorted_selected_count, selectedIds.size),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() }
                        )
                    } else {
                        if (accentDotColor != null) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(accentDotColor)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() }
                        )
                    }
                }

                if (isOrganizeMode) {
                    val visibleIds = remember(visibleItems) { visibleItems.map { it.item.id }.toSet() }
                    val allVisibleSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedIds }
                    TextButton(
                        onClick = {
                            selectedIds = if (allVisibleSelected) {
                                selectedIds - visibleIds
                            } else {
                                selectedIds + visibleIds
                            }
                        },
                        enabled = visibleItems.isNotEmpty(),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(if (allVisibleSelected) R.string.action_clear else R.string.action_select_all))
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (items.isNotEmpty()) {
                            IconButton(
                                onClick = { isOrganizeMode = true },
                                modifier = Modifier.testTag("scoped_organize_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Checklist,
                                    contentDescription = stringResource(R.string.action_organize),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        if (onEditScopeClick != null) {
                            IconButton(
                                onClick = onEditScopeClick,
                                modifier = Modifier.testTag("scoped_edit_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = stringResource(R.string.action_edit),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(columns),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = if (isOrganizeMode) 112.dp else 32.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalItemSpacing = 12.dp,
                modifier = Modifier.weight(1f)
            ) {
                if (subtitle.isNotBlank()) {
                    item(span = StaggeredGridItemSpan.FullLine, key = "scope_subtitle") {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                }

                if (items.size > 1 || activeTypeFilter != UnsortedFilter.ALL) {
                    item(span = StaggeredGridItemSpan.FullLine, key = "scope_type_filter") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scoped_type_filter_row")
                        ) {
                            lazyRowItems(
                                items = UnsortedFilter.entries,
                                key = { it.key }
                            ) { filter ->
                                val labelRes = when (filter) {
                                    UnsortedFilter.ALL -> R.string.unsorted_filter_all
                                    UnsortedFilter.LINKS -> R.string.unsorted_filter_links
                                    UnsortedFilter.IMAGES -> R.string.unsorted_filter_images
                                    UnsortedFilter.TEXT -> R.string.unsorted_filter_text
                                }
                                FilterChip(
                                    selected = activeTypeFilter == filter,
                                    onClick = { activeTypeFilter = filter },
                                    label = {
                                        Text(
                                            text = stringResource(labelRes),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("scoped_filter_${filter.key.lowercase()}")
                                )
                            }
                        }
                    }
                }

                if (items.isEmpty()) {
                    item(span = StaggeredGridItemSpan.FullLine, key = "scope_empty") {
                        EmptyStateCard(
                            icon = Icons.Outlined.Folder,
                            iconTint = MaterialTheme.colorScheme.secondary,
                            title = stringResource(R.string.scoped_empty_title),
                            body = stringResource(R.string.scoped_empty_body),
                            modifier = Modifier.padding(top = 20.dp)
                        )
                    }
                } else if (visibleItems.isEmpty()) {
                    item(span = StaggeredGridItemSpan.FullLine, key = "scope_filtered_empty") {
                        EmptyStateCard(
                            icon = Icons.Outlined.Search,
                            iconTint = MaterialTheme.colorScheme.secondary,
                            title = stringResource(R.string.scoped_filtered_empty_title),
                            body = stringResource(R.string.scoped_filtered_empty_body),
                            ctaLabel = stringResource(R.string.scoped_show_all_cta),
                            onCtaClick = { activeTypeFilter = UnsortedFilter.ALL },
                            ctaTestTag = "scoped_filter_reset_button",
                            ctaIcon = Icons.Filled.Close,
                            modifier = Modifier.padding(top = 20.dp)
                        )
                    }
                } else {
                    items(
                        items = visibleItems,
                        key = { "scoped_${it.item.id}" },
                        contentType = { it.item.type }
                    ) { item ->
                        val isSelected = item.item.id in selectedIds
                        VaultItemCard(
                            itemWithDetails = item,
                            selectionMode = isOrganizeMode,
                            isSelected = isSelected,
                            showTypeIndicator = true,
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
        }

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
                onTogglePinClick = { onBulkSetPinned(selectedIds, !allSelectedPinned) },
                onDeleteClick = { showBulkDeleteDialog = true }
            )
        }
    }
}
