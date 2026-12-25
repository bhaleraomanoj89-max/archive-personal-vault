package com.example.ui.util

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Color
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private const val PATTERN_MONTH_DAY = "MMM d"
private const val PATTERN_CAPTURE_DATE = "MMM d, yyyy · h:mm a"
private const val PATTERN_SHORT_CAPTURE_DATE = "MMM d · h:mm a"

@RequiresApi(Build.VERSION_CODES.O)
private object JavaTimeFormatters {
    val monthDay: DateTimeFormatter = DateTimeFormatter.ofPattern(PATTERN_MONTH_DAY)
    val captureDate: DateTimeFormatter = DateTimeFormatter.ofPattern(PATTERN_CAPTURE_DATE)
    val shortCaptureDate: DateTimeFormatter = DateTimeFormatter.ofPattern(PATTERN_SHORT_CAPTURE_DATE)

    fun format(
        formatter: DateTimeFormatter,
        epochMillis: Long,
        locale: Locale = Locale.getDefault(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String = formatter
        .withLocale(locale)
        .withZone(zoneId)
        .format(Instant.ofEpochMilli(epochMillis))
}

private class LegacyThreadLocalFormatter(private val pattern: String) {
    private val holder = ThreadLocal<Triple<Locale, TimeZone, SimpleDateFormat>>()

    fun format(
        epochMillis: Long,
        locale: Locale = Locale.getDefault(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val current = holder.get()
        val sdf = if (current != null && current.first == locale && current.second == timeZone) {
            current.third
        } else {
            SimpleDateFormat(pattern, locale).apply {
                this.timeZone = timeZone
            }.also { holder.set(Triple(locale, timeZone, it)) }
        }
        return sdf.format(Date(epochMillis))
    }
}

private val legacyMonthDayFormatter = LegacyThreadLocalFormatter(PATTERN_MONTH_DAY)
private val legacyCaptureDateFormatter = LegacyThreadLocalFormatter(PATTERN_CAPTURE_DATE)
private val legacyShortCaptureDateFormatter = LegacyThreadLocalFormatter(PATTERN_SHORT_CAPTURE_DATE)

@RequiresApi(Build.VERSION_CODES.O)
internal fun formatWithImmutableJavaTime(
    pattern: String,
    epochMillis: Long,
    locale: Locale = Locale.getDefault(),
    zoneId: ZoneId = ZoneId.systemDefault()
): String {
    val formatter = when (pattern) {
        PATTERN_MONTH_DAY -> JavaTimeFormatters.monthDay
        PATTERN_CAPTURE_DATE -> JavaTimeFormatters.captureDate
        else -> JavaTimeFormatters.shortCaptureDate
    }
    return JavaTimeFormatters.format(formatter, epochMillis, locale, zoneId)
}

fun formatRelativeTimestamp(epochMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
    val diff = (nowMillis - epochMillis).coerceAtLeast(0L)
    val minute = 60_000L
    val hour = 60 * minute
    val day = 24 * hour

    return when {
        diff < minute -> "Just now"
        diff < hour -> "${diff / minute}m ago"
        diff < day -> "${diff / hour}h ago"
        diff < 7 * day -> "${diff / day}d ago"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
            JavaTimeFormatters.format(JavaTimeFormatters.monthDay, epochMillis)
        }
        else -> legacyMonthDayFormatter.format(epochMillis)
    }
}

fun formatCaptureDate(epochMillis: Long): String {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        JavaTimeFormatters.format(JavaTimeFormatters.captureDate, epochMillis)
    } else {
        legacyCaptureDateFormatter.format(epochMillis)
    }
}

fun formatShortCaptureDate(epochMillis: Long): String {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        JavaTimeFormatters.format(JavaTimeFormatters.shortCaptureDate, epochMillis)
    } else {
        legacyShortCaptureDateFormatter.format(epochMillis)
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.getDefault(), "%.0f KB", kb.coerceAtLeast(1.0))
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.getDefault(), "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.getDefault(), "%.2f GB", gb)
}

fun parseHexColor(hex: String, fallback: Color = Color(0xFFD6B88C)): Color {
    return runCatching {
        val cleaned = hex.trim().removePrefix("#")
        val parsed = when (cleaned.length) {
            6 -> 0xFF000000L or cleaned.toLong(16)
            8 -> cleaned.toLong(16)
            else -> return fallback
        }
        Color(parsed)
    }.getOrDefault(fallback)
}
