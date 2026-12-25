package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.entity.CollectionEntity
import com.example.data.local.entity.CollectionWithCount
import com.example.data.local.entity.TagEntity
import com.example.data.local.entity.TagWithCount
import com.example.data.repository.VaultRepository
import com.example.domain.util.TaxonomySortOrder
import com.example.domain.util.VaultTaxonomyHelper
import com.example.ui.components.AccessibleColorSwatchSelector
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.VaultScreenHeader
import com.example.ui.util.parseHexColor

@Composable
fun CollectionsScreen(
    collections: List<CollectionWithCount>,
    tags: List<TagWithCount>,
    onOpenCollection: (Long) -> Unit,
    onCreateCollection: (String, String) -> Unit,
    onUpdateCollection: (Long, String, String) -> Unit,
    onDeleteCollection: (Long) -> Unit,
    onOpenTag: (Long) -> Unit,
    onCreateTag: (String, String) -> Unit,
    onUpdateTag: (Long, String, String) -> Unit,
    onDeleteTag: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSegment by rememberSaveable { mutableIntStateOf(0) } // 0 = Collections, 1 = Tags
    var filterQuery by rememberSaveable { mutableStateOf("") }
    var sortOrder by rememberSaveable { mutableStateOf(TaxonomySortOrder.NAME_ASC) }

    var showCreateCollectionDialog by remember { mutableStateOf(false) }
    var editingCollection by remember { mutableStateOf<CollectionEntity?>(null) }
    var deletingCollection by remember { mutableStateOf<CollectionEntity?>(null) }

    var showCreateTagDialog by remember { mutableStateOf(false) }
    var editingTag by remember { mutableStateOf<TagEntity?>(null) }
    var deletingTag by remember { mutableStateOf<TagEntity?>(null) }
    val openCollectionActionLabel = stringResource(R.string.cd_open_collection)
    val openTagActionLabel = stringResource(R.string.cd_open_tag)
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val allCollectionEntities = remember(collections) { collections.map { it.collection } }
    val allTagEntities = remember(tags) { tags.map { it.tag } }
    val visibleCollections = remember(collections, filterQuery, sortOrder) {
        VaultTaxonomyHelper.filterAndSortCollections(collections, filterQuery, sortOrder)
    }
    val visibleTags = remember(tags, filterQuery, sortOrder) {
        VaultTaxonomyHelper.filterAndSortTags(tags, filterQuery, sortOrder)
    }

    if (showCreateCollectionDialog) {
        CollectionEditorDialog(
            title = stringResource(R.string.collections_new),
            confirmLabel = stringResource(R.string.collections_create),
            existingCollections = allCollectionEntities,
            onDismiss = { showCreateCollectionDialog = false },
            onConfirm = { name, desc ->
                onCreateCollection(name, desc)
                showCreateCollectionDialog = false
            }
        )
    }

    editingCollection?.let { target ->
        CollectionEditorDialog(
            title = stringResource(R.string.collections_edit),
            confirmLabel = stringResource(R.string.action_save),
            initialName = target.name,
            initialDescription = target.description,
            existingCollections = allCollectionEntities,
            editingCollectionId = target.id,
            onDismiss = { editingCollection = null },
            onConfirm = { name, desc ->
                onUpdateCollection(target.id, name, desc)
                editingCollection = null
            }
        )
    }

    deletingCollection?.let { target ->
        ConfirmDestructiveDialog(
            title = stringResource(R.string.delete_collection_confirm_title),
            body = stringResource(R.string.delete_collection_confirm_body),
            onDismiss = { deletingCollection = null },
            onConfirm = {
                onDeleteCollection(target.id)
                deletingCollection = null
            }
        )
    }

    if (showCreateTagDialog) {
        TagEditorDialog(
            title = stringResource(R.string.tags_new),
            confirmLabel = stringResource(R.string.collections_create),
            existingTags = allTagEntities,
            onDismiss = { showCreateTagDialog = false },
            onConfirm = { name, color ->
                onCreateTag(name, color)
                showCreateTagDialog = false
            }
        )
    }

    editingTag?.let { target ->
        TagEditorDialog(
            title = stringResource(R.string.tags_edit),
            confirmLabel = stringResource(R.string.action_save),
            initialName = target.name,
            initialColor = target.color,
            existingTags = allTagEntities,
            editingTagId = target.id,
            onDismiss = { editingTag = null },
            onConfirm = { name, color ->
                onUpdateTag(target.id, name, color)
                editingTag = null
            }
        )
    }

    deletingTag?.let { target ->
        ConfirmDestructiveDialog(
            title = stringResource(R.string.delete_tag_confirm_title),
            body = stringResource(R.string.delete_tag_confirm_body),
            onDismiss = { deletingTag = null },
            onConfirm = {
                onDeleteTag(target.id)
                deletingTag = null
            }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = 104.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("collections_list")
    ) {
        item(key = "collections_header") {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                VaultScreenHeader(
                    title = stringResource(R.string.collections_title),
                    subtitle = stringResource(R.string.collections_subtitle),
                    trailingContent = {
                        Surface(
                            onClick = {
                                if (selectedSegment == 0) {
                                    showCreateCollectionDialog = true
                                } else {
                                    showCreateTagDialog = true
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag(if (selectedSegment == 0) "collections_new_button" else "tags_new_button")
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
                                    text = stringResource(R.string.capture_new_collection),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                )

                // Segmented switcher: Collections vs Tags
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                        .padding(4.dp)
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SegmentTabButton(
                        label = "${stringResource(R.string.collections_title)} (${collections.size})",
                        selected = selectedSegment == 0,
                        onClick = { selectedSegment = 0 },
                        testTag = "segment_collections_tab",
                        modifier = Modifier.weight(1f)
                    )
                    SegmentTabButton(
                        label = "${stringResource(R.string.tags_tab_label)} (${tags.size})",
                        selected = selectedSegment == 1,
                        onClick = { selectedSegment = 1 },
                        testTag = "segment_tags_tab",
                        modifier = Modifier.weight(1f)
                    )
                }

                val currentSegmentHasItems = if (selectedSegment == 0) collections.isNotEmpty() else tags.isNotEmpty()
                if (currentSegmentHasItems || filterQuery.isNotBlank()) {
                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = stringResource(
                                    if (selectedSegment == 0) {
                                        R.string.collections_filter_placeholder
                                    } else {
                                        R.string.tags_filter_placeholder
                                    }
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = if (filterQuery.isNotEmpty()) {
                            {
                                IconButton(
                                    onClick = { filterQuery = "" },
                                    modifier = Modifier.testTag("taxonomy_filter_clear_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.cd_clear_filter),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                            }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("taxonomy_filter_input")
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item(key = "sort_name") {
                            FilterChip(
                                selected = sortOrder == TaxonomySortOrder.NAME_ASC,
                                onClick = { sortOrder = TaxonomySortOrder.NAME_ASC },
                                label = {
                                    Text(
                                        text = stringResource(R.string.taxonomy_sort_name),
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
                                    .testTag("taxonomy_sort_name_chip")
                            )
                        }
                        item(key = "sort_most_items") {
                            FilterChip(
                                selected = sortOrder == TaxonomySortOrder.MOST_ITEMS,
                                onClick = { sortOrder = TaxonomySortOrder.MOST_ITEMS },
                                label = {
                                    Text(
                                        text = stringResource(R.string.taxonomy_sort_most_items),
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
                                    .testTag("taxonomy_sort_most_items_chip")
                            )
                        }
                    }
                }
            }
        }

        if (selectedSegment == 0) {
            if (collections.isEmpty()) {
                item(key = "collections_empty") {
                    EmptyStateCard(
                        icon = Icons.Outlined.Folder,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        title = stringResource(R.string.collections_empty_title),
                        body = stringResource(R.string.collections_empty_body),
                        ctaLabel = stringResource(R.string.collections_new),
                        onCtaClick = { showCreateCollectionDialog = true },
                        ctaTestTag = "collections_empty_create_button",
                        modifier = Modifier.padding(top = 18.dp)
                    )
                }
            } else if (visibleCollections.isEmpty()) {
                item(key = "collections_filter_empty") {
                    EmptyStateCard(
                        icon = Icons.Outlined.Search,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        title = stringResource(R.string.taxonomy_filter_empty_title),
                        body = stringResource(R.string.taxonomy_filter_empty_body),
                        ctaLabel = stringResource(R.string.taxonomy_clear_filter),
                        onCtaClick = { filterQuery = "" },
                        ctaTestTag = "collections_filter_clear_cta",
                        ctaIcon = Icons.Filled.Close,
                        modifier = Modifier.padding(top = 18.dp)
                    )
                }
            } else {
                items(
                    items = visibleCollections,
                    key = { "collection_${it.collection.id}" },
                    contentType = { "collection" }
                ) { entry ->
                    Surface(
                        onClick = { onOpenCollection(entry.collection.id) },
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics {
                                onClick(label = openCollectionActionLabel, action = null)
                            }
                            .testTag("collection_card_${entry.collection.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = entry.collection.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (entry.collection.description.isNotBlank()) {
                                    Text(
                                        text = entry.collection.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = pluralStringResource(
                                        R.plurals.saved_items_count,
                                        entry.itemCount,
                                        entry.itemCount
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { editingCollection = entry.collection },
                                    modifier = Modifier.testTag("edit_collection_${entry.collection.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = stringResource(
                                            R.string.cd_edit_collection,
                                            entry.collection.name
                                        ),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { deletingCollection = entry.collection },
                                    modifier = Modifier.testTag("delete_collection_${entry.collection.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = stringResource(
                                            R.string.cd_delete_collection,
                                            entry.collection.name
                                        ),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (tags.isEmpty()) {
                item(key = "tags_empty") {
                    EmptyStateCard(
                        icon = Icons.AutoMirrored.Outlined.Label,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        title = stringResource(R.string.tags_empty_title),
                        body = stringResource(R.string.tags_empty_body),
                        ctaLabel = stringResource(R.string.tags_new),
                        onCtaClick = { showCreateTagDialog = true },
                        ctaTestTag = "tags_empty_create_button",
                        modifier = Modifier.padding(top = 18.dp)
                    )
                }
            } else if (visibleTags.isEmpty()) {
                item(key = "tags_filter_empty") {
                    EmptyStateCard(
                        icon = Icons.Outlined.Search,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        title = stringResource(R.string.taxonomy_filter_empty_title),
                        body = stringResource(R.string.taxonomy_filter_empty_body),
                        ctaLabel = stringResource(R.string.taxonomy_clear_filter),
                        onCtaClick = { filterQuery = "" },
                        ctaTestTag = "tags_filter_clear_cta",
                        ctaIcon = Icons.Filled.Close,
                        modifier = Modifier.padding(top = 18.dp)
                    )
                }
            } else {
                items(
                    items = visibleTags,
                    key = { "tag_${it.tag.id}" },
                    contentType = { "tag" }
                ) { entry ->
                    val accentColor = parseHexColor(entry.tag.color, MaterialTheme.colorScheme.primary)
                    Surface(
                        onClick = { onOpenTag(entry.tag.id) },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics {
                                onClick(label = openTagActionLabel, action = null)
                            }
                            .testTag("tag_card_${entry.tag.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(accentColor.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(11.dp)
                                        .clip(CircleShape)
                                        .background(accentColor)
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "#${entry.tag.name}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = pluralStringResource(
                                        R.plurals.items_count,
                                        entry.itemCount,
                                        entry.itemCount
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { editingTag = entry.tag },
                                    modifier = Modifier.testTag("edit_tag_${entry.tag.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = stringResource(
                                            R.string.cd_edit_tag,
                                            entry.tag.name
                                        ),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { deletingTag = entry.tag },
                                    modifier = Modifier.testTag("delete_tag_${entry.tag.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = stringResource(
                                            R.string.cd_delete_tag,
                                            entry.tag.name
                                        ),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SegmentTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            androidx.compose.ui.graphics.Color.Transparent
        },
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .selectable(
                selected = selected,
                role = Role.Tab,
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2,
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CollectionEditorDialog(
    title: String,
    confirmLabel: String,
    initialName: String = "",
    initialDescription: String = "",
    existingCollections: List<CollectionEntity> = emptyList(),
    editingCollectionId: Long? = null,
    onDismiss: () -> Unit,
    onConfirm: (name: String, description: String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var description by remember { mutableStateOf(initialDescription) }
    val normalizedName = remember(name) { VaultTaxonomyHelper.normalizeCollectionName(name) }
    val duplicateConflict = remember(normalizedName, existingCollections, editingCollectionId) {
        VaultTaxonomyHelper.findDuplicateCollection(
            candidateName = normalizedName,
            existing = existingCollections,
            excludingId = editingCollectionId
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.collections_name_label)) },
                    singleLine = true,
                    isError = duplicateConflict != null,
                    supportingText = duplicateConflict?.let { conflict ->
                        {
                            Text(
                                text = stringResource(R.string.collection_duplicate_error, conflict.name),
                                modifier = Modifier.testTag("collection_editor_error_text")
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("collection_editor_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.collections_desc_label)) },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("collection_editor_desc_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(normalizedName, description.trim()) },
                enabled = normalizedName.isNotEmpty() && duplicateConflict == null,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("collection_editor_confirm_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.collections_cancel))
            }
        }
    )
}

@Composable
fun TagEditorDialog(
    title: String,
    confirmLabel: String,
    initialName: String = "",
    initialColor: String = VaultRepository.DEFAULT_TAG_COLORS.first(),
    existingTags: List<TagEntity> = emptyList(),
    editingTagId: Long? = null,
    onDismiss: () -> Unit,
    onConfirm: (name: String, color: String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var selectedColor by remember { mutableStateOf(initialColor) }
    val normalizedName = remember(name) { VaultTaxonomyHelper.normalizeTagName(name) }
    val duplicateConflict = remember(normalizedName, existingTags, editingTagId) {
        VaultTaxonomyHelper.findDuplicateTag(
            candidateName = normalizedName,
            existing = existingTags,
            excludingId = editingTagId
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.tags_name_label)) },
                    prefix = { Text("#") },
                    singleLine = true,
                    isError = duplicateConflict != null,
                    supportingText = duplicateConflict?.let { conflict ->
                        {
                            Text(
                                text = stringResource(R.string.tag_duplicate_error, conflict.name),
                                modifier = Modifier.testTag("tag_editor_error_text")
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tag_editor_name_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.tags_color_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AccessibleColorSwatchSelector(
                        colors = VaultRepository.DEFAULT_TAG_COLORS,
                        selectedColorHex = selectedColor,
                        onColorSelected = { selectedColor = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(normalizedName, selectedColor) },
                enabled = normalizedName.isNotEmpty() && duplicateConflict == null,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("tag_editor_confirm_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.collections_cancel))
            }
        }
    )
}
