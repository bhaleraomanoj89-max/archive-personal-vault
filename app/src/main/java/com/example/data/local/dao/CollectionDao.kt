package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.CollectionEntity
import com.example.data.local.entity.CollectionWithCount
import kotlinx.coroutines.flow.Flow

@Dao
interface CollectionDao {

    @Query("SELECT * FROM collections ORDER BY name COLLATE NOCASE ASC")
    fun observeAllCollections(): Flow<List<CollectionEntity>>

    @Query(
        """
        SELECT c.*, COUNT(v.id) AS itemCount
        FROM collections c
        LEFT JOIN vault_items v ON v.primaryCollectionId = c.id
        GROUP BY c.id
        ORDER BY c.name COLLATE NOCASE ASC
        """
    )
    fun observeCollectionsWithCount(): Flow<List<CollectionWithCount>>

    @Query("SELECT * FROM collections WHERE id = :collectionId LIMIT 1")
    fun observeCollectionById(collectionId: Long): Flow<CollectionEntity?>

    @Query("SELECT COUNT(*) FROM collections")
    fun observeCollectionCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM collections")
    suspend fun getCollectionCountOnce(): Int

    @Query("SELECT * FROM collections WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun getCollectionByName(name: String): CollectionEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCollection(collection: CollectionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCollectionsIgnore(collections: List<CollectionEntity>)

    @Update
    suspend fun updateCollection(collection: CollectionEntity)

    @Query("SELECT * FROM collections ORDER BY id ASC")
    suspend fun getAllCollectionsOnce(): List<CollectionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollectionsReplace(collections: List<CollectionEntity>)

    @Query("DELETE FROM collections")
    suspend fun deleteAllCollections()

    @Query("DELETE FROM collections WHERE id = :collectionId")
    suspend fun deleteCollectionById(collectionId: Long)
}
