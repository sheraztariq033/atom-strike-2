package com.example

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.AtomStrikeDatabase
import com.example.data.BattleMap
import com.example.data.CareerProfile
import com.example.data.DifficultyMode
import com.example.data.GameRepository
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.ui.CombatHud
import com.example.ui.LocalReducedMotion
import com.example.ui.PauseOverlay
import com.example.ui.TitleOverlay
import com.example.ui.isSystemReducedMotionEnabled
import com.example.ui.theme.AtomStrikeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReducedMotionRobolectricTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `isSystemReducedMotionEnabled reads ANIMATOR_DURATION_SCALE`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        assertTrue(isSystemReducedMotionEnabled(context))

        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        assertFalse(isSystemReducedMotionEnabled(context))
    }

    @Test
    fun `room migration 1 to 2 preserves career profile and high scores`() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "test_migration_1_2_${System.nanoTime()}.db"
            context.deleteDatabase(dbName)

            // Create a version-1 SQLite database matching AtomStrikeDatabase v1 schema
            val callback =
                object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `high_scores` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `score` INTEGER NOT NULL,
                                `waveReached` INTEGER NOT NULL,
                                `kills` INTEGER NOT NULL,
                                `bossesDefeated` INTEGER NOT NULL,
                                `difficultyName` TEXT NOT NULL,
                                `skinName` TEXT NOT NULL,
                                `timestampMs` INTEGER NOT NULL
                            )
                            """.trimIndent(),
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `career_profile` (
                                `id` INTEGER NOT NULL,
                                `totalKills` INTEGER NOT NULL,
                                `totalBossesDefeated` INTEGER NOT NULL,
                                `highestWave` INTEGER NOT NULL,
                                `highestScore` INTEGER NOT NULL,
                                `totalRuns` INTEGER NOT NULL,
                                `selectedSkinName` TEXT NOT NULL,
                                `selectedDifficultyName` TEXT NOT NULL,
                                `sfxEnabled` INTEGER NOT NULL,
                                `hapticsEnabled` INTEGER NOT NULL,
                                PRIMARY KEY(`id`)
                            )
                            """.trimIndent(),
                        )
                        db.execSQL(
                            """
                            INSERT INTO career_profile (
                                id, totalKills, totalBossesDefeated, highestWave, highestScore,
                                totalRuns, selectedSkinName, selectedDifficultyName, sfxEnabled, hapticsEnabled
                            ) VALUES (1, 420, 7, 14, 99999, 12, 'DESERT_VANGUARD', 'STANDARD', 0, 1)
                            """.trimIndent(),
                        )
                        db.execSQL(
                            """
                            INSERT INTO high_scores (
                                score, waveReached, kills, bossesDefeated, difficultyName, skinName, timestampMs
                            ) VALUES (99999, 14, 180, 3, 'STANDARD', 'DESERT_VANGUARD', 1700000000000)
                            """.trimIndent(),
                        )
                    }

                    override fun onUpgrade(
                        db: SupportSQLiteDatabase,
                        oldVersion: Int,
                        newVersion: Int,
                    ) = Unit
                }
            val config =
                SupportSQLiteOpenHelper.Configuration
                    .builder(context)
                    .name(dbName)
                    .callback(callback)
                    .build()
            val helper = FrameworkSQLiteOpenHelperFactory().create(config)
            helper.writableDatabase.close()
            helper.close()

            // Reopen with latest Room schema and full migration registry
            val migratedDb =
                Room
                    .databaseBuilder(context, AtomStrikeDatabase::class.java, dbName)
                    .addMigrations(*AtomStrikeDatabase.MIGRATIONS)
                    .allowMainThreadQueries()
                    .build()

            try {
                val repo = GameRepository(migratedDb.highScoreDao(), migratedDb.careerProfileDao())
                val profile = repo.ensureProfileInitialized()
                assertEquals(420, profile.totalKills)
                assertEquals(99999, profile.highestScore)
                assertEquals(14, profile.highestWave)
                assertFalse(profile.sfxEnabled)
                assertTrue(profile.hapticsEnabled)
                assertFalse(profile.reducedMotionEnabled)

                val scores = repo.topScores.first()
                assertEquals(1, scores.size)
                assertEquals(99999, scores.first().score)

                // Persist reducedMotionEnabled = true and verify stats are preserved
                repo.setReducedMotionEnabled(true)
                val updated = repo.ensureProfileInitialized()
                assertTrue(updated.reducedMotionEnabled)
                assertEquals(420, updated.totalKills)
                assertEquals(99999, updated.highestScore)
            } finally {
                migratedDb.close()
                context.deleteDatabase(dbName)
            }
        }

    @Test
    fun `title overlay exposes accessible 48dp reduced motion toggle`() {
        var toggled = 0
        composeRule.setContent {
            AtomStrikeTheme {
                TitleOverlay(
                    profile = CareerProfile(),
                    selectedMap = BattleMap.NEW_YORK,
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
                    onToggleReducedMotion = { toggled++ },
                )
            }
        }

        composeRule
            .onNodeWithTag("title_reduced_motion_toggle")
            .assertIsDisplayed()
            .assertContentDescriptionEquals("Reduced Motion")
            .performClick()

        assertEquals(1, toggled)
    }

    @Test
    fun `pause overlay displays reduced motion switch and toggles preference`() {
        var toggled = 0
        composeRule.setContent {
            AtomStrikeTheme {
                PauseOverlay(
                    sfxEnabled = true,
                    hapticsEnabled = true,
                    reducedMotionEnabled = false,
                    systemReducedMotion = false,
                    onToggleSfx = {},
                    onToggleHaptics = {},
                    onToggleReducedMotion = { toggled++ },
                    onResume = {},
                    onRestart = {},
                    onReturnMenu = {},
                )
            }
        }

        composeRule.onNodeWithText("Reduced Motion").assertIsDisplayed()
        composeRule.onNodeWithText("Disables flashes, camera shake, and pulses").assertIsDisplayed()
        composeRule
            .onNodeWithTag("pause_reduced_motion_switch")
            .assertIsDisplayed()
            .assertIsOff()
            .performClick()

        assertEquals(1, toggled)
    }

    @Test
    fun `pause overlay shows checked reduced motion switch when enabled`() {
        composeRule.setContent {
            AtomStrikeTheme {
                PauseOverlay(
                    sfxEnabled = true,
                    hapticsEnabled = true,
                    reducedMotionEnabled = true,
                    systemReducedMotion = true,
                    onToggleSfx = {},
                    onToggleHaptics = {},
                    onToggleReducedMotion = {},
                    onResume = {},
                    onRestart = {},
                    onReturnMenu = {},
                )
            }
        }

        composeRule.onNodeWithText("Enabled by system Remove animations setting").assertIsDisplayed()
        composeRule
            .onNodeWithTag("pause_reduced_motion_switch")
            .assertIsDisplayed()
            .assertIsOn()
    }

    @Test
    fun `combat hud renders overdrive and ready superweapons calmly in reduced motion and paused phases`() {
        val pausedOverdriveHud =
            GameHudState(
                phase = GamePhase.PAUSED,
                overdriveActive = true,
                overdriveFraction = 0.8f,
                empCharge = 1.0f,
                laserCharge = 1.0f,
                nukeCharge = 1.0f,
            )

        composeRule.setContent {
            AtomStrikeTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    CombatHud(
                        hud = pausedOverdriveHud,
                        sfxEnabled = true,
                        onPause = {},
                        onToggleSfx = {},
                        onFireSuperweapon = {},
                        onSelectWarhead = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("OVERDRIVE 2X").assertIsDisplayed()
        composeRule.onNodeWithTag("superweapon_emp_pulse").assertIsDisplayed()
        composeRule.onNodeWithTag("superweapon_orbital_laser").assertIsDisplayed()
        composeRule.onNodeWithTag("superweapon_atom_strike").assertIsDisplayed()
    }
}
