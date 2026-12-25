package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.data.local.dao.CollectionDao
import com.example.data.local.dao.TagDao
import com.example.data.local.dao.VaultItemDao
import com.example.data.local.entity.CollectionEntity
import com.example.data.local.entity.ItemTagCrossRef
import com.example.data.local.entity.TagEntity
import com.example.data.local.entity.VaultItemEntity
import com.example.data.local.entity.VaultTypeConverters

@Database(
    entities = [
        VaultItemEntity::class,
        TagEntity::class,
        CollectionEntity::class,
        ItemTagCrossRef::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(VaultTypeConverters::class)
abstract class VaultDatabase : RoomDatabase() {

    abstract fun vaultItemDao(): VaultItemDao
    abstract fun collectionDao(): CollectionDao
    abstract fun tagDao(): TagDao

    companion object {
        private const val DATABASE_NAME = "folio_vault.db"

        @Volatile
        private var INSTANCE: VaultDatabase? = null

        fun getInstance(context: Context): VaultDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VaultDatabase::class.java,
                    DATABASE_NAME
                ).build().also { INSTANCE = it }
            }
        }
    }
}
