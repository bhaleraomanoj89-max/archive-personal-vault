package com.example.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.data.local.VaultDatabase
import com.example.data.local.entity.CollectionEntity
import com.example.data.local.entity.ItemTagCrossRef
import com.example.data.local.entity.TagEntity
import com.example.data.local.entity.VaultItemEntity
import com.example.data.local.entity.VaultItemType
import com.example.data.storage.MediaStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

data class BackupExportSummary(
    val itemCount: Int,
    val exportedImageCount: Int,
    val missingImageCount: Int,
    val collectionCount: Int,
    val tagCount: Int
)

sealed interface BackupExportResult {
    data class Success(val summary: BackupExportSummary) : BackupExportResult
    data class Failure(val message: String) : BackupExportResult
}

data class ParsedBackupItem(
    val id: Long,
    val type: VaultItemType,
    val title: String,
    val content: String,
    val relativeImagePath: String?,
    val caption: String,
    val primaryCollectionId: Long?,
    val isPinned: Boolean,
    val isOrganized: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)

data class ValidatedBackupArchive(
    val sourceUri: Uri,
    val exportedAt: Long,
    val collections: List<CollectionEntity>,
    val tags: List<TagEntity>,
    val items: List<ParsedBackupItem>,
    val itemTags: List<ItemTagCrossRef>,
    val expectedMediaPaths: Set<String>,
    val presentMediaPaths: Set<String>
) {
    val itemCount: Int get() = items.size
    val collectionCount: Int get() = collections.size
    val tagCount: Int get() = tags.size
    val imageItemCount: Int get() = items.count { it.type == VaultItemType.IMAGE }
    val availableImageCount: Int get() = expectedMediaPaths.count { it in presentMediaPaths }
    val missingImageCount: Int get() = expectedMediaPaths.count { it !in presentMediaPaths }
}

sealed interface BackupInspectionResult {
    data class Valid(val archive: ValidatedBackupArchive) : BackupInspectionResult
    data class Invalid(val reason: String) : BackupInspectionResult
}

data class BackupRestoreSummary(
    val restoredItems: Int,
    val restoredImages: Int,
    val missingImages: Int,
    val restoredCollections: Int,
    val restoredTags: Int
)

sealed interface BackupRestoreResult {
    data class Success(val summary: BackupRestoreSummary) : BackupRestoreResult
    data class Failure(val message: String) : BackupRestoreResult
}

/**
 * Fully offline Android Storage Access Framework (SAF) ZIP backup & validated replace-restore engine.
 * Preserves all Room records, relationships, timestamps, pin/organization states, and original images.
 */
class VaultBackupManager(
    private val context: Context,
    private val database: VaultDatabase,
    private val mediaStorageManager: MediaStorageManager
) {
    fun suggestBackupFileName(nowMillis: Long = System.currentTimeMillis()): String =
        VaultBackupCodec.suggestBackupFileName(nowMillis)

    /**
     * Exports the entire Room database and original private images into a single ZIP archive
     * written to the user-selected SAF destination URI on Dispatchers.IO.
     */
    suspend fun exportVaultToZip(destinationUri: Uri): BackupExportResult =
        withContext(Dispatchers.IO) {
            try {
                val snapshot = database.withTransaction {
                    VaultSnapshot(
                        collections = database.collectionDao().getAllCollectionsOnce(),
                        tags = database.tagDao().getAllTagsOnce(),
                        items = database.vaultItemDao().getAllItemsOnce(),
                        crossRefs = database.vaultItemDao().getAllCrossRefsOnce()
                    )
                }

                val outputStream = context.contentResolver.openOutputStream(destinationUri, "wt")
                    ?: context.contentResolver.openOutputStream(destinationUri)
                    ?: return@withContext BackupExportResult.Failure("Unable to open destination file for writing.")

                val summary = VaultBackupCodec.writeSnapshotToZip(
                    snapshot = snapshot,
                    outputStream = outputStream,
                    exportedAt = System.currentTimeMillis()
                )

                BackupExportResult.Success(summary)
            } catch (e: Exception) {
                BackupExportResult.Failure(
                    e.message?.takeIf { it.isNotBlank() } ?: "Backup export failed."
                )
            }
        }

    /**
     * Phase 1 of Restore: Strictly validates the ZIP structure, zip-slip safety, and JSON metadata
     * BEFORE touching the existing database or stored images.
     */
    suspend fun inspectBackupZip(sourceUri: Uri): BackupInspectionResult =
        withContext(Dispatchers.IO) {
            try {
                val inputStream = context.contentResolver.openInputStream(sourceUri)
                    ?: return@withContext BackupInspectionResult.Invalid("Unable to open the selected backup file.")

                when (val result = VaultBackupCodec.inspectZipStream(inputStream)) {
                    is PayloadInspectionResult.Valid ->
                        BackupInspectionResult.Valid(result.payload.toValidatedArchive(sourceUri))
                    is PayloadInspectionResult.Invalid ->
                        BackupInspectionResult.Invalid(result.reason)
                }
            } catch (e: Exception) {
                BackupInspectionResult.Invalid(
                    "Invalid or corrupted backup file: ${e.message ?: "Unable to read ZIP archive."}"
                )
            }
        }

    /**
     * Phase 2 of Restore (Replace Existing Vault ONLY, after explicit user confirmation):
     * 1. Extracts all valid media files to a private staging folder first.
     * 2. Moves staged files into vault_images/ with fresh filenames.
     * 3. Replaces all Room tables inside one atomic transaction.
     * 4. Cleans up replaced old media files only AFTER transaction commits cleanly.
     */
    suspend fun replaceVaultWithBackup(archive: ValidatedBackupArchive): BackupRestoreResult =
        withContext(Dispatchers.IO) {
            val stagingDir = File(context.filesDir, "vault_restore_staging_${UUID.randomUUID().toString().take(8)}")
            val newlyCopiedFiles = mutableListOf<File>()

            try {
                if (!stagingDir.mkdirs()) {
                    throw IOException("Unable to prepare temporary restore workspace.")
                }

                // Step 1: Extract needed media entries into staging directory
                val stagedPathByRelative = if (archive.expectedMediaPaths.isNotEmpty()) {
                    val inputStream = context.contentResolver.openInputStream(archive.sourceUri)
                        ?: throw IOException("Unable to reopen selected backup file.")
                    VaultBackupCodec.extractMediaEntries(
                        inputStream = inputStream,
                        expectedMediaPaths = archive.expectedMediaPaths,
                        stagingDir = stagingDir
                    )
                } else {
                    emptyMap()
                }

                // Step 2: Copy staged files into final vault_images directory with collision-free names
                val vaultImagesDir = mediaStorageManager.getMediaDirectory()
                val oldImageFiles = vaultImagesDir.listFiles()?.filter { it.isFile }.orEmpty()
                val finalPathByRelative = hashMapOf<String, String>()

                stagedPathByRelative.forEach { (relativePath, stagedFile) ->
                    val ext = stagedFile.extension.ifBlank { "jpg" }
                    val finalFile = File(
                        vaultImagesDir,
                        "vault_restored_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.$ext"
                    )
                    stagedFile.inputStream().use { input ->
                        finalFile.outputStream().use { output ->
                            input.copyTo(output, bufferSize = COPY_BUFFER_SIZE)
                            output.flush()
                        }
                    }
                    newlyCopiedFiles.add(finalFile)
                    finalPathByRelative[relativePath] = finalFile.absolutePath
                }

                // Step 3: Build Room entities preserving all IDs, relationships, timestamps, and flags
                var restoredImageCount = 0
                var missingImageCount = 0

                val entitiesToInsert = archive.items.map { parsed ->
                    val mappedPath = parsed.relativeImagePath?.let { rel ->
                        val resolved = finalPathByRelative[rel]
                        if (resolved != null) {
                            restoredImageCount++
                        } else {
                            missingImageCount++
                        }
                        resolved
                    }
                    VaultItemEntity(
                        id = parsed.id,
                        type = parsed.type,
                        title = parsed.title,
                        content = parsed.content,
                        imagePath = mappedPath,
                        caption = parsed.caption,
                        primaryCollectionId = parsed.primaryCollectionId,
                        isPinned = parsed.isPinned,
                        isOrganized = parsed.isOrganized,
                        createdAt = parsed.createdAt,
                        updatedAt = parsed.updatedAt
                    )
                }

                // Step 4: Atomic Room transaction replacing all existing vault tables
                database.withTransaction {
                    val itemDao = database.vaultItemDao()
                    val collectionDao = database.collectionDao()
                    val tagDao = database.tagDao()

                    itemDao.deleteAllCrossRefs()
                    itemDao.deleteAllItems()
                    tagDao.deleteAllTags()
                    collectionDao.deleteAllCollections()

                    if (archive.collections.isNotEmpty()) {
                        collectionDao.insertCollectionsReplace(archive.collections)
                    }
                    if (archive.tags.isNotEmpty()) {
                        tagDao.insertTagsReplace(archive.tags)
                    }
                    if (entitiesToInsert.isNotEmpty()) {
                        itemDao.insertItems(entitiesToInsert)
                    }
                    if (archive.itemTags.isNotEmpty()) {
                        itemDao.insertCrossRefs(archive.itemTags)
                    }
                }

                // Step 5: DB transaction succeeded — safely delete replaced old media files
                val keepPaths = finalPathByRelative.values.toSet()
                oldImageFiles.forEach { oldFile ->
                    if (oldFile.absolutePath !in keepPaths) {
                        runCatching { oldFile.delete() }
                    }
                }

                BackupRestoreResult.Success(
                    BackupRestoreSummary(
                        restoredItems = entitiesToInsert.size,
                        restoredImages = restoredImageCount,
                        missingImages = missingImageCount,
                        restoredCollections = archive.collections.size,
                        restoredTags = archive.tags.size
                    )
                )
            } catch (e: Exception) {
                // Roll back newly copied files so existing vault media stays untouched
                newlyCopiedFiles.forEach { runCatching { it.delete() } }
                BackupRestoreResult.Failure(
                    e.message?.takeIf { it.isNotBlank() } ?: "Could not restore backup. Existing vault was not modified."
                )
            } finally {
                runCatching { stagingDir.deleteRecursively() }
            }
        }

    companion object {
        private const val COPY_BUFFER_SIZE = 16 * 1024
    }
}
