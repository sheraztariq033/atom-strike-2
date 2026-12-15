package com.example.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.example.data.BattleMap
import com.example.data.CareerProfile
import com.example.data.DifficultyMode
import com.example.data.SiloSkin
import com.example.data.UpgradeCatalog
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.ui.theme.AtomStrikeTheme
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
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ResponsiveHudAndOverlaysTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var rootView: View? = null

    private fun setViewportContent(
        widthDp: Dp,
        heightDp: Dp,
        fontScale: Float = 1f,
        horizontalInsetDp: Dp = 0.dp,
        verticalInsetDp: Dp = 0.dp,
        content: @Composable () -> Unit,
    ) {
        composeRule.setContent {
            rootView = LocalView.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = 1f, fontScale = fontScale),
            ) {
                AtomStrikeTheme {
                    Box(modifier = Modifier.size(widthDp, heightDp)) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = horizontalInsetDp, vertical = verticalInsetDp),
                        ) {
                            content()
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun assertInsideViewport(
        bounds: DpRect,
        widthDp: Dp,
        heightDp: Dp,
        label: String,
    ) {
        assertTrue(
            "$label left (${bounds.left}) should be >= 0.dp",
            bounds.left >= -0.5.dp,
        )
        assertTrue(
            "$label top (${bounds.top}) should be >= 0.dp",
            bounds.top >= -0.5.dp,
        )
        assertTrue(
            "$label right (${bounds.right}) should be <= $widthDp",
            bounds.right <= widthDp + 0.5.dp,
        )
        assertTrue(
            "$label bottom (${bounds.bottom}) should be <= $heightDp",
            bounds.bottom <= heightDp + 0.5.dp,
        )
    }

    private fun assertNoHorizontalOverlap(
        left: DpRect,
        right: DpRect,
        leftLabel: String,
        rightLabel: String,
    ) {
        assertTrue(
            "$leftLabel right (${left.right}) overlaps $rightLabel left (${right.left})",
            left.right <= right.left + 0.5.dp,
        )
    }

    private fun maybeSaveScreenshot(filename: String) {
        if (System.getProperty("captureScreenshots") != "true") return
        val view = rootView ?: return
        if (view.width <= 0 || view.height <= 0) return
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        composeRule.runOnUiThread {
            val canvas = Canvas(bitmap)
            canvas.drawColor(android.graphics.Color.parseColor("#0B0E14"))
            view.draw(canvas)
        }
        val file = File("/tmp", filename)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    private fun assertNoTextTruncation(
        node: SemanticsNodeInteraction,
        expectedText: String,
        label: String,
    ) {
        val results = mutableListOf<TextLayoutResult>()
        val action = node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action
        action?.invoke(results)
        assertTrue("$label should have a TextLayoutResult", results.isNotEmpty())
        val layout = results.first()
        assertTrue("$label should have positive width (was ${layout.size.width})", layout.size.width > 0)
        assertFalse(
            "$label should not be truncated with ellipsis (width=${layout.size.width}, ellipsized=${layout.isLineEllipsized(0)})",
            layout.isLineEllipsized(0),
        )
        val visibleEnd = layout.getLineEnd(0, visibleEnd = true)
        assertTrue(
            "$label should render all ${expectedText.length} characters (visibleEnd=$visibleEnd)",
            visibleEnd >= expectedText.length,
        )
    }

    private fun sampleBossHud(): GameHudState =
        GameHudState(
            phase = GamePhase.PLAYING,
            wave = 5,
            score = 14850,
            combo = 4,
            hull = 82f,
            maxHull = 100f,
            shield = 100f,
            maxShield = 100f,
            waveEnemiesRemaining = 4,
            activeBossName = "Colossus Dreadnought",
            activeBossHpFraction = 0.68f,
            selectedMap = BattleMap.TOKYO,
        )

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-mdpi")
    fun combatHud_compactLandscapeWithCutoutInsets_hasZeroTopRowOverlap() {
        val viewportW = 640.dp
        val viewportH = 360.dp

        setViewportContent(
            widthDp = viewportW,
            heightDp = viewportH,
            horizontalInsetDp = 48.dp,
        ) {
            CombatHud(
                hud = sampleBossHud(),
                sfxEnabled = true,
                onPause = {},
                onToggleSfx = {},
                onFireSuperweapon = {},
                onSelectWarhead = {},
            )
        }

        val vitals = composeRule.onNodeWithTag("hud_vitals_panel").assertIsDisplayed().getUnclippedBoundsInRoot()
        val boss = composeRule.onNodeWithTag("hud_boss_bar").assertIsDisplayed().getUnclippedBoundsInRoot()
        val topRight = composeRule.onNodeWithTag("hud_top_right_controls").assertIsDisplayed().getUnclippedBoundsInRoot()
        val sfxBtn = composeRule.onNodeWithTag("hud_sfx_toggle").assertIsDisplayed().getUnclippedBoundsInRoot()
        val pauseBtn = composeRule.onNodeWithTag("pause_button").assertIsDisplayed().getUnclippedBoundsInRoot()

        assertInsideViewport(vitals, viewportW, viewportH, "hud_vitals_panel")
        assertInsideViewport(boss, viewportW, viewportH, "hud_boss_bar")
        assertInsideViewport(topRight, viewportW, viewportH, "hud_top_right_controls")

        assertNoHorizontalOverlap(vitals, boss, "hud_vitals_panel", "hud_boss_bar")
        assertNoHorizontalOverlap(boss, topRight, "hud_boss_bar", "hud_top_right_controls")

        assertTrue("vitals width (${vitals.width}) should be in [164.dp, 214.dp]", vitals.width in 163.5.dp..214.5.dp)
        assertTrue("boss bar width (${boss.width}) should be <= 296.dp", boss.width <= 296.5.dp)
        assertTrue("sfx button height (${sfxBtn.height}) should be >= 48.dp", sfxBtn.height >= 47.5.dp)
        assertTrue("pause button height (${pauseBtn.height}) should be >= 48.dp", pauseBtn.height >= 47.5.dp)
        maybeSaveScreenshot("combat_hud_640x360.png")
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-mdpi")
    fun pauseOverlay_compactLandscapeWithLargeFont_keepsAllActionButtonsInsideViewport() {
        val viewportW = 640.dp
        val viewportH = 360.dp

        setViewportContent(
            widthDp = viewportW,
            heightDp = viewportH,
            fontScale = 1.3f,
        ) {
            PauseOverlay(
                sfxEnabled = true,
                hapticsEnabled = true,
                onToggleSfx = {},
                onToggleHaptics = {},
                onResume = {},
                onRestart = {},
                onReturnMenu = {},
            )
        }

        val resume = composeRule.onNodeWithTag("resume_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val restart = composeRule.onNodeWithTag("pause_restart_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val menu = composeRule.onNodeWithTag("pause_menu_button").assertIsDisplayed().getUnclippedBoundsInRoot()

        assertInsideViewport(resume, viewportW, viewportH, "resume_button")
        assertInsideViewport(restart, viewportW, viewportH, "pause_restart_button")
        assertInsideViewport(menu, viewportW, viewportH, "pause_menu_button")

        assertTrue("resume_button height >= 48.dp", resume.height >= 47.5.dp)
        assertTrue("pause_restart_button height >= 48.dp", restart.height >= 47.5.dp)
        assertTrue("pause_menu_button height >= 48.dp", menu.height >= 47.5.dp)
        maybeSaveScreenshot("pause_overlay_640x360_130pct.png")
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-mdpi")
    fun gameOverOverlay_compactLandscapeWithLargeFont_keepsActionButtonsInsideViewport() {
        val viewportW = 640.dp
        val viewportH = 360.dp

        setViewportContent(
            widthDp = viewportW,
            heightDp = viewportH,
            fontScale = 1.3f,
        ) {
            GameOverOverlay(
                hud =
                    sampleBossHud().copy(
                        phase = GamePhase.GAME_OVER,
                        kills = 87,
                        bossesDefeated = 2,
                        isNewHighScore = true,
                        newlyUnlockedSkins = listOf(SiloSkin.OBSIDIAN_STEALTH),
                    ),
                profile =
                    CareerProfile(
                        highestScore = 14850,
                        highestWave = 5,
                        totalKills = 87,
                        totalBossesDefeated = 2,
                    ),
                onEquipSkin = {},
                onRestart = {},
                onOpenArmory = {},
                onReturnMenu = {},
            )
        }

        val redeploy = composeRule.onNodeWithTag("gameover_redeploy_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val armory = composeRule.onNodeWithTag("gameover_armory_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val menu = composeRule.onNodeWithTag("gameover_menu_button").assertIsDisplayed().getUnclippedBoundsInRoot()

        assertInsideViewport(redeploy, viewportW, viewportH, "gameover_redeploy_button")
        assertInsideViewport(armory, viewportW, viewportH, "gameover_armory_button")
        assertInsideViewport(menu, viewportW, viewportH, "gameover_menu_button")

        assertTrue("gameover_redeploy_button height >= 48.dp", redeploy.height >= 47.5.dp)
        assertTrue("gameover_armory_button height >= 48.dp", armory.height >= 47.5.dp)
        assertTrue("gameover_menu_button height >= 48.dp", menu.height >= 47.5.dp)
        maybeSaveScreenshot("gameover_overlay_640x360_130pct.png")
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-mdpi")
    fun upgradeDraftOverlay_compactLandscapeWithLargeFont_keepsAllCardFootersInsideViewport() {
        val viewportW = 640.dp
        val viewportH = 360.dp
        val choices = UpgradeCatalog.all.take(3)

        setViewportContent(
            widthDp = viewportW,
            heightDp = viewportH,
            fontScale = 1.3f,
        ) {
            UpgradeDraftOverlay(
                hud =
                    sampleBossHud().copy(
                        phase = GamePhase.UPGRADE_DRAFT,
                        wave = 5,
                        upgradeChoices = choices,
                        activeUpgrades = emptyMap(),
                        draftRerollsRemaining = 1,
                        canRerollDraft = true,
                    ),
                onPickUpgrade = {},
                onReroll = {},
                onSkip = {},
            )
        }

        for (idx in choices.indices) {
            val card = composeRule.onNodeWithTag("upgrade_card_$idx").assertIsDisplayed().getUnclippedBoundsInRoot()
            val footer =
                composeRule
                    .onNodeWithTag("upgrade_card_footer_$idx", useUnmergedTree = true)
                    .assertIsDisplayed()
                    .getUnclippedBoundsInRoot()
            assertInsideViewport(card, viewportW, viewportH, "upgrade_card_$idx")
            assertInsideViewport(footer, viewportW, viewportH, "upgrade_card_footer_$idx")
        }
        maybeSaveScreenshot("upgrade_draft_640x360_130pct.png")
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-mdpi")
    fun titleOverlay_compactLandscapeWithCutoutInsets_rendersAllDockButtonsWithoutTruncation() {
        val viewportW = 640.dp
        val viewportH = 360.dp

        setViewportContent(
            widthDp = viewportW,
            heightDp = viewportH,
            horizontalInsetDp = 48.dp,
        ) {
            TitleOverlay(
                profile = CareerProfile(highestScore = 14850, highestWave = 9, totalKills = 342),
                selectedMap = BattleMap.TOKYO,
                selectedDifficulty = DifficultyMode.STANDARD,
                onSelectDifficulty = {},
                onPlayNow = {},
                onOpenMaps = {},
                onOpenArmory = {},
                onOpenCodex = {},
                onOpenLeaderboard = {},
                onToggleSfx = {},
                onToggleHaptics = {},
            )
        }

        val mapBanner = composeRule.onNodeWithTag("title_map_banner").assertIsDisplayed().getUnclippedBoundsInRoot()
        val armory = composeRule.onNodeWithTag("armory_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val codex = composeRule.onNodeWithTag("codex_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val scores = composeRule.onNodeWithTag("leaderboard_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val playNow = composeRule.onNodeWithTag("play_now_button").assertIsDisplayed().getUnclippedBoundsInRoot()

        assertInsideViewport(mapBanner, viewportW, viewportH, "title_map_banner")
        val allButtons =
            listOf(
                "armory_button" to armory,
                "codex_button" to codex,
                "leaderboard_button" to scores,
                "play_now_button" to playNow,
            )
        allButtons.forEach { (name, bounds) ->
            assertInsideViewport(bounds, viewportW, viewportH, name)
            assertTrue("$name height (${bounds.height}) should be >= 48.dp", bounds.height >= 47.5.dp)
        }
        assertNoHorizontalOverlap(armory, codex, "armory_button", "codex_button")
        assertNoHorizontalOverlap(codex, scores, "codex_button", "leaderboard_button")
        assertNoHorizontalOverlap(scores, playNow, "leaderboard_button", "play_now_button")

        assertNoTextTruncation(composeRule.onNodeWithText("HANGAR", useUnmergedTree = true), "HANGAR", "HANGAR label")
        assertNoTextTruncation(composeRule.onNodeWithText("INTEL", useUnmergedTree = true), "INTEL", "INTEL label")
        assertNoTextTruncation(composeRule.onNodeWithText("SCORES", useUnmergedTree = true), "SCORES", "SCORES label")
        assertNoTextTruncation(composeRule.onNodeWithText("PLAY NOW", useUnmergedTree = true), "PLAY NOW", "PLAY NOW label")
        maybeSaveScreenshot("title_overlay_640x360.png")
    }

    @Test
    @Config(qualifiers = "w915dp-h412dp-land-mdpi")
    fun combatHud_widescreen915x412_retains214dpVitalsAnd296dpBossBar() {
        val viewportW = 915.dp
        val viewportH = 412.dp

        setViewportContent(widthDp = viewportW, heightDp = viewportH) {
            CombatHud(
                hud = sampleBossHud(),
                sfxEnabled = true,
                onPause = {},
                onToggleSfx = {},
                onFireSuperweapon = {},
                onSelectWarhead = {},
            )
        }

        val vitals = composeRule.onNodeWithTag("hud_vitals_panel").assertIsDisplayed().getUnclippedBoundsInRoot()
        val boss = composeRule.onNodeWithTag("hud_boss_bar").assertIsDisplayed().getUnclippedBoundsInRoot()
        val topRight = composeRule.onNodeWithTag("hud_top_right_controls").assertIsDisplayed().getUnclippedBoundsInRoot()

        assertNoHorizontalOverlap(vitals, boss, "hud_vitals_panel", "hud_boss_bar")
        assertNoHorizontalOverlap(boss, topRight, "hud_boss_bar", "hud_top_right_controls")
        assertTrue("widescreen vitals width (${vitals.width}) should be 214.dp", vitals.width in 213.dp..215.dp)
        assertTrue("widescreen boss bar width (${boss.width}) should be 296.dp", boss.width in 295.dp..297.dp)
        maybeSaveScreenshot("combat_hud_915x412.png")
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun titleOverlay_tablet1280x800_retainsHorizontalDockWithoutTruncation() {
        val viewportW = 1280.dp
        val viewportH = 800.dp

        setViewportContent(widthDp = viewportW, heightDp = viewportH) {
            TitleOverlay(
                profile = CareerProfile(highestScore = 14850, highestWave = 9, totalKills = 342),
                selectedMap = BattleMap.TOKYO,
                selectedDifficulty = DifficultyMode.STANDARD,
                onSelectDifficulty = {},
                onPlayNow = {},
                onOpenMaps = {},
                onOpenArmory = {},
                onOpenCodex = {},
                onOpenLeaderboard = {},
                onToggleSfx = {},
                onToggleHaptics = {},
            )
        }

        val playNow = composeRule.onNodeWithTag("play_now_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertInsideViewport(playNow, viewportW, viewportH, "play_now_button")
        assertTrue("play_now_button width (${playNow.width}) should be in [148.dp, 220.dp]", playNow.width in 147.5.dp..220.5.dp)
        composeRule.onNodeWithTag("title_map_banner").assertIsDisplayed()
        assertNoTextTruncation(composeRule.onNodeWithText("HANGAR", useUnmergedTree = true), "HANGAR", "HANGAR label")
        assertNoTextTruncation(composeRule.onNodeWithText("INTEL", useUnmergedTree = true), "INTEL", "INTEL label")
        assertNoTextTruncation(composeRule.onNodeWithText("SCORES", useUnmergedTree = true), "SCORES", "SCORES label")
        assertNoTextTruncation(composeRule.onNodeWithText("PLAY NOW", useUnmergedTree = true), "PLAY NOW", "PLAY NOW label")
        maybeSaveScreenshot("title_overlay_1280x800.png")
    }
}
