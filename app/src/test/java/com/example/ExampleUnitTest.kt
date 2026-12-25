package com.example

import androidx.compose.ui.graphics.Color
import com.example.data.local.entity.CollectionEntity
import com.example.data.local.entity.ItemTagCrossRef
import com.example.data.local.entity.TagEntity
import com.example.data.local.entity.VaultItemEntity
import com.example.data.local.entity.VaultItemType
import com.example.domain.util.UrlDetector
import com.example.ui.util.formatCaptureDate
import com.example.ui.util.formatFileSize
import com.example.ui.util.formatRelativeTimestamp
import com.example.ui.util.formatShortCaptureDate
import com.example.ui.util.formatWithImmutableJavaTime
import com.example.ui.util.parseHexColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * JVM unit tests verifying core offline URL detection, schema stability, formatting utilities, and compatibility invariants.
 */
class ExampleUnitTest {

    @Test
    fun urlDetector_extractsValidHttpsLinkAndDomain() {
        val detected = UrlDetector.extractFirstLink("Read later: https://www.example.com/articles/clean-architecture.")
        assertNotNull(detected)
        assertEquals("https://www.example.com/articles/clean-architecture", detected!!.url)
        assertEquals("example.com", detected.domain)
        assertEquals("Read later:", detected.surroundingText)
    }

    @Test
    fun urlDetector_rejectsInvalidUrls() {
        assertFalse(UrlDetector.isValidHttpUrl("ftp://example.com/file"))
        assertFalse(UrlDetector.isValidHttpUrl("not a url"))
        assertNull(UrlDetector.extractFirstLink("Just a private plain-text note."))
    }

    @Test
    fun urlDetector_derivesReadableTitle() {
        val title = UrlDetector.deriveReadableTitle("https://developer.android.com/jetpack/compose/mental-model")
        assertEquals("Mental model", title)
    }

    @Test
    fun roomEntities_preserveStage1SchemaFields() {
        val collection = CollectionEntity(id = 1L, name = "Study", description = "Notes")
        val tag = TagEntity(id = 2L, name = "design", color = "#D6B88C")
        val item = VaultItemEntity(
            id = 3L,
            type = VaultItemType.LINK,
            title = "Archive Guide",
            content = "https://example.com",
            imagePath = null,
            caption = "Reference",
            primaryCollectionId = collection.id,
            isPinned = true,
            isOrganized = true,
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_001_000L
        )
        val crossRef = ItemTagCrossRef(itemId = item.id, tagId = tag.id)

        assertTrue(item.isPinned)
        assertTrue(item.isOrganized)
        assertEquals(1L, item.primaryCollectionId)
        assertEquals(3L, crossRef.itemId)
        assertEquals(2L, crossRef.tagId)
    }

    @Test
    fun timeFormatters_formatRelativeTimestampBuckets() {
        val now = 1_700_000_000_000L
        assertEquals("Just now", formatRelativeTimestamp(now - 20_000L, now))
        assertEquals("5m ago", formatRelativeTimestamp(now - 5 * 60_000L, now))
        assertEquals("3h ago", formatRelativeTimestamp(now - 3 * 3_600_000L, now))
        assertEquals("4d ago", formatRelativeTimestamp(now - 4 * 86_400_000L, now))

        val originalLocale = Locale.getDefault()
        val originalZone = TimeZone.getDefault()
        try {
            Locale.setDefault(Locale.US)
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            // 2023-11-14T22:13:20Z minus 10 days -> 2023-11-04
            val older = formatRelativeTimestamp(now - 10 * 86_400_000L, now)
            assertEquals("Nov 4", older)
        } finally {
            Locale.setDefault(originalLocale)
            TimeZone.setDefault(originalZone)
        }
    }

    @Test
    fun timeFormatters_formatCaptureDatesConsistentlyAcrossJavaTimeAndLegacyPaths() {
        // 2023-11-14T22:13:20Z
        val epochMillis = 1_700_000_000_000L
        val originalLocale = Locale.getDefault()
        val originalZone = TimeZone.getDefault()
        try {
            Locale.setDefault(Locale.US)
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

            val captureDate = formatCaptureDate(epochMillis)
            val shortCaptureDate = formatShortCaptureDate(epochMillis)
            val javaTimeCapture = formatWithImmutableJavaTime(
                pattern = "MMM d, yyyy · h:mm a",
                epochMillis = epochMillis,
                locale = Locale.US,
                zoneId = ZoneId.of("UTC")
            )
            val javaTimeShort = formatWithImmutableJavaTime(
                pattern = "MMM d · h:mm a",
                epochMillis = epochMillis,
                locale = Locale.US,
                zoneId = ZoneId.of("UTC")
            )

            assertEquals("Nov 14, 2023 · 10:13 PM", captureDate)
            assertEquals("Nov 14 · 10:13 PM", shortCaptureDate)
            assertEquals(captureDate, javaTimeCapture)
            assertEquals(shortCaptureDate, javaTimeShort)
        } finally {
            Locale.setDefault(originalLocale)
            TimeZone.setDefault(originalZone)
        }
    }

    @Test
    fun timeFormatters_immutableFormatterIsThreadSafeAcrossConcurrentCalls() {
        val epochMillis = 1_700_000_000_000L
        val executor = Executors.newFixedThreadPool(4)
        try {
            val tasks = (0 until 32).map { index ->
                Callable {
                    formatWithImmutableJavaTime(
                        pattern = "MMM d, yyyy · h:mm a",
                        epochMillis = epochMillis + index * 60_000L,
                        locale = Locale.US,
                        zoneId = ZoneId.of("UTC")
                    )
                }
            }
            val results = executor.invokeAll(tasks).map { it.get() }
            assertEquals("Nov 14, 2023 · 10:13 PM", results[0])
            assertEquals("Nov 14, 2023 · 10:14 PM", results[1])
            assertEquals("Nov 14, 2023 · 10:44 PM", results[31])
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun timeFormatters_formatFileSizeFormatsAllUnits() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertEquals("0 KB", formatFileSize(0L))
            assertEquals("1 KB", formatFileSize(512L))
            assertEquals("1.0 MB", formatFileSize(1024L * 1024L))
            assertEquals("2.00 GB", formatFileSize(2L * 1024L * 1024L * 1024L))
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun parseHexColor_handlesValidAndInvalidHexValues() {
        assertEquals(Color(0xFFD6B88C), parseHexColor("#D6B88C"))
        assertEquals(Color(0x80D6B88C), parseHexColor("80D6B88C"))
        val fallback = Color(0xFF112233)
        assertEquals(fallback, parseHexColor("invalid", fallback))
    }
}
