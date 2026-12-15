package com.example.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseMigrationTest {
    @Test
    fun migration1To2PreservesHighScoresAndCareerProfile() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "migration_test_${System.nanoTime()}.db"
            val dbFile = context.getDatabasePath(dbName)
            dbFile.parentFile?.mkdirs()

            // Create a version 1 database matching the original schema
            val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            rawDb.execSQL(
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
            rawDb.execSQL(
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
            rawDb.execSQL(
                """
                INSERT INTO `high_scores` (`score`, `waveReached`, `kills`, `bossesDefeated`, `difficultyName`, `skinName`, `timestampMs`)
                VALUES (9850, 7, 142, 1, 'HARDCORE', 'OBSIDIAN_STEALTH', 1700000000000)
                """.trimIndent(),
            )
            rawDb.execSQL(
                """
                INSERT INTO `career_profile` (`id`, `totalKills`, `totalBossesDefeated`, `highestWave`, `highestScore`, `totalRuns`, `selectedSkinName`, `selectedDifficultyName`, `sfxEnabled`, `hapticsEnabled`)
                VALUES (1, 142, 1, 7, 9850, 4, 'OBSIDIAN_STEALTH', 'HARDCORE', 1, 0)
                """.trimIndent(),
            )
            rawDb.version = 1
            rawDb.close()

            // Re-open using Room with explicit migration registry through v6
            val migratedDb =
                Room
                    .databaseBuilder(
                        context,
                        AtomStrikeDatabase::class.java,
                        dbName,
                    ).addMigrations(*AtomStrikeDatabase.MIGRATIONS)
                    .allowMainThreadQueries()
                    .build()

            try {
                val repo = GameRepository(migratedDb.highScoreDao(), migratedDb.careerProfileDao())
                val scores = repo.topScores.first()
                assertEquals(1, scores.size)
                assertEquals(9850, scores[0].score)
                assertEquals(7, scores[0].waveReached)
                assertEquals("HARDCORE", scores[0].difficultyName)
                assertEquals("", scores[0].mapName)

                val profile = migratedDb.careerProfileDao().getProfileOnce()!!
                assertEquals(142, profile.totalKills)
                assertEquals(1, profile.totalBossesDefeated)
                assertEquals(7, profile.highestWave)
                assertEquals(9850, profile.highestScore)
                assertEquals(4, profile.totalRuns)
                assertEquals("OBSIDIAN_STEALTH", profile.selectedSkinName)
                assertEquals(BattleMap.TOKYO, BattleMap.fromSavedName(profile.selectedMapName))
                assertFalse(profile.hapticsEnabled)
                assertFalse("Migrated tutorialCompleted should default to false", profile.tutorialCompleted)

                // Persisting tutorialCompleted = true preserves all existing career stats
                repo.setTutorialCompleted(true)
                val updated = migratedDb.careerProfileDao().getProfileOnce()!!
                assertTrue(updated.tutorialCompleted)
                assertEquals(9850, updated.highestScore)
                assertEquals(142, updated.totalKills)
            } finally {
                migratedDb.close()
                dbFile.delete()
            }
        }

    @Test
    fun migration2To3PreservesHighScoresAndCareerProfile() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "migration_2_3_test_${System.nanoTime()}.db"
            val dbFile = context.getDatabasePath(dbName)
            dbFile.parentFile?.mkdirs()

            // Create a version 2 database matching the schema after MIGRATION_1_2
            val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            rawDb.execSQL(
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
            rawDb.execSQL(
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
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            rawDb.execSQL(
                """
                INSERT INTO `high_scores` (`score`, `waveReached`, `kills`, `bossesDefeated`, `difficultyName`, `skinName`, `mapName`, `timestampMs`)
                VALUES (12400, 9, 180, 2, 'OVERDRIVE', 'OBSIDIAN_STEALTH', 'GLACIER_OUTPOST', 1700000000000)
                """.trimIndent(),
            )
            rawDb.execSQL(
                """
                INSERT INTO `career_profile` (`id`, `totalKills`, `totalBossesDefeated`, `highestWave`, `highestScore`, `totalRuns`, `selectedSkinName`, `selectedDifficultyName`, `selectedMapName`, `sfxEnabled`, `hapticsEnabled`)
                VALUES (1, 180, 2, 9, 12400, 5, 'OBSIDIAN_STEALTH', 'OVERDRIVE', 'GLACIER_OUTPOST', 1, 0)
                """.trimIndent(),
            )
            rawDb.version = 2
            rawDb.close()

            val migratedDb =
                Room
                    .databaseBuilder(
                        context,
                        AtomStrikeDatabase::class.java,
                        dbName,
                    ).addMigrations(*AtomStrikeDatabase.MIGRATIONS)
                    .allowMainThreadQueries()
                    .build()

            try {
                val repo = GameRepository(migratedDb.highScoreDao(), migratedDb.careerProfileDao())
                val scores = repo.topScores.first()
                assertEquals(1, scores.size)
                assertEquals(12400, scores[0].score)
                assertEquals("GLACIER_OUTPOST", scores[0].mapName)

                val profile = migratedDb.careerProfileDao().getProfileOnce()!!
                assertEquals(180, profile.totalKills)
                assertEquals("GLACIER_OUTPOST", profile.selectedMapName)
                assertFalse("Migrated tutorialCompleted should default to false", profile.tutorialCompleted)

                repo.setTutorialCompleted(true)
                val updated = migratedDb.careerProfileDao().getProfileOnce()!!
                assertTrue(updated.tutorialCompleted)
                assertEquals("GLACIER_OUTPOST", updated.selectedMapName)
            } finally {
                migratedDb.close()
                dbFile.delete()
            }
        }

    @Test
    fun migration3To4PreservesHighScoresReducedMotionAndCareerProfile() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "migration_3_4_test_${System.nanoTime()}.db"
            val dbFile = context.getDatabasePath(dbName)
            dbFile.parentFile?.mkdirs()

            // Create a version 3 database matching the schema after MIGRATION_2_3
            val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            rawDb.execSQL(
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
            rawDb.execSQL(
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
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            rawDb.execSQL(
                """
                INSERT INTO `high_scores` (`score`, `waveReached`, `kills`, `bossesDefeated`, `difficultyName`, `skinName`, `mapName`, `timestampMs`)
                VALUES (15200, 11, 210, 3, 'OVERDRIVE', 'OBSIDIAN_STEALTH', 'GLACIER_OUTPOST', 1700000000000)
                """.trimIndent(),
            )
            rawDb.execSQL(
                """
                INSERT INTO `career_profile` (`id`, `totalKills`, `totalBossesDefeated`, `highestWave`, `highestScore`, `totalRuns`, `selectedSkinName`, `selectedDifficultyName`, `selectedMapName`, `sfxEnabled`, `hapticsEnabled`, `reducedMotionEnabled`)
                VALUES (1, 210, 3, 11, 15200, 6, 'OBSIDIAN_STEALTH', 'OVERDRIVE', 'GLACIER_OUTPOST', 1, 0, 1)
                """.trimIndent(),
            )
            rawDb.version = 3
            rawDb.close()

            val migratedDb =
                Room
                    .databaseBuilder(
                        context,
                        AtomStrikeDatabase::class.java,
                        dbName,
                    ).addMigrations(*AtomStrikeDatabase.MIGRATIONS)
                    .allowMainThreadQueries()
                    .build()

            try {
                val repo = GameRepository(migratedDb.highScoreDao(), migratedDb.careerProfileDao())
                val scores = repo.topScores.first()
                assertEquals(1, scores.size)
                assertEquals(15200, scores[0].score)
                assertEquals("GLACIER_OUTPOST", scores[0].mapName)

                val profile = migratedDb.careerProfileDao().getProfileOnce()!!
                assertEquals(210, profile.totalKills)
                assertTrue("Migrated reducedMotionEnabled should be preserved", profile.reducedMotionEnabled)
                assertFalse("Migrated tutorialCompleted should default to false", profile.tutorialCompleted)

                repo.setTutorialCompleted(true)
                val updated = migratedDb.careerProfileDao().getProfileOnce()!!
                assertTrue(updated.tutorialCompleted)
                assertTrue(updated.reducedMotionEnabled)
            } finally {
                migratedDb.close()
                dbFile.delete()
            }
        }

    @Test
    fun migration4To5PreservesDailyBountyAndCareerProfile() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "migration_4_5_test_${System.nanoTime()}.db"
            val dbFile = context.getDatabasePath(dbName)
            dbFile.parentFile?.mkdirs()

            // Create a version 4 database matching the schema after MIGRATION_3_4
            val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            rawDb.execSQL(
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
            rawDb.execSQL(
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
            rawDb.execSQL(
                """
                INSERT INTO `career_profile` (
                    `id`, `totalKills`, `totalBossesDefeated`, `highestWave`, `highestScore`, `totalRuns`,
                    `selectedSkinName`, `selectedDifficultyName`, `selectedMapName`, `sfxEnabled`,
                    `hapticsEnabled`, `reducedMotionEnabled`, `dailyBountyEpochDay`, `dailyBountyProgress`,
                    `dailyBountyClaimed`, `loginStreakDays`
                ) VALUES (1, 320, 4, 13, 24500, 9, 'OBSIDIAN_STEALTH', 'OVERDRIVE', 'GLACIER_OUTPOST', 1, 0, 1, 20450, 35, 1, 5)
                """.trimIndent(),
            )
            rawDb.version = 4
            rawDb.close()

            val migratedDb =
                Room
                    .databaseBuilder(
                        context,
                        AtomStrikeDatabase::class.java,
                        dbName,
                    ).addMigrations(*AtomStrikeDatabase.MIGRATIONS)
                    .allowMainThreadQueries()
                    .build()

            try {
                val repo = GameRepository(migratedDb.highScoreDao(), migratedDb.careerProfileDao())
                val profile = migratedDb.careerProfileDao().getProfileOnce()!!
                assertEquals(320, profile.totalKills)
                assertEquals(20450L, profile.dailyBountyEpochDay)
                assertEquals(35, profile.dailyBountyProgress)
                assertTrue(profile.dailyBountyClaimed)
                assertEquals(5, profile.loginStreakDays)
                assertEquals(1.0f, profile.sfxVolume, 0.0001f)
                assertFalse(profile.reducedFlashAndShake)
                assertFalse("Migrated tutorialCompleted should default to false", profile.tutorialCompleted)

                repo.setTutorialCompleted(true)
                val updated = migratedDb.careerProfileDao().getProfileOnce()!!
                assertTrue(updated.tutorialCompleted)
                assertEquals(5, updated.loginStreakDays)
                assertTrue(updated.dailyBountyClaimed)
            } finally {
                migratedDb.close()
                dbFile.delete()
            }
        }

    @Test
    fun migration5To6PreservesSfxVolumeReducedFlashAndCareerProfile() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "migration_5_6_test_${System.nanoTime()}.db"
            val dbFile = context.getDatabasePath(dbName)
            dbFile.parentFile?.mkdirs()

            // Create a version 5 database matching the schema after MIGRATION_4_5
            val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            rawDb.execSQL(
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
            rawDb.execSQL(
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
                    `sfxVolume` REAL NOT NULL,
                    `reducedFlashAndShake` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            rawDb.execSQL(
                """
                INSERT INTO `career_profile` (
                    `id`, `totalKills`, `totalBossesDefeated`, `highestWave`, `highestScore`, `totalRuns`,
                    `selectedSkinName`, `selectedDifficultyName`, `selectedMapName`, `sfxEnabled`,
                    `hapticsEnabled`, `reducedMotionEnabled`, `dailyBountyEpochDay`, `dailyBountyProgress`,
                    `dailyBountyClaimed`, `loginStreakDays`, `sfxVolume`, `reducedFlashAndShake`
                ) VALUES (1, 500, 8, 16, 42000, 14, 'OBSIDIAN_STEALTH', 'OVERDRIVE', 'GLACIER_OUTPOST', 1, 0, 1, 20460, 40, 1, 6, 0.75, 1)
                """.trimIndent(),
            )
            rawDb.version = 5
            rawDb.close()

            val migratedDb =
                Room
                    .databaseBuilder(
                        context,
                        AtomStrikeDatabase::class.java,
                        dbName,
                    ).addMigrations(*AtomStrikeDatabase.MIGRATIONS)
                    .allowMainThreadQueries()
                    .build()

            try {
                val repo = GameRepository(migratedDb.highScoreDao(), migratedDb.careerProfileDao())
                val profile = migratedDb.careerProfileDao().getProfileOnce()!!
                assertEquals(500, profile.totalKills)
                assertEquals(0.75f, profile.sfxVolume, 0.0001f)
                assertTrue(profile.reducedFlashAndShake)
                assertFalse("Migrated tutorialCompleted should default to false", profile.tutorialCompleted)

                repo.setTutorialCompleted(true)
                val updated = migratedDb.careerProfileDao().getProfileOnce()!!
                assertTrue(updated.tutorialCompleted)
                assertEquals(0.75f, updated.sfxVolume, 0.0001f)
                assertTrue(updated.reducedFlashAndShake)
            } finally {
                migratedDb.close()
                dbFile.delete()
            }
        }
}
