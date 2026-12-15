package com.example.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.BattleMap
import com.example.ui.theme.AtomStrikeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class MapsOverlayTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun mapsOverlay_displaysRealWorldCitiesLandmarksSeedAndControls() {
        var selectedMap by mutableStateOf(BattleMap.NEW_YORK)
        var activeSeed by mutableLongStateOf(0x84F2A9L)
        var autoRandomize by mutableStateOf(true)
        var rerollClicks = 0
        var deployed = false

        composeRule.setContent {
            AtomStrikeTheme {
                MapsOverlay(
                    selectedMap = selectedMap,
                    activeSeed = activeSeed,
                    autoRandomize = autoRandomize,
                    onSelectMap = { selectedMap = it },
                    onRerollDistrict = {
                        rerollClicks++
                        activeSeed = 0xA1B2C3L
                    },
                    onToggleAutoRandomize = { autoRandomize = it },
                    onDeployNow = { deployed = true },
                    onClose = {},
                )
            }
        }

        val screenshotPath = System.getProperty("captureMapsOverlayScreenshot")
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

        composeRule.onNodeWithText("CITIES & ZONES").assertIsDisplayed()
        composeRule.onNodeWithText("NEW YORK · MANHATTAN").assertIsDisplayed()
        composeRule.onNodeWithTag("map_landmark_new_york", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("EMPIRE SPIRE", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("NY-84F2A9").assertIsDisplayed()
        composeRule.onNodeWithText("DEPLOY TO NEW YORK").assertIsDisplayed()
        composeRule.onNodeWithTag("maps_auto_randomize_toggle").assertIsOn()

        // Tap Reroll District and verify seed updates immediately
        composeRule.onNodeWithTag("maps_reroll_district_button").performClick()
        assertEquals(1, rerollClicks)
        composeRule.onNodeWithText("NY-A1B2C3").assertIsDisplayed()

        // Toggle Auto-Randomize off
        composeRule.onNodeWithTag("maps_auto_randomize_toggle").performClick()
        assertFalse(autoRandomize)
        composeRule.onNodeWithTag("maps_auto_randomize_toggle").assertIsOff()

        // Switch city to Tokyo and verify seed prefix & Deploy CTA update
        composeRule.onNodeWithTag("map_card_tokyo").performClick()
        assertEquals(BattleMap.TOKYO, selectedMap)
        composeRule.onNodeWithText("TY-A1B2C3").assertIsDisplayed()
        composeRule.onNodeWithText("DEPLOY TO TOKYO").assertIsDisplayed()

        // Tap Deploy
        composeRule.onNodeWithTag("maps_deploy_button").performClick()
        assertTrue(deployed)
    }
}
