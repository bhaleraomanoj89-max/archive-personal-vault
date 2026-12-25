package com.example

import coil.size.Dimension
import coil.size.pxOrElse
import com.example.domain.util.UrlDetector
import com.example.ui.util.ImageFileValidator
import com.example.ui.util.VaultImageTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * JVM unit tests for Phase A3: URL detection, offline link preview normalization,
 * image signature validation, and large-image subsampling invariants.
 */
class UrlAndImageUnitTest {

    @Test
    fun urlDetector_detectsUrlsWithAndWithoutSchemeAndWww() {
        val withHttps = UrlDetector.extractFirstLink("https://www.example.com/guide")
        assertNotNull(withHttps)
        assertEquals("https://www.example.com/guide", withHttps!!.url)
        assertEquals("example.com", withHttps.domain)

        val withoutWww = UrlDetector.extractFirstLink("https://example.com/guide")
        assertNotNull(withoutWww)
        assertEquals("https://example.com/guide", withoutWww!!.url)
        assertEquals("example.com", withoutWww.domain)

        val schemelessWww = UrlDetector.extractFirstLink("Open www.example.com/articles/vault later.")
        assertNotNull(schemelessWww)
        assertEquals("www.example.com/articles/vault", schemelessWww!!.url)
        assertEquals("https://www.example.com/articles/vault", schemelessWww.normalizedUrl)
        assertEquals("example.com", schemelessWww.domain)
        assertEquals("Open later.", schemelessWww.surroundingText)

        val schemelessBare = UrlDetector.extractFirstLink("See developer.android.com/jetpack/compose")
        assertNotNull(schemelessBare)
        assertEquals("developer.android.com/jetpack/compose", schemelessBare!!.url)
        assertEquals("https://developer.android.com/jetpack/compose", schemelessBare.normalizedUrl)
        assertEquals("developer.android.com", schemelessBare.domain)
    }

    @Test
    fun urlDetector_preservesQueryParametersFragmentsAndPorts() {
        val queryAndFragment = UrlDetector.extractFirstLink(
            "Reference: https://example.com/search?q=vault+notes&filter[tag]=kotlin&sort=desc#top-results!"
        )
        assertNotNull(queryAndFragment)
        assertEquals(
            "https://example.com/search?q=vault+notes&filter[tag]=kotlin&sort=desc#top-results",
            queryAndFragment!!.url
        )
        assertEquals("example.com", queryAndFragment.domain)

        val withPort = UrlDetector.extractFirstLink("Local server at https://example.com:8443/dashboard?tab=1")
        assertNotNull(withPort)
        assertEquals("https://example.com:8443/dashboard?tab=1", withPort!!.url)
        assertEquals("example.com", withPort.domain)

        val localhostWithPort = UrlDetector.extractFirstLink("Dev UI http://localhost:8080/api/v1")
        assertNotNull(localhostWithPort)
        assertEquals("http://localhost:8080/api/v1", localhostWithPort!!.url)
        assertEquals("localhost", localhostWithPort.domain)
    }

    @Test
    fun urlDetector_supportsInternationalizedDomainNames() {
        val unicodeDomain = UrlDetector.extractFirstLink("City portal: https://münchen.de/rathaus?lang=de")
        assertNotNull(unicodeDomain)
        assertEquals("https://münchen.de/rathaus?lang=de", unicodeDomain!!.url)
        assertEquals("münchen.de", unicodeDomain.domain)
        assertTrue(unicodeDomain.normalizedUrl.startsWith("https://xn--mnchen-3ya.de/rathaus"))

        val schemelessUnicode = UrlDetector.extractFirstLink("Visit münchen.de/info today")
        assertNotNull(schemelessUnicode)
        assertEquals("münchen.de/info", schemelessUnicode!!.url)
        assertEquals("münchen.de", schemelessUnicode.domain)

        val punycode = UrlDetector.extractFirstLink("https://xn--mnchen-3ya.de/info")
        assertNotNull(punycode)
        assertEquals("münchen.de", punycode!!.domain)
    }

    @Test
    fun urlDetector_handlesTrailingPunctuationAndBalancedParentheses() {
        val balancedWiki = UrlDetector.extractFirstLink(
            "Read https://en.wikipedia.org/wiki/Kotlin_(programming_language) tonight."
        )
        assertNotNull(balancedWiki)
        assertEquals(
            "https://en.wikipedia.org/wiki/Kotlin_(programming_language)",
            balancedWiki!!.url
        )
        assertEquals("Read tonight.", balancedWiki.surroundingText)

        val wrappedInParens = UrlDetector.extractFirstLink(
            "Docs (see https://en.wikipedia.org/wiki/Kotlin_(programming_language)), ok?"
        )
        assertNotNull(wrappedInParens)
        assertEquals(
            "https://en.wikipedia.org/wiki/Kotlin_(programming_language)",
            wrappedInParens!!.url
        )

        val quotedTrailing = UrlDetector.extractFirstLink("Check \"https://example.com/a/b?x=1\", please!")
        assertNotNull(quotedTrailing)
        assertEquals("https://example.com/a/b?x=1", quotedTrailing!!.url)
    }

    @Test
    fun urlDetector_preservesEmbeddedLongTextContextWithoutFalsePositives() {
        val embedded = UrlDetector.extractFirstLink(
            "Meeting notes:\nCompare architecture drafts at https://docs.example.com/arch/v2?tab=spec#overview before Friday."
        )
        assertNotNull(embedded)
        assertEquals("https://docs.example.com/arch/v2?tab=spec#overview", embedded!!.url)
        assertEquals(
            "Meeting notes:\nCompare architecture drafts at before Friday.",
            embedded.surroundingText
        )

        // Ordinary text, filenames, versions, emails, and typos must NOT trigger link extraction
        assertNull(UrlDetector.extractFirstLink("Just a plain note about version v1.2.3 and e.g. details."))
        assertNull(UrlDetector.extractFirstLink("Inspect MainActivity.kt, notes.txt, and archive-backup.zip."))
        assertNull(UrlDetector.extractFirstLink("Email support@example.com or hello@archive.org tomorrow."))
        assertNull(UrlDetector.extractFirstLink("Finished section 12.34 before Mr.Smith arrived."))
        assertNull(UrlDetector.extractFirstLink("hello.world is plain text without a web TLD."))
    }

    @Test
    fun urlDetector_rejectsInvalidAndIncompleteUrls() {
        val invalidInputs = listOf(
            "",
            "   ",
            "https://",
            "http://",
            "https://.",
            "https://..com",
            "https://.example.com",
            "https://example.",
            "https://-bad.com",
            "https://bad-.com",
            "https://foo..bar.com",
            "https://example.com:0",
            "https://example.com:99999",
            "https://example.com:abc",
            "ftp://example.com/file",
            "javascript:alert(1)",
            "mailto:user@example.com",
            "www.",
            ".com"
        )
        invalidInputs.forEach { candidate ->
            assertFalse("Expected invalid HTTP URL for '$candidate'", UrlDetector.isValidHttpUrl(candidate))
            assertFalse("Expected invalid Web URL for '$candidate'", UrlDetector.isValidWebUrl(candidate))
            assertNull("Expected null normalized URL for '$candidate'", UrlDetector.normalizeUrl(candidate))
        }
    }

    @Test
    fun urlDetector_buildsReliableOfflineLinkPreviewMetadata() {
        val schemelessPreview = UrlDetector.buildOfflinePreview("WWW.Example.COM:8443/docs/getting-started?v=2#intro")
        assertTrue(schemelessPreview.isValid)
        assertEquals("https://www.example.com:8443/docs/getting-started?v=2#intro", schemelessPreview.normalizedUrl)
        assertEquals("example.com:8443", schemelessPreview.displayHost)
        assertEquals("Getting started", schemelessPreview.displayTitle)
        assertEquals("/docs/getting-started", schemelessPreview.displayPath)

        val customTitlePreview = UrlDetector.buildOfflinePreview(
            rawUrl = "https://kotlinlang.org/docs/coroutines-overview.html",
            storedTitle = "Custom Coroutines Note"
        )
        assertEquals("Custom Coroutines Note", customTitlePreview.displayTitle)
        assertEquals("kotlinlang.org", customTitlePreview.displayHost)

        val invalidPreview = UrlDetector.buildOfflinePreview("not a valid url", storedTitle = "")
        assertFalse(invalidPreview.isValid)
        assertNull(invalidPreview.normalizedUrl)
        assertEquals("", invalidPreview.displayHost)
        assertEquals("not a valid url", invalidPreview.displayTitle)
    }

    @Test
    fun imageFileValidator_detectsSupportedImageSignaturesAndRejectsCorruptOrTextData() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val gif = "GIF89a\u0001\u0000".encodeToByteArray()
        val webp = "RIFF\u0024\u0000\u0000\u0000WEBP".encodeToByteArray()
        val bmp = byteArrayOf(0x42, 0x4D, 0x10, 0x00)
        val heic = byteArrayOf(0x00, 0x00, 0x00, 0x18) + "ftypheic".encodeToByteArray()

        assertTrue(ImageFileValidator.hasSupportedImageSignature(jpeg))
        assertTrue(ImageFileValidator.hasSupportedImageSignature(png))
        assertTrue(ImageFileValidator.hasSupportedImageSignature(gif))
        assertTrue(ImageFileValidator.hasSupportedImageSignature(webp))
        assertTrue(ImageFileValidator.hasSupportedImageSignature(bmp))
        assertTrue(ImageFileValidator.hasSupportedImageSignature(heic))

        assertFalse(ImageFileValidator.hasSupportedImageSignature(byteArrayOf()))
        assertFalse(ImageFileValidator.hasSupportedImageSignature(byteArrayOf(0x00, 0x01)))
        assertFalse(ImageFileValidator.hasSupportedImageSignature("Not an image file".encodeToByteArray()))
        assertFalse(ImageFileValidator.hasSupportedImageSignature("%PDF-1.7\n".encodeToByteArray()))
    }

    @Test
    fun imageSubsamplingAndTiers_capLargeImageMemoryWhilePreservingDetail() {
        // 50MP camera photo (8160 x 6120) -> thumbnail must downsample heavily (8x),
        // fullscreen caps cleanly within 2560px bound (4x).
        val thumbSample = ImageFileValidator.calculateInSampleSize(8160, 6120, 600, 600)
        val fullscreenSample = ImageFileValidator.calculateInSampleSize(8160, 6120, 2560, 2560)
        val smallIconSample = ImageFileValidator.calculateInSampleSize(320, 240, 600, 600)

        assertEquals(8, thumbSample)
        assertEquals(2, fullscreenSample)
        assertEquals(1, smallIconSample)
        assertEquals(1, ImageFileValidator.calculateInSampleSize(0, 0, 600, 600))

        // Verify all tiers use bounded pixel dimensions (no unbounded ORIGINAL OOM risk)
        VaultImageTier.entries.forEach { tier ->
            val widthPx = (tier.targetSize.width as? Dimension.Pixels)?.pxOrElse { 0 } ?: 0
            val heightPx = (tier.targetSize.height as? Dimension.Pixels)?.pxOrElse { 0 } ?: 0
            assertTrue("${tier.name} width must be bounded <= 2560", widthPx in 1..2560)
            assertTrue("${tier.name} height must be bounded <= 2560", heightPx in 1..2560)
        }

        assertTrue(VaultImageTier.CARD_THUMBNAIL.allowRgb565)
        assertTrue(VaultImageTier.PINNED_THUMBNAIL.allowRgb565)
        assertTrue(VaultImageTier.CAPTURE_PREVIEW.allowRgb565)
        assertFalse(VaultImageTier.DETAIL_PREVIEW.allowRgb565)
        assertFalse(VaultImageTier.FULLSCREEN.allowRgb565)
    }

    @Test
    fun urlDetector_formatsCompactPathAndHandlesExtremelyLongOrMalformedUrls() {
        val longDeepUrl = "https://www.github.com/android/architecture-samples/blob/main/app/src/main/java/TodoRepository.kt?utm_source=feed&utm_medium=social&ref=very_long_tracking_token_123456"
        val deepPreview = UrlDetector.buildOfflinePreview(longDeepUrl)

        assertTrue(deepPreview.isValid)
        assertEquals("github.com", deepPreview.displayHost)
        assertEquals("/android/…/TodoRepository.kt", deepPreview.compactPath)
        assertEquals("github.com/android/…/TodoRepository.kt", deepPreview.compactDisplayUrl)
        assertEquals(longDeepUrl, deepPreview.rawUrl)
        assertEquals(longDeepUrl, deepPreview.normalizedUrl)

        val extremelyLongMalformed = "not-a-valid-url-" + "x".repeat(120)
        val malformedPreview = UrlDetector.buildOfflinePreview(extremelyLongMalformed)
        assertFalse(malformedPreview.isValid)
        assertNull(malformedPreview.compactPath)
        assertTrue(malformedPreview.compactDisplayUrl.length <= 72)
        assertTrue(malformedPreview.compactDisplayUrl.endsWith("…"))
        assertEquals(extremelyLongMalformed, malformedPreview.rawUrl)
    }

    @Test
    fun imageFileValidator_preValidatesMissingZeroByteAndValidLocalFilesAndBoundsAspectRatios() {
        val tempDir = Files.createTempDirectory("archive_b3_test").toFile()
        try {
            val missing = File(tempDir, "missing.jpg")
            val emptyFile = File(tempDir, "empty.jpg").apply { createNewFile() }
            val validFile = File(tempDir, "valid.jpg").apply {
                writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()))
            }

            assertFalse(ImageFileValidator.isUsableLocalFile(null))
            assertFalse(ImageFileValidator.isUsableLocalFile(missing))
            assertFalse(ImageFileValidator.isUsableLocalFile(emptyFile))
            assertFalse(ImageFileValidator.isUsableLocalFile(tempDir))
            assertTrue(ImageFileValidator.isUsableLocalFile(validFile))

            assertNull(ImageFileValidator.resolvePreviewData(missing))
            assertNull(ImageFileValidator.resolvePreviewData(emptyFile))
            assertNull(ImageFileValidator.resolvePreviewData("   "))
            assertEquals(validFile, ImageFileValidator.resolvePreviewData(validFile))

            // Aspect ratio bounds across portrait, square, landscape, extreme panoramic, and invalid dims
            assertEquals(0.75f, ImageFileValidator.computeBoundedAspectRatio(900, 1200), 0.001f)
            assertEquals(1.0f, ImageFileValidator.computeBoundedAspectRatio(1000, 1000), 0.001f)
            assertEquals(0.72f, ImageFileValidator.computeBoundedAspectRatio(200, 2000), 0.001f)
            assertEquals(1.65f, ImageFileValidator.computeBoundedAspectRatio(4000, 800), 0.001f)
            assertEquals(4f / 3f, ImageFileValidator.computeBoundedAspectRatio(0, 100), 0.001f)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
