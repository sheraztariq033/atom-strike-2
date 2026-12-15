package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.data.BattleMap
import com.example.data.CareerProfile
import com.example.data.DifficultyMode
import com.example.game.GameHudState
import com.example.ui.theme.AegisCyan
import com.example.ui.theme.AtomStrikeTheme
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.OrdnanceAmber
import com.example.ui.theme.SignalCrimson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.text.NumberFormat

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TacticalUiPrimitivesTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun tacticalPillTab_rendersLabel_exposesTestTag_andInvokesOnClick() {
        var clicks = 0
        var selected by mutableStateOf(false)

        composeRule.setContent {
            AtomStrikeTheme {
                TacticalPillTab(
                    label = "CITIES (4)",
                    selected = selected,
                    onClick = {
                        clicks++
                        selected = !selected
                    },
                    accent = AegisCyan,
                    height = 48.dp,
                    horizontalPadding = 0.dp,
                    testTag = "maps_filter_cities",
                    maxLines = 1,
                )
            }
        }

        composeRule.onNodeWithTag("maps_filter_cities").assertIsDisplayed()
        composeRule.onNodeWithText("CITIES (4)").assertIsDisplayed()

        composeRule.onNodeWithTag("maps_filter_cities").performClick()
        assertEquals(1, clicks)
        assertTrue(selected)
    }

    @Test
    fun tacticalProgressBar_clampsProgress_andRendersWithOptionalBorder() {
        composeRule.setContent {
            AtomStrikeTheme {
                Column {
                    TacticalProgressBar(
                        progress = -0.25f,
                        fillColor = SignalCrimson,
                        modifier =
                            Modifier
                                .width(62.dp)
                                .testTag("progress_low"),
                        height = 6.dp,
                        cornerRadius = 3.dp,
                        trackColor = Color(0xC80A0D12),
                        border = BorderStroke(0.75.dp, AegisCyan),
                    )
                    TacticalProgressBar(
                        progress = 1.75f,
                        fillColor = OrdnanceAmber,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .testTag("progress_high"),
                        height = 4.dp,
                        cornerRadius = 2.dp,
                    )
                }
            }
        }

        composeRule.onNodeWithTag("progress_low").assertIsDisplayed()
        composeRule.onNodeWithTag("progress_high").assertIsDisplayed()
    }

    @Test
    fun glassIconButton_rendersIcon_exposesTestTag_andInvokesOnClick() {
        var clicks = 0

        composeRule.setContent {
            AtomStrikeTheme {
                GlassIconButton(
                    icon = Icons.Filled.Pause,
                    contentDescription = "Pause Command",
                    tint = HudTextPrimary,
                    onClick = { clicks++ },
                    testTag = "pause_button",
                )
            }
        }

        composeRule.onNodeWithTag("pause_button").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Pause Command").assertIsDisplayed()

        composeRule.onNodeWithTag("pause_button").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun rememberIntegerFormatter_cachesInstanceAcrossRecompositions() {
        val captured = mutableListOf<NumberFormat>()
        var recomposeTrigger by mutableIntStateOf(0)

        composeRule.setContent {
            AtomStrikeTheme {
                val formattedValue = 1234567 + recomposeTrigger
                val fmt = rememberIntegerFormatter()
                captured.add(fmt)
                Button(
                    onClick = { recomposeTrigger++ },
                    modifier = Modifier.testTag("recompose_button"),
                ) {
                    Text(text = fmt.format(formattedValue))
                }
            }
        }

        composeRule.onNodeWithText("1,234,567").assertIsDisplayed()
        composeRule.onNodeWithTag("recompose_button").performClick()
        composeRule.onNodeWithText("1,234,568").assertIsDisplayed()

        assertTrue(captured.size >= 2)
        assertSame(captured.first(), captured.last())
    }

    @Test
    fun mapsAndCodexOverlays_preserveTabTags_andSwitchTabs() {
        var showCodex by mutableStateOf(false)

        composeRule.setContent {
            AtomStrikeTheme {
                if (!showCodex) {
                    MapsOverlay(
                        selectedMap = BattleMap.entries.first(),
                        onSelectMap = {},
                        onDeployNow = {},
                        onClose = {},
                    )
                } else {
                    CodexOverlay(onClose = {})
                }
            }
        }

        composeRule.onNodeWithTag("maps_filter_all").assertIsDisplayed()
        composeRule.onNodeWithTag("maps_filter_cities").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("maps_filter_wilds").assertIsDisplayed().performClick()

        composeRule.runOnIdle { showCodex = true }

        composeRule.onNodeWithTag("codex_tab_hostiles").assertIsDisplayed()
        composeRule.onNodeWithTag("codex_tab_arsenal").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("TRI-WARHEAD SILO RACK").assertIsDisplayed()
    }

    @Test
    fun titleOverlayAndCombatHud_preserveTopBarGlassIconButtonTags() {
        var titleSfxClicks = 0
        var titleHapticsClicks = 0
        var hudSfxClicks = 0
        var pauseClicks = 0
        var showHud by mutableStateOf(false)

        composeRule.setContent {
            AtomStrikeTheme {
                if (!showHud) {
                    TitleOverlay(
                        profile = CareerProfile(),
                        selectedMap = BattleMap.entries.first(),
                        selectedDifficulty = DifficultyMode.STANDARD,
                        onSelectDifficulty = {},
                        onPlayNow = {},
                        onOpenMaps = {},
                        onOpenArmory = {},
                        onOpenCodex = {},
                        onOpenLeaderboard = {},
                        onToggleSfx = { titleSfxClicks++ },
                        onToggleHaptics = { titleHapticsClicks++ },
                    )
                } else {
                    CombatHud(
                        hud = GameHudState(),
                        sfxEnabled = true,
                        onPause = { pauseClicks++ },
                        onToggleSfx = { hudSfxClicks++ },
                        onFireSuperweapon = {},
                        onSelectWarhead = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("title_sfx_toggle").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("title_haptics_toggle").assertIsDisplayed().performClick()
        assertEquals(1, titleSfxClicks)
        assertEquals(1, titleHapticsClicks)

        composeRule.runOnIdle { showHud = true }

        composeRule.onNodeWithTag("hud_sfx_toggle").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("pause_button").assertIsDisplayed().performClick()
        assertEquals(1, hudSfxClicks)
        assertEquals(1, pauseClicks)
    }
}
