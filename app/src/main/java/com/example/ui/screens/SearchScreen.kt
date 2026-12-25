package com.example.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.entity.CollectionEntity
import com.example.data.local.entity.TagEntity
import com.example.data.local.entity.VaultItemWithDetails
import com.example.data.repository.SearchFilter
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.VaultItemCard
import com.example.ui.components.VaultScreenHeader
import com.example.ui.util.parseHexColor
import com.example.ui.viewmodel.SearchUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    uiState: SearchUiState,
    collections: List<CollectionEntity>,
    tags: List<TagEntity>,
    onQueryChanged: (String) -> Unit,
    onFilterSelected: (SearchFilter) -> Unit,
    onCollectionFilterSelected: (Long?) -> Unit,
    onTagFilterSelected: (Long?) -> Unit,
    onClearFiltersOnly: () -> Unit,
    onClearAllFilters: () -> Unit,
    onItemClick: (VaultItemWithDetails) -> Unit,
    modifier: Modifier = Modifier
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    val selectedCollection = remember(uiState.selectedCollectionId, collections) {
        uiState.selectedCollectionId?.let { id -> collections.firstOrNull { it.id == id } }
    }
    val selectedTag = remember(uiState.selectedTagId, tags) {
        uiState.selectedTagId?.let { id -> tags.firstOrNull { it.id == id } }
    }

    val showCountBadge = uiState.query.isNotBlank() || uiState.hasActiveFilters
    val isBrowsingAllEmpty = uiState.query.isBlank() && !uiState.hasActiveFilters && uiState.results.isEmpty()

    var showCollectionMenu by remember { mutableStateOf(false) }
    var showTagMenu by remember { mutableStateOf(false) }

    val searchInputDescription = stringResource(R.string.cd_search_input)
    val searchingDescription = stringResource(R.string.cd_search_in_progress)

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
                bottom = 104.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalItemSpacing = 12.dp,
            modifier = Modifier
                .fillMaxSize()
                .testTag("search_results_grid")
        ) {
            item(span = StaggeredGridItemSpan.FullLine, key = "search_header") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(bottom = 2.dp)
                ) {
                    VaultScreenHeader(
                        title = stringResource(R.string.search_title),
                        trailingContent = if (showCountBadge) {
                            {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier
                                        .semantics {
                                            liveRegion = LiveRegionMode.Polite
                                        }
                                        .testTag("search_match_count_badge")
                                ) {
                                    Text(
                                        text = pluralStringResource(
                                            R.plurals.search_match_count,
                                            uiState.results.size,
                                            uiState.results.size
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        } else {
                            null
                        }
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            value = uiState.query,
                            onValueChange = onQueryChanged,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.search_placeholder),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            trailingIcon = {
                                if (uiState.query.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onQueryChanged("") },
                                        modifier = Modifier.testTag("search_clear_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = stringResource(R.string.cd_clear_search),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    keyboardController?.hide()
                                    focusManager.clearFocus()
                                }
                            ),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics {
                                    contentDescription = searchInputDescription
                                }
                                .testTag("search_query_input")
                        )

                        // Reserved 2dp progress track prevents staggered-grid jump while typing
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .padding(horizontal = 6.dp)
                        ) {
                            if (uiState.isSearching) {
                                LinearProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(1.dp))
                                        .semantics { contentDescription = searchingDescription }
                                        .testTag("search_loading_indicator")
                                )
                            }
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_filter_chips")
                    ) {
                        items(
                            items = SearchFilter.entries,
                            key = { it.key },
                            contentType = { "filter_chip" }
                        ) { filter ->
                            val selected = uiState.activeFilter == filter
                            FilterChip(
                                selected = selected,
                                onClick = { onFilterSelected(filter) },
                                label = {
                                    Text(
                                        text = stringResource(searchFilterLabelRes(filter)),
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
                                    .testTag("search_filter_${filter.key.lowercase()}")
                            )
                        }
                    }

                    if (collections.isNotEmpty() || tags.isNotEmpty() || uiState.hasActiveFilters) {
                        val collectionFilterCd = stringResource(R.string.cd_filter_by_collection)
                        val tagFilterCd = stringResource(R.string.cd_filter_by_tag)

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_secondary_filters")
                        ) {
                            if (collections.isNotEmpty()) {
                                Box {
                                    val isSelected = uiState.selectedCollectionId != null
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { showCollectionMenu = true },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.Folder,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        trailingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.ArrowDropDown,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = selectedCollection?.name
                                                    ?: stringResource(R.string.search_filter_collection_any),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = isSelected,
                                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                                            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .semantics { contentDescription = collectionFilterCd }
                                            .testTag("search_collection_filter_chip")
                                    )

                                    DropdownMenu(
                                        expanded = showCollectionMenu,
                                        onDismissRequest = { showCollectionMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.search_filter_all_collections)) },
                                            trailingIcon = if (uiState.selectedCollectionId == null) {
                                                {
                                                    Icon(
                                                        imageVector = Icons.Filled.Check,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            } else {
                                                null
                                            },
                                            onClick = {
                                                onCollectionFilterSelected(null)
                                                showCollectionMenu = false
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                        collections.forEach { collection ->
                                            val chosen = uiState.selectedCollectionId == collection.id
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = collection.name,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                },
                                                trailingIcon = if (chosen) {
                                                    {
                                                        Icon(
                                                            imageVector = Icons.Filled.Check,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                } else {
                                                    null
                                                },
                                                onClick = {
                                                    onCollectionFilterSelected(if (chosen) null else collection.id)
                                                    showCollectionMenu = false
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (tags.isNotEmpty()) {
                                Box {
                                    val isSelected = uiState.selectedTagId != null
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { showTagMenu = true },
                                        leadingIcon = {
                                            if (selectedTag != null) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            parseHexColor(
                                                                selectedTag.color,
                                                                MaterialTheme.colorScheme.primary
                                                            )
                                                        )
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Outlined.Sell,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        },
                                        trailingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.ArrowDropDown,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = selectedTag?.let { "#${it.name}" }
                                                    ?: stringResource(R.string.search_filter_tag_any),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = isSelected,
                                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                                            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .semantics { contentDescription = tagFilterCd }
                                            .testTag("search_tag_filter_chip")
                                    )

                                    DropdownMenu(
                                        expanded = showTagMenu,
                                        onDismissRequest = { showTagMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.search_filter_all_tags)) },
                                            trailingIcon = if (uiState.selectedTagId == null) {
                                                {
                                                    Icon(
                                                        imageVector = Icons.Filled.Check,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            } else {
                                                null
                                            },
                                            onClick = {
                                                onTagFilterSelected(null)
                                                showTagMenu = false
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                        tags.forEach { tag ->
                                            val chosen = uiState.selectedTagId == tag.id
                                            DropdownMenuItem(
                                                text = {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(8.dp)
                                                                .clip(CircleShape)
                                                                .background(
                                                                    parseHexColor(
                                                                        tag.color,
                                                                        MaterialTheme.colorScheme.primary
                                                                    )
                                                                )
                                                        )
                                                        Text(
                                                            text = "#${tag.name}",
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                },
                                                trailingIcon = if (chosen) {
                                                    {
                                                        Icon(
                                                            imageVector = Icons.Filled.Check,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                } else {
                                                    null
                                                },
                                                onClick = {
                                                    onTagFilterSelected(if (chosen) null else tag.id)
                                                    showTagMenu = false
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (uiState.hasActiveFilters) {
                                TextButton(
                                    onClick = onClearFiltersOnly,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("search_clear_filters_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.search_clear_filters),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isBrowsingAllEmpty) {
                item(span = StaggeredGridItemSpan.FullLine, key = "search_prompt") {
                    EmptyStateCard(
                        icon = Icons.Outlined.Search,
                        title = stringResource(R.string.search_empty_prompt_title),
                        body = stringResource(R.string.search_empty_prompt_body),
                        modifier = Modifier.padding(top = 20.dp)
                    )
                }
            } else if (uiState.results.isEmpty() && !uiState.isSearching) {
                item(span = StaggeredGridItemSpan.FullLine, key = "search_no_results") {
                    EmptyStateCard(
                        icon = Icons.Outlined.Search,
                        title = stringResource(R.string.search_no_results_title),
                        body = stringResource(
                            if (uiState.hasActiveFilters) {
                                R.string.search_no_results_filtered_body
                            } else {
                                R.string.search_no_results_body
                            }
                        ),
                        ctaLabel = if (uiState.query.isNotBlank() || uiState.hasActiveFilters) {
                            stringResource(R.string.search_clear_all_cta)
                        } else {
                            null
                        },
                        onCtaClick = if (uiState.query.isNotBlank() || uiState.hasActiveFilters) {
                            onClearAllFilters
                        } else {
                            null
                        },
                        ctaTestTag = "search_empty_clear_all_button",
                        ctaIcon = Icons.Filled.Close,
                        modifier = Modifier.padding(top = 20.dp)
                    )
                }
            } else {
                items(
                    items = uiState.results,
                    key = { "search_${it.item.id}" },
                    contentType = { it.item.type }
                ) { item ->
                    VaultItemCard(
                        itemWithDetails = item,
                        showTypeIndicator = true,
                        onClick = { onItemClick(item) }
                    )
                }
            }
        }
    }
}

@StringRes
private fun searchFilterLabelRes(filter: SearchFilter): Int = when (filter) {
    SearchFilter.ALL -> R.string.search_filter_all
    SearchFilter.UNSORTED -> R.string.search_filter_unsorted
    SearchFilter.LINKS -> R.string.search_filter_links
    SearchFilter.IMAGES -> R.string.search_filter_images
    SearchFilter.TEXT -> R.string.search_filter_text
    SearchFilter.PINNED -> R.string.search_filter_pinned
}
