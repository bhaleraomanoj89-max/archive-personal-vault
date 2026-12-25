package com.example.data.local.entity

import androidx.room.TypeConverter

enum class VaultItemType {
    LINK,
    IMAGE,
    TEXT
}

class VaultTypeConverters {
    @TypeConverter
    fun fromVaultItemType(value: VaultItemType): String = value.name

    @TypeConverter
    fun toVaultItemType(value: String): VaultItemType =
        runCatching { VaultItemType.valueOf(value) }.getOrDefault(VaultItemType.TEXT)
}
