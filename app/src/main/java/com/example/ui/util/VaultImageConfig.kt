package com.example.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Size
import java.io.File

enum class VaultImageTier(
    val targetSize: Size,
    val allowRgb565: Boolean,
    val crossfadeMillis: Int
) {
    CAPTURE_PREVIEW(
        targetSize = Size(280, 280),
        allowRgb565 = true,
        crossfadeMillis = 150
    ),
    PINNED_THUMBNAIL(
        targetSize = Size(480, 480),
        allowRgb565 = true,
        crossfadeMillis = 160
    ),
    CARD_THUMBNAIL(
        targetSize = Size(600, 600),
        allowRgb565 = true,
        crossfadeMillis = 180
    ),
    TRIAGE_PREVIEW(
        targetSize = Size(1080, 1080),
        allowRgb565 = false,
        crossfadeMillis = 180
    ),
    DETAIL_PREVIEW(
        targetSize = Size(1280, 1280),
        allowRgb565 = false,
        crossfadeMillis = 180
    ),
    FULLSCREEN(
        // Bounds decoded bitmap safely below GPU GL_MAX_TEXTURE_SIZE / OOM thresholds
        // while keeping crisp detail for pinch-to-zoom and leaving the original file untouched.
        targetSize = Size(2560, 2560),
        allowRgb565 = false,
        crossfadeMillis = 160
    )
}

@Composable
fun rememberVaultImageRequest(
    data: Any?,
    tier: VaultImageTier
): ImageRequest {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    return remember(data, tier, appContext) {
        ImageRequest.Builder(appContext)
            .data(data)
            .size(tier.targetSize)
            .precision(Precision.INEXACT)
            .allowRgb565(tier.allowRgb565)
            .diskCachePolicy(CachePolicy.DISABLED)
            .networkCachePolicy(CachePolicy.DISABLED)
            .crossfade(tier.crossfadeMillis)
            .build()
    }
}

/**
 * Pure-JVM helpers for verifying image headers and bounded decode sizing.
 */
object ImageFileValidator {
    private val heifBrands = setOf("heic", "heix", "hevc", "hevx", "mif1", "msf1", "avif", "avis")

    fun hasSupportedImageSignature(headerBytes: ByteArray): Boolean {
        if (headerBytes.size < 4) return false

        // JPEG: FF D8 FF
        if (headerBytes[0] == 0xFF.toByte() &&
            headerBytes[1] == 0xD8.toByte() &&
            headerBytes[2] == 0xFF.toByte()
        ) {
            return true
        }

        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (headerBytes.size >= 8 &&
            headerBytes[0] == 0x89.toByte() &&
            headerBytes[1] == 0x50.toByte() &&
            headerBytes[2] == 0x4E.toByte() &&
            headerBytes[3] == 0x47.toByte() &&
            headerBytes[4] == 0x0D.toByte() &&
            headerBytes[5] == 0x0A.toByte() &&
            headerBytes[6] == 0x1A.toByte() &&
            headerBytes[7] == 0x0A.toByte()
        ) {
            return true
        }

        // GIF: GIF87a or GIF89a
        if (headerBytes.size >= 6) {
            val prefix = headerBytes.copyOfRange(0, 6).decodeToString()
            if (prefix == "GIF87a" || prefix == "GIF89a") return true
        }

        // WebP: RIFF....WEBP
        if (headerBytes.size >= 12) {
            val riff = headerBytes.copyOfRange(0, 4).decodeToString()
            val webp = headerBytes.copyOfRange(8, 12).decodeToString()
            if (riff == "RIFF" && webp == "WEBP") return true
        }

        // BMP: BM
        if (headerBytes[0] == 0x42.toByte() && headerBytes[1] == 0x4D.toByte()) {
            return true
        }

        // ISO BMFF (HEIC / HEIF / AVIF): ....ftyp<brand>
        if (headerBytes.size >= 12) {
            val boxType = headerBytes.copyOfRange(4, 8).decodeToString()
            val majorBrand = headerBytes.copyOfRange(8, 12).decodeToString().lowercase()
            if (boxType == "ftyp" && majorBrand in heifBrands) return true
        }

        return false
    }

    fun calculateInSampleSize(
        sourceWidth: Int,
        sourceHeight: Int,
        maxTargetWidth: Int,
        maxTargetHeight: Int
    ): Int {
        if (sourceWidth <= 0 || sourceHeight <= 0 || maxTargetWidth <= 0 || maxTargetHeight <= 0) {
            return 1
        }
        var inSampleSize = 1
        while (
            (sourceWidth / (inSampleSize * 2)) >= maxTargetWidth ||
            (sourceHeight / (inSampleSize * 2)) >= maxTargetHeight
        ) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    fun isUsableLocalFile(file: File?): Boolean =
        file != null && file.exists() && file.isFile && file.length() > 0L

    fun resolvePreviewData(data: Any?): Any? = when (data) {
        null -> null
        is File -> if (isUsableLocalFile(data)) data else null
        is String -> data.takeIf { it.isNotBlank() }
        else -> data
    }

    fun computeBoundedAspectRatio(
        sourceWidth: Int,
        sourceHeight: Int,
        minRatio: Float = 0.72f,
        maxRatio: Float = 1.65f,
        fallbackRatio: Float = 4f / 3f
    ): Float {
        if (sourceWidth <= 0 || sourceHeight <= 0) return fallbackRatio
        val raw = sourceWidth.toFloat() / sourceHeight.toFloat()
        return raw.coerceIn(minRatio, maxRatio)
    }
}
