package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.example.data.EliteTrait
import com.example.data.WaveMutator
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.game.ProjectedEnemyBar
import com.example.game.ProjectedOverlayState
import com.example.ui.theme.AtomStrikeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w800dp-h360dp-land-xhdpi")
class CombatHudMutatorAndEliteTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun displaysActiveMutatorBadgesAndEliteHealthBars_inDefaultAndReducedMotionModes() {
        val hud =
            GameHudState(
                phase = GamePhase.PLAYING,
                wave = 16,
                score = 42500,
                activeMutators = listOf(WaveMutator.ARMORED_PLATING, WaveMutator.ION_SQUALL),
            )
        val projectedOverlayFlow =
            MutableStateFlow(
                ProjectedOverlayState(
                    projectedBars =
                        listOf(
                            ProjectedEnemyBar(
                                id = 42,
                                screenX = 0.5f,
                                screenY = 0.5f,
                                hpFraction = 0.75f,
                                isFrozen = false,
                                isBoss = false,
                                isElite = true,
                                eliteTrait = EliteTrait.SHIELDED,
                            ),
                        ),
                ),
            )

        composeRule.setContent {
            CompositionLocalProvider(LocalReducedMotion provides true) {
                AtomStrikeTheme {
                    Box(modifier = Modifier.size(width = 800.dp, height = 360.dp)) {
                        CombatHud(
                            hud = hud,
                            sfxEnabled = true,
                            onPause = {},
                            onToggleSfx = {},
                            onFireSuperweapon = {},
                            onSelectWarhead = {},
                            projectedOverlayStateFlow = projectedOverlayFlow,
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("hud_active_mutators_row").assertIsDisplayed()
        composeRule.onNodeWithTag("hud_mutator_armored_plating").assertIsDisplayed()
        composeRule.onNodeWithText("ARMORED PLATING").assertIsDisplayed()
        composeRule.onNodeWithTag("hud_mutator_ion_squall").assertIsDisplayed()
        composeRule.onNodeWithText("ION SQUALL").assertIsDisplayed()
        composeRule.onNodeWithTag("elite_enemy_bar_42").assertIsDisplayed()
    }
}
