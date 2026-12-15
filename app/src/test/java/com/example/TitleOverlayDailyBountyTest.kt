package com.example

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.data.BattleMap
import com.example.data.CareerProfile
import com.example.data.DifficultyMode
import com.example.ui.TitleOverlay
import com.example.ui.theme.AtomStrikeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w800dp-h400dp-land")
class TitleOverlayDailyBountyTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun titleOverlay_displaysDailyBountyStreakClaimButtonWith48dpTargetAndScoresBadge() {
        var claimedClicks = 0
        // Epoch day 20000 -> INTERCEPT 80 HOSTILES (target 80)
        val claimableProfile =
            CareerProfile(
                totalKills = 600, // Silver (2)
                totalBossesDefeated = 5, // Silver (2)
                highestWave = 10, // Silver (2)
                totalRuns = 10, // Silver (2) -> 8/16 total
                dailyBountyEpochDay = 20_000L,
                dailyBountyProgress = 80,
                dailyBountyClaimed = false,
                loginStreakDays = 4,
            )

        composeRule.setContent {
            AtomStrikeTheme {
                TitleOverlay(
                    profile = claimableProfile,
                    selectedMap = BattleMap.TOKYO,
                    selectedDifficulty = DifficultyMode.STANDARD,
                    reducedMotionEnabled = true,
                    onSelectDifficulty = {},
                    onPlayNow = {},
                    onOpenMaps = {},
                    onOpenArmory = {},
                    onOpenCodex = {},
                    onOpenLeaderboard = {},
                    onToggleSfx = {},
                    onToggleHaptics = {},
                    onToggleReducedMotion = {},
                    onClaimDailyBounty = { claimedClicks++ },
                    currentEpochDay = 20_000L,
                )
            }
        }

        composeRule.onNodeWithTag("daily_bounty_strip").assertIsDisplayed()
        composeRule.onNodeWithText("DAY 4 STREAK").assertIsDisplayed()
        composeRule.onNodeWithText("80 / 80").assertIsDisplayed()
        composeRule
            .onNodeWithTag("daily_bounty_claim_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .performClick()

        assertEquals(1, claimedClicks)
        composeRule.onNodeWithTag("scores_milestone_badge", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("8/16", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun titleOverlay_displaysClaimedBadgeAfterDailyBountyIsClaimed() {
        val claimedProfile =
            CareerProfile(
                dailyBountyEpochDay = 20_000L,
                dailyBountyProgress = 80,
                dailyBountyClaimed = true,
                loginStreakDays = 5,
            )

        composeRule.setContent {
            AtomStrikeTheme {
                TitleOverlay(
                    profile = claimedProfile,
                    selectedMap = BattleMap.TOKYO,
                    selectedDifficulty = DifficultyMode.STANDARD,
                    reducedMotionEnabled = false,
                    onSelectDifficulty = {},
                    onPlayNow = {},
                    onOpenMaps = {},
                    onOpenArmory = {},
                    onOpenCodex = {},
                    onOpenLeaderboard = {},
                    onToggleSfx = {},
                    onToggleHaptics = {},
                    onToggleReducedMotion = {},
                    onClaimDailyBounty = {},
                    currentEpochDay = 20_000L,
                )
            }
        }

        composeRule.onNodeWithTag("daily_bounty_claimed_badge").assertIsDisplayed()
        composeRule.onNodeWithText("CLAIMED").assertIsDisplayed()
        composeRule.onNodeWithText("DAY 5 STREAK").assertIsDisplayed()
    }
}
