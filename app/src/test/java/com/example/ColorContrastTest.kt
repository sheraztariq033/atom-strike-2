package com.example

import androidx.compose.ui.graphics.Color
import com.example.data.BattleMap
import com.example.ui.TACTICAL_BADGE_MAX_FILL_ALPHA
import com.example.ui.TACTICAL_BADGE_MIN_FILL_ALPHA
import com.example.ui.TacticalBadgeTextColor
import com.example.ui.theme.AegisCyan
import com.example.ui.theme.AtomStrikeColorScheme
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonGlass
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.HudTextMuted
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.ObsidianBackdrop
import com.example.ui.theme.OrdnanceAmber
import com.example.ui.theme.PrototypeGold
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.SupplyEmerald
import com.example.ui.theme.WarheadOrange
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Verifies WCAG 2.2 AA contrast thresholds for every shared theme token pair,
 * interactive border surface pairing, tinted badge/tab pairing, and all eight
 * [BattleMap] accent badges.
 */
class ColorContrastTest {
    private companion object {
        const val MIN_NORMAL_TEXT_CONTRAST = 4.5
        const val MIN_NON_TEXT_CONTRAST = 3.0
    }

    @Test
    fun materialColorSchemePairs_meetWcagAaNormalTextContrast() {
        val scheme = AtomStrikeColorScheme
        val pairs =
            listOf(
                "onPrimary on primary" to (scheme.onPrimary to scheme.primary),
                "onPrimaryContainer on primaryContainer" to (scheme.onPrimaryContainer to scheme.primaryContainer),
                "onSecondary on secondary" to (scheme.onSecondary to scheme.secondary),
                "onSecondaryContainer on secondaryContainer" to (scheme.onSecondaryContainer to scheme.secondaryContainer),
                "onTertiary on tertiary" to (scheme.onTertiary to scheme.tertiary),
                "onError on error" to (scheme.onError to scheme.error),
                "onBackground on background" to (scheme.onBackground to scheme.background),
                "onSurface on surface" to (scheme.onSurface to scheme.surface),
                "onSurfaceVariant on surfaceVariant" to (scheme.onSurfaceVariant to scheme.surfaceVariant),
            )

        for ((label, pair) in pairs) {
            assertContrastAtLeast(label, pair.first, pair.second, MIN_NORMAL_TEXT_CONTRAST)
        }
    }

    @Test
    fun hudTextTokens_meetWcagAaContrastOnAllDarkSurfaces() {
        val carbonGlassOpaque = compositeOver(CarbonGlass, ObsidianBackdrop)
        val carbonElevated85 = compositeOver(CarbonElevated.copy(alpha = 0.85f), ObsidianBackdrop)

        val surfaces =
            listOf(
                "ObsidianBackdrop" to ObsidianBackdrop,
                "CarbonSurface" to CarbonSurface,
                "CarbonElevated" to CarbonElevated,
                "CarbonElevated@85%" to carbonElevated85,
                "CarbonGlass" to carbonGlassOpaque,
            )
        val textTokens =
            listOf(
                "HudTextPrimary" to HudTextPrimary,
                "HudTextSecondary" to HudTextSecondary,
                "HudTextMuted" to HudTextMuted,
            )

        for ((textName, textColor) in textTokens) {
            for ((surfaceName, surfaceColor) in surfaces) {
                assertContrastAtLeast(
                    "$textName on $surfaceName",
                    textColor,
                    surfaceColor,
                    MIN_NORMAL_TEXT_CONTRAST,
                )
            }
        }
    }

    @Test
    fun carbonBorderAndOutline_meetWcagAaNonTextContrast() {
        val carbonGlassOpaque = compositeOver(CarbonGlass, ObsidianBackdrop)
        val carbonBorder75OnGlass = compositeOver(CarbonBorder.copy(alpha = 0.75f), carbonGlassOpaque)

        val borderPairs =
            listOf(
                "CarbonBorder on CarbonElevated" to (CarbonBorder to CarbonElevated),
                "CarbonBorder on CarbonSurface" to (CarbonBorder to CarbonSurface),
                "CarbonBorder on CarbonGlass" to (CarbonBorder to carbonGlassOpaque),
                "CarbonBorder@75% on CarbonGlass" to (carbonBorder75OnGlass to carbonGlassOpaque),
                "scheme.outline on scheme.surface" to (AtomStrikeColorScheme.outline to AtomStrikeColorScheme.surface),
                "scheme.outline on scheme.surfaceVariant" to (AtomStrikeColorScheme.outline to AtomStrikeColorScheme.surfaceVariant),
            )

        for ((label, pair) in borderPairs) {
            assertContrastAtLeast(label, pair.first, pair.second, MIN_NON_TEXT_CONTRAST)
        }
    }

    @Test
    fun tacticalBadgesAndSelectedCodexTabs_meetWcagAaContrast() {
        val codexCardSurface = compositeOver(CarbonElevated.copy(alpha = 0.92f), CarbonSurface)
        val accents =
            listOf(
                "SignalCrimson" to SignalCrimson,
                "WarheadOrange" to WarheadOrange,
                "OrdnanceAmber" to OrdnanceAmber,
                "AegisCyan" to AegisCyan,
                "SupplyEmerald" to SupplyEmerald,
                "PrototypeGold" to PrototypeGold,
            )
        val fillAlphas = listOf(TACTICAL_BADGE_MIN_FILL_ALPHA, 0.18f, 0.20f, TACTICAL_BADGE_MAX_FILL_ALPHA)

        for ((accentName, accentColor) in accents) {
            for (alpha in fillAlphas) {
                val badgeBgOnCard = compositeOver(accentColor.copy(alpha = alpha), codexCardSurface)
                assertContrastAtLeast(
                    "TacticalBadgeTextColor on $accentName@${(alpha * 100).toInt()}% (Codex card)",
                    TacticalBadgeTextColor,
                    badgeBgOnCard,
                    MIN_NORMAL_TEXT_CONTRAST,
                )

                val tabBgOnSurface = compositeOver(accentColor.copy(alpha = alpha), CarbonSurface)
                assertContrastAtLeast(
                    "HudTextPrimary on $accentName@${(alpha * 100).toInt()}% (Codex tab)",
                    HudTextPrimary,
                    tabBgOnSurface,
                    MIN_NORMAL_TEXT_CONTRAST,
                )
            }
        }
    }

    @Test
    fun allEightBattleMapAccentBadges_meetWcagAaContrast() {
        val carbonGlassOpaque = compositeOver(CarbonGlass, ObsidianBackdrop)
        assertTrue("Expected 8 BattleMap entries", BattleMap.entries.size == 8)

        for (map in BattleMap.entries) {
            val accent = Color(map.accentHex.toInt())

            // Tactical bonus badge rendered on selected (CarbonElevated) and unselected (CarbonGlass) cards
            val selectedBadgeBg = compositeOver(accent.copy(alpha = TACTICAL_BADGE_MIN_FILL_ALPHA), CarbonElevated)
            assertContrastAtLeast(
                "${map.name} TacticalBadge (selected card)",
                TacticalBadgeTextColor,
                selectedBadgeBg,
                MIN_NORMAL_TEXT_CONTRAST,
            )

            val unselectedBadgeBg = compositeOver(accent.copy(alpha = TACTICAL_BADGE_MIN_FILL_ALPHA), carbonGlassOpaque)
            assertContrastAtLeast(
                "${map.name} TacticalBadge (unselected card)",
                TacticalBadgeTextColor,
                unselectedBadgeBg,
                MIN_NORMAL_TEXT_CONTRAST,
            )

            // Deploy button preserves ObsidianBackdrop text on solid map accent
            assertContrastAtLeast(
                "${map.name} deploy button (ObsidianBackdrop on accent)",
                ObsidianBackdrop,
                accent,
                MIN_NORMAL_TEXT_CONTRAST,
            )
        }
    }

    private fun assertContrastAtLeast(
        label: String,
        foreground: Color,
        background: Color,
        minimumRatio: Double,
    ) {
        val opaqueBg = if (background.alpha < 1f) compositeOver(background, ObsidianBackdrop) else background
        val opaqueFg = if (foreground.alpha < 1f) compositeOver(foreground, opaqueBg) else foreground
        val ratio = contrastRatio(opaqueFg, opaqueBg)
        assertTrue(
            "$label contrast ${"%.2f".format(ratio)}:1 is below WCAG minimum ${"%.1f".format(minimumRatio)}:1",
            ratio >= minimumRatio,
        )
    }

    private fun compositeOver(
        foreground: Color,
        background: Color,
    ): Color {
        val fgAlpha = foreground.alpha
        val bgAlpha = background.alpha
        val outAlpha = fgAlpha + bgAlpha * (1f - fgAlpha)
        if (outAlpha <= 0f) return Color.Transparent
        val r = (foreground.red * fgAlpha + background.red * bgAlpha * (1f - fgAlpha)) / outAlpha
        val g = (foreground.green * fgAlpha + background.green * bgAlpha * (1f - fgAlpha)) / outAlpha
        val b = (foreground.blue * fgAlpha + background.blue * bgAlpha * (1f - fgAlpha)) / outAlpha
        return Color(red = r, green = g, blue = b, alpha = outAlpha)
    }

    private fun contrastRatio(
        color1: Color,
        color2: Color,
    ): Double {
        val l1 = relativeLuminance(color1)
        val l2 = relativeLuminance(color2)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(color: Color): Double {
        val r = linearizeChannel(color.red.toDouble())
        val g = linearizeChannel(color.green.toDouble())
        val b = linearizeChannel(color.blue.toDouble())
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun linearizeChannel(channel: Double): Double =
        if (channel <= 0.04045) {
            channel / 12.92
        } else {
            ((channel + 0.055) / 1.055).pow(2.4)
        }
}
