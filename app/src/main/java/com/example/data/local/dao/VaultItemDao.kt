package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.local.entity.ItemTagCrossRef
import com.example.data.local.entity.VaultItemEntity
import com.example.data.local.entity.VaultItemWithDetails
import kotlinx.coroutines.flow.Flow

@Dao
interface VaultItemDao {

    @Transaction
    @Query(
        """
        SELECT * FROM vault_items
        ORDER BY isPinned DESC, createdAt DESC
        """
    )
    fun observeAllItemsWithDetails(): Flow<List<VaultItemWithDetails>>

    @Transaction
    @Query(
        """
        SELECT * FROM vault_items
        WHERE isPinned = 1
        ORDER BY updatedAt DESC, createdAt DESC
        """
    )
    fun observePinnedItems(): Flow<List<VaultItemWithDetails>>

    @Transaction
    @Query(
        """
        SELECT * FROM vault_items
        WHERE isPinned = 0
        ORDER BY createdAt DESC
        """
    )
    fun observeRecentUnpinnedItems(): Flow<List<VaultItemWithDetails>>

    @Transaction
    @Query(
        """
        SELECT * FROM vault_items
        WHERE isOrganized = 0
        ORDER BY createdAt DESC
        """
    )
    fun observeUnsortedItems(): Flow<List<VaultItemWithDetails>>

    @Transaction
    @Query(
        """
        SELECT * FROM vault_items
        WHERE primaryCollectionId = :collectionId
        ORDER BY isPinned DESC, createdAt DESC
        """
    )
    fun observeItemsByCollection(collectionId: Long): Flow<List<VaultItemWithDetails>>

    @Transaction
    @Query(
        """
        SELECT v.* FROM vault_items v
        INNER JOIN item_tag_cross_ref ref ON ref.itemId = v.id
        WHERE ref.tagId = :tagId
        ORDER BY v.isPinned DESC, v.createdAt DESC
        """
    )
    fun observeItemsByTag(tagId: Long): Flow<List<VaultItemWithDetails>>

    @Query("SELECT COUNT(*) FROM vault_items WHERE isOrganized = 0")
    fun observeUnsortedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM vault_items")
    fun observeTotalCount(): Flow<Int>

    @Transaction
    @Query("SELECT * FROM vault_items WHERE id = :itemId")
    fun observeItemById(itemId: Long): Flow<VaultItemWithDetails?>

    @Transaction
    @Query("SELECT * FROM vault_items WHERE id IN (:itemIds)")
    suspend fun getItemsWithDetailsByIds(itemIds: List<Long>): List<VaultItemWithDetails>

    @Query("SELECT * FROM vault_items WHERE id = :itemId")
    suspend fun getItemById(itemId: Long): VaultItemEntity?

    /**
     * Indexed structural pre-filter for Search (status/type, optional collection, optional tag).
     * Text matching, multi-word AND scoring, URL/host equivalence, and relevance sorting
     * execute offline in [com.example.domain.util.VaultSearchEngine] on indexed records.
     */
    @Transaction
    @Query(
        """
        SELECT * FROM vault_items v
        WHERE (
            :filterKey = 'ALL'
            OR (:filterKey = 'UNSORTED' AND v.isOrganized = 0)
            OR (:filterKey = 'LINKS' AND v.type = 'LINK')
            OR (:filterKey = 'IMAGES' AND v.type = 'IMAGE')
            OR (:filterKey = 'TEXT' AND v.type = 'TEXT')
            OR (:filterKey = 'PINNED' AND v.isPinned = 1)
        )
        AND (:collectionId IS NULL OR v.primaryCollectionId = :collectionId)
        AND (
            :tagId IS NULL
            OR EXISTS (
                SELECT 1 FROM item_tag_cross_ref ref
                WHERE ref.itemId = v.id AND ref.tagId = :tagId
            )
        )
        ORDER BY v.isPinned DESC, v.updatedAt DESC, v.createdAt DESC, v.id DESC
        """
    )
    fun observeItemsForSearchFilter(
        filterKey: String,
        collectionId: Long?,
        tagId: Long?
    ): Flow<List<VaultItemWithDetails>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: VaultItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<VaultItemEntity>): List<Long>

    @Update
    suspend fun updateItem(item: VaultItemEntity)

    @Query("UPDATE vault_items SET isPinned = :isPinned, updatedAt = :updatedAt WHERE id = :itemId")
    suspend fun updatePinState(itemId: Long, isPinned: Boolean, updatedAt: Long)

    @Query("UPDATE vault_items SET isPinned = :isPinned, updatedAt = :updatedAt WHERE id IN (:itemIds)")
    suspend fun updatePinStateForIds(itemIds: List<Long>, isPinned: Boolean, updatedAt: Long)

    @Query(
        """
        UPDATE vault_items
        SET primaryCollectionId = :collectionId,
            isOrganized = CASE WHEN :markOrganized = 1 THEN 1 ELSE isOrganized END,
            updatedAt = :updatedAt
        WHERE id IN (:itemIds)
        """
    )
    suspend fun updateCollectionForIds(
        itemIds: List<Long>,
        collectionId: Long?,
        markOrganized: Boolean,
        updatedAt: Long
    )

    @Query(
        """
        UPDATE vault_items
        SET isOrganized = :isOrganized,
            updatedAt = :updatedAt
        WHERE id IN (:itemIds)
        """
    )
    suspend fun updateOrganizedStateForIds(itemIds: List<Long>, isOrganized: Boolean, updatedAt: Long)

    @Query("SELECT * FROM vault_items ORDER BY id ASC")
    suspend fun getAllItemsOnce(): List<VaultItemEntity>

    @Query("SELECT * FROM item_tag_cross_ref ORDER BY itemId ASC, tagId ASC")
    suspend fun getAllCrossRefsOnce(): List<ItemTagCrossRef>

    @Query("DELETE FROM item_tag_cross_ref")
    suspend fun deleteAllCrossRefs()

    @Query("DELETE FROM vault_items")
    suspend fun deleteAllItems()

    @Query("DELETE FROM vault_items WHERE id = :itemId")
    suspend fun deleteItemById(itemId: Long)

    @Query("DELETE FROM vault_items WHERE id IN (:itemIds)")
    suspend fun deleteItemsByIds(itemIds: List<Long>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCrossRefs(crossRefs: List<ItemTagCrossRef>)

    @Query("DELETE FROM item_tag_cross_ref WHERE itemId = :itemId")
    suspend fun deleteCrossRefsForItem(itemId: Long)

    @Query("DELETE FROM item_tag_cross_ref WHERE itemId = :itemId AND tagId = :tagId")
    suspend fun deleteCrossRef(itemId: Long, tagId: Long)

    @Query("DELETE FROM item_tag_cross_ref WHERE itemId IN (:itemIds) AND tagId IN (:tagIds)")
    suspend fun deleteCrossRefsForItemsAndTags(itemIds: List<Long>, tagIds: List<Long>)

    @Transaction
    suspend fun insertItemWithTags(item: VaultItemEntity, tagIds: List<Long>): Long {
        val insertedId = insertItem(item)
        if (tagIds.isNotEmpty()) {
            insertCrossRefs(tagIds.distinct().map { tagId -> ItemTagCrossRef(insertedId, tagId) })
        }
        return insertedId
    }

    @Transaction
    suspend fun insertItemsWithTags(items: List<VaultItemEntity>, tagIds: List<Long>): List<Long> {
        val insertedIds = insertItems(items)
        if (tagIds.isNotEmpty()) {
            val distinctTags = tagIds.distinct()
            val refs = insertedIds.flatMap { itemId ->
                distinctTags.map { tagId -> ItemTagCrossRef(itemId, tagId) }
            }
            insertCrossRefs(refs)
        }
        return insertedIds
    }

    @Transaction
    suspend fun replaceItemTags(itemId: Long, tagIds: List<Long>) {
        deleteCrossRefsForItem(itemId)
        if (tagIds.isNotEmpty()) {
            insertCrossRefs(tagIds.distinct().map { tagId -> ItemTagCrossRef(itemId, tagId) })
        }
    }

    @Transaction
    suspend fun bulkAddTags(itemIds: List<Long>, tagIds: List<Long>, updatedAt: Long) {
        if (itemIds.isEmpty() || tagIds.isEmpty()) return
        val refs = itemIds.distinct().flatMap { itemId ->
            tagIds.distinct().map { tagId -> ItemTagCrossRef(itemId, tagId) }
        }
        insertCrossRefs(refs)
        updateOrganizedStateForIds(itemIds.distinct(), isOrganized = true, updatedAt = updatedAt)
    }

    @Transaction
    suspend fun bulkRemoveTags(itemIds: List<Long>, tagIds: List<Long>) {
        if (itemIds.isEmpty() || tagIds.isEmpty()) return
        deleteCrossRefsForItemsAndTags(itemIds.distinct(), tagIds.distinct())
    }

    @Query("SELECT id FROM collections")
    suspend fun getAllCollectionIdsOnce(): List<Long>

    @Query("SELECT id FROM tags")
    suspend fun getAllTagIdsOnce(): List<Long>

    @Transaction
    suspend fun restoreDeletedItems(items: List<VaultItemWithDetails>) {
        if (items.isEmpty()) return
        val existingCollectionIds = getAllCollectionIdsOnce().toHashSet()
        val existingTagIds = getAllTagIdsOnce().toHashSet()

        items.forEach { snapshot ->
            val sanitizedCollectionId = snapshot.item.primaryCollectionId
                ?.takeIf { it in existingCollectionIds }
            insertItem(snapshot.item.copy(primaryCollectionId = sanitizedCollectionId))

            val validTagRefs = snapshot.tags
                .filter { tag -> tag.id in existingTagIds }
                .map { tag -> ItemTagCrossRef(snapshot.item.id, tag.id) }
            if (validTagRefs.isNotEmpty()) {
                insertCrossRefs(validTagRefs)
            }
        }
    }
}
