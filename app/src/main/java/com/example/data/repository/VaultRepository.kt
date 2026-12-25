package com.example.data.repository

import android.net.Uri
import com.example.data.local.dao.CollectionDao
import com.example.data.local.dao.TagDao
import com.example.data.local.dao.VaultItemDao
import com.example.data.local.entity.CollectionEntity
import com.example.data.local.entity.CollectionWithCount
import com.example.data.local.entity.ItemTagCrossRef
import com.example.data.local.entity.TagEntity
import com.example.data.local.entity.TagWithCount
import com.example.data.local.entity.VaultItemEntity
import com.example.data.local.entity.VaultItemType
import com.example.data.local.entity.VaultItemWithDetails
import com.example.data.storage.LocalStorageStats
import com.example.data.storage.MediaStorageManager
import com.example.domain.util.IndexedVaultItem
import com.example.domain.util.UrlDetector
import com.example.domain.util.VaultSearchEngine
import com.example.domain.util.VaultTaxonomyHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

enum class SearchFilter(val key: String, val label: String) {
    ALL("ALL", "All"),
    UNSORTED("UNSORTED", "Unsorted"),
    LINKS("LINKS", "Links"),
    IMAGES("IMAGES", "Images"),
    TEXT("TEXT", "Text"),
    PINNED("PINNED", "Pinned")
}

data class CaptureItemDraft(
    val rawText: String = "",
    val title: String = "",
    val caption: String = "",
    val imageUris: List<Uri> = emptyList(),
    val primaryCollectionId: Long? = null,
    val tagIds: List<Long> = emptyList(),
    val isPinned: Boolean = false,
    val markOrganizedIfDetailsPresent: Boolean = false
)

sealed interface SaveResult {
    data class Success(val savedCount: Int, val primaryType: VaultItemType) : SaveResult
    data class Error(val message: String) : SaveResult
}

class VaultRepository(
    private val vaultItemDao: VaultItemDao,
    private val collectionDao: CollectionDao,
    private val tagDao: TagDao,
    private val mediaStorageManager: MediaStorageManager
) {
    val pinnedItems: Flow<List<VaultItemWithDetails>> = vaultItemDao.observePinnedItems()
    val recentUnpinnedItems: Flow<List<VaultItemWithDetails>> = vaultItemDao.observeRecentUnpinnedItems()
    val unsortedItems: Flow<List<VaultItemWithDetails>> = vaultItemDao.observeUnsortedItems()
    val unsortedCount: Flow<Int> = vaultItemDao.observeUnsortedCount()
    val totalItemCount: Flow<Int> = vaultItemDao.observeTotalCount()
    val allCollections: Flow<List<CollectionEntity>> = collectionDao.observeAllCollections()
    val collectionsWithCount: Flow<List<CollectionWithCount>> = collectionDao.observeCollectionsWithCount()
    val collectionCount: Flow<Int> = collectionDao.observeCollectionCount()
    val allTags: Flow<List<TagEntity>> = tagDao.observeAllTags()
    val tagsWithCount: Flow<List<TagWithCount>> = tagDao.observeTagsWithCount()

    fun observeItemById(itemId: Long): Flow<VaultItemWithDetails?> =
        vaultItemDao.observeItemById(itemId)

    fun observeCollectionById(collectionId: Long): Flow<CollectionEntity?> =
        collectionDao.observeCollectionById(collectionId)

    fun observeItemsByCollection(collectionId: Long): Flow<List<VaultItemWithDetails>> =
        vaultItemDao.observeItemsByCollection(collectionId)

    fun observeTagById(tagId: Long): Flow<TagEntity?> =
        tagDao.observeTagById(tagId)

    fun observeItemsByTag(tagId: Long): Flow<List<VaultItemWithDetails>> =
        vaultItemDao.observeItemsByTag(tagId)

    fun observeIndexedSearchPool(
        filter: SearchFilter,
        collectionId: Long? = null,
        tagId: Long? = null
    ): Flow<List<IndexedVaultItem>> =
        vaultItemDao.observeItemsForSearchFilter(
            filterKey = filter.key,
            collectionId = collectionId,
            tagId = tagId
        )
            .distinctUntilChanged()
            .map { items -> items.map(VaultSearchEngine::indexItem) }
            .flowOn(Dispatchers.Default)

    fun searchAndFilterItems(
        query: String,
        filter: SearchFilter,
        collectionId: Long? = null,
        tagId: Long? = null
    ): Flow<List<VaultItemWithDetails>> =
        observeIndexedSearchPool(filter, collectionId, tagId)
            .map { indexed -> VaultSearchEngine.searchIndexed(indexed, query) }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)

    suspend fun seedDefaultCollectionsIfNeeded() = withContext(Dispatchers.IO) {
        if (collectionDao.getCollectionCountOnce() == 0) {
            collectionDao.insertCollectionsIgnore(DEFAULT_COLLECTIONS)
        }
    }

    suspend fun saveDraft(draft: CaptureItemDraft): SaveResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val hasDetails = draft.primaryCollectionId != null || draft.tagIds.isNotEmpty()
        val isOrganized = draft.markOrganizedIfDetailsPresent && hasDetails

        if (draft.imageUris.isNotEmpty()) {
            val copiedPaths = mutableListOf<String>()
            for (uri in draft.imageUris) {
                val copied = mediaStorageManager.copyImageToVault(uri)
                copied.onSuccess { path -> copiedPaths.add(path) }
            }
            if (copiedPaths.isEmpty()) {
                return@withContext SaveResult.Error("Could not save selected image to private storage.")
            }

            val trimmedTitle = draft.title.trim()
            val trimmedContent = draft.rawText.trim()
            val trimmedCaption = draft.caption.trim()

            val entities = copiedPaths.mapIndexed { index, path ->
                val itemTimestamp = now + index
                VaultItemEntity(
                    type = VaultItemType.IMAGE,
                    title = trimmedTitle,
                    content = trimmedContent,
                    imagePath = path,
                    caption = trimmedCaption,
                    primaryCollectionId = draft.primaryCollectionId,
                    isPinned = draft.isPinned,
                    isOrganized = isOrganized,
                    createdAt = itemTimestamp,
                    updatedAt = itemTimestamp
                )
            }
            vaultItemDao.insertItemsWithTags(entities, draft.tagIds)
            return@withContext SaveResult.Success(entities.size, VaultItemType.IMAGE)
        }

        val trimmedInput = draft.rawText.trim()
        val trimmedTitle = draft.title.trim()
        val trimmedCaption = draft.caption.trim()

        if (trimmedInput.isEmpty() && trimmedTitle.isEmpty()) {
            return@withContext SaveResult.Error("Add a link, note, or image before saving.")
        }

        val detectedLink = UrlDetector.extractFirstLink(trimmedInput)
        val itemEntity = if (detectedLink != null) {
            val resolvedTitle = trimmedTitle.ifBlank {
                UrlDetector.deriveReadableTitle(detectedLink.normalizedUrl)
            }
            val resolvedCaption = when {
                trimmedCaption.isNotBlank() && detectedLink.surroundingText.isNotBlank() ->
                    "$trimmedCaption\n\n${detectedLink.surroundingText}"
                trimmedCaption.isNotBlank() -> trimmedCaption
                detectedLink.surroundingText.isNotBlank() -> detectedLink.surroundingText
                else -> ""
            }
            VaultItemEntity(
                type = VaultItemType.LINK,
                title = resolvedTitle,
                content = detectedLink.url,
                imagePath = null,
                caption = resolvedCaption,
                primaryCollectionId = draft.primaryCollectionId,
                isPinned = draft.isPinned,
                isOrganized = isOrganized,
                createdAt = now,
                updatedAt = now
            )
        } else {
            VaultItemEntity(
                type = VaultItemType.TEXT,
                title = trimmedTitle,
                content = draft.rawText.trimEnd().ifBlank { trimmedTitle },
                imagePath = null,
                caption = trimmedCaption,
                primaryCollectionId = draft.primaryCollectionId,
                isPinned = draft.isPinned,
                isOrganized = isOrganized,
                createdAt = now,
                updatedAt = now
            )
        }

        vaultItemDao.insertItemWithTags(itemEntity, draft.tagIds)
        SaveResult.Success(1, itemEntity.type)
    }

    suspend fun ingestSharedText(rawText: String, subject: String?): SaveResult {
        val cleanText = rawText.trim()
        val cleanSubject = subject?.trim().orEmpty()
        if (cleanText.isEmpty() && cleanSubject.isEmpty()) {
            return SaveResult.Error("Shared content was empty.")
        }
        return saveDraft(
            CaptureItemDraft(
                rawText = cleanText.ifBlank { cleanSubject },
                title = if (cleanSubject != cleanText) cleanSubject else "",
                markOrganizedIfDetailsPresent = false
            )
        )
    }

    suspend fun ingestSharedImages(uris: List<Uri>, captionText: String? = null): SaveResult {
        if (uris.isEmpty()) {
            return SaveResult.Error("No images found in share request.")
        }
        return saveDraft(
            CaptureItemDraft(
                imageUris = uris,
                caption = captionText?.trim().orEmpty(),
                markOrganizedIfDetailsPresent = false
            )
        )
    }

    suspend fun updateItemDetails(
        itemId: Long,
        title: String,
        content: String,
        caption: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val existing = vaultItemDao.getItemById(itemId)
                ?: throw IllegalStateException("Item no longer exists")
            val updated = existing.copy(
                title = title.trim(),
                content = if (existing.type == VaultItemType.TEXT) content else content.trim(),
                caption = caption.trim(),
                updatedAt = System.currentTimeMillis()
            )
            vaultItemDao.updateItem(updated)
        }
    }

    suspend fun setItemCollection(
        itemId: Long,
        collectionId: Long?,
        markOrganized: Boolean = collectionId != null
    ) = withContext(Dispatchers.IO) {
        vaultItemDao.updateCollectionForIds(
            itemIds = listOf(itemId),
            collectionId = collectionId,
            markOrganized = markOrganized,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun setItemTags(
        itemId: Long,
        tagIds: List<Long>,
        markOrganizedIfNonEmpty: Boolean = true
    ) = withContext(Dispatchers.IO) {
        vaultItemDao.replaceItemTags(itemId, tagIds)
        if (markOrganizedIfNonEmpty && tagIds.isNotEmpty()) {
            vaultItemDao.updateOrganizedStateForIds(
                itemIds = listOf(itemId),
                isOrganized = true,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    suspend fun addTagToItem(itemId: Long, tagId: Long) = withContext(Dispatchers.IO) {
        vaultItemDao.insertCrossRefs(listOf(ItemTagCrossRef(itemId = itemId, tagId = tagId)))
        vaultItemDao.updateOrganizedStateForIds(
            itemIds = listOf(itemId),
            isOrganized = true,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun removeTagFromItem(itemId: Long, tagId: Long) = withContext(Dispatchers.IO) {
        vaultItemDao.deleteCrossRef(itemId = itemId, tagId = tagId)
    }

    suspend fun triageOrganizeItem(
        itemId: Long,
        collectionId: Long?,
        tagIds: List<Long>,
        isPinned: Boolean? = null
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        vaultItemDao.updateCollectionForIds(
            itemIds = listOf(itemId),
            collectionId = collectionId,
            markOrganized = true,
            updatedAt = now
        )
        vaultItemDao.replaceItemTags(itemId, tagIds)
        if (isPinned != null) {
            vaultItemDao.updatePinState(
                itemId = itemId,
                isPinned = isPinned,
                updatedAt = now
            )
        }
        vaultItemDao.updateOrganizedStateForIds(
            itemIds = listOf(itemId),
            isOrganized = true,
            updatedAt = now
        )
    }

    suspend fun togglePin(itemId: Long, currentlyPinned: Boolean) = withContext(Dispatchers.IO) {
        vaultItemDao.updatePinState(
            itemId = itemId,
            isPinned = !currentlyPinned,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun bulkSetPinned(itemIds: List<Long>, isPinned: Boolean) = withContext(Dispatchers.IO) {
        if (itemIds.isEmpty()) return@withContext
        vaultItemDao.updatePinStateForIds(
            itemIds = itemIds.distinct(),
            isPinned = isPinned,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun bulkMarkOrganized(itemIds: List<Long>) = withContext(Dispatchers.IO) {
        if (itemIds.isEmpty()) return@withContext
        vaultItemDao.updateOrganizedStateForIds(
            itemIds = itemIds.distinct(),
            isOrganized = true,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun bulkAssignCollection(
        itemIds: List<Long>,
        collectionId: Long?,
        markOrganized: Boolean = collectionId != null
    ) = withContext(Dispatchers.IO) {
        if (itemIds.isEmpty()) return@withContext
        vaultItemDao.updateCollectionForIds(
            itemIds = itemIds.distinct(),
            collectionId = collectionId,
            markOrganized = markOrganized,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun bulkAddTags(itemIds: List<Long>, tagIds: List<Long>) = withContext(Dispatchers.IO) {
        vaultItemDao.bulkAddTags(
            itemIds = itemIds,
            tagIds = tagIds,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun bulkRemoveTags(itemIds: List<Long>, tagIds: List<Long>) = withContext(Dispatchers.IO) {
        vaultItemDao.bulkRemoveTags(itemIds = itemIds, tagIds = tagIds)
    }

    /**
     * Deletes rows from Room while returning snapshots so Undo can restore both DB records
     * and tag links before underlying image files are purged from internal storage.
     */
    suspend fun softDeleteItemsForUndo(itemIds: List<Long>): List<VaultItemWithDetails> =
        withContext(Dispatchers.IO) {
            val distinctIds = itemIds.distinct()
            if (distinctIds.isEmpty()) return@withContext emptyList()
            val snapshots = vaultItemDao.getItemsWithDetailsByIds(distinctIds)
            if (snapshots.isNotEmpty()) {
                vaultItemDao.deleteItemsByIds(distinctIds)
            }
            snapshots
        }

    suspend fun restoreDeletedItems(snapshots: List<VaultItemWithDetails>) =
        withContext(Dispatchers.IO) {
            if (snapshots.isNotEmpty()) {
                vaultItemDao.restoreDeletedItems(snapshots)
            }
        }

    suspend fun purgeDeletedMediaFiles(snapshots: List<VaultItemWithDetails>) =
        withContext(Dispatchers.IO) {
            snapshots.forEach { snapshot ->
                mediaStorageManager.deleteImageFile(snapshot.item.imagePath)
            }
        }

    suspend fun createCollection(name: String, description: String = ""): Result<Long> =
        withContext(Dispatchers.IO) {
            val trimmedName = VaultTaxonomyHelper.normalizeCollectionName(name)
            if (trimmedName.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Collection name cannot be empty"))
            }
            val existing = collectionDao.getCollectionByName(trimmedName)
                ?: VaultTaxonomyHelper.findDuplicateCollection(trimmedName, collectionDao.getAllCollectionsOnce())
            if (existing != null) {
                return@withContext Result.failure(IllegalArgumentException("A collection named \"$trimmedName\" already exists"))
            }
            runCatching {
                collectionDao.insertCollection(
                    CollectionEntity(
                        name = trimmedName,
                        description = description.trim()
                    )
                )
            }
        }

    suspend fun updateCollection(
        collectionId: Long,
        name: String,
        description: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val trimmedName = VaultTaxonomyHelper.normalizeCollectionName(name)
        if (trimmedName.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Collection name cannot be empty"))
        }
        val conflict = collectionDao.getCollectionByName(trimmedName)
            ?.takeIf { it.id != collectionId }
            ?: VaultTaxonomyHelper.findDuplicateCollection(
                trimmedName,
                collectionDao.getAllCollectionsOnce(),
                excludingId = collectionId
            )
        if (conflict != null) {
            return@withContext Result.failure(IllegalArgumentException("A collection named \"$trimmedName\" already exists"))
        }
        runCatching {
            collectionDao.updateCollection(
                CollectionEntity(
                    id = collectionId,
                    name = trimmedName,
                    description = description.trim()
                )
            )
        }
    }

    suspend fun deleteCollection(collectionId: Long) = withContext(Dispatchers.IO) {
        collectionDao.deleteCollectionById(collectionId)
    }

    suspend fun getOrCreateTag(name: String, color: String = ""): Result<TagEntity> =
        withContext(Dispatchers.IO) {
            val trimmed = VaultTaxonomyHelper.normalizeTagName(name)
            if (trimmed.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Tag name cannot be empty"))
            }
            val existing = tagDao.getTagByName(trimmed)
                ?: VaultTaxonomyHelper.findDuplicateTag(trimmed, tagDao.getAllTagsOnce())
            if (existing != null) {
                return@withContext Result.success(existing)
            }
            runCatching {
                val chosenColor = color.ifBlank {
                    DEFAULT_TAG_COLORS[trimmed.hashCode().and(Int.MAX_VALUE) % DEFAULT_TAG_COLORS.size]
                }
                val id = tagDao.insertTag(TagEntity(name = trimmed, color = chosenColor))
                if (id > 0L) {
                    TagEntity(id = id, name = trimmed, color = chosenColor)
                } else {
                    tagDao.getTagByName(trimmed)
                        ?: VaultTaxonomyHelper.findDuplicateTag(trimmed, tagDao.getAllTagsOnce())
                        ?: throw IllegalStateException("Failed to create tag")
                }
            }
        }

    suspend fun createTag(name: String, color: String): Result<TagEntity> =
        withContext(Dispatchers.IO) {
            val trimmed = VaultTaxonomyHelper.normalizeTagName(name)
            if (trimmed.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Tag name cannot be empty"))
            }
            val existing = tagDao.getTagByName(trimmed)
                ?: VaultTaxonomyHelper.findDuplicateTag(trimmed, tagDao.getAllTagsOnce())
            if (existing != null) {
                return@withContext Result.failure(IllegalArgumentException("Tag \"#$trimmed\" already exists"))
            }
            getOrCreateTag(trimmed, color)
        }

    suspend fun updateTag(tagId: Long, name: String, color: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val trimmed = VaultTaxonomyHelper.normalizeTagName(name)
            if (trimmed.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Tag name cannot be empty"))
            }
            val conflict = tagDao.getTagByName(trimmed)
                ?.takeIf { it.id != tagId }
                ?: VaultTaxonomyHelper.findDuplicateTag(
                    trimmed,
                    tagDao.getAllTagsOnce(),
                    excludingId = tagId
                )
            if (conflict != null) {
                return@withContext Result.failure(IllegalArgumentException("Tag \"#$trimmed\" already exists"))
            }
            runCatching {
                tagDao.updateTag(
                    TagEntity(
                        id = tagId,
                        name = trimmed,
                        color = color.ifBlank { DEFAULT_TAG_COLORS.first() }
                    )
                )
            }
        }

    suspend fun deleteTag(tagId: Long) = withContext(Dispatchers.IO) {
        tagDao.deleteTagById(tagId)
    }

    suspend fun saveImageToDeviceGallery(imagePath: String?, title: String): Result<String> =
        mediaStorageManager.saveImageToDeviceGallery(imagePath, title)

    fun getShareableImageUri(imagePath: String?): Pair<Uri, String>? =
        mediaStorageManager.getShareableImageUri(imagePath)

    suspend fun getStorageStats(): LocalStorageStats = mediaStorageManager.calculateStorageStats()

    companion object {
        val DEFAULT_TAG_COLORS = listOf(
            "#D6B88C",
            "#8EA89B",
            "#C98A7A",
            "#8C9DB5",
            "#B39CB8",
            "#A8A27E"
        )

        val DEFAULT_COLLECTIONS = listOf(
            CollectionEntity(
                name = "Study",
                description = "Articles, papers, courses, and learning notes"
            ),
            CollectionEntity(
                name = "Personal",
                description = "Everyday thoughts, reminders, and keepsakes"
            ),
            CollectionEntity(
                name = "Projects",
                description = "Specs, inspirations, and active work references"
            ),
            CollectionEntity(
                name = "Important",
                description = "High-priority records to keep close at hand"
            ),
            CollectionEntity(
                name = "References",
                description = "Guides, visual moodboards, and reusable resources"
            ),
            CollectionEntity(
                name = "Technology",
                description = "Engineering tools, docs, and tech reading"
            )
        )
    }
}
