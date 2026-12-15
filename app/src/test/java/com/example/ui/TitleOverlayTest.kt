package com.example.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.BattleMap
import com.example.data.CareerProfile
import com.example.data.DifficultyMode
import com.example.ui.theme.AtomStrikeTheme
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
class TitleOverlayTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun titleOverlayUsesSingleMapBannerWithoutDuplicateMapsButtonAndKeepsDockActionsClickable() {
        var openedMaps = false
        var openedArmory = false
        var openedCodex = false
        var openedLeaderboard = false
        var startedGame = false

        val profile =
            CareerProfile(
                highestScore = 42850,
                highestWave = 12,
                totalKills = 384,
                sfxEnabled = true,
                hapticsEnabled = true,
            )

        composeRule.setContent {
            AtomStrikeTheme {
                TitleOverlay(
                    profile = profile,
                    selectedMap = BattleMap.TOKYO,
                    selectedDifficulty = DifficultyMode.HARDCORE,
                    onSelectDifficulty = {},
                    onPlayNow = { startedGame = true },
                    onOpenMaps = { openedMaps = true },
                    onOpenArmory = { openedArmory = true },
                    onOpenCodex = { openedCodex = true },
                    onOpenLeaderboard = { openedLeaderboard = true },
                    onToggleSfx = {},
                    onToggleHaptics = {},
                )
            }
        }

        val screenshotPath = System.getProperty("captureTitleScreenshot")
        if (!screenshotPath.isNullOrBlank()) {
            composeRule.waitForIdle()
            Thread.sleep(250L)
            composeRule.waitForIdle()
            composeRule.runOnUiThread {
                val root = composeRule.activity.window.decorView
                if (root.width > 0 && root.height > 0) {
                    val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    root.draw(canvas)
                    FileOutputStream(File(screenshotPath)).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                }
            }
        }

        // Single map selector in Row 1, no duplicate maps_button in Row 2
        composeRule.onNodeWithTag("title_map_banner").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("CHANGE ▸").assertIsDisplayed()
        composeRule.onNodeWithTag("maps_button").assertDoesNotExist()

        // Three equal-width dock navigation buttons + PLAY NOW CTA
        composeRule.onNodeWithTag("armory_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("codex_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("leaderboard_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("play_now_button").assertIsDisplayed().performClick()

        assertTrue(openedMaps)
        assertTrue(openedArmory)
        assertTrue(openedCodex)
        assertTrue(openedLeaderboard)
        assertTrue(startedGame)
    }
}
