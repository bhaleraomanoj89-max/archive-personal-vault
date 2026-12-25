package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "vault_items",
    foreignKeys = [
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["primaryCollectionId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["type"]),
        Index(value = ["primaryCollectionId"]),
        Index(value = ["isPinned"]),
        Index(value = ["isOrganized"]),
        Index(value = ["createdAt"]),
        Index(value = ["updatedAt"])
    ]
)
data class VaultItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val type: VaultItemType,
    val title: String = "",
    val content: String = "",
    val imagePath: String? = null,
    val caption: String = "",
    val primaryCollectionId: Long? = null,
    val isPinned: Boolean = false,
    val isOrganized: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)
