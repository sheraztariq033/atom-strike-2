package com.example.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AtomStrikeMigrationTest {
    @Test
    fun `MIGRATION_4_5 preserves existing career profile and high scores with default settings`() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "migration_4_5_test.db"
            val dbFile = context.getDatabasePath(dbName)
            dbFile.parentFile?.mkdirs()
            if (dbFile.exists()) dbFile.delete()

            // Create v4 database manually matching Room's v4 schema
            val v4Db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            try {
                v4Db.execSQL(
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
                        `selectedMapName` TEXT NOT NULL,
                        `sfxEnabled` INTEGER NOT NULL,
                        `hapticsEnabled` INTEGER NOT NULL,
                        `reducedMotionEnabled` INTEGER NOT NULL,
                        `dailyBountyEpochDay` INTEGER NOT NULL,
                        `dailyBountyProgress` INTEGER NOT NULL,
                        `dailyBountyClaimed` INTEGER NOT NULL,
                        `loginStreakDays` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                v4Db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `high_scores` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `score` INTEGER NOT NULL,
                        `waveReached` INTEGER NOT NULL,
                        `kills` INTEGER NOT NULL,
                        `bossesDefeated` INTEGER NOT NULL,
                        `difficultyName` TEXT NOT NULL,
                        `skinName` TEXT NOT NULL,
                        `mapName` TEXT NOT NULL,
                        `timestampMs` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                v4Db.execSQL(
                    """
                    INSERT INTO career_profile (
                        id, totalKills, totalBossesDefeated, highestWave, highestScore, totalRuns,
                        selectedSkinName, selectedDifficultyName, selectedMapName, sfxEnabled, hapticsEnabled,
                        reducedMotionEnabled, dailyBountyEpochDay, dailyBountyProgress, dailyBountyClaimed, loginStreakDays
                    ) VALUES (
                        1, 420, 7, 15, 98750, 12, 'DESERT_VANGUARD', 'STANDARD', 'GLACIER_OUTPOST', 1, 0, 1, 20050, 3, 1, 5
                    )
                    """.trimIndent(),
                )
                v4Db.execSQL(
                    """
                    INSERT INTO high_scores (
                        score, waveReached, kills, bossesDefeated, difficultyName, skinName, mapName, timestampMs
                    ) VALUES (
                        98750, 15, 110, 3, 'STANDARD', 'DESERT_VANGUARD', 'GLACIER_OUTPOST', 1700000000000
                    )
                    """.trimIndent(),
                )
                v4Db.version = 4
            } finally {
                v4Db.close()
            }

            // Open with latest Room schema and full migration registry (no destructive fallback so schema mismatches fail)
            val migratedDb =
                Room
                    .databaseBuilder(context, AtomStrikeDatabase::class.java, dbName)
                    .addMigrations(*AtomStrikeDatabase.MIGRATIONS)
                    .allowMainThreadQueries()
                    .build()

            try {
                val profile = migratedDb.careerProfileDao().getProfileOnce()
                assertNotNull(profile)
                requireNotNull(profile)
                assertEquals(420, profile.totalKills)
                assertEquals(7, profile.totalBossesDefeated)
                assertEquals(15, profile.highestWave)
                assertEquals(98750, profile.highestScore)
                assertEquals(12, profile.totalRuns)
                assertEquals("GLACIER_OUTPOST", profile.selectedMapName)
                assertEquals(true, profile.sfxEnabled)
                assertEquals(false, profile.hapticsEnabled)
                assertEquals(true, profile.reducedMotionEnabled)
                assertEquals(20050L, profile.dailyBountyEpochDay)
                assertEquals(3, profile.dailyBountyProgress)
                assertEquals(true, profile.dailyBountyClaimed)
                assertEquals(5, profile.loginStreakDays)
                assertEquals(1.0f, profile.sfxVolume, 0.0001f)
                assertFalse(profile.reducedFlashAndShake)

                val scores = migratedDb.highScoreDao().observeTopScores().first()
                assertEquals(1, scores.size)
                assertEquals(98750, scores[0].score)
                assertEquals(15, scores[0].waveReached)
                assertEquals(110, scores[0].kills)
                assertEquals("GLACIER_OUTPOST", scores[0].mapName)
            } finally {
                migratedDb.close()
                dbFile.delete()
            }
        }

    @Test
    fun `MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, and MIGRATION_4_5 preserve v1 records through v5`() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "migration_1_5_test.db"
            val dbFile = context.getDatabasePath(dbName)
            dbFile.parentFile?.mkdirs()
            if (dbFile.exists()) dbFile.delete()

            val v1Db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            try {
                v1Db.execSQL(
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
                v1Db.execSQL(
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
                v1Db.execSQL(
                    """
                    INSERT INTO career_profile (
                        id, totalKills, totalBossesDefeated, highestWave, highestScore, totalRuns,
                        selectedSkinName, selectedDifficultyName, sfxEnabled, hapticsEnabled
                    ) VALUES (
                        1, 420, 7, 15, 98750, 12, 'DESERT_VANGUARD', 'STANDARD', 1, 0
                    )
                    """.trimIndent(),
                )
                v1Db.execSQL(
                    """
                    INSERT INTO high_scores (
                        score, waveReached, kills, bossesDefeated, difficultyName, skinName, timestampMs
                    ) VALUES (
                        98750, 15, 110, 3, 'STANDARD', 'DESERT_VANGUARD', 1700000000000
                    )
                    """.trimIndent(),
                )
                v1Db.version = 1
            } finally {
                v1Db.close()
            }

            val migratedDb =
                Room
                    .databaseBuilder(context, AtomStrikeDatabase::class.java, dbName)
                    .addMigrations(*AtomStrikeDatabase.MIGRATIONS)
                    .allowMainThreadQueries()
                    .build()

            try {
                val profile = migratedDb.careerProfileDao().getProfileOnce()
                assertNotNull(profile)
                requireNotNull(profile)
                assertEquals(420, profile.totalKills)
                assertEquals("NEO_TOKYO", profile.selectedMapName)
                assertFalse(profile.reducedMotionEnabled)
                assertEquals(0L, profile.dailyBountyEpochDay)
                assertEquals(0, profile.dailyBountyProgress)
                assertFalse(profile.dailyBountyClaimed)
                assertEquals(0, profile.loginStreakDays)
                assertEquals(1.0f, profile.sfxVolume, 0.0001f)
                assertFalse(profile.reducedFlashAndShake)

                val scores = migratedDb.highScoreDao().observeTopScores().first()
                assertEquals(1, scores.size)
                assertEquals(98750, scores[0].score)
                assertEquals("", scores[0].mapName)
            } finally {
                migratedDb.close()
                dbFile.delete()
            }
        }
}
