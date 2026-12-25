package com.example

import com.example.data.repository.VaultRepository
import com.example.ui.theme.AlabasterPrimary
import com.example.ui.theme.ChampagneAccent
import com.example.ui.theme.ChampagneContainer
import com.example.ui.theme.ChampagneOnAccent
import com.example.ui.theme.ChampagneOnContainer
import com.example.ui.theme.CharcoalBackground
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.CharcoalSurfaceCard
import com.example.ui.theme.CharcoalSurfaceElevated
import com.example.ui.theme.CharcoalSurfaceHighest
import com.example.ui.theme.ClayContainer
import com.example.ui.theme.ClayOnContainer
import com.example.ui.theme.ClayTertiary
import com.example.ui.theme.MutedError
import com.example.ui.theme.MutedErrorContainer
import com.example.ui.theme.MutedOnError
import com.example.ui.theme.SageContainer
import com.example.ui.theme.SageOnContainer
import com.example.ui.theme.SageSecondary
import com.example.ui.theme.SlateSecondary
import com.example.ui.util.AccessibilityUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying WCAG 2.1 contrast ratios across Archive's dark theme tokens
 * and semantic color-swatch name mappings.
 */
class AccessibilityUnitTest {

    @Test
    fun darkTheme_primaryTextAndSurfacePairsMeetWcagAA() {
        val pairs = listOf(
            "onBackground on background" to (AlabasterPrimary to CharcoalBackground),
            "onSurface on surface" to (AlabasterPrimary to CharcoalSurface),
            "onSurface on surfaceContainer" to (AlabasterPrimary to CharcoalSurfaceCard),
            "onSurface on surfaceContainerHigh" to (AlabasterPrimary to CharcoalSurfaceElevated),
            "onSurface on surfaceContainerHighest" to (AlabasterPrimary to CharcoalSurfaceHighest),
            "onSurfaceVariant on background" to (SlateSecondary to CharcoalBackground),
            "onSurfaceVariant on surface" to (SlateSecondary to CharcoalSurface),
            "onSurfaceVariant on surfaceContainer" to (SlateSecondary to CharcoalSurfaceCard),
            "onSurfaceVariant on surfaceContainerHigh" to (SlateSecondary to CharcoalSurfaceElevated),
            "onSurfaceVariant on surfaceContainerHighest" to (SlateSecondary to CharcoalSurfaceHighest),
            "primary on background" to (ChampagneAccent to CharcoalBackground),
            "primary on surfaceContainer" to (ChampagneAccent to CharcoalSurfaceCard),
            "primary on surfaceContainerHigh" to (ChampagneAccent to CharcoalSurfaceElevated),
            "onPrimary on primary" to (ChampagneOnAccent to ChampagneAccent),
            "onPrimaryContainer on primaryContainer" to (ChampagneOnContainer to ChampagneContainer),
            "primary on primaryContainer" to (ChampagneAccent to ChampagneContainer),
            "secondary on surfaceContainer" to (SageSecondary to CharcoalSurfaceCard),
            "onSecondaryContainer on secondaryContainer" to (SageOnContainer to SageContainer),
            "tertiary on surfaceContainer" to (ClayTertiary to CharcoalSurfaceCard),
            "onTertiaryContainer on tertiaryContainer" to (ClayOnContainer to ClayContainer),
            "error on surfaceContainer" to (MutedError to CharcoalSurfaceCard),
            "onError on error" to (MutedOnError to MutedError),
            "onErrorContainer on errorContainer" to (AlabasterPrimary to MutedErrorContainer)
        )

        pairs.forEach { (label, colors) ->
            val ratio = AccessibilityUtils.contrastRatio(colors.first, colors.second)
            assertTrue(
                "Expected WCAG AA (>= 4.5:1) for $label, but was ${"%.2f".format(ratio)}",
                ratio >= 4.5
            )
        }
    }

    @Test
    fun lowAlphaSecondaryTextRegressesBelowWcagAA() {
        val fullAlphaRatio = AccessibilityUtils.contrastRatio(
            foreground = SlateSecondary,
            background = CharcoalSurfaceCard
        )
        val reducedAlphaRatio = AccessibilityUtils.contrastRatio(
            foreground = SlateSecondary.copy(alpha = 0.70f),
            background = CharcoalSurfaceCard
        )

        assertTrue(fullAlphaRatio >= 4.5)
        assertTrue(reducedAlphaRatio < 4.5)
    }

    @Test
    fun tagColorNameRes_mapsAllDefaultSwatchesToDistinctNamedResources() {
        val mapped = VaultRepository.DEFAULT_TAG_COLORS.map { hex ->
            AccessibilityUtils.tagColorNameRes(hex)
        }
        assertEquals(VaultRepository.DEFAULT_TAG_COLORS.size, mapped.toSet().size)
        mapped.forEach { resId ->
            assertNotEquals(R.string.tag_color_custom, resId)
        }

        // Case-insensitive and whitespace-tolerant lookup
        assertEquals(
            AccessibilityUtils.tagColorNameRes("#D6B88C"),
            AccessibilityUtils.tagColorNameRes("  #d6b88c ")
        )
        assertEquals(
            R.string.tag_color_custom,
            AccessibilityUtils.tagColorNameRes("#123456")
        )
    }
}
