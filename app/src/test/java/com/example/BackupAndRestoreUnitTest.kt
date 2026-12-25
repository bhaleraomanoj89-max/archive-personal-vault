package com.example

import com.example.data.backup.BackupJsonCodec
import com.example.data.backup.PayloadInspectionResult
import com.example.data.backup.VaultBackupCodec
import com.example.data.backup.VaultSnapshot
import com.example.data.local.entity.CollectionEntity
import com.example.data.local.entity.ItemTagCrossRef
import com.example.data.local.entity.TagEntity
import com.example.data.local.entity.VaultItemEntity
import com.example.data.local.entity.VaultItemType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Phase C JVM regression tests verifying Backup & Restore integrity (C2) and data preservation (C5):
 * - Full ZIP export/import round-trip preserving records, relationships, timestamps, and original images
 * - Legacy Folio 1.0 backup compatibility (`appName = "Folio"` or omitted, `schemaVersion = 1`)
 * - Empty vault and large multi-collection/tag archives with repeated round-trip fidelity
 * - Missing and 0-byte corrupted image handling
 * - Invalid ZIP, malformed JSON, unsupported schema versions, and Zip-Slip path traversal rejection
 */
class BackupAndRestoreUnitTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun suggestBackupFileName_identifiesArchiveWithExpectedExtension() {
        val suggested = VaultBackupCodec.suggestBackupFileName(1_700_000_000_000L)
        assertTrue(suggested.startsWith("archive-vault-backup-"))
        assertTrue(suggested.endsWith(".zip"))
    }

    @Test
    fun exportAndInspect_fullVaultRoundTrip_preservesMetadataRelationshipsAndOriginalImageBytes() {
        val mediaRoot = tempFolder.newFolder("vault_images")
        val imgBytesA = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3, 4, 5, 6)
        val imgBytesB = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 10, 20, 30, 40)
        val fileA = File(mediaRoot, "sample_photo.png").apply { writeBytes(imgBytesA) }
        val fileB = File(mediaRoot, "receipt scan.jpg").apply { writeBytes(imgBytesB) }

        val snapshot = VaultSnapshot(
            collections = listOf(
                CollectionEntity(id = 1L, name = "Study", description = "Papers & guides"),
                CollectionEntity(id = 2L, name = "Receipts", description = "Expenses")
            ),
            tags = listOf(
                TagEntity(id = 10L, name = "kotlin", color = "#D6B88C"),
                TagEntity(id = 11L, name = "offline", color = "#8EA89B")
            ),
            items = listOf(
                VaultItemEntity(
                    id = 100L,
                    type = VaultItemType.LINK,
                    title = "Kotlin Docs",
                    content = "https://kotlinlang.org/docs/home.html",
                    imagePath = null,
                    caption = "Language reference",
                    primaryCollectionId = 1L,
                    isPinned = true,
                    isOrganized = true,
                    createdAt = 1_700_000_000_000L,
                    updatedAt = 1_700_000_005_000L
                ),
                VaultItemEntity(
                    id = 101L,
                    type = VaultItemType.TEXT,
                    title = "Architecture Note",
                    content = "Keep Room schema at v1.",
                    imagePath = null,
                    caption = "",
                    primaryCollectionId = null,
                    isPinned = false,
                    isOrganized = false,
                    createdAt = 1_700_000_010_000L,
                    updatedAt = 1_700_000_010_000L
                ),
                VaultItemEntity(
                    id = 102L,
                    type = VaultItemType.IMAGE,
                    title = "Diagram",
                    content = "",
                    imagePath = fileA.absolutePath,
                    caption = "Whiteboard capture",
                    primaryCollectionId = 1L,
                    isPinned = true,
                    isOrganized = true,
                    createdAt = 1_700_000_020_000L,
                    updatedAt = 1_700_000_025_000L
                ),
                VaultItemEntity(
                    id = 103L,
                    type = VaultItemType.IMAGE,
                    title = "Invoice",
                    content = "",
                    imagePath = fileB.absolutePath,
                    caption = "Hardware",
                    primaryCollectionId = 2L,
                    isPinned = false,
                    isOrganized = true,
                    createdAt = 1_700_000_030_000L,
                    updatedAt = 1_700_000_030_000L
                )
            ),
            crossRefs = listOf(
                ItemTagCrossRef(itemId = 100L, tagId = 10L),
                ItemTagCrossRef(itemId = 100L, tagId = 11L),
                ItemTagCrossRef(itemId = 102L, tagId = 11L)
            )
        )

        val zipBytes = ByteArrayOutputStream().use { out ->
            val summary = VaultBackupCodec.writeSnapshotToZip(
                snapshot = snapshot,
                outputStream = out,
                exportedAt = 1_700_000_050_000L
            )
            assertEquals(4, summary.itemCount)
            assertEquals(2, summary.exportedImageCount)
            assertEquals(0, summary.missingImageCount)
            assertEquals(2, summary.collectionCount)
            assertEquals(2, summary.tagCount)
            out.toByteArray()
        }

        // Verify metadata JSON identifies application as "Archive" and schemaVersion = 1
        val rawMetadataJson = extractMetadataJsonText(zipBytes)
        assertNotNull(rawMetadataJson)
        @Suppress("UNCHECKED_CAST")
        val rootObj = BackupJsonCodec.parse(rawMetadataJson!!) as Map<String, Any?>
        assertEquals(1L, rootObj["schemaVersion"])
        assertEquals("Archive", rootObj["appName"])

        // Inspect backup archive
        val inspection = VaultBackupCodec.inspectZipStream(ByteArrayInputStream(zipBytes))
        assertTrue(inspection is PayloadInspectionResult.Valid)
        val payload = (inspection as PayloadInspectionResult.Valid).payload
        assertEquals(1_700_000_050_000L, payload.exportedAt)
        assertEquals(4, payload.itemCount)
        assertEquals(2, payload.availableImageCount)
        assertEquals(0, payload.missingImageCount)
        assertEquals(snapshot.collections, payload.collections)
        assertEquals(snapshot.tags, payload.tags)
        assertEquals(snapshot.crossRefs, payload.itemTags)

        // Extract media and verify original image bytes match bit-for-bit
        val stagingDir = tempFolder.newFolder("staging")
        val extracted = VaultBackupCodec.extractMediaEntries(
            inputStream = ByteArrayInputStream(zipBytes),
            expectedMediaPaths = payload.expectedMediaPaths,
            stagingDir = stagingDir
        )
        assertEquals(2, extracted.size)

        val restoredDiagram = payload.items.first { it.id == 102L }
        val restoredInvoice = payload.items.first { it.id == 103L }
        assertTrue(restoredDiagram.isPinned)
        assertTrue(restoredDiagram.isOrganized)
        assertEquals(1L, restoredDiagram.primaryCollectionId)
        assertArrayEquals(imgBytesA, extracted[restoredDiagram.relativeImagePath]!!.readBytes())
        assertArrayEquals(imgBytesB, extracted[restoredInvoice.relativeImagePath]!!.readBytes())
    }

    @Test
    fun inspectBackup_restoresLegacyFolio10ArchiveWithoutStrictAppNameCheck() {
        val legacyJsonWithFolioName = """
            {
              "schemaVersion": 1,
              "appName": "Folio",
              "exportedAt": 1695000000000,
              "collections": [{"id": 1, "name": "Reading", "description": null}],
              "tags": [{"id": 2, "name": "legacy", "color": "#D6B88C"}],
              "items": [
                {
                  "id": 5,
                  "type": "LINK",
                  "title": "Folio 1.0 Saved Link",
                  "content": "https://example.org/post",
                  "relativeImagePath": null,
                  "caption": null,
                  "primaryCollectionId": 1,
                  "isPinned": true,
                  "isOrganized": true,
                  "createdAt": 1694000000000,
                  "updatedAt": 1694000100000
                }
              ],
              "itemTags": [{"itemId": 5, "tagId": 2}]
            }
        """.trimIndent()

        val legacyZip = buildZipBytes(
            VaultBackupCodec.METADATA_ENTRY_NAME to legacyJsonWithFolioName.toByteArray(Charsets.UTF_8)
        )
        val inspection = VaultBackupCodec.inspectZipStream(ByteArrayInputStream(legacyZip))
        assertTrue(inspection is PayloadInspectionResult.Valid)
        val payload = (inspection as PayloadInspectionResult.Valid).payload
        assertEquals(1, payload.itemCount)
        assertEquals("", payload.collections.single().description)
        assertEquals("", payload.items.single().caption)
        assertNull(payload.items.single().relativeImagePath)

        // Also verify an archive with no appName field restores cleanly
        val omittedAppNameJson = legacyJsonWithFolioName.replace("\"appName\": \"Folio\",", "")
        val omittedZip = buildZipBytes(
            VaultBackupCodec.METADATA_ENTRY_NAME to omittedAppNameJson.toByteArray(Charsets.UTF_8)
        )
        val omittedInspection = VaultBackupCodec.inspectZipStream(ByteArrayInputStream(omittedZip))
        assertTrue(omittedInspection is PayloadInspectionResult.Valid)
    }

    @Test
    fun exportAndInspect_emptyVault_roundTripsCleanly() {
        val emptySnapshot = VaultSnapshot(
            collections = emptyList(),
            tags = emptyList(),
            items = emptyList(),
            crossRefs = emptyList()
        )
        val zipBytes = ByteArrayOutputStream().use { out ->
            val summary = VaultBackupCodec.writeSnapshotToZip(emptySnapshot, out, exportedAt = 1_700_100_000_000L)
            assertEquals(0, summary.itemCount)
            assertEquals(0, summary.exportedImageCount)
            assertEquals(0, summary.collectionCount)
            assertEquals(0, summary.tagCount)
            out.toByteArray()
        }

        val inspection = VaultBackupCodec.inspectZipStream(ByteArrayInputStream(zipBytes))
        assertTrue(inspection is PayloadInspectionResult.Valid)
        val payload = (inspection as PayloadInspectionResult.Valid).payload
        assertEquals(0, payload.itemCount)
        assertEquals(0, payload.collectionCount)
        assertEquals(0, payload.tagCount)
        assertTrue(payload.itemTags.isEmpty())
    }

    @Test
    fun exportAndInspect_largeArchiveWithRepeatedRoundTrip_preservesIntegrity() {
        val mediaDir = tempFolder.newFolder("large_media")
        // Create two subdirectories with identically named image files to verify ZIP entry deduplication
        val sub1 = File(mediaDir, "a").apply { mkdirs() }
        val sub2 = File(mediaDir, "b").apply { mkdirs() }
        val imgFiles = (0 until 20).map { idx ->
            val parent = if (idx % 2 == 0) sub1 else sub2
            File(parent, "photo_${idx / 2}.jpg").apply {
                writeBytes(ByteArray(256) { b -> ((idx + b) % 127).toByte() })
            }
        }

        val collections = (1L..15L).map { id ->
            CollectionEntity(id = id, name = "Collection $id", description = "Desc $id")
        }
        val tags = (1L..20L).map { id ->
            TagEntity(id = id, name = "tag$id", color = "#D6B88C")
        }
        val items = (1L..150L).map { id ->
            val type = when ((id % 3).toInt()) {
                0 -> VaultItemType.IMAGE
                1 -> VaultItemType.LINK
                else -> VaultItemType.TEXT
            }
            val imgFile = if (type == VaultItemType.IMAGE) imgFiles[(id.toInt() / 3) % imgFiles.size] else null
            VaultItemEntity(
                id = id,
                type = type,
                title = "Item #$id",
                content = if (type == VaultItemType.LINK) "https://example.com/$id" else "Note body $id",
                imagePath = imgFile?.absolutePath,
                caption = "Caption $id",
                primaryCollectionId = ((id - 1) % 15L) + 1L,
                isPinned = id % 10L == 0L,
                isOrganized = id % 2L == 0L,
                createdAt = 1_700_000_000_000L + id * 1000L,
                updatedAt = 1_700_000_000_000L + id * 1000L
            )
        }
        val crossRefs = items.map { item ->
            ItemTagCrossRef(itemId = item.id, tagId = ((item.id - 1) % 20L) + 1L)
        }

        // Round-trip 1
        val zip1 = ByteArrayOutputStream().use { out ->
            val summary = VaultBackupCodec.writeSnapshotToZip(
                VaultSnapshot(collections, tags, items, crossRefs),
                out,
                exportedAt = 1_700_200_000_000L
            )
            assertEquals(150, summary.itemCount)
            assertEquals(0, summary.missingImageCount)
            out.toByteArray()
        }

        val inspected1 = (VaultBackupCodec.inspectZipStream(ByteArrayInputStream(zip1)) as PayloadInspectionResult.Valid).payload
        assertEquals(150, inspected1.itemCount)
        assertEquals(0, inspected1.missingImageCount)
        assertEquals(20, inspected1.expectedMediaPaths.size) // 20 distinct source files deduplicated cleanly

        val stagingDir = tempFolder.newFolder("large_staging")
        val extracted1 = VaultBackupCodec.extractMediaEntries(
            inputStream = ByteArrayInputStream(zip1),
            expectedMediaPaths = inspected1.expectedMediaPaths,
            stagingDir = stagingDir
        )
        assertEquals(20, extracted1.size)

        // Rebuild VaultSnapshot from restored entities and re-export (Round-trip 2)
        val restoredItems = inspected1.items.map { parsed ->
            VaultItemEntity(
                id = parsed.id,
                type = parsed.type,
                title = parsed.title,
                content = parsed.content,
                imagePath = parsed.relativeImagePath?.let { extracted1[it]?.absolutePath },
                caption = parsed.caption,
                primaryCollectionId = parsed.primaryCollectionId,
                isPinned = parsed.isPinned,
                isOrganized = parsed.isOrganized,
                createdAt = parsed.createdAt,
                updatedAt = parsed.updatedAt
            )
        }
        val zip2 = ByteArrayOutputStream().use { out ->
            VaultBackupCodec.writeSnapshotToZip(
                VaultSnapshot(inspected1.collections, inspected1.tags, restoredItems, inspected1.itemTags),
                out,
                exportedAt = 1_700_300_000_000L
            )
            out.toByteArray()
        }

        val inspected2 = (VaultBackupCodec.inspectZipStream(ByteArrayInputStream(zip2)) as PayloadInspectionResult.Valid).payload
        assertEquals(150, inspected2.itemCount)
        assertEquals(15, inspected2.collectionCount)
        assertEquals(20, inspected2.tagCount)
        assertEquals(150, inspected2.itemTags.size)
        assertEquals(0, inspected2.missingImageCount)
    }

    @Test
    fun inspectAndExtract_missingAndZeroByteImages_handledGracefullyWithoutFailure() {
        val dir = tempFolder.newFolder("corrupt_media")
        val missingFile = File(dir, "does_not_exist.jpg")
        val zeroByteFile = File(dir, "empty.jpg").apply { writeBytes(ByteArray(0)) }
        val validFile = File(dir, "valid.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }

        val snapshot = VaultSnapshot(
            collections = emptyList(),
            tags = emptyList(),
            items = listOf(
                VaultItemEntity(1L, VaultItemType.IMAGE, "Missing", "", missingFile.absolutePath, "", null, false, false, 100L, 100L),
                VaultItemEntity(2L, VaultItemType.IMAGE, "Zero", "", zeroByteFile.absolutePath, "", null, false, false, 101L, 101L),
                VaultItemEntity(3L, VaultItemType.IMAGE, "Valid", "", validFile.absolutePath, "", null, false, false, 102L, 102L)
            ),
            crossRefs = emptyList()
        )
        val zipBytes = ByteArrayOutputStream().use { out ->
            val summary = VaultBackupCodec.writeSnapshotToZip(snapshot, out, exportedAt = 200L)
            assertEquals(3, summary.itemCount)
            assertEquals(1, summary.exportedImageCount)
            assertEquals(2, summary.missingImageCount)
            out.toByteArray()
        }
        val exportedPayload = (VaultBackupCodec.inspectZipStream(ByteArrayInputStream(zipBytes)) as PayloadInspectionResult.Valid).payload
        assertEquals(1, exportedPayload.availableImageCount)
        assertEquals(0, exportedPayload.missingImageCount)

        // Now test an archive whose JSON references missing + 0-byte ZIP entries
        val partialJson = """
            {
              "schemaVersion": 1,
              "appName": "Archive",
              "exportedAt": 1700000000000,
              "collections": [],
              "tags": [],
              "items": [
                {"id": 1, "type": "IMAGE", "title": "Ok", "content": "", "relativeImagePath": "media/ok.jpg", "caption": "", "primaryCollectionId": null, "isPinned": false, "isOrganized": false, "createdAt": 100, "updatedAt": 100},
                {"id": 2, "type": "IMAGE", "title": "ZeroEntry", "content": "", "relativeImagePath": "media/zero.jpg", "caption": "", "primaryCollectionId": null, "isPinned": false, "isOrganized": false, "createdAt": 101, "updatedAt": 101},
                {"id": 3, "type": "IMAGE", "title": "MissingEntry", "content": "", "relativeImagePath": "media/missing.jpg", "caption": "", "primaryCollectionId": null, "isPinned": false, "isOrganized": false, "createdAt": 102, "updatedAt": 102}
              ],
              "itemTags": []
            }
        """.trimIndent()
        val partialZip = buildZipBytes(
            VaultBackupCodec.METADATA_ENTRY_NAME to partialJson.toByteArray(Charsets.UTF_8),
            "media/ok.jpg" to byteArrayOf(7, 8, 9),
            "media/zero.jpg" to ByteArray(0)
        )
        val partialPayload = (VaultBackupCodec.inspectZipStream(ByteArrayInputStream(partialZip)) as PayloadInspectionResult.Valid).payload
        assertEquals(3, partialPayload.expectedMediaPaths.size)
        assertEquals(2, partialPayload.availableImageCount)
        assertEquals(1, partialPayload.missingImageCount)

        val extracted = VaultBackupCodec.extractMediaEntries(
            inputStream = ByteArrayInputStream(partialZip),
            expectedMediaPaths = partialPayload.expectedMediaPaths,
            stagingDir = tempFolder.newFolder("partial_staging")
        )
        assertEquals(setOf("media/ok.jpg"), extracted.keys)
    }

    @Test
    fun inspectBackup_rejectsInvalidCorruptZipSlipAndUnsupportedSchema() {
        // 1. Non-ZIP bytes
        assertTrue(VaultBackupCodec.inspectZipStream(ByteArrayInputStream("not a zip".toByteArray())) is PayloadInspectionResult.Invalid)

        // 2. Empty byte stream
        assertTrue(VaultBackupCodec.inspectZipStream(ByteArrayInputStream(ByteArray(0))) is PayloadInspectionResult.Invalid)

        // 3. ZIP missing metadata JSON
        val noMetaZip = buildZipBytes("media/pic.jpg" to byteArrayOf(1, 2, 3))
        assertTrue(VaultBackupCodec.inspectZipStream(ByteArrayInputStream(noMetaZip)) is PayloadInspectionResult.Invalid)

        // 4. Malformed JSON
        val badJsonZip = buildZipBytes(VaultBackupCodec.METADATA_ENTRY_NAME to "{broken".toByteArray())
        assertTrue(VaultBackupCodec.inspectZipStream(ByteArrayInputStream(badJsonZip)) is PayloadInspectionResult.Invalid)

        // 5. Unsupported schemaVersion
        val futureSchemaJson = """{"schemaVersion":2,"collections":[],"tags":[],"items":[],"itemTags":[]}"""
        val futureZip = buildZipBytes(VaultBackupCodec.METADATA_ENTRY_NAME to futureSchemaJson.toByteArray())
        assertTrue(VaultBackupCodec.inspectZipStream(ByteArrayInputStream(futureZip)) is PayloadInspectionResult.Invalid)

        // 6. Zip-slip traversal path inside ZIP entry
        val validEmptyJson = """{"schemaVersion":1,"collections":[],"tags":[],"items":[],"itemTags":[]}"""
        val zipSlipArchive = buildZipBytes(
            VaultBackupCodec.METADATA_ENTRY_NAME to validEmptyJson.toByteArray(),
            "media/../../escape.jpg" to byteArrayOf(1, 2)
        )
        assertTrue(VaultBackupCodec.inspectZipStream(ByteArrayInputStream(zipSlipArchive)) is PayloadInspectionResult.Invalid)
        assertNull(VaultBackupCodec.normalizeZipEntryPath("../secret.txt"))
        assertNull(VaultBackupCodec.normalizeZipEntryPath("/absolute/path.jpg"))
        assertEquals("media/pic.jpg", VaultBackupCodec.normalizeZipEntryPath("media\\pic.jpg"))

        // 7. Duplicate collection names differing only by case
        val dupCollectionJson = """
            {
              "schemaVersion": 1,
              "collections": [
                {"id": 1, "name": "Study", "description": ""},
                {"id": 2, "name": "study", "description": ""}
              ],
              "tags": [],
              "items": [],
              "itemTags": []
            }
        """.trimIndent()
        val dupZip = buildZipBytes(VaultBackupCodec.METADATA_ENTRY_NAME to dupCollectionJson.toByteArray())
        val dupResult = VaultBackupCodec.inspectZipStream(ByteArrayInputStream(dupZip))
        assertFalse(dupResult is PayloadInspectionResult.Valid)
    }

    @Test
    fun exportAndInspect_specialCharactersUnicodeAndDanglingRefs_handledCleanly() {
        val snapshot = VaultSnapshot(
            collections = listOf(CollectionEntity(id = 1L, name = "Caf\u00E9 & \"Quotes\"", description = "Line1\nLine2\\slash")),
            tags = listOf(TagEntity(id = 10L, name = "notes", color = "#D6B88C")),
            items = listOf(
                VaultItemEntity(
                    id = 50L,
                    type = VaultItemType.TEXT,
                    title = "Tab\tNewline\n\"Quote\"\\Backslash",
                    content = "Unicode: \u2014 \u00E9 \u65E5\u672C\u8A9E & control",
                    imagePath = null,
                    caption = "Line A\r\nLine B",
                    primaryCollectionId = 1L,
                    isPinned = true,
                    isOrganized = true,
                    createdAt = 1_700_000_000_000L,
                    updatedAt = 1_700_000_000_500L
                )
            ),
            crossRefs = listOf(
                ItemTagCrossRef(itemId = 50L, tagId = 10L),
                ItemTagCrossRef(itemId = 50L, tagId = 999L), // dangling tag ID
                ItemTagCrossRef(itemId = 888L, tagId = 10L)  // dangling item ID
            )
        )

        val zipBytes = ByteArrayOutputStream().use { out ->
            VaultBackupCodec.writeSnapshotToZip(snapshot, out, exportedAt = 1_700_000_001_000L)
            out.toByteArray()
        }

        val inspected = (VaultBackupCodec.inspectZipStream(ByteArrayInputStream(zipBytes)) as PayloadInspectionResult.Valid).payload
        val item = inspected.items.single()
        assertEquals("Caf\u00E9 & \"Quotes\"", inspected.collections.single().name)
        assertEquals("Line1\nLine2\\slash", inspected.collections.single().description)
        assertEquals("Tab\tNewline\n\"Quote\"\\Backslash", item.title)
        assertEquals("Unicode: \u2014 \u00E9 \u65E5\u672C\u8A9E & control", item.content)
        assertEquals("Line A\r\nLine B", item.caption)
        assertEquals(listOf(ItemTagCrossRef(itemId = 50L, tagId = 10L)), inspected.itemTags)
    }

    private fun buildZipBytes(vararg entries: Pair<String, ByteArray>): ByteArray =
        ByteArrayOutputStream().use { out ->
            ZipOutputStream(out).use { zip ->
                entries.forEach { (name, bytes) ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(bytes)
                    zip.closeEntry()
                }
            }
            out.toByteArray()
        }

    private fun extractMetadataJsonText(zipBytes: ByteArray): String? {
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zipIn ->
            var entry = zipIn.nextEntry
            while (entry != null) {
                if (entry.name == VaultBackupCodec.METADATA_ENTRY_NAME) {
                    return zipIn.readBytes().toString(Charsets.UTF_8)
                }
                zipIn.closeEntry()
                entry = zipIn.nextEntry
            }
        }
        return null
    }
}
