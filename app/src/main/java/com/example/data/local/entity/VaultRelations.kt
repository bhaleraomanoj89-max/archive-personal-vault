package com.example.data.local.entity

import androidx.room.Embedded
import androidx.room.Junction
import androidx.room.Relation

data class VaultItemWithDetails(
    @Embedded
    val item: VaultItemEntity,
    @Relation(
        parentColumn = "primaryCollectionId",
        entityColumn = "id"
    )
    val collection: CollectionEntity? = null,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = ItemTagCrossRef::class,
            parentColumn = "itemId",
            entityColumn = "tagId"
        )
    )
    val tags: List<TagEntity> = emptyList()
)

data class CollectionWithCount(
    @Embedded
    val collection: CollectionEntity,
    val itemCount: Int
)

data class TagWithCount(
    @Embedded
    val tag: TagEntity,
    val itemCount: Int
)
