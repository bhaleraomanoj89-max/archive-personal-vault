package com.example.data.storage

import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

data class LocalStorageStats(
    val imageCount: Int = 0,
    val totalBytes: Long = 0L,
    val databaseBytes: Long = 0L
)

/**
 * Extensible contract reserved for Stage 3 Storage Access Framework (SAF) local backup & restore.
 */
interface VaultBackupContract {
    fun getMediaDirectory(): File
}

class MediaStorageManager(
    private val context: Context
) : VaultBackupContract {

    private val imagesDir: File
        get() = File(context.filesDir, IMAGES_DIRECTORY).apply {
            if (!exists()) mkdirs()
        }

    override fun getMediaDirectory(): File = imagesDir

    /**
     * Copies image bytes from a content:// or file:// Uri into app-private internal storage
     * on Dispatchers.IO so temporary URI permissions from Photo Picker or Share Sheet
     * are never relied upon after capture.
     */
    suspend fun copyImageToVault(sourceUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val mimeType = runCatching { context.contentResolver.getType(sourceUri) }.getOrNull()
            if (!mimeType.isNullOrBlank() &&
                !mimeType.startsWith("image/", ignoreCase = true) &&
                mimeType != "application/octet-stream"
            ) {
                throw IOException("Unsupported image format ($mimeType)")
            }

            val extension = resolveExtension(mimeType, sourceUri)
            val fileName = "vault_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.$extension"
            val destination = File(imagesDir, fileName)

            try {
                val inputStream = try {
                    context.contentResolver.openInputStream(sourceUri)
                } catch (sec: SecurityException) {
                    throw IOException("Permission denied while reading selected image", sec)
                } ?: throw IOException("Unable to open image stream for URI")

                inputStream.use { input ->
                    destination.outputStream().use { output ->
                        val copied = input.copyTo(output, bufferSize = DEFAULT_BUFFER_SIZE)
                        if (copied <= 0L) {
                            throw IOException("Selected image file is empty")
                        }
                        output.flush()
                    }
                }

                // Verify the saved bytes decode as a real image header without allocating pixel memory
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(destination.absolutePath, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    throw IOException("Selected file is corrupted or an unsupported image format")
                }

                destination.absolutePath
            } catch (t: Throwable) {
                runCatching { if (destination.exists()) destination.delete() }
                throw t
            }
        }
    }

    /**
     * Exports a stored vault image to the device gallery via MediaStore (zero broad storage permissions).
     */
    suspend fun saveImageToDeviceGallery(imagePath: String?, displayTitle: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (imagePath.isNullOrBlank()) throw IOException("Image file path is missing")
                val sourceFile = File(imagePath)
                if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) {
                    throw IOException("Image file no longer exists on device")
                }

                val extension = sourceFile.extension.lowercase().ifBlank { "jpg" }
                val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
                    ?: "image/jpeg"
                val sanitizedName = displayTitle
                    .trim()
                    .replace(Regex("""[^a-zA-Z0-9_\- ]"""), "")
                    .replace(Regex("""\s+"""), "_")
                    .take(40)
                    .ifBlank { "archive_${System.currentTimeMillis()}" }
                val fileName = "$sanitizedName.$extension"

                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(
                            MediaStore.Images.Media.RELATIVE_PATH,
                            "${Environment.DIRECTORY_PICTURES}/Archive"
                        )
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }

                val collectionUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }

                val targetUri = resolver.insert(collectionUri, values)
                    ?: throw IOException("Unable to create gallery media entry")

                try {
                    resolver.openOutputStream(targetUri)?.use { output ->
                        sourceFile.inputStream().use { input ->
                            input.copyTo(output, bufferSize = DEFAULT_BUFFER_SIZE)
                        }
                        output.flush()
                    } ?: throw IOException("Unable to open gallery output stream")

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val publishValues = ContentValues().apply {
                            put(MediaStore.Images.Media.IS_PENDING, 0)
                        }
                        resolver.update(targetUri, publishValues, null, null)
                    }
                    fileName
                } catch (e: Exception) {
                    resolver.delete(targetUri, null, null)
                    throw e
                }
            }
        }

    /**
     * Generates a secure FileProvider URI and MIME type for sharing a private vault image.
     */
    fun getShareableImageUri(imagePath: String?): Pair<Uri, String>? {
        if (imagePath.isNullOrBlank()) return null
        val file = File(imagePath)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val mime = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(file.extension.lowercase())
            ?: "image/*"
        return uri to mime
    }

    suspend fun deleteImageFile(imagePath: String?): Boolean = withContext(Dispatchers.IO) {
        if (imagePath.isNullOrBlank()) return@withContext false
        runCatching {
            val file = File(imagePath)
            val canonicalBase = imagesDir.canonicalPath
            val canonicalTarget = file.canonicalPath
            if (canonicalTarget.startsWith("$canonicalBase${File.separator}") && file.exists()) {
                file.delete()
            } else {
                false
            }
        }.getOrDefault(false)
    }

    suspend fun calculateStorageStats(): LocalStorageStats = withContext(Dispatchers.IO) {
        val files = imagesDir.listFiles()?.filter { it.isFile }.orEmpty()
        val dbFile = context.getDatabasePath("folio_vault.db")
        val dbWal = File("${dbFile.path}-wal")
        val dbShm = File("${dbFile.path}-shm")
        val dbSize = listOf(dbFile, dbWal, dbShm).filter { it.exists() }.sumOf { it.length() }

        LocalStorageStats(
            imageCount = files.size,
            totalBytes = files.sumOf { it.length() },
            databaseBytes = dbSize
        )
    }

    private fun resolveExtension(mimeType: String?, uri: Uri): String {
        val fromMime = mimeType?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
        if (!fromMime.isNullOrBlank()) {
            return fromMime.lowercase()
        }
        val fromPath = uri.lastPathSegment?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return when (fromPath) {
            "png", "jpg", "jpeg", "webp", "gif", "heic", "heif" -> fromPath
            else -> "jpg"
        }
    }

    companion object {
        private const val IMAGES_DIRECTORY = "vault_images"
    }
}
