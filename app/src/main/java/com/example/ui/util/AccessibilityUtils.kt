package com.example.ui.util

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.example.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

object AccessibilityUtils {

    @StringRes
    fun tagColorNameRes(hex: String): Int = when (hex.trim().uppercase()) {
        "#D6B88C" -> R.string.tag_color_champagne_gold
        "#8EA89B" -> R.string.tag_color_sage_green
        "#C98A7A" -> R.string.tag_color_terracotta_clay
        "#8C9DB5" -> R.string.tag_color_slate_blue
        "#B39CB8" -> R.string.tag_color_muted_lavender
        "#A8A27E" -> R.string.tag_color_warm_olive
        else -> R.string.tag_color_custom
    }

    /**
     * Computes WCAG 2.1 relative luminance for an sRGB [Color].
     */
    fun relativeLuminance(color: Color): Double {
        fun linearize(channel: Float): Double {
            val c = channel.toDouble().coerceIn(0.0, 1.0)
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linearize(color.red) +
            0.7152 * linearize(color.green) +
            0.0722 * linearize(color.blue)
    }

    /**
     * Computes WCAG 2.1 contrast ratio between [foreground] and [background].
     * Supports translucent [foreground] alpha composited over opaque [background].
     */
    fun contrastRatio(foreground: Color, background: Color): Double {
        val alpha = foreground.alpha.coerceIn(0f, 1f)
        val composited = if (alpha < 1f) {
            Color(
                red = foreground.red * alpha + background.red * (1f - alpha),
                green = foreground.green * alpha + background.green * (1f - alpha),
                blue = foreground.blue * alpha + background.blue * (1f - alpha),
                alpha = 1f
            )
        } else {
            foreground
        }
        val l1 = relativeLuminance(composited)
        val l2 = relativeLuminance(background)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }
}
