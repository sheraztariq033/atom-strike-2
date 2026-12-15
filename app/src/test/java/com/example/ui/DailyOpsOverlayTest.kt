package com.example.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.data.BattleMap
import com.example.data.CareerProfile
import com.example.data.ContractMetricType
import com.example.data.DailyContractRecord
import com.example.data.DailyOpModifier
import com.example.data.DailyOperationConfig
import com.example.data.DailyOperationRecord
import com.example.data.DifficultyMode
import com.example.data.MilestoneBadge
import com.example.data.SiloSkin
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.ui.theme.AtomStrikeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w892dp-h412dp-land-xxhdpi")
class DailyOpsOverlayTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun captureWindowToFile(path: String) {
        composeRule.waitForIdle()
        Thread.sleep(250L)
        composeRule.waitForIdle()
        composeRule.runOnUiThread {
            val root = composeRule.activity.window.decorView
            if (root.width > 0 && root.height > 0) {
                val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                root.draw(canvas)
                File(path).parentFile?.mkdirs()
                FileOutputStream(File(path)).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            }
        }
    }

    @Test
    fun dailyOpsOverlay_rendersStreakContractsAndDailyOpWith48dpTargets() {
        val epochDay = 20_555L
        val profile =
            CareerProfile(
                commandCredits = 1_250,
                currentStreak = 3,
                bestStreak = 5,
                lastStreakEpochDay = epochDay - 1L,
                lastStreakRewardClaimedEpochDay = epochDay - 1L,
                unlockedBadges = MilestoneBadge.CONTRACT_HUNTER.name,
            )
        val contracts =
            listOf(
                DailyContractRecord(
                    id = "${epochDay}_0",
                    epochDay = epochDay,
                    slotIndex = 0,
                    templateId = "INTERCEPT_HOSTILES",
                    title = "INTERCEPT 120 HOSTILES",
                    metricType = ContractMetricType.KILLS.name,
                    targetMapName = null,
                    targetValue = 120,
                    progress = 120,
                    rewardCredits = 100,
                    isClaimed = false,
                ),
                DailyContractRecord(
                    id = "${epochDay}_1",
                    epochDay = epochDay,
                    slotIndex = 1,
                    templateId = "SURVIVE_WAVE_MAP",
                    title = "SURVIVE TO WAVE 6 IN NEO-TOKYO BAY",
                    metricType = ContractMetricType.MAP_WAVE_REACHED.name,
                    targetMapName = BattleMap.TOKYO.name,
                    targetValue = 6,
                    progress = 4,
                    rewardCredits = 150,
                    isClaimed = false,
                ),
                DailyContractRecord(
                    id = "${epochDay}_2",
                    epochDay = epochDay,
                    slotIndex = 2,
                    templateId = "DEFEAT_BOSSES",
                    title = "DEFEAT 2 BOSS UNITS",
                    metricType = ContractMetricType.BOSSES_DEFEATED.name,
                    targetMapName = null,
                    targetValue = 2,
                    progress = 0,
                    rewardCredits = 200,
                    isClaimed = false,
                ),
            )
        val operation =
            DailyOperationRecord(
                epochDay = epochDay,
                codeName = "OPERATION IRON SKY",
                seed = 2026121401L,
                seedDisplayCode = "20261214",
                mapName = BattleMap.TOKYO.name,
                difficultyName = DifficultyMode.HARDCORE.name,
                modifierId = DailyOpModifier.HEAVY_ARMOR_SURGE.name,
                modifierLabel = DailyOpModifier.HEAVY_ARMOR_SURGE.displayName,
                scoreBonusPercent = DailyOpModifier.HEAVY_ARMOR_SURGE.scoreBonusPercent,
                rewardCredits = 250,
                bestScore = 42_800,
                bestWave = 5,
                attempts = 2,
                isCompleted = false,
                completionRewardClaimed = false,
            )

        var streakClaimed = false
        var claimedContractId: String? = null
        var launchedDailyOp = false
        var closed = false

        composeRule.setContent {
            AtomStrikeTheme {
                DailyOpsOverlay(
                    profile = profile,
                    todayEpochDay = epochDay,
                    contracts = contracts,
                    operation = operation,
                    reducedMotionEnabled = false,
                    countdownOverride = "07:42:18",
                    onClaimStreak = { streakClaimed = true },
                    onClaimContract = { claimedContractId = it },
                    onLaunchDailyOp = { launchedDailyOp = true },
                    onClose = { closed = true },
                )
            }
        }

        val screenshotPath = System.getProperty("captureDailyOpsScreenshot")
        if (!screenshotPath.isNullOrBlank()) {
            captureWindowToFile(screenshotPath)
        }

        // Header & status assertions
        composeRule.onNodeWithText("DAILY OPS").assertIsDisplayed()
        composeRule.onNodeWithText("1,250").assertIsDisplayed()
        composeRule.onNodeWithText("SEED #20261214").assertIsDisplayed()

        // 48dp minimum touch targets on all interactive controls
        composeRule
            .onNodeWithTag("daily_ops_close_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)

        composeRule
            .onNodeWithTag("daily_ops_claim_streak_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertTrue(streakClaimed)

        composeRule
            .onNodeWithTag("daily_ops_claim_contract_0")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals("${epochDay}_0", claimedContractId)

        composeRule
            .onNodeWithTag("daily_ops_launch_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertTrue(launchedDailyOp)

        composeRule.onNodeWithTag("daily_ops_close_button").performClick()
        assertTrue(closed)
    }

    @Test
    fun titleOverlay_showsCompactDailyOpsPillAndDockButtonWith48dpTargets() {
        val epochDay = 20_555L
        val profile =
            CareerProfile(
                highestScore = 148_500,
                highestWave = 14,
                commandCredits = 1_250,
                currentStreak = 3,
                lastStreakEpochDay = epochDay - 1L,
                lastStreakRewardClaimedEpochDay = epochDay - 1L,
            )
        val contracts =
            listOf(
                DailyContractRecord(
                    id = "${epochDay}_0",
                    epochDay = epochDay,
                    slotIndex = 0,
                    templateId = "INTERCEPT_HOSTILES",
                    title = "INTERCEPT 120 HOSTILES",
                    metricType = ContractMetricType.KILLS.name,
                    targetMapName = null,
                    targetValue = 120,
                    progress = 120,
                    rewardCredits = 100,
                    isClaimed = false,
                ),
            )
        var openedDailyOpsCount = 0

        composeRule.setContent {
            AtomStrikeTheme {
                TitleOverlay(
                    profile = profile,
                    selectedMap = BattleMap.TOKYO,
                    selectedDifficulty = DifficultyMode.HARDCORE,
                    reducedMotionEnabled = false,
                    dailyContracts = contracts,
                    todayEpochDay = epochDay,
                    onSelectDifficulty = {},
                    onPlayNow = {},
                    onOpenDailyOps = { openedDailyOpsCount++ },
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

        val screenshotPath = System.getProperty("captureTitleDailyOpsScreenshot")
        if (!screenshotPath.isNullOrBlank()) {
            captureWindowToFile(screenshotPath)
        }

        composeRule
            .onNodeWithTag("title_daily_ops_pill")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        composeRule
            .onNodeWithTag("daily_ops_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(2, openedDailyOpsCount)
    }

    @Test
    fun armoryOverlay_displaysCreditsAndMilestoneBadges() {
        val profile =
            CareerProfile(
                commandCredits = 1_250,
                currentStreak = 7,
                bestStreak = 7,
                unlockedBadges = "${MilestoneBadge.STREAK_7_SILO.name},${MilestoneBadge.DAILY_OP_VICTOR.name}",
            )

        composeRule.setContent {
            AtomStrikeTheme {
                ArmoryOverlay(
                    profile = profile,
                    previewedSkin = SiloSkin.DESERT_VANGUARD,
                    onPreviewSkin = {},
                    onEquipSkin = {},
                    onClose = {},
                )
            }
        }

        composeRule.onNodeWithTag("armory_credits_bar").assertIsDisplayed()
        composeRule.onNodeWithText("CREDITS: 1,250 CR").assertIsDisplayed()
        composeRule.onNodeWithText("BADGES 2/3").assertIsDisplayed()
    }

    @Test
    fun gameOverOverlay_displaysDailyOpsDebriefSection() {
        val profile = CareerProfile(commandCredits = 950)
        val opConfig =
            DailyOperationConfig(
                epochDay = 20_555L,
                codeName = "OPERATION IRON SKY",
                seed = 2026121401L,
                seedDisplayCode = "20261214",
                map = BattleMap.TOKYO,
                difficulty = DifficultyMode.HARDCORE,
                modifier = DailyOpModifier.HEAVY_ARMOR_SURGE,
                scoreBonusPercent = 30,
            )
        val hud =
            GameHudState(
                phase = GamePhase.GAME_OVER,
                wave = 6,
                score = 64_200,
                kills = 82,
                bossesDefeated = 1,
                peakCombo = 12,
                selectedMap = BattleMap.TOKYO,
                difficulty = DifficultyMode.HARDCORE,
                activeDailyOperation = opConfig,
                newlyCompletedContractTitles = listOf("INTERCEPT 120 HOSTILES"),
                streakAdvancedToDay = 4,
                dailyOpBonusCredits = 250,
                newlyUnlockedBadges = listOf(MilestoneBadge.DAILY_OP_VICTOR),
            )

        composeRule.setContent {
            AtomStrikeTheme {
                GameOverOverlay(
                    hud = hud,
                    profile = profile,
                    onEquipSkin = {},
                    onRestart = {},
                    onOpenArmory = {},
                    onReturnMenu = {},
                )
            }
        }

        composeRule
            .onNodeWithText("OPERATION IRON SKY · ${BattleMap.TOKYO.displayName} · HARDCORE · 1.8x Score")
            .assertIsDisplayed()
        composeRule.onNodeWithTag("debrief_daily_ops_section").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("LOGIN STREAK ADVANCED • DAY 4 ACTIVE").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("DAILY OP COMPLETE • +250 CR AWARDED").performScrollTo().assertIsDisplayed()
    }
}
