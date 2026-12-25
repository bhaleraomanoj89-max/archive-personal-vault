package com.example.data.backup

import android.net.Uri
import com.example.data.local.entity.CollectionEntity
import com.example.data.local.entity.ItemTagCrossRef
import com.example.data.local.entity.TagEntity
import com.example.data.local.entity.VaultItemEntity
import com.example.data.local.entity.VaultItemType
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

internal data class VaultSnapshot(
    val collections: List<CollectionEntity>,
    val tags: List<TagEntity>,
    val items: List<VaultItemEntity>,
    val crossRefs: List<ItemTagCrossRef>
)

internal data class ValidatedBackupPayload(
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

    fun toValidatedArchive(sourceUri: Uri): ValidatedBackupArchive =
        ValidatedBackupArchive(
            sourceUri = sourceUri,
            exportedAt = exportedAt,
            collections = collections,
            tags = tags,
            items = items,
            itemTags = itemTags,
            expectedMediaPaths = expectedMediaPaths,
            presentMediaPaths = presentMediaPaths
        )
}

internal sealed interface PayloadInspectionResult {
    data class Valid(val payload: ValidatedBackupPayload) : PayloadInspectionResult
    data class Invalid(val reason: String) : PayloadInspectionResult
}

internal object VaultBackupCodec {
    const val SUPPORTED_SCHEMA_VERSION = 1
    const val METADATA_ENTRY_NAME = "vault_backup.json"
    const val MEDIA_DIR_PREFIX = "media/"
    private const val COPY_BUFFER_SIZE = 16 * 1024
    private const val MAX_METADATA_BYTES = 50 * 1024 * 1024

    fun suggestBackupFileName(nowMillis: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(nowMillis))
        return "archive-vault-backup-$stamp.zip"
    }

    fun writeSnapshotToZip(
        snapshot: VaultSnapshot,
        outputStream: OutputStream,
        exportedAt: Long = System.currentTimeMillis()
    ): BackupExportSummary {
        val mediaFilesToWrite = linkedMapOf<String, File>()
        val relativePathByItemId = hashMapOf<Long, String>()
        var missingImages = 0

        snapshot.items.forEach { item ->
            val rawPath = item.imagePath
            if (item.type == VaultItemType.IMAGE && !rawPath.isNullOrBlank()) {
                val file = File(rawPath)
                if (file.exists() && file.isFile && file.length() > 0L) {
                    val ext = file.extension.lowercase(Locale.US).ifBlank { "jpg" }
                    val safeBaseName = file.nameWithoutExtension
                        .replace(Regex("""[^a-zA-Z0-9_\-]"""), "_")
                        .take(48)
                        .ifBlank { "img_${item.id}" }
                    var candidate = "$MEDIA_DIR_PREFIX${safeBaseName}.$ext"
                    var suffix = 1
                    while (
                        candidate in mediaFilesToWrite &&
                        mediaFilesToWrite[candidate]?.canonicalPath != file.canonicalPath
                    ) {
                        candidate = "$MEDIA_DIR_PREFIX${safeBaseName}_${suffix}.$ext"
                        suffix++
                    }
                    mediaFilesToWrite[candidate] = file
                    relativePathByItemId[item.id] = candidate
                } else {
                    missingImages++
                }
            }
        }

        val metadataJson = buildBackupJsonString(
            snapshot = snapshot,
            relativePathByItemId = relativePathByItemId,
            exportedAt = exportedAt
        )

        ZipOutputStream(BufferedOutputStream(outputStream)).use { zipOut ->
            val jsonBytes = metadataJson.toByteArray(Charsets.UTF_8)
            zipOut.putNextEntry(ZipEntry(METADATA_ENTRY_NAME))
            zipOut.write(jsonBytes)
            zipOut.closeEntry()

            mediaFilesToWrite.forEach { (relativePath, sourceFile) ->
                zipOut.putNextEntry(ZipEntry(relativePath))
                sourceFile.inputStream().use { input ->
                    input.copyTo(zipOut, bufferSize = COPY_BUFFER_SIZE)
                }
                zipOut.closeEntry()
            }
            zipOut.finish()
        }

        return BackupExportSummary(
            itemCount = snapshot.items.size,
            exportedImageCount = mediaFilesToWrite.size,
            missingImageCount = missingImages,
            collectionCount = snapshot.collections.size,
            tagCount = snapshot.tags.size
        )
    }

    fun inspectZipStream(
        inputStream: InputStream,
        defaultTimestampMillis: Long = System.currentTimeMillis()
    ): PayloadInspectionResult {
        var entryCount = 0
        var metadataJsonText: String? = null
        val presentMediaPaths = mutableSetOf<String>()

        ZipInputStream(BufferedInputStream(inputStream)).use { zipIn ->
            var entry = zipIn.nextEntry
            while (entry != null) {
                entryCount++
                val normalized = normalizeZipEntryPath(entry.name)
                    ?: return PayloadInspectionResult.Invalid(
                        "Backup archive contains an unsafe or invalid file path."
                    )

                if (!entry.isDirectory) {
                    when {
                        normalized == METADATA_ENTRY_NAME -> {
                            metadataJsonText = readBoundedUtf8(zipIn, MAX_METADATA_BYTES)
                                ?: return PayloadInspectionResult.Invalid(
                                    "Backup metadata is too large or unreadable."
                                )
                        }

                        normalized.startsWith(MEDIA_DIR_PREFIX) -> {
                            presentMediaPaths.add(normalized)
                        }
                    }
                }
                zipIn.closeEntry()
                entry = zipIn.nextEntry
            }
        }

        if (entryCount == 0) {
            return PayloadInspectionResult.Invalid(
                "The selected file is not a valid ZIP archive."
            )
        }

        val jsonRaw = metadataJsonText
            ?: return PayloadInspectionResult.Invalid(
                "Missing vault metadata ($METADATA_ENTRY_NAME). Please select a valid Archive backup."
            )

        return parseAndValidateMetadata(
            jsonRaw = jsonRaw,
            presentMediaPaths = presentMediaPaths,
            defaultTimestampMillis = defaultTimestampMillis
        )
    }

    fun extractMediaEntries(
        inputStream: InputStream,
        expectedMediaPaths: Set<String>,
        stagingDir: File
    ): Map<String, File> {
        val stagedPathByRelative = hashMapOf<String, File>()
        if (expectedMediaPaths.isEmpty()) return stagedPathByRelative

        val canonicalStaging = stagingDir.canonicalPath
        ZipInputStream(BufferedInputStream(inputStream)).use { zipIn ->
            var entry = zipIn.nextEntry
            while (entry != null) {
                val normalized = normalizeZipEntryPath(entry.name)
                    ?: throw IOException("Unsafe file path encountered in backup archive.")

                if (!entry.isDirectory && normalized in expectedMediaPaths) {
                    val ext = normalized.substringAfterLast('.', "jpg")
                        .lowercase(Locale.US)
                        .replace(Regex("""[^a-z0-9]"""), "")
                        .ifBlank { "jpg" }
                    val stagedFile = File(
                        stagingDir,
                        "staged_${stagedPathByRelative.size}_${UUID.randomUUID().toString().take(8)}.$ext"
                    )
                    if (!stagedFile.canonicalPath.startsWith("$canonicalStaging${File.separator}")) {
                        throw IOException("Invalid staged path during restore.")
                    }
                    stagedFile.outputStream().use { out ->
                        val written = zipIn.copyTo(out, bufferSize = COPY_BUFFER_SIZE)
                        out.flush()
                        if (written > 0L) {
                            stagedPathByRelative[normalized] = stagedFile
                        } else {
                            stagedFile.delete()
                        }
                    }
                }
                zipIn.closeEntry()
                entry = zipIn.nextEntry
            }
        }
        return stagedPathByRelative
    }

    fun buildBackupJsonString(
        snapshot: VaultSnapshot,
        relativePathByItemId: Map<Long, String>,
        exportedAt: Long
    ): String {
        val root = linkedMapOf<String, Any?>(
            "schemaVersion" to SUPPORTED_SCHEMA_VERSION,
            "appName" to "Archive",
            "exportedAt" to exportedAt,
            "collections" to snapshot.collections.map { col ->
                linkedMapOf<String, Any?>(
                    "id" to col.id,
                    "name" to col.name,
                    "description" to col.description
                )
            },
            "tags" to snapshot.tags.map { tag ->
                linkedMapOf<String, Any?>(
                    "id" to tag.id,
                    "name" to tag.name,
                    "color" to tag.color
                )
            },
            "items" to snapshot.items.map { item ->
                linkedMapOf<String, Any?>(
                    "id" to item.id,
                    "type" to item.type.name,
                    "title" to item.title,
                    "content" to item.content,
                    "relativeImagePath" to relativePathByItemId[item.id],
                    "caption" to item.caption,
                    "primaryCollectionId" to item.primaryCollectionId,
                    "isPinned" to item.isPinned,
                    "isOrganized" to item.isOrganized,
                    "createdAt" to item.createdAt,
                    "updatedAt" to item.updatedAt
                )
            },
            "itemTags" to snapshot.crossRefs.map { ref ->
                linkedMapOf<String, Any?>(
                    "itemId" to ref.itemId,
                    "tagId" to ref.tagId
                )
            }
        )
        return BackupJsonCodec.stringifyPretty(root)
    }

    fun parseAndValidateMetadata(
        jsonRaw: String,
        presentMediaPaths: Set<String>,
        defaultTimestampMillis: Long = System.currentTimeMillis()
    ): PayloadInspectionResult {
        val root = try {
            @Suppress("UNCHECKED_CAST")
            BackupJsonCodec.parse(jsonRaw) as? Map<String, Any?>
                ?: return PayloadInspectionResult.Invalid("Backup metadata JSON is malformed or corrupted.")
        } catch (_: Exception) {
            return PayloadInspectionResult.Invalid("Backup metadata JSON is malformed or corrupted.")
        }

        val schemaVersion = root.optLong("schemaVersion", -1L).toInt()
        if (schemaVersion != SUPPORTED_SCHEMA_VERSION) {
            return PayloadInspectionResult.Invalid(
                "Unsupported backup version ($schemaVersion). Expected version $SUPPORTED_SCHEMA_VERSION."
            )
        }

        val exportedAt = root.optLong("exportedAt", defaultTimestampMillis)
            .takeIf { it > 0L } ?: defaultTimestampMillis

        val collectionsArray = root.optArray("collections")
            ?: return PayloadInspectionResult.Invalid("Backup metadata is missing collections data.")
        val tagsArray = root.optArray("tags")
            ?: return PayloadInspectionResult.Invalid("Backup metadata is missing tags data.")
        val itemsArray = root.optArray("items")
            ?: return PayloadInspectionResult.Invalid("Backup metadata is missing items data.")
        val itemTagsArray = root.optArray("itemTags")
            ?: return PayloadInspectionResult.Invalid("Backup metadata is missing item-tag relationships.")

        val collections = mutableListOf<CollectionEntity>()
        val collectionIds = hashSetOf<Long>()
        val collectionNamesLower = hashSetOf<String>()
        for (i in collectionsArray.indices) {
            val obj = collectionsArray[i].asJsonObjectOrNull()
                ?: return PayloadInspectionResult.Invalid("Corrupted collection entry at index $i.")
            val id = obj.optLong("id", -1L)
            val name = obj.optNullableString("name").trim()
            val description = obj.optNullableString("description").trim()
            if (id <= 0L || name.isEmpty()) {
                return PayloadInspectionResult.Invalid("Invalid collection record at index $i.")
            }
            if (!collectionIds.add(id) || !collectionNamesLower.add(name.lowercase(Locale.ROOT))) {
                return PayloadInspectionResult.Invalid("Duplicate collection found in backup (\"$name\").")
            }
            collections.add(CollectionEntity(id = id, name = name, description = description))
        }

        val tags = mutableListOf<TagEntity>()
        val tagIds = hashSetOf<Long>()
        val tagNamesLower = hashSetOf<String>()
        for (i in tagsArray.indices) {
            val obj = tagsArray[i].asJsonObjectOrNull()
                ?: return PayloadInspectionResult.Invalid("Corrupted tag entry at index $i.")
            val id = obj.optLong("id", -1L)
            val name = obj.optNullableString("name").trim()
            val color = obj.optNullableString("color", "#D6B88C").ifBlank { "#D6B88C" }
            if (id <= 0L || name.isEmpty()) {
                return PayloadInspectionResult.Invalid("Invalid tag record at index $i.")
            }
            if (!tagIds.add(id) || !tagNamesLower.add(name.lowercase(Locale.ROOT))) {
                return PayloadInspectionResult.Invalid("Duplicate tag found in backup (\"$name\").")
            }
            tags.add(TagEntity(id = id, name = name, color = color))
        }

        val items = mutableListOf<ParsedBackupItem>()
        val itemIds = hashSetOf<Long>()
        val expectedMediaPaths = mutableSetOf<String>()
        for (i in itemsArray.indices) {
            val obj = itemsArray[i].asJsonObjectOrNull()
                ?: return PayloadInspectionResult.Invalid("Corrupted vault item at index $i.")
            val id = obj.optLong("id", -1L)
            if (id <= 0L || !itemIds.add(id)) {
                return PayloadInspectionResult.Invalid("Invalid or duplicate item ID at index $i.")
            }
            val typeStr = obj.optNullableString("type")
            val type = runCatching { VaultItemType.valueOf(typeStr) }.getOrNull()
                ?: return PayloadInspectionResult.Invalid("Unknown item type \"$typeStr\" at index $i.")

            val rawColId = obj.optLong("primaryCollectionId", -1L)
            val primaryCollectionId = if (rawColId in collectionIds) rawColId else null

            val rawRel = obj.optNullableString("relativeImagePath").trim()
            val relativeImagePath = if (rawRel.isEmpty()) {
                null
            } else {
                val normalizedRel = normalizeZipEntryPath(rawRel)
                    ?: return PayloadInspectionResult.Invalid("Unsafe media path \"$rawRel\" in backup.")
                if (!normalizedRel.startsWith(MEDIA_DIR_PREFIX)) {
                    return PayloadInspectionResult.Invalid("Invalid media path \"$rawRel\" in backup.")
                }
                expectedMediaPaths.add(normalizedRel)
                normalizedRel
            }

            val createdAt = obj.optLong("createdAt", exportedAt).takeIf { it > 0L } ?: exportedAt
            val updatedAt = obj.optLong("updatedAt", createdAt).takeIf { it > 0L } ?: createdAt

            items.add(
                ParsedBackupItem(
                    id = id,
                    type = type,
                    title = obj.optNullableString("title"),
                    content = obj.optNullableString("content"),
                    relativeImagePath = relativeImagePath,
                    caption = obj.optNullableString("caption"),
                    primaryCollectionId = primaryCollectionId,
                    isPinned = obj.optBoolean("isPinned", false),
                    isOrganized = obj.optBoolean("isOrganized", false),
                    createdAt = createdAt,
                    updatedAt = updatedAt
                )
            )
        }

        val itemTags = mutableListOf<ItemTagCrossRef>()
        val seenPairs = hashSetOf<Pair<Long, Long>>()
        for (i in itemTagsArray.indices) {
            val obj = itemTagsArray[i].asJsonObjectOrNull()
                ?: return PayloadInspectionResult.Invalid("Corrupted item-tag relationship at index $i.")
            val itemId = obj.optLong("itemId", -1L)
            val tagId = obj.optLong("tagId", -1L)
            if (itemId in itemIds && tagId in tagIds && seenPairs.add(itemId to tagId)) {
                itemTags.add(ItemTagCrossRef(itemId = itemId, tagId = tagId))
            }
        }

        return PayloadInspectionResult.Valid(
            ValidatedBackupPayload(
                exportedAt = exportedAt,
                collections = collections,
                tags = tags,
                items = items,
                itemTags = itemTags,
                expectedMediaPaths = expectedMediaPaths,
                presentMediaPaths = presentMediaPaths
            )
        )
    }

    fun normalizeZipEntryPath(rawName: String): String? {
        val cleaned = rawName.replace('\\', '/').trim()
        if (cleaned.isEmpty() || cleaned.startsWith("/")) return null
        val segments = cleaned.split('/')
        if (segments.any { it == ".." }) return null
        return segments.filter { it.isNotEmpty() && it != "." }.joinToString("/")
            .takeIf { it.isNotEmpty() }
    }

    private fun readBoundedUtf8(zipIn: ZipInputStream, maxBytes: Int): String? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(COPY_BUFFER_SIZE)
        var total = 0
        while (true) {
            val read = zipIn.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun Any?.asJsonObjectOrNull(): Map<String, Any?>? {
        @Suppress("UNCHECKED_CAST")
        return this as? Map<String, Any?>
    }

    private fun Map<String, Any?>.optArray(key: String): List<Any?>? =
        this[key] as? List<*>

    private fun Map<String, Any?>.optNullableString(key: String, fallback: String = ""): String =
        (this[key] as? String) ?: fallback

    private fun Map<String, Any?>.optLong(key: String, fallback: Long): Long =
        when (val v = this[key]) {
            is Number -> v.toLong()
            is String -> v.toLongOrNull() ?: fallback
            else -> fallback
        }

    private fun Map<String, Any?>.optBoolean(key: String, fallback: Boolean): Boolean =
        when (val v = this[key]) {
            is Boolean -> v
            else -> fallback
        }
}

/**
 * Dependency-free RFC-8259 JSON parser and pretty-printer so Backup & Restore
 * serialization runs identically on Android devices and pure JVM unit tests.
 */
internal object BackupJsonCodec {
    fun parse(json: String): Any? {
        val parser = Parser(json)
        val value = parser.parseValue()
        parser.skipWhitespace()
        if (!parser.isAtEnd()) {
            throw IllegalArgumentException("Unexpected trailing JSON content")
        }
        return value
    }

    fun stringifyPretty(value: Any?, indentSpaces: Int = 2): String {
        val sb = StringBuilder(1024)
        writeValue(sb, value, depth = 0, indentSpaces = indentSpaces)
        return sb.toString()
    }

    private fun writeValue(sb: StringBuilder, value: Any?, depth: Int, indentSpaces: Int) {
        when (value) {
            null -> sb.append("null")
            is Boolean, is Int, is Long, is Double, is Float -> sb.append(value.toString())
            is String -> writeEscapedString(sb, value)
            is Map<*, *> -> {
                if (value.isEmpty()) {
                    sb.append("{}")
                    return
                }
                sb.append("{\n")
                val entries = value.entries.toList()
                entries.forEachIndexed { idx, (k, v) ->
                    appendIndent(sb, (depth + 1) * indentSpaces)
                    writeEscapedString(sb, k.toString())
                    sb.append(": ")
                    writeValue(sb, v, depth + 1, indentSpaces)
                    if (idx < entries.lastIndex) sb.append(',')
                    sb.append('\n')
                }
                appendIndent(sb, depth * indentSpaces)
                sb.append('}')
            }
            is List<*> -> {
                if (value.isEmpty()) {
                    sb.append("[]")
                    return
                }
                sb.append("[\n")
                value.forEachIndexed { idx, item ->
                    appendIndent(sb, (depth + 1) * indentSpaces)
                    writeValue(sb, item, depth + 1, indentSpaces)
                    if (idx < value.lastIndex) sb.append(',')
                    sb.append('\n')
                }
                appendIndent(sb, depth * indentSpaces)
                sb.append(']')
            }
            else -> writeEscapedString(sb, value.toString())
        }
    }

    private fun appendIndent(sb: StringBuilder, spaces: Int) {
        repeat(spaces) { sb.append(' ') }
    }

    private fun writeEscapedString(sb: StringBuilder, raw: String) {
        sb.append('"')
        for (ch in raw) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append("\\u")
                    sb.append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append('"')
    }

    private class Parser(private val src: String) {
        private var pos: Int = 0

        fun isAtEnd(): Boolean = pos >= src.length

        fun skipWhitespace() {
            while (pos < src.length && src[pos] in charArrayOf(' ', '\t', '\n', '\r')) {
                pos++
            }
        }

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) throw IllegalArgumentException("Unexpected end of JSON")
            return when (src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected character '${src[pos]}' at $pos")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            skipWhitespace()
            val map = linkedMapOf<String, Any?>()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                if (pos >= src.length || src[pos] != '"') {
                    throw IllegalArgumentException("Expected string key at $pos")
                }
                val key = parseString()
                skipWhitespace()
                if (pos >= src.length || src[pos] != ':') {
                    throw IllegalArgumentException("Expected ':' at $pos")
                }
                pos++
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (pos >= src.length) throw IllegalArgumentException("Unterminated object")
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            skipWhitespace()
            val list = mutableListOf<Any?>()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWhitespace()
                if (pos >= src.length) throw IllegalArgumentException("Unterminated array")
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when {
                    ch == '"' -> return sb.toString()
                    ch == '\\' -> {
                        if (pos >= src.length) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = src[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) throw IllegalArgumentException("Invalid unicode escape")
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Invalid escape '\\$esc'")
                        }
                    }
                    ch.code < 0x20 -> throw IllegalArgumentException("Unescaped control char")
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseLiteral(literal: String, value: Any?): Any? {
            if (!src.startsWith(literal, pos)) {
                throw IllegalArgumentException("Invalid literal at $pos")
            }
            pos += literal.length
            return value
        }

        private fun parseNumber(): Number {
            val start = pos
            if (src[pos] == '-') pos++
            if (pos >= src.length || src[pos] !in '0'..'9') {
                throw IllegalArgumentException("Invalid number at $start")
            }
            while (pos < src.length && src[pos] in '0'..'9') pos++
            var isFloat = false
            if (pos < src.length && src[pos] == '.') {
                isFloat = true
                pos++
                if (pos >= src.length || src[pos] !in '0'..'9') {
                    throw IllegalArgumentException("Invalid fraction at $pos")
                }
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                if (pos >= src.length || src[pos] !in '0'..'9') {
                    throw IllegalArgumentException("Invalid exponent at $pos")
                }
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            val token = src.substring(start, pos)
            return if (isFloat) token.toDouble() else token.toLong()
        }
    }
}
