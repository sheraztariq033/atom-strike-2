package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.BattleMap
import com.example.data.CareerProfile
import com.example.data.DifficultyMode
import com.example.data.UpgradeCatalog
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.ui.CombatHud
import com.example.ui.LocalReducedMotion
import com.example.ui.PauseOverlay
import com.example.ui.TitleOverlay
import com.example.ui.UpgradeDraftOverlay
import com.example.ui.theme.AtomStrikeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScalableUiFontScaleInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Composable
    private fun ScaledLandscapeContainer(
        fontScale: Float,
        content: @Composable () -> Unit,
    ) {
        AtomStrikeTheme {
            CompositionLocalProvider(
                LocalReducedMotion provides true,
                LocalDensity provides Density(density = 2f, fontScale = fontScale),
            ) {
                Box(modifier = Modifier.size(width = 800.dp, height = 360.dp)) {
                    content()
                }
            }
        }
    }

    private fun assertMinTouchHeight(
        tag: String,
        minDp: Dp = 48.dp,
    ) {
        val bounds = composeRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
        assertTrue(
            "Expected '$tag' height (${bounds.height}) >= $minDp",
            bounds.height >= minDp - 0.5.dp,
        )
    }

    @Test
    fun titleOverlay_isOperableAndMeetsTouchTargetsAt2x() {
        var playClicks = 0
        composeRule.setContent {
            ScaledLandscapeContainer(fontScale = 2.0f) {
                TitleOverlay(
                    profile = CareerProfile(highestScore = 100_000, highestWave = 10, totalKills = 300),
                    selectedMap = BattleMap.TOKYO,
                    selectedDifficulty = DifficultyMode.STANDARD,
                    reducedMotionEnabled = true,
                    onSelectDifficulty = {},
                    onPlayNow = { playClicks++ },
                    onOpenMaps = {},
                    onOpenArmory = {},
                    onOpenCodex = {},
                    onOpenLeaderboard = {},
                    onToggleSfx = {},
                    onToggleHaptics = {},
                    onToggleReducedMotion = {},
                )
            }
        }

        composeRule.onNodeWithTag("title_map_banner").performScrollTo()
        assertMinTouchHeight("title_map_banner")
        composeRule.onNodeWithTag("play_now_button").performScrollTo()
        assertMinTouchHeight("play_now_button")
        composeRule.onNodeWithTag("play_now_button").performClick()
        assertEquals(1, playClicks)
    }

    @Test
    fun combatHud_controlsMeetTouchTargetsAt2x() {
        composeRule.setContent {
            ScaledLandscapeContainer(fontScale = 2.0f) {
                CombatHud(
                    hud =
                        GameHudState(
                            phase = GamePhase.PLAYING,
                            empCharge = 1f,
                            laserCharge = 1f,
                            nukeCharge = 1f,
                        ),
                    sfxEnabled = true,
                    onPause = {},
                    onToggleSfx = {},
                    onFireSuperweapon = {},
                    onSelectWarhead = {},
                )
            }
        }

        assertMinTouchHeight("warhead_thermobaric")
        assertMinTouchHeight("superweapon_emp_pulse")
        assertMinTouchHeight("superweapon_orbital_laser")
        assertMinTouchHeight("superweapon_atom_strike")
    }

    @Test
    fun pauseAndDraftOverlays_scrollToActionsAt2x() {
        var resumed = 0
        composeRule.setContent {
            ScaledLandscapeContainer(fontScale = 2.0f) {
                PauseOverlay(
                    sfxEnabled = true,
                    hapticsEnabled = true,
                    reducedMotionEnabled = true,
                    systemReducedMotion = false,
                    onToggleSfx = {},
                    onToggleHaptics = {},
                    onToggleReducedMotion = {},
                    onResume = { resumed++ },
                    onRestart = {},
                    onReturnMenu = {},
                )
            }
        }

        composeRule.onNodeWithTag("resume_button").performScrollTo().assertIsDisplayed()
        assertMinTouchHeight("resume_button")
        composeRule.onNodeWithTag("resume_button").performClick()
        assertEquals(1, resumed)
    }

    @Test
    fun upgradeDraftOverlay_scrollsToSkipButtonAt2x() {
        var skipped = 0
        composeRule.setContent {
            ScaledLandscapeContainer(fontScale = 2.0f) {
                UpgradeDraftOverlay(
                    hud =
                        GameHudState(
                            phase = GamePhase.UPGRADE_DRAFT,
                            upgradeChoices = UpgradeCatalog.all.take(3),
                            canRerollDraft = true,
                            draftRerollsRemaining = 1,
                        ),
                    onPickUpgrade = {},
                    onReroll = {},
                    onSkip = { skipped++ },
                )
            }
        }

        composeRule.onNodeWithTag("draft_skip_button").performScrollTo().assertIsDisplayed()
        assertMinTouchHeight("draft_skip_button")
        composeRule.onNodeWithTag("draft_skip_button").performClick()
        assertEquals(1, skipped)
    }
}
