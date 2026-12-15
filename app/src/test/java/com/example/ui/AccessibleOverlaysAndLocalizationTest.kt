package com.example.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BattleMap
import com.example.data.CareerProfile
import com.example.data.DifficultyMode
import com.example.data.HighScoreRecord
import com.example.data.SiloSkin
import com.example.ui.theme.AtomStrikeTheme
import com.example.ui.theme.AtomStrikeTypography
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.HudTextMuted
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
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.max
import kotlin.math.min

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w892dp-h412dp-land-xxhdpi")
class AccessibleOverlaysAndLocalizationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun hasRole(expected: Role): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, expected)

    private fun hasStateDescription(expected: String): SemanticsMatcher =
        SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expected)

    private fun captureScreenshotIfRequested(propertyName: String) {
        val screenshotPath = System.getProperty(propertyName)
        if (!screenshotPath.isNullOrBlank()) {
            composeRule.waitForIdle()
            Thread.sleep(200L)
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
    }

    @Test
    fun hudTextMutedContrastAndLabelSmallTypographyMeetWcagAA() {
        val fg = HudTextMuted.luminance()
        val bg = CarbonElevated.luminance()
        val contrastRatio = (max(fg, bg) + 0.05f) / (min(fg, bg) + 0.05f)

        assertTrue(
            "Expected HudTextMuted on CarbonElevated contrast >= 4.5:1, got $contrastRatio",
            contrastRatio >= 4.5f,
        )
        assertTrue(
            "Expected labelSmall fontSize >= 12.sp, got ${AtomStrikeTypography.labelSmall.fontSize}",
            AtomStrikeTypography.labelSmall.fontSize >= 12.sp,
        )
        assertTrue(
            "Expected labelSmall lineHeight >= 16.sp, got ${AtomStrikeTypography.labelSmall.lineHeight}",
            AtomStrikeTypography.labelSmall.lineHeight >= 16.sp,
        )
    }

    @Test
    fun titleOverlayTogglesAndDifficultyTilesExposeAccessibleSemanticsAnd48dpTargets() {
        var sfxClicks = 0
        var hapticsClicks = 0
        var selectedDifficulty = DifficultyMode.STANDARD

        composeRule.setContent {
            AtomStrikeTheme {
                TitleOverlay(
                    profile =
                        CareerProfile(
                            highestScore = 42_850,
                            highestWave = 14,
                            totalKills = 318,
                            sfxEnabled = true,
                            hapticsEnabled = false,
                        ),
                    selectedMap = BattleMap.TOKYO,
                    selectedDifficulty = selectedDifficulty,
                    onSelectDifficulty = { selectedDifficulty = it },
                    onPlayNow = {},
                    onOpenMaps = {},
                    onOpenArmory = {},
                    onOpenCodex = {},
                    onOpenLeaderboard = {},
                    onToggleSfx = { sfxClicks++ },
                    onToggleHaptics = { hapticsClicks++ },
                )
            }
        }

        captureScreenshotIfRequested("captureTitleScreenshot")

        composeRule
            .onNodeWithTag("title_sfx_toggle")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .assert(hasRole(Role.Switch))
            .assertIsOn()
            .assert(hasStateDescription("On"))
            .performClick()

        composeRule
            .onNodeWithTag("title_haptics_toggle")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .assert(hasRole(Role.Switch))
            .assertIsOff()
            .assert(hasStateDescription("Off"))
            .performClick()

        assertEquals(1, sfxClicks)
        assertEquals(1, hapticsClicks)

        // RadioButton semantics on difficulty tiles
        composeRule
            .onNodeWithTag("difficulty_standard")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .assert(hasRole(Role.RadioButton))
            .assertIsSelected()

        composeRule
            .onNodeWithTag("difficulty_hardcore")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .assert(hasRole(Role.RadioButton))
            .assertIsNotSelected()
            .performClick()

        assertEquals(DifficultyMode.HARDCORE, selectedDifficulty)

        composeRule
            .onNodeWithTag("difficulty_overdrive")
            .assertIsDisplayed()
            .assert(hasRole(Role.RadioButton))
            .assertIsNotSelected()
    }

    @Test
    fun armoryOverlayEquipButtonsMeet48dpMinimumTarget() {
        val profile =
            CareerProfile(
                highestWave = 10,
                totalBossesDefeated = 2,
                totalKills = 200,
                selectedSkinName = SiloSkin.DESERT_VANGUARD.name,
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

        composeRule
            .onNodeWithTag("equip_skin_desert_vanguard")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)

        composeRule
            .onNodeWithTag("equip_skin_arctic_aegis")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
    }

    @Test
    fun leaderboardOverlayTabsPluralsAndLocaleFormattingWorkCorrectly() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            val scores =
                listOf(
                    HighScoreRecord(
                        id = 1,
                        score = 42_850,
                        waveReached = 14,
                        kills = 2,
                        bossesDefeated = 2,
                        difficultyName = DifficultyMode.OVERDRIVE.name,
                        skinName = SiloSkin.DESERT_VANGUARD.name,
                        mapName = BattleMap.TOKYO.name,
                    ),
                    HighScoreRecord(
                        id = 2,
                        score = 18_400,
                        waveReached = 8,
                        kills = 1,
                        bossesDefeated = 1,
                        difficultyName = DifficultyMode.HARDCORE.name,
                        skinName = SiloSkin.DESERT_VANGUARD.name,
                        mapName = BattleMap.LONDON.name,
                    ),
                    HighScoreRecord(
                        id = 3,
                        score = 6_250,
                        waveReached = 3,
                        kills = 0,
                        bossesDefeated = 0,
                        difficultyName = DifficultyMode.STANDARD.name,
                        skinName = SiloSkin.DESERT_VANGUARD.name,
                        mapName = BattleMap.RED_CANYON.name,
                    ),
                )

            composeRule.setContent {
                var selectedDifficulty by androidx.compose.runtime.remember {
                    androidx.compose.runtime.mutableStateOf<DifficultyMode?>(null)
                }
                AtomStrikeTheme {
                    LeaderboardOverlay(
                        scores = scores,
                        selectedDifficulty = selectedDifficulty,
                        onSelectDifficulty = { selectedDifficulty = it },
                        onClose = {},
                    )
                }
            }

            captureScreenshotIfRequested("captureLeaderboardScreenshot")

            // 48dp touch targets and Role.Tab + Selected semantics
            composeRule
                .onNodeWithTag("leaderboard_filter_all")
                .assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp)
                .assertWidthIsAtLeast(48.dp)
                .assert(hasRole(Role.Tab))
                .assertIsSelected()

            composeRule
                .onNodeWithTag("leaderboard_filter_hardcore")
                .assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp)
                .assertWidthIsAtLeast(48.dp)
                .assert(hasRole(Role.Tab))
                .assertIsNotSelected()

            // Pluralization: 2 -> Kills/Bosses, 1 -> Kill/Boss, 0 -> Kills/Bosses
            composeRule.onNodeWithText("Wave 14 · 2 Kills · 2 Bosses").assertIsDisplayed()
            composeRule.onNodeWithText("Wave 8 · 1 Kill · 1 Boss").assertIsDisplayed()
            composeRule.onNodeWithText("Wave 3 · 0 Kills · 0 Bosses").assertIsDisplayed()

            // Selecting a difficulty tab updates selection semantics
            composeRule.onNodeWithTag("leaderboard_filter_hardcore").performClick()
            composeRule.onNodeWithTag("leaderboard_filter_hardcore").assertIsSelected()
            composeRule.onNodeWithTag("leaderboard_filter_all").assertIsNotSelected()
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun numberFormattingRespectsDefaultLocale() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            val scores =
                listOf(
                    HighScoreRecord(
                        id = 1,
                        score = 42_850,
                        waveReached = 14,
                        kills = 1_250,
                        bossesDefeated = 3,
                        difficultyName = DifficultyMode.OVERDRIVE.name,
                        skinName = SiloSkin.DESERT_VANGUARD.name,
                        mapName = BattleMap.TOKYO.name,
                    ),
                )

            composeRule.setContent {
                AtomStrikeTheme {
                    LeaderboardOverlay(scores = scores, onClose = {})
                }
            }

            // German locale uses '.' as thousands separator
            composeRule.onNodeWithText("42.850").assertIsDisplayed()
            composeRule.onNodeWithText("Wave 14 · 1.250 Kills · 3 Bosses").assertIsDisplayed()
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun mapsAndCodexTabsExposeRoleTabAnd48dpTargets() {
        composeRule.setContent {
            AtomStrikeTheme {
                MapsOverlay(
                    selectedMap = BattleMap.TOKYO,
                    onSelectMap = {},
                    onDeployNow = {},
                    onClose = {},
                )
            }
        }

        composeRule
            .onNodeWithTag("maps_filter_all")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .assert(hasRole(Role.Tab))
            .assertIsSelected()

        composeRule
            .onNodeWithTag("maps_filter_cities")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .assert(hasRole(Role.Tab))
            .assertIsNotSelected()
            .performClick()

        composeRule.onNodeWithTag("maps_filter_cities").assertIsSelected()
        composeRule.onNodeWithTag("maps_filter_all").assertIsNotSelected()
    }

    @Test
    fun codexTabsExposeRoleTabAnd48dpTargets() {
        composeRule.setContent {
            AtomStrikeTheme {
                CodexOverlay(onClose = {})
            }
        }

        composeRule
            .onNodeWithTag("codex_tab_hostiles")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .assert(hasRole(Role.Tab))
            .assertIsSelected()

        composeRule
            .onNodeWithTag("codex_tab_arsenal")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .assert(hasRole(Role.Tab))
            .assertIsNotSelected()
            .performClick()

        composeRule.onNodeWithTag("codex_tab_arsenal").assertIsSelected()
        composeRule.onNodeWithTag("codex_tab_hostiles").assertIsNotSelected()
    }

    @Test
    fun stringsXmlHasZeroUnusedKeysAndZeroCanyonCopyInUiResources() {
        val projectDir = findAppModuleDir()
        val mainDir = File(projectDir, "src/main")
        val stringsFile = File(mainDir, "res/values/strings.xml")
        assertTrue("strings.xml not found at ${stringsFile.absolutePath}", stringsFile.exists())

        val stringsContent = stringsFile.readText()
        assertFalse(
            "strings.xml should not contain stale 'canyon' wording",
            stringsContent.contains("canyon", ignoreCase = true),
        )

        // Check overlay UI files for stale canyon copy
        listOf(
            "java/com/example/ui/TitleOverlay.kt",
            "java/com/example/ui/Overlays.kt",
            "java/com/example/ui/MapsAndCodexOverlays.kt",
            "java/com/example/ui/AccessibleComponents.kt",
        ).forEach { relPath ->
            val file = File(mainDir, relPath)
            assertTrue("Expected UI file ${file.absolutePath}", file.exists())
            assertFalse(
                "$relPath should not contain stale 'canyon' wording",
                file.readText().contains("canyon", ignoreCase = true),
            )
        }

        // Parse every <string> and <plurals> key in strings.xml
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(stringsFile)
        val stringKeys = mutableListOf<String>()
        val stringNodes = doc.getElementsByTagName("string")
        for (i in 0 until stringNodes.length) {
            stringKeys.add(
                stringNodes
                    .item(i)
                    .attributes
                    .getNamedItem("name")
                    .nodeValue,
            )
        }
        val pluralKeys = mutableListOf<String>()
        val pluralNodes = doc.getElementsByTagName("plurals")
        for (i in 0 until pluralNodes.length) {
            pluralKeys.add(
                pluralNodes
                    .item(i)
                    .attributes
                    .getNamedItem("name")
                    .nodeValue,
            )
        }

        val allSourceText =
            mainDir
                .walkTopDown()
                .filter { it.isFile && (it.extension == "kt" || it.extension == "xml") && it != stringsFile }
                .joinToString("\n") { it.readText() }

        val unusedStrings =
            stringKeys.filter { key ->
                !Regex("""(R\.string\.|@string/)$key\b""").containsMatchIn(allSourceText)
            }
        val unusedPlurals =
            pluralKeys.filter { key ->
                !Regex("""(R\.plurals\.|@plurals/)$key\b""").containsMatchIn(allSourceText)
            }

        assertEquals("Unused <string> keys in strings.xml: $unusedStrings", emptyList<String>(), unusedStrings)
        assertEquals("Unused <plurals> keys in strings.xml: $unusedPlurals", emptyList<String>(), unusedPlurals)
    }

    private fun findAppModuleDir(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        return when {
            File(cwd, "src/main/res/values/strings.xml").exists() -> cwd
            File(cwd, "app/src/main/res/values/strings.xml").exists() -> File(cwd, "app")
            else -> error("Could not locate app module directory from ${cwd.absolutePath}")
        }
    }
}
