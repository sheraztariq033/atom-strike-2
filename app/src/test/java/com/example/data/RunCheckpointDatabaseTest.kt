package com.example.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.game.GamePhase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RunCheckpointDatabaseTest {
    private lateinit var context: Context
    private val dbName = "test_atom_strike_migration.db"
    private var db: AtomStrikeDatabase? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(dbName)
    }

    @After
    fun tearDown() {
        db?.close()
        db = null
        context.deleteDatabase(dbName)
    }

    @Test
    fun `migration from v1 to v6 preserves high_scores and career_profile and creates saved_run_checkpoint`() =
        runTest {
            val dbFile = context.getDatabasePath(dbName)
            dbFile.parentFile?.mkdirs()

            // Create a real version 1 SQLite schema matching AtomStrikeDatabase v1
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
                    INSERT INTO high_scores (id, score, waveReached, kills, bossesDefeated, difficultyName, skinName, timestampMs)
                    VALUES (1, 48920, 12, 412, 2, 'HARDCORE', 'OBSIDIAN_STEALTH', 1700000000000)
                    """.trimIndent(),
                )
                sqlite.execSQL(
                    """
                    INSERT INTO career_profile (id, totalKills, totalBossesDefeated, highestWave, highestScore, totalRuns, selectedSkinName, selectedDifficultyName, sfxEnabled, hapticsEnabled)
                    VALUES (1, 412, 2, 12, 48920, 9, 'OBSIDIAN_STEALTH', 'HARDCORE', 1, 0)
                    """.trimIndent(),
                )
                sqlite.version = 1
            }

            // Open with Room v6 + explicit migrations through MIGRATION_5_6
            val migratedDb =
                Room
                    .databaseBuilder(context, AtomStrikeDatabase::class.java, dbName)
                    .addMigrations(*AtomStrikeDatabase.MIGRATIONS)
                    .allowMainThreadQueries()
                    .build()
            db = migratedDb

            val scores = migratedDb.highScoreDao().observeTopScores().first()
            assertEquals(1, scores.size)
            assertEquals(48920, scores.first().score)
            assertEquals(12, scores.first().waveReached)
            assertEquals("HARDCORE", scores.first().difficultyName)
            assertEquals("", scores.first().mapName)

            val profile = migratedDb.careerProfileDao().getProfileOnce()
            assertNotNull(profile)
            assertEquals(412, profile!!.totalKills)
            assertEquals(2, profile.totalBossesDefeated)
            assertEquals(12, profile.highestWave)
            assertEquals(48920, profile.highestScore)
            assertEquals("OBSIDIAN_STEALTH", profile.selectedSkinName)
            assertEquals(BattleMap.TOKYO, BattleMap.fromSavedName(profile.selectedMapName))
            assertEquals(false, profile.reducedMotionEnabled)
            assertEquals(false, profile.hapticsEnabled)

            // Verify saved_run_checkpoint table works post-migration
            val repo = GameRepository(migratedDb)
            val checkpoint = sampleCheckpoint(wave = 7, phase = GamePhase.PLAYING)
            repo.saveCheckpoint(checkpoint)

            val restored = repo.savedCheckpoint.first()
            assertEquals(checkpoint, restored)
        }

    @Test
    fun `migration from v2 to v6 preserves selectedMapName and mapName and creates saved_run_checkpoint`() =
        runTest {
            val dbFile = context.getDatabasePath(dbName)
            dbFile.parentFile?.mkdirs()

            // Create a real version 2 SQLite schema matching AtomStrikeDatabase v2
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
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                sqlite.execSQL(
                    """
                    INSERT INTO high_scores (id, score, waveReached, kills, bossesDefeated, difficultyName, skinName, mapName, timestampMs)
                    VALUES (1, 52000, 14, 480, 3, 'OVERDRIVE', 'ARCTIC_AEGIS', 'GLACIER_OUTPOST', 1700000000000)
                    """.trimIndent(),
                )
                sqlite.execSQL(
                    """
                    INSERT INTO career_profile (id, totalKills, totalBossesDefeated, highestWave, highestScore, totalRuns, selectedSkinName, selectedDifficultyName, selectedMapName, sfxEnabled, hapticsEnabled)
                    VALUES (1, 480, 3, 14, 52000, 11, 'ARCTIC_AEGIS', 'OVERDRIVE', 'GLACIER_OUTPOST', 1, 1)
                    """.trimIndent(),
                )
                sqlite.version = 2
            }

            val migratedDb =
                Room
                    .databaseBuilder(context, AtomStrikeDatabase::class.java, dbName)
                    .addMigrations(*AtomStrikeDatabase.MIGRATIONS)
                    .allowMainThreadQueries()
                    .build()
            db = migratedDb

            val scores = migratedDb.highScoreDao().observeTopScores().first()
            assertEquals(1, scores.size)
            assertEquals("GLACIER_OUTPOST", scores.first().mapName)

            val profile = migratedDb.careerProfileDao().getProfileOnce()
            assertNotNull(profile)
            assertEquals("GLACIER_OUTPOST", profile!!.selectedMapName)

            val repo = GameRepository(migratedDb)
            val checkpoint = sampleCheckpoint(wave = 9, phase = GamePhase.PLAYING)
            repo.saveCheckpoint(checkpoint)

            assertEquals(checkpoint, repo.savedCheckpoint.first())
        }

    @Test
    fun `corrupt enum names in saved_run_checkpoint are discarded and return null`() =
        runTest {
            val inMemory =
                Room
                    .inMemoryDatabaseBuilder(context, AtomStrikeDatabase::class.java)
                    .allowMainThreadQueries()
                    .build()
            db = inMemory

            val repo = GameRepository(inMemory)

            val corrupt =
                RunCheckpointCodec
                    .toEntity(sampleCheckpoint(wave = 4, phase = GamePhase.PLAYING))
                    .copy(mapName = "NON_EXISTENT_MAP")
            inMemory.runCheckpointDao().upsertCheckpoint(corrupt)

            val loaded = repo.savedCheckpoint.first()
            assertNull(loaded)
            assertNull(inMemory.runCheckpointDao().getCheckpointOnce())
        }

    @Test
    fun `upgrade draft checkpoint with empty choices is rejected as corrupt`() =
        runTest {
            val inMemory =
                Room
                    .inMemoryDatabaseBuilder(context, AtomStrikeDatabase::class.java)
                    .allowMainThreadQueries()
                    .build()
            db = inMemory

            val repo = GameRepository(inMemory)

            val corruptDraft =
                RunCheckpointCodec
                    .toEntity(
                        sampleCheckpoint(wave = 3, phase = GamePhase.UPGRADE_DRAFT),
                    ).copy(pendingUpgradeChoicesEncoded = "")
            inMemory.runCheckpointDao().upsertCheckpoint(corruptDraft)

            assertNull(repo.loadValidCheckpointOnce())
            assertNull(inMemory.runCheckpointDao().getCheckpointOnce())
        }

    @Test
    fun `codec round-trips full checkpoint including upgrade stacks and pending draft choices`() {
        val original =
            sampleCheckpoint(
                wave = 5,
                phase = GamePhase.UPGRADE_DRAFT,
                choices = listOf(UpgradeId.TWIN_SALVO, UpgradeId.AEGIS_CAPACITOR, UpgradeId.REPAIR_NANOBOTS),
            )
        val entity = RunCheckpointCodec.toEntity(original)
        val decoded = RunCheckpointCodec.fromEntityOrNull(entity)
        assertEquals(original, decoded)
    }

    private fun sampleCheckpoint(
        wave: Int,
        phase: GamePhase,
        choices: List<UpgradeId> =
            if (phase == GamePhase.UPGRADE_DRAFT) {
                listOf(UpgradeId.TWIN_SALVO, UpgradeId.WARHEAD_PAYLOAD, UpgradeId.CIWS_RAILGUNS)
            } else {
                emptyList()
            },
    ): RunCheckpoint =
        RunCheckpoint(
            map = BattleMap.TOKYO,
            skin = SiloSkin.ARCTIC_AEGIS,
            difficulty = DifficultyMode.HARDCORE,
            warheadMode = WarheadMode.CRYO_SHATTER,
            wave = wave,
            score = 14250,
            kills = 118,
            bossesDefeated = 1,
            hull = 85f,
            maxHull = 125f,
            shield = 90f,
            maxShield = 140f,
            empCharge = 72f,
            laserCharge = 110f,
            nukeCharge = 180f,
            upgradeStacks =
                mapOf(
                    UpgradeId.TWIN_SALVO to 1,
                    UpgradeId.WARHEAD_PAYLOAD to 2,
                    UpgradeId.AEGIS_CAPACITOR to 1,
                ),
            activePhase = phase,
            pendingUpgradeChoices = choices,
            savedAtMs = 1700000123456L,
        )
}
