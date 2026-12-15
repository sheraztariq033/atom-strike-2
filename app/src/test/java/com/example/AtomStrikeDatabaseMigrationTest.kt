package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AtomStrikeDatabase
import com.example.data.BattleMap
import com.example.data.DailyOperationRecord
import com.example.data.DailyOpsGenerator
import com.example.data.DefenseShip
import com.example.data.DifficultyMode
import com.example.data.GameRepository
import com.example.data.HangarUpgrade
import com.example.data.PurchaseResult
import com.example.data.SiloSkin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AtomStrikeDatabaseMigrationTest {
    @Test
    fun migration1To2_preservesExistingRecordsAndAppliesColumnDefaults() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "migration_1_2_test.db"
            context.deleteDatabase(dbName)

            val dbFile = context.getDatabasePath(dbName)
            dbFile.parentFile?.mkdirs()

            // Create a version 1 database matching the pre-migration Room schema
            SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sqlite ->
                sqlite.execSQL(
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
                sqlite.execSQL(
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
                sqlite.execSQL(
                    """
                    INSERT INTO `career_profile` (
                        `id`, `totalKills`, `totalBossesDefeated`, `highestWave`, `highestScore`,
                        `totalRuns`, `selectedSkinName`, `selectedDifficultyName`, `sfxEnabled`, `hapticsEnabled`
                    ) VALUES (1, 250, 3, 12, 95000, 7, 'DESERT_VANGUARD', 'HARDCORE', 1, 0)
                    """.trimIndent(),
                )
                sqlite.execSQL(
                    """
                    INSERT INTO `high_scores` (
                        `id`, `score`, `waveReached`, `kills`, `bossesDefeated`,
                        `difficultyName`, `skinName`, `timestampMs`
                    ) VALUES (1, 95000, 12, 160, 2, 'HARDCORE', 'DESERT_VANGUARD', 1700000000000)
                    """.trimIndent(),
                )
                sqlite.version = 1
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
                assertEquals(250, profile!!.totalKills)
                assertEquals(95_000, profile.highestScore)
                assertEquals("NEO_TOKYO", profile.selectedMapName)
                assertEquals(BattleMap.TOKYO, BattleMap.fromSavedName(profile.selectedMapName))
                assertEquals(0, profile.commandCredits)
                assertEquals(0, profile.currentStreak)

                val scores = migratedDb.highScoreDao().observeTopScores().first()
                assertEquals(1, scores.size)
                assertEquals(95_000, scores[0].score)
                assertEquals("", scores[0].mapName)

                val repository =
                    GameRepository(
                        migratedDb.highScoreDao(),
                        migratedDb.careerProfileDao(),
                        migratedDb.dailyOpsDao(),
                    )
                val migratedProfile = repository.ensureProfileInitialized()
                assertEquals(BattleMap.TOKYO.name, migratedProfile.selectedMapName)
                assertEquals(250, migratedProfile.totalKills)
                assertEquals(95_000, migratedProfile.highestScore)
                repository.selectMap(BattleMap.GLACIER_OUTPOST)
                repository.recordCompletedRun(
                    score = 120_000,
                    waveReached = 14,
                    kills = 210,
                    bossesDefeated = 2,
                    difficulty = DifficultyMode.OVERDRIVE,
                    skin = SiloSkin.DESERT_VANGUARD,
                    map = BattleMap.GLACIER_OUTPOST,
                )
            } finally {
                migratedDb.close()
            }

            // Re-open database to confirm selectedMapName and new high score survive restart
            val reopenedDb =
                Room
                    .databaseBuilder(context, AtomStrikeDatabase::class.java, dbName)
                    .addMigrations(*AtomStrikeDatabase.MIGRATIONS)
                    .allowMainThreadQueries()
                    .build()

            try {
                val restoredProfile = reopenedDb.careerProfileDao().getProfileOnce()
                assertEquals(BattleMap.GLACIER_OUTPOST.name, restoredProfile?.selectedMapName)

                val restoredScores = reopenedDb.highScoreDao().observeTopScores().first()
                assertEquals(2, restoredScores.size)
                assertEquals(BattleMap.GLACIER_OUTPOST.name, restoredScores[0].mapName)
                assertEquals("", restoredScores[1].mapName)
            } finally {
                reopenedDb.close()
                context.deleteDatabase(dbName)
            }
        }

    @Test
    fun observeScoresByDifficulty_returnsAllStandardRunsWhenOverdriveExceeds50() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db =
                Room
                    .inMemoryDatabaseBuilder(context, AtomStrikeDatabase::class.java)
                    .allowMainThreadQueries()
                    .build()

            try {
                val repository = GameRepository(db.highScoreDao(), db.careerProfileDao())

                // Insert 55 high-scoring OVERDRIVE runs
                for (i in 1..55) {
                    repository.recordCompletedRun(
                        score = 100_000 + i * 1_000,
                        waveReached = 15,
                        kills = 200,
                        bossesDefeated = 2,
                        difficulty = DifficultyMode.OVERDRIVE,
                        skin = SiloSkin.DESERT_VANGUARD,
                        map = BattleMap.LONDON,
                    )
                }

                // Insert 5 lower-scoring STANDARD runs
                for (i in 1..5) {
                    repository.recordCompletedRun(
                        score = 10_000 + i * 500,
                        waveReached = 6,
                        kills = 80,
                        bossesDefeated = 1,
                        difficulty = DifficultyMode.STANDARD,
                        skin = SiloSkin.DESERT_VANGUARD,
                        map = BattleMap.TOKYO,
                    )
                }

                // Global top 50 contains only OVERDRIVE runs
                val globalTop = repository.observeScores(null).first()
                assertEquals(50, globalTop.size)
                assertEquals(true, globalTop.all { it.difficultyName == DifficultyMode.OVERDRIVE.name })

                // Querying STANDARD directly returns all 5 STANDARD runs
                val standardScores = repository.observeScores(DifficultyMode.STANDARD).first()
                assertEquals(5, standardScores.size)
                assertEquals(12_500, standardScores.first().score)
                assertEquals(10_500, standardScores.last().score)
                assertEquals(true, standardScores.all { it.mapName == BattleMap.TOKYO.name })

                // Querying OVERDRIVE returns up to 50 OVERDRIVE runs
                val overdriveScores = repository.observeScores(DifficultyMode.OVERDRIVE).first()
                assertEquals(50, overdriveScores.size)
                assertEquals(155_000, overdriveScores.first().score)
            } finally {
                db.close()
            }
        }

    @Test
    fun migration3To4_preservesCareerProfileAndAppliesBountyDefaults() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "migration_3_4_test.db"
            context.deleteDatabase(dbName)

            val dbFile = context.getDatabasePath(dbName)
            dbFile.parentFile?.mkdirs()

            // Create a version 3 database matching the pre-migration Room schema
            SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sqlite ->
                sqlite.execSQL(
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
                sqlite.execSQL(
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
                sqlite.execSQL(
                    """
                    INSERT INTO `career_profile` (
                        `id`, `totalKills`, `totalBossesDefeated`, `highestWave`, `highestScore`,
                        `totalRuns`, `selectedSkinName`, `selectedDifficultyName`, `selectedMapName`,
                        `sfxEnabled`, `hapticsEnabled`, `reducedMotionEnabled`
                    ) VALUES (1, 610, 6, 15, 134500, 14, 'SOLAR_TITAN', 'OVERDRIVE', 'NEO_TOKYO', 1, 1, 1)
                    """.trimIndent(),
                )
                sqlite.version = 3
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
                assertEquals(610, profile!!.totalKills)
                assertEquals(6, profile.totalBossesDefeated)
                assertEquals(15, profile.highestWave)
                assertEquals(134_500, profile.highestScore)
                assertEquals(14, profile.totalRuns)
                assertEquals(true, profile.reducedMotionEnabled)
                assertEquals(0L, profile.dailyBountyEpochDay)
                assertEquals(0, profile.dailyBountyProgress)
                assertFalse(profile.dailyBountyClaimed)
                assertEquals(0, profile.loginStreakDays)
                assertEquals(0, profile.alloyBalance)
                assertEquals(DefenseShip.VANGUARD_SILO, profile.selectedShip())
            } finally {
                migratedDb.close()
                context.deleteDatabase(dbName)
            }
        }

    @Test
    fun migration5ToCurrent_preservesScoresCountersSkinsHangarDailyOpsAndMonetizationTables() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "migration_5_current_test.db"
            context.deleteDatabase(dbName)

            val dbFile = context.getDatabasePath(dbName)
            dbFile.parentFile?.mkdirs()

            // Create a version 5 database matching the pre-hangar / pre-daily-ops / pre-monetization Room schema
            SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sqlite ->
                sqlite.execSQL(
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
                sqlite.execSQL(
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
                sqlite.execSQL(
                    """
                    INSERT INTO `career_profile` (
                        `id`, `totalKills`, `totalBossesDefeated`, `highestWave`, `highestScore`,
                        `totalRuns`, `selectedSkinName`, `selectedDifficultyName`, `selectedMapName`,
                        `sfxEnabled`, `hapticsEnabled`, `reducedMotionEnabled`,
                        `dailyBountyEpochDay`, `dailyBountyProgress`, `dailyBountyClaimed`, `loginStreakDays`,
                        `sfxVolume`, `reducedFlashAndShake`
                    ) VALUES (1, 180, 2, 7, 62000, 5, 'ARCTIC_AEGIS', 'HARDCORE', 'NEO_TOKYO', 1, 1, 1, 20000, 35, 0, 2, 0.75, 1)
                    """.trimIndent(),
                )
                sqlite.execSQL(
                    """
                    INSERT INTO `high_scores` (
                        `id`, `score`, `waveReached`, `kills`, `bossesDefeated`,
                        `difficultyName`, `skinName`, `mapName`, `timestampMs`
                    ) VALUES (1, 62000, 7, 110, 1, 'HARDCORE', 'ARCTIC_AEGIS', 'NEO_TOKYO', 1700000000000)
                    """.trimIndent(),
                )
                sqlite.version = 5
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
                assertEquals(180, profile!!.totalKills)
                assertEquals(2, profile.totalBossesDefeated)
                assertEquals(7, profile.highestWave)
                assertEquals(62_000, profile.highestScore)
                assertEquals(5, profile.totalRuns)
                assertEquals(SiloSkin.ARCTIC_AEGIS.name, profile.selectedSkinName)
                assertEquals(20_000L, profile.dailyBountyEpochDay)
                assertEquals(35, profile.dailyBountyProgress)
                assertEquals(2, profile.loginStreakDays)
                assertEquals(0.75f, profile.sfxVolume, 0.0001f)
                assertTrue(profile.reducedFlashAndShake)
                assertTrue(SiloSkin.OBSIDIAN_STEALTH.isUnlocked(profile.highestWave, profile.totalBossesDefeated, profile.totalKills))
                assertTrue(SiloSkin.ARCTIC_AEGIS.isUnlocked(profile.highestWave, profile.totalBossesDefeated, profile.totalKills))
                assertTrue(SiloSkin.SOLAR_TITAN.isUnlocked(profile.highestWave, profile.totalBossesDefeated, profile.totalKills))
                assertEquals(0, profile.alloyBalance)
                assertEquals(DefenseShip.VANGUARD_SILO, profile.selectedShip())
                assertEquals(setOf(DefenseShip.VANGUARD_SILO), profile.unlockedShips())
                assertEquals(0, profile.shieldUpgradeRank)
                assertEquals(0, profile.turretUpgradeRank)
                assertEquals(0, profile.commandCredits)
                assertEquals(0, profile.currentStreak)
                assertEquals(0, profile.bestStreak)
                assertEquals(-1L, profile.lastStreakEpochDay)
                assertEquals(-1L, profile.lastStreakRewardClaimedEpochDay)
                assertEquals(0, profile.completedContractsTotal)
                assertEquals(0, profile.completedDailyOpsTotal)
                assertEquals("", profile.unlockedBadges)

                val scores = migratedDb.highScoreDao().observeTopScores().first()
                assertEquals(1, scores.size)
                assertEquals(62_000, scores[0].score)

                // Verify new daily_contracts and daily_operations tables are readable & writable
                val epochDay = 20_500L
                val contracts = DailyOpsGenerator.generateContracts(epochDay)
                migratedDb.dailyOpsDao().upsertContracts(contracts)
                val storedContracts = migratedDb.dailyOpsDao().getContractsForDay(epochDay)
                assertEquals(3, storedContracts.size)

                val opRecord = DailyOpsGenerator.generateOperation(epochDay)
                migratedDb.dailyOpsDao().upsertOperation(opRecord)
                val storedOp = migratedDb.dailyOpsDao().getOperationForDay(epochDay)
                assertNotNull(storedOp)
                assertEquals(opRecord.seedDisplayCode, storedOp!!.seedDisplayCode)

                // Verify monetization_cache table is readable & writable
                migratedDb.monetizationCacheDao().upsertCache(
                    com.example.data.MonetizationCacheEntity(
                        uid = "pilot-v6",
                        pilotDisplayName = "Commander",
                        isSignedIn = true,
                        atomCores = 3400,
                        removeAdsOwned = true,
                        ownedSkinsCsv = "ARCTIC_AEGIS,OBSIDIAN_STEALTH",
                    ),
                )
                val cache = migratedDb.monetizationCacheDao().getCacheOnce()
                assertNotNull(cache)
                assertEquals(3400, cache!!.atomCores)
                assertEquals(true, cache.removeAdsOwned)
                assertEquals(setOf("ARCTIC_AEGIS", "OBSIDIAN_STEALTH"), cache.ownedSkinsSet())

                // Verify Alloy earned from a run and upgrade purchase persist across reopen
                val repo =
                    GameRepository(
                        migratedDb.highScoreDao(),
                        migratedDb.careerProfileDao(),
                        migratedDb.dailyOpsDao(),
                    )
                val runResult =
                    repo.recordCompletedRun(
                        score = 70_000,
                        waveReached = 8,
                        kills = 120,
                        bossesDefeated = 1,
                        difficulty = DifficultyMode.HARDCORE,
                        skin = SiloSkin.ARCTIC_AEGIS,
                        map = BattleMap.TOKYO,
                    )
                assertTrue(runResult.alloyEarned > 0)
                val buyResult = repo.purchaseHangarUpgrade(HangarUpgrade.AEGIS_CAPACITOR)
                assertTrue(buyResult is PurchaseResult.Success)
            } finally {
                migratedDb.close()
            }

            val reopenedDb =
                Room
                    .databaseBuilder(context, AtomStrikeDatabase::class.java, dbName)
                    .addMigrations(*AtomStrikeDatabase.MIGRATIONS)
                    .allowMainThreadQueries()
                    .build()

            try {
                val restored = reopenedDb.careerProfileDao().getProfileOnce()!!
                assertEquals(1, restored.shieldUpgradeRank)
                assertTrue(restored.alloyBalance > 0)
            } finally {
                reopenedDb.close()
                context.deleteDatabase(dbName)
            }
        }

    @Test
    fun migration8To10_preservesMainV8MonetizationAndOnboardingData() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "migration_8_10_test.db"
            context.deleteDatabase(dbName)

            val dbFile = context.getDatabasePath(dbName)
            dbFile.parentFile?.mkdirs()

            // Create a version 8 database matching origin/main's v8 schema
            // (saved_run_checkpoint from v6, monetization_cache from v7, tutorialCompleted from v8)
            SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sqlite ->
                sqlite.execSQL(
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
                sqlite.execSQL(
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
                        `tutorialCompleted` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                sqlite.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_run_checkpoint` (
                        `id` INTEGER NOT NULL,
                        `mapName` TEXT NOT NULL,
                        `skinName` TEXT NOT NULL,
                        `difficultyName` TEXT NOT NULL,
                        `warheadModeName` TEXT NOT NULL,
                        `wave` INTEGER NOT NULL,
                        `score` INTEGER NOT NULL,
                        `kills` INTEGER NOT NULL,
                        `bossesDefeated` INTEGER NOT NULL,
                        `hull` REAL NOT NULL,
                        `maxHull` REAL NOT NULL,
                        `shield` REAL NOT NULL,
                        `maxShield` REAL NOT NULL,
                        `empCharge` REAL NOT NULL,
                        `laserCharge` REAL NOT NULL,
                        `nukeCharge` REAL NOT NULL,
                        `upgradeStacksEncoded` TEXT NOT NULL,
                        `activePhaseName` TEXT NOT NULL,
                        `pendingUpgradeChoicesEncoded` TEXT NOT NULL,
                        `savedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                sqlite.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `monetization_cache` (
                        `id` INTEGER NOT NULL,
                        `uid` TEXT NOT NULL DEFAULT '',
                        `pilotDisplayName` TEXT NOT NULL DEFAULT '',
                        `isSignedIn` INTEGER NOT NULL DEFAULT 0,
                        `atomCores` INTEGER NOT NULL DEFAULT 0,
                        `removeAdsOwned` INTEGER NOT NULL DEFAULT 0,
                        `ownedSkinsCsv` TEXT NOT NULL DEFAULT '',
                        `bonusDraftRerolls` INTEGER NOT NULL DEFAULT 0,
                        `lastSyncedEpochMs` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                sqlite.execSQL(
                    """
                    INSERT INTO `career_profile` (
                        `id`, `totalKills`, `totalBossesDefeated`, `highestWave`, `highestScore`,
                        `totalRuns`, `selectedSkinName`, `selectedDifficultyName`, `selectedMapName`,
                        `sfxEnabled`, `hapticsEnabled`, `reducedMotionEnabled`,
                        `dailyBountyEpochDay`, `dailyBountyProgress`, `dailyBountyClaimed`, `loginStreakDays`,
                        `sfxVolume`, `reducedFlashAndShake`, `tutorialCompleted`
                    ) VALUES (1, 310, 4, 11, 88000, 9, 'ARCTIC_AEGIS', 'HARDCORE', 'TOKYO', 1, 1, 0, 20500, 40, 1, 3, 0.85, 0, 1)
                    """.trimIndent(),
                )
                sqlite.execSQL(
                    """
                    INSERT INTO `monetization_cache` (
                        `id`, `uid`, `pilotDisplayName`, `isSignedIn`, `atomCores`,
                        `removeAdsOwned`, `ownedSkinsCsv`, `bonusDraftRerolls`, `lastSyncedEpochMs`
                    ) VALUES (1, 'pilot-main-v8', 'AcePilot', 1, 2200, 1, 'SOLAR_TITAN', 2, 1750000000000)
                    """.trimIndent(),
                )
                sqlite.version = 8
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
                assertEquals(310, profile!!.totalKills)
                assertTrue(profile.tutorialCompleted)
                assertEquals(0, profile.alloyBalance)
                assertEquals(DefenseShip.VANGUARD_SILO, profile.selectedShip())
                assertEquals(0, profile.commandCredits)
                assertEquals(0, profile.currentStreak)

                val cache = migratedDb.monetizationCacheDao().getCacheOnce()
                assertNotNull(cache)
                assertEquals("pilot-main-v8", cache!!.uid)
                assertEquals(2200, cache.atomCores)
                assertTrue(cache.removeAdsOwned)
                assertEquals(setOf("SOLAR_TITAN"), cache.ownedSkinsSet())
            } finally {
                migratedDb.close()
                context.deleteDatabase(dbName)
            }
        }
}
