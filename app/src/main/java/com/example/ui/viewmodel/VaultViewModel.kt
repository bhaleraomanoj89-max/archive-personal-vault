package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.VaultToastEvent
import com.example.data.backup.BackupExportResult
import com.example.data.backup.BackupInspectionResult
import com.example.data.backup.BackupRestoreResult
import com.example.data.backup.ValidatedBackupArchive
import com.example.data.backup.VaultBackupManager
import com.example.data.local.entity.CollectionEntity
import com.example.data.local.entity.CollectionWithCount
import com.example.data.local.entity.TagEntity
import com.example.data.local.entity.TagWithCount
import com.example.data.local.entity.VaultItemType
import com.example.data.local.entity.VaultItemWithDetails
import com.example.data.repository.CaptureItemDraft
import com.example.data.repository.SaveResult
import com.example.data.repository.SearchFilter
import com.example.data.repository.VaultRepository
import com.example.data.storage.LocalStorageStats
import com.example.domain.util.DetectedLink
import com.example.domain.util.IndexedVaultItem
import com.example.domain.util.UrlDetector
import com.example.domain.util.VaultDashboardHelpers
import com.example.domain.util.VaultSearchEngine
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

@Immutable
data class HomeUiState(
    val pinnedItems: List<VaultItemWithDetails> = emptyList(),
    val recentItems: List<VaultItemWithDetails> = emptyList(),
    val topCollections: List<CollectionWithCount> = emptyList(),
    val unsortedCount: Int = 0,
    val collectionCount: Int = 0,
    val linkCount: Int = 0,
    val imageCount: Int = 0,
    val textCount: Int = 0,
    val totalItemCount: Int = 0,
    val isLoaded: Boolean = false
)

@Immutable
data class SettingsUiState(
    val totalItemCount: Int = 0,
    val unsortedCount: Int = 0,
    val collectionCount: Int = 0,
    val tagCount: Int = 0,
    val storageStats: LocalStorageStats = LocalStorageStats()
)

@Immutable
data class QuickCaptureUiState(
    val isVisible: Boolean = false,
    val rawText: String = "",
    val title: String = "",
    val caption: String = "",
    val selectedImageUris: List<Uri> = emptyList(),
    val detectedLink: DetectedLink? = null,
    val showDetailsSection: Boolean = false,
    val selectedCollectionId: Long? = null,
    val selectedTagIds: Set<Long> = emptySet(),
    val isPinned: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null
) {
    val canSave: Boolean
        get() = !isSaving && (rawText.isNotBlank() || title.isNotBlank() || selectedImageUris.isNotEmpty())
}

private data class PendingUndoDeletion(
    val batchId: Long,
    val items: List<VaultItemWithDetails>
)

sealed interface BackupUiState {
    data object Idle : BackupUiState
    data object Exporting : BackupUiState
    data object Validating : BackupUiState
    data class AwaitingRestoreConfirmation(val archive: ValidatedBackupArchive) : BackupUiState
    data object Restoring : BackupUiState
    data class Error(val title: String, val message: String) : BackupUiState
}

@Immutable
data class SearchUiState(
    val query: String = "",
    val activeFilter: SearchFilter = SearchFilter.ALL,
    val selectedCollectionId: Long? = null,
    val selectedTagId: Long? = null,
    val results: List<VaultItemWithDetails> = emptyList(),
    val isSearching: Boolean = false
) {
    val hasActiveFilters: Boolean
        get() = activeFilter != SearchFilter.ALL || selectedCollectionId != null || selectedTagId != null
}

private data class SearchFilterCriteria(
    val filter: SearchFilter = SearchFilter.ALL,
    val collectionId: Long? = null,
    val tagId: Long? = null
)

private data class SearchOutcome(
    val criteria: SearchFilterCriteria = SearchFilterCriteria(),
    val normalizedQuery: String = "",
    val results: List<VaultItemWithDetails> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class VaultViewModel(
    private val repository: VaultRepository,
    private val backupManager: VaultBackupManager,
    private val appContainer: AppContainer
) : ViewModel() {

    val toastEvents: Flow<VaultToastEvent> = appContainer.toastEvents

    private val undoBatchCounter = AtomicLong(1L)
    private var pendingUndoDeletion: PendingUndoDeletion? = null

    val homeUiState: StateFlow<HomeUiState> = combine(
        repository.pinnedItems,
        repository.recentUnpinnedItems,
        repository.collectionsWithCount,
        repository.unsortedCount,
        repository.totalItemCount
    ) { pinned, recent, collections, unsorted, total ->
        val breakdown = VaultDashboardHelpers.computeTypeBreakdown(pinned, recent)
        val topCollections = VaultDashboardHelpers.selectTopActiveCollections(collections)
        HomeUiState(
            pinnedItems = pinned,
            recentItems = recent,
            topCollections = topCollections,
            unsortedCount = unsorted,
            collectionCount = collections.size,
            linkCount = breakdown.linkCount,
            imageCount = breakdown.imageCount,
            textCount = breakdown.textCount,
            totalItemCount = total,
            isLoaded = true
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    val unsortedCount: StateFlow<Int> = repository.unsortedCount
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0
        )

    val unsortedItems: StateFlow<List<VaultItemWithDetails>> = repository.unsortedItems
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val collectionsWithCount: StateFlow<List<CollectionWithCount>> = repository.collectionsWithCount
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val allCollections: StateFlow<List<CollectionEntity>> = repository.allCollections
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val allTags: StateFlow<List<TagEntity>> = repository.allTags
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val tagsWithCount: StateFlow<List<TagWithCount>> = repository.tagsWithCount
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    // Reactive Search + Filter state
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchFilter = MutableStateFlow(SearchFilter.ALL)
    val searchFilter: StateFlow<SearchFilter> = _searchFilter.asStateFlow()

    private val _searchCollectionId = MutableStateFlow<Long?>(null)
    private val _searchTagId = MutableStateFlow<Long?>(null)

    private val _searchCriteriaFlow: Flow<SearchFilterCriteria> = combine(
        _searchFilter,
        _searchCollectionId,
        _searchTagId
    ) { filter, collectionId, tagId ->
        SearchFilterCriteria(
            filter = filter,
            collectionId = collectionId,
            tagId = tagId
        )
    }.distinctUntilChanged()

    private val _indexedSearchPool: Flow<Pair<SearchFilterCriteria, List<IndexedVaultItem>>> =
        _searchCriteriaFlow.flatMapLatest { criteria ->
            repository.observeIndexedSearchPool(
                filter = criteria.filter,
                collectionId = criteria.collectionId,
                tagId = criteria.tagId
            ).map { pool -> criteria to pool }
        }

    private val _debouncedNormalizedQuery: Flow<String> = _searchQuery
        .map { VaultSearchEngine.normalizeQuery(it) }
        .distinctUntilChanged()
        .debounce { query -> if (query.isEmpty()) 0L else 160L }

    private val _searchOutcome: StateFlow<SearchOutcome> = combine(
        _indexedSearchPool,
        _debouncedNormalizedQuery
    ) { (criteria, pool), normalizedQuery ->
        Triple(criteria, pool, normalizedQuery)
    }.mapLatest { (criteria, pool, normalizedQuery) ->
        val matched = withContext(Dispatchers.Default) {
            VaultSearchEngine.searchIndexed(pool, normalizedQuery)
        }
        SearchOutcome(
            criteria = criteria,
            normalizedQuery = normalizedQuery,
            results = matched
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SearchOutcome()
    )

    val searchUiState: StateFlow<SearchUiState> = combine(
        _searchQuery,
        _searchCriteriaFlow,
        _searchOutcome
    ) { rawQuery, criteria, outcome ->
        val normalizedInput = VaultSearchEngine.normalizeQuery(rawQuery)
        val pendingQueryWork = normalizedInput.isNotEmpty() &&
            (normalizedInput != outcome.normalizedQuery || criteria != outcome.criteria)
        SearchUiState(
            query = rawQuery,
            activeFilter = criteria.filter,
            selectedCollectionId = criteria.collectionId,
            selectedTagId = criteria.tagId,
            results = outcome.results,
            isSearching = pendingQueryWork
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SearchUiState()
    )

    val searchResults: StateFlow<List<VaultItemWithDetails>> = _searchOutcome
        .map { it.results }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _backupUiState = MutableStateFlow<BackupUiState>(BackupUiState.Idle)
    val backupUiState: StateFlow<BackupUiState> = _backupUiState.asStateFlow()

    private val _storageStats = MutableStateFlow(LocalStorageStats())
    private var storageStatsDirty = true

    val settingsUiState: StateFlow<SettingsUiState> = combine(
        repository.totalItemCount,
        repository.unsortedCount,
        repository.collectionCount,
        repository.allTags,
        _storageStats
    ) { total, unsorted, collections, tags, stats ->
        SettingsUiState(
            totalItemCount = total,
            unsortedCount = unsorted,
            collectionCount = collections,
            tagCount = tags.size,
            storageStats = stats
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState()
    )

    private val _captureState = MutableStateFlow(QuickCaptureUiState())
    val captureState: StateFlow<QuickCaptureUiState> = _captureState.asStateFlow()

    fun refreshStorageStats() {
        storageStatsDirty = false
        viewModelScope.launch {
            _storageStats.value = repository.getStorageStats()
        }
    }

    fun refreshStorageStatsIfNeeded() {
        if (storageStatsDirty) {
            refreshStorageStats()
        }
    }

    fun notify(message: String, isError: Boolean = false) {
        appContainer.emitToast(message, isError = isError)
    }

    // Reactive detail / scoped queries
    fun observeItem(itemId: Long): Flow<VaultItemWithDetails?> = repository.observeItemById(itemId)

    fun observeCollection(collectionId: Long): Flow<CollectionEntity?> =
        repository.observeCollectionById(collectionId)

    fun observeItemsByCollection(collectionId: Long): Flow<List<VaultItemWithDetails>> =
        repository.observeItemsByCollection(collectionId)

    fun observeTag(tagId: Long): Flow<TagEntity?> = repository.observeTagById(tagId)

    fun observeItemsByTag(tagId: Long): Flow<List<VaultItemWithDetails>> =
        repository.observeItemsByTag(tagId)

    // Search & filters
    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateSearchFilter(filter: SearchFilter) {
        _searchFilter.value = filter
    }

    fun updateSearchCollectionFilter(collectionId: Long?) {
        _searchCollectionId.value = collectionId
    }

    fun updateSearchTagFilter(tagId: Long?) {
        _searchTagId.value = tagId
    }

    fun clearAllSearchFilters() {
        _searchQuery.value = ""
        _searchFilter.value = SearchFilter.ALL
        _searchCollectionId.value = null
        _searchTagId.value = null
    }

    // Single item management
    fun togglePin(item: VaultItemWithDetails) {
        viewModelScope.launch {
            val wasPinned = item.item.isPinned
            repository.togglePin(item.item.id, wasPinned)
            appContainer.emitToast(if (wasPinned) "Removed from Pinned" else "Pinned to Home")
        }
    }

    fun updateItemDetails(
        itemId: Long,
        title: String,
        content: String,
        caption: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.updateItemDetails(itemId, title, content, caption)
                .onSuccess {
                    appContainer.emitToast("Changes saved")
                    onComplete()
                }
                .onFailure { err ->
                    appContainer.emitToast(err.message ?: "Unable to save changes", isError = true)
                }
        }
    }

    fun assignCollectionToItem(itemId: Long, collectionId: Long?, collectionName: String? = null) {
        viewModelScope.launch {
            repository.setItemCollection(itemId, collectionId, markOrganized = collectionId != null)
            val msg = if (collectionId == null) {
                "Removed from collection"
            } else {
                "Moved to ${collectionName ?: "collection"}"
            }
            appContainer.emitToast(msg)
        }
    }

    fun toggleTagOnItem(item: VaultItemWithDetails, tagId: Long) {
        viewModelScope.launch {
            val currentlyAssigned = item.tags.any { it.id == tagId }
            if (currentlyAssigned) {
                repository.removeTagFromItem(item.item.id, tagId)
            } else {
                repository.addTagToItem(item.item.id, tagId)
            }
        }
    }

    fun addNewTagAndAssignToItem(itemId: Long, tagName: String) {
        val clean = tagName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.getOrCreateTag(clean)
                .onSuccess { tag ->
                    repository.addTagToItem(itemId, tag.id)
                }
                .onFailure { err ->
                    appContainer.emitToast(err.message ?: "Could not add tag", isError = true)
                }
        }
    }

    // Triage Mode
    fun completeTriageItem(
        itemId: Long,
        collectionId: Long?,
        tagIds: List<Long>,
        isPinned: Boolean? = null,
        onCompleted: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.triageOrganizeItem(
                itemId = itemId,
                collectionId = collectionId,
                tagIds = tagIds,
                isPinned = isPinned
            )
            onCompleted()
        }
    }

    // Bulk Organize Mode operations
    fun bulkMarkOrganized(itemIds: Set<Long>) {
        if (itemIds.isEmpty()) return
        viewModelScope.launch {
            repository.bulkMarkOrganized(itemIds.toList())
            val countLabel = if (itemIds.size == 1) "1 item" else "${itemIds.size} items"
            appContainer.emitToast("Marked $countLabel organized")
        }
    }
    fun bulkAddTags(itemIds: Set<Long>, tagIds: Set<Long>) {
        if (itemIds.isEmpty() || tagIds.isEmpty()) return
        viewModelScope.launch {
            repository.bulkAddTags(itemIds.toList(), tagIds.toList())
            val tagLabel = if (tagIds.size == 1) "1 tag" else "${tagIds.size} tags"
            val itemLabel = if (itemIds.size == 1) "1 item" else "${itemIds.size} items"
            appContainer.emitToast("Added $tagLabel to $itemLabel")
        }
    }

    fun bulkRemoveTags(itemIds: Set<Long>, tagIds: Set<Long>) {
        if (itemIds.isEmpty() || tagIds.isEmpty()) return
        viewModelScope.launch {
            repository.bulkRemoveTags(itemIds.toList(), tagIds.toList())
            val tagLabel = if (tagIds.size == 1) "1 tag" else "${tagIds.size} tags"
            val itemLabel = if (itemIds.size == 1) "1 item" else "${itemIds.size} items"
            appContainer.emitToast("Removed $tagLabel from $itemLabel")
        }
    }

    fun bulkAssignCollection(itemIds: Set<Long>, collectionId: Long?, collectionName: String?) {
        if (itemIds.isEmpty()) return
        viewModelScope.launch {
            repository.bulkAssignCollection(
                itemIds = itemIds.toList(),
                collectionId = collectionId,
                markOrganized = collectionId != null
            )
            val countLabel = if (itemIds.size == 1) "1 item" else "${itemIds.size} items"
            val msg = if (collectionId == null) {
                "Cleared collection for $countLabel"
            } else {
                "Moved $countLabel to ${collectionName ?: "collection"}"
            }
            appContainer.emitToast(msg)
        }
    }

    fun bulkSetPinned(itemIds: Set<Long>, pin: Boolean) {
        if (itemIds.isEmpty()) return
        viewModelScope.launch {
            repository.bulkSetPinned(itemIds.toList(), pin)
            val countLabel = if (itemIds.size == 1) "1 item" else "${itemIds.size} items"
            appContainer.emitToast(if (pin) "Pinned $countLabel" else "Unpinned $countLabel")
        }
    }

    // Undo-capable Deletion (single or bulk)
    fun deleteItemWithUndo(itemId: Long) {
        deleteItemsWithUndo(listOf(itemId))
    }

    fun deleteItemsWithUndo(itemIds: Collection<Long>) {
        val ids = itemIds.distinct()
        if (ids.isEmpty()) return

        viewModelScope.launch {
            // Purge any previously expired undo batch before replacing it
            pendingUndoDeletion?.let { stale ->
                repository.purgeDeletedMediaFiles(stale.items)
            }
            pendingUndoDeletion = null

            val deletedSnapshots = repository.softDeleteItemsForUndo(ids)
            if (deletedSnapshots.isEmpty()) return@launch
            storageStatsDirty = true

            val batchId = undoBatchCounter.incrementAndGet()
            pendingUndoDeletion = PendingUndoDeletion(batchId = batchId, items = deletedSnapshots)

            val label = if (deletedSnapshots.size == 1) {
                "Deleted 1 item"
            } else {
                "Deleted ${deletedSnapshots.size} items"
            }
            appContainer.emitToast(
                message = label,
                actionLabel = "Undo",
                undoBatchId = batchId
            )
        }
    }

    fun undoDelete(batchId: Long) {
        val pending = pendingUndoDeletion ?: return
        if (pending.batchId != batchId) return
        pendingUndoDeletion = null

        viewModelScope.launch {
            repository.restoreDeletedItems(pending.items)
            refreshStorageStats()
            val label = if (pending.items.size == 1) {
                "Restored 1 item"
            } else {
                "Restored ${pending.items.size} items"
            }
            appContainer.emitToast(label)
        }
    }

    fun finalizeExpiredDelete(batchId: Long) {
        val pending = pendingUndoDeletion ?: return
        if (pending.batchId != batchId) return
        pendingUndoDeletion = null

        viewModelScope.launch {
            repository.purgeDeletedMediaFiles(pending.items)
            refreshStorageStats()
        }
    }

    // Image export & sharing
    fun saveImageToDevice(imagePath: String?, title: String) {
        viewModelScope.launch {
            repository.saveImageToDeviceGallery(imagePath, title)
                .onSuccess {
                    appContainer.emitToast("Saved to Pictures/Archive")
                }
                .onFailure { err ->
                    appContainer.emitToast(err.message ?: "Could not save image", isError = true)
                }
        }
    }

    fun getShareableImageUri(imagePath: String?): Pair<Uri, String>? =
        repository.getShareableImageUri(imagePath)

    // Collections CRUD
    fun createCollection(
        name: String,
        description: String,
        selectInCapture: Boolean = false,
        onCreated: (Long) -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.createCollection(name, description)
                .onSuccess { newId ->
                    if (selectInCapture) {
                        _captureState.update { it.copy(selectedCollectionId = newId) }
                    }
                    onCreated(newId)
                    appContainer.emitToast("Collection \"${name.trim()}\" created")
                }
                .onFailure { err ->
                    appContainer.emitToast(err.message ?: "Could not create collection", isError = true)
                }
        }
    }

    fun updateCollection(collectionId: Long, name: String, description: String) {
        viewModelScope.launch {
            repository.updateCollection(collectionId, name, description)
                .onSuccess {
                    appContainer.emitToast("Collection updated")
                }
                .onFailure { err ->
                    appContainer.emitToast(err.message ?: "Could not update collection", isError = true)
                }
        }
    }

    fun deleteCollection(collectionId: Long) {
        viewModelScope.launch {
            repository.deleteCollection(collectionId)
            appContainer.emitToast("Collection deleted")
        }
    }

    // Tags CRUD
    fun createTag(name: String, color: String, onCreated: (TagEntity) -> Unit = {}) {
        viewModelScope.launch {
            repository.createTag(name, color)
                .onSuccess { tag ->
                    onCreated(tag)
                    appContainer.emitToast("Tag #${tag.name} created")
                }
                .onFailure { err ->
                    appContainer.emitToast(err.message ?: "Could not create tag", isError = true)
                }
        }
    }

    fun getOrCreateTag(name: String, onResolved: (TagEntity) -> Unit = {}) {
        viewModelScope.launch {
            repository.getOrCreateTag(name)
                .onSuccess(onResolved)
                .onFailure { err ->
                    appContainer.emitToast(err.message ?: "Could not add tag", isError = true)
                }
        }
    }

    fun updateTag(tagId: Long, name: String, color: String) {
        viewModelScope.launch {
            repository.updateTag(tagId, name, color)
                .onSuccess {
                    appContainer.emitToast("Tag updated")
                }
                .onFailure { err ->
                    appContainer.emitToast(err.message ?: "Could not update tag", isError = true)
                }
        }
    }

    fun deleteTag(tagId: Long) {
        viewModelScope.launch {
            repository.deleteTag(tagId)
            appContainer.emitToast("Tag deleted")
        }
    }

    // Quick Capture
    fun openQuickCapture() {
        _captureState.value = QuickCaptureUiState(isVisible = true)
    }

    fun dismissQuickCapture() {
        _captureState.value = QuickCaptureUiState(isVisible = false)
    }

    fun onCaptureTextChanged(newText: String) {
        val detected = UrlDetector.extractFirstLink(newText)
        _captureState.update {
            it.copy(
                rawText = newText,
                detectedLink = detected,
                errorMessage = null
            )
        }
    }

    fun onCaptureTitleChanged(newTitle: String) {
        _captureState.update { it.copy(title = newTitle, errorMessage = null) }
    }

    fun onCaptureCaptionChanged(newCaption: String) {
        _captureState.update { it.copy(caption = newCaption, errorMessage = null) }
    }

    fun onImagesPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _captureState.update { state ->
            val merged = (state.selectedImageUris + uris).distinct()
            state.copy(selectedImageUris = merged, errorMessage = null)
        }
    }

    fun onRemovePickedImage(uri: Uri) {
        _captureState.update { state ->
            state.copy(selectedImageUris = state.selectedImageUris.filterNot { it == uri })
        }
    }

    fun toggleCaptureDetailsSection() {
        _captureState.update { it.copy(showDetailsSection = !it.showDetailsSection) }
    }

    fun selectCaptureCollection(collectionId: Long?) {
        _captureState.update { state ->
            state.copy(
                selectedCollectionId = if (state.selectedCollectionId == collectionId) null else collectionId
            )
        }
    }

    fun toggleCaptureTag(tagId: Long) {
        _captureState.update { state ->
            val updated = if (tagId in state.selectedTagIds) {
                state.selectedTagIds - tagId
            } else {
                state.selectedTagIds + tagId
            }
            state.copy(selectedTagIds = updated)
        }
    }

    fun addInlineTag(tagName: String) {
        val clean = tagName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.getOrCreateTag(clean).onSuccess { tag ->
                _captureState.update { state ->
                    state.copy(selectedTagIds = state.selectedTagIds + tag.id)
                }
            }
        }
    }

    fun toggleCapturePinned() {
        _captureState.update { it.copy(isPinned = !it.isPinned) }
    }

    fun quickSaveToUnsorted() {
        saveCapture(includeDetails = false)
    }

    fun saveWithDetails() {
        saveCapture(includeDetails = true)
    }

    private fun saveCapture(includeDetails: Boolean) {
        val current = _captureState.value
        if (!current.canSave) return

        viewModelScope.launch {
            _captureState.update { it.copy(isSaving = true, errorMessage = null) }

            val draft = CaptureItemDraft(
                rawText = current.rawText,
                title = current.title,
                caption = current.caption,
                imageUris = current.selectedImageUris,
                primaryCollectionId = if (includeDetails) current.selectedCollectionId else null,
                tagIds = if (includeDetails) current.selectedTagIds.toList() else emptyList(),
                isPinned = if (includeDetails) current.isPinned else false,
                markOrganizedIfDetailsPresent = includeDetails
            )

            when (val result = repository.saveDraft(draft)) {
                is SaveResult.Success -> {
                    _captureState.value = QuickCaptureUiState(isVisible = false)
                    refreshStorageStats()
                    val destinationLabel = if (
                        includeDetails && (current.selectedCollectionId != null || current.selectedTagIds.isNotEmpty())
                    ) {
                        "Vault"
                    } else {
                        "Unsorted"
                    }
                    val message = when (result.primaryType) {
                        VaultItemType.IMAGE -> if (result.savedCount == 1) {
                            "Image saved to $destinationLabel"
                        } else {
                            "${result.savedCount} images saved to $destinationLabel"
                        }
                        VaultItemType.LINK -> "Link saved to $destinationLabel"
                        VaultItemType.TEXT -> "Note saved to $destinationLabel"
                    }
                    appContainer.emitToast(message)
                }

                is SaveResult.Error -> {
                    _captureState.update { it.copy(isSaving = false, errorMessage = result.message) }
                }
            }
        }
    }

    // Offline SAF Backup & Validated Replace-Restore
    fun suggestBackupFileName(): String = backupManager.suggestBackupFileName()

    fun dismissBackupDialog() {
        val current = _backupUiState.value
        if (current is BackupUiState.AwaitingRestoreConfirmation || current is BackupUiState.Error) {
            _backupUiState.value = BackupUiState.Idle
        }
    }

    fun exportBackupToUri(destinationUri: Uri) {
        if (_backupUiState.value !is BackupUiState.Idle) return
        viewModelScope.launch {
            _backupUiState.value = BackupUiState.Exporting
            when (val result = backupManager.exportVaultToZip(destinationUri)) {
                is BackupExportResult.Success -> {
                    _backupUiState.value = BackupUiState.Idle
                    val s = result.summary
                    val msg = buildString {
                        append("Backup exported: ${s.itemCount} ")
                        append(if (s.itemCount == 1) "item" else "items")
                        if (s.exportedImageCount > 0) {
                            append(", ${s.exportedImageCount} ")
                            append(if (s.exportedImageCount == 1) "image" else "images")
                        }
                        if (s.missingImageCount > 0) {
                            append(" (${s.missingImageCount} missing skipped)")
                        }
                    }
                    appContainer.emitToast(msg)
                }

                is BackupExportResult.Failure -> {
                    _backupUiState.value = BackupUiState.Error(
                        title = "Backup failed",
                        message = result.message
                    )
                }
            }
        }
    }

    fun inspectBackupForRestore(sourceUri: Uri) {
        if (_backupUiState.value !is BackupUiState.Idle) return
        viewModelScope.launch {
            _backupUiState.value = BackupUiState.Validating
            when (val inspection = backupManager.inspectBackupZip(sourceUri)) {
                is BackupInspectionResult.Valid -> {
                    _backupUiState.value = BackupUiState.AwaitingRestoreConfirmation(inspection.archive)
                }

                is BackupInspectionResult.Invalid -> {
                    _backupUiState.value = BackupUiState.Error(
                        title = "Invalid backup archive",
                        message = "${inspection.reason}\n\nYour existing vault was left untouched."
                    )
                }
            }
        }
    }

    fun confirmReplaceRestore() {
        val state = _backupUiState.value as? BackupUiState.AwaitingRestoreConfirmation ?: return
        viewModelScope.launch {
            _backupUiState.value = BackupUiState.Restoring
            // Clear any pending undo buffer since the entire vault is being replaced
            pendingUndoDeletion = null

            when (val result = backupManager.replaceVaultWithBackup(state.archive)) {
                is BackupRestoreResult.Success -> {
                    _backupUiState.value = BackupUiState.Idle
                    refreshStorageStats()
                    val s = result.summary
                    val msg = buildString {
                        append("Vault restored: ${s.restoredItems} ")
                        append(if (s.restoredItems == 1) "item" else "items")
                        if (s.restoredImages > 0) {
                            append(", ${s.restoredImages} ")
                            append(if (s.restoredImages == 1) "image" else "images")
                        }
                        if (s.missingImages > 0) {
                            append(" (${s.missingImages} missing from archive)")
                        }
                    }
                    appContainer.emitToast(msg)
                }

                is BackupRestoreResult.Failure -> {
                    _backupUiState.value = BackupUiState.Error(
                        title = "Restore failed",
                        message = result.message
                    )
                }
            }
        }
    }

    class Factory(private val appContainer: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return VaultViewModel(
                repository = appContainer.vaultRepository,
                backupManager = appContainer.vaultBackupManager,
                appContainer = appContainer
            ) as T
        }
    }
}
