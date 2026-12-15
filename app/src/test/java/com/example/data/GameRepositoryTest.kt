package com.example.data

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GameRepositoryTest {
    private lateinit var database: AtomStrikeDatabase
    private lateinit var repository: GameRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room
                .inMemoryDatabaseBuilder(context, AtomStrikeDatabase::class.java)
                .allowMainThreadQueries()
                .addMigrations(*AtomStrikeDatabase.MIGRATIONS)
                .build()
        repository = GameRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `setSfxVolume persists clamped volume values`() =
        runTest {
            repository.setSfxVolume(0.65f)
            assertEquals(0.65f, repository.ensureProfileInitialized().sfxVolume, 0.0001f)

            repository.setSfxVolume(1.8f)
            assertEquals(1.0f, repository.ensureProfileInitialized().sfxVolume, 0.0001f)

            repository.setSfxVolume(-0.3f)
            assertEquals(0f, repository.ensureProfileInitialized().sfxVolume, 0.0001f)

            repository.setSfxVolume(Float.NaN)
            assertEquals(0f, repository.ensureProfileInitialized().sfxVolume, 0.0001f)
        }

    @Test
    fun `setReducedFlashAndShake persists toggle without clobbering other fields`() =
        runTest {
            repository.setSfxVolume(0.4f)
            repository.setHapticsEnabled(false)

            repository.setReducedFlashAndShake(true)
            val enabledProfile = repository.ensureProfileInitialized()
            assertTrue(enabledProfile.reducedFlashAndShake)
            assertEquals(0.4f, enabledProfile.sfxVolume, 0.0001f)
            assertFalse(enabledProfile.hapticsEnabled)

            repository.setReducedFlashAndShake(false)
            assertFalse(repository.ensureProfileInitialized().reducedFlashAndShake)
        }

    @Test
    fun `schema json v1 through v7 are exported and database exposes migration registry`() {
        val schemaV1 = File("schemas/com.example.data.AtomStrikeDatabase/1.json")
        assertTrue(
            "Expected exported Room schema v1 at ${schemaV1.absolutePath}",
            schemaV1.exists(),
        )
        val contentV1 = schemaV1.readText()
        assertTrue(contentV1.contains("\"tableName\": \"high_scores\""))
        assertTrue(contentV1.contains("\"tableName\": \"career_profile\""))

        val schemaV2 = File("schemas/com.example.data.AtomStrikeDatabase/2.json")
        assertTrue(
            "Expected exported Room schema v2 at ${schemaV2.absolutePath}",
            schemaV2.exists(),
        )
        val contentV2 = schemaV2.readText()
        assertTrue(contentV2.contains("\"tableName\": \"high_scores\""))
        assertTrue(contentV2.contains("\"tableName\": \"career_profile\""))
        assertTrue(contentV2.contains("\"columnName\": \"selectedMapName\""))
        assertTrue(contentV2.contains("\"columnName\": \"mapName\""))

        val schemaV3 = File("schemas/com.example.data.AtomStrikeDatabase/3.json")
        assertTrue(
            "Expected exported Room schema v3 at ${schemaV3.absolutePath}",
            schemaV3.exists(),
        )
        val contentV3 = schemaV3.readText()
        assertTrue(contentV3.contains("\"tableName\": \"high_scores\""))
        assertTrue(contentV3.contains("\"tableName\": \"career_profile\""))
        assertTrue(contentV3.contains("\"columnName\": \"reducedMotionEnabled\""))

        val schemaV4 = File("schemas/com.example.data.AtomStrikeDatabase/4.json")
        assertTrue(
            "Expected exported Room schema v4 at ${schemaV4.absolutePath}",
            schemaV4.exists(),
        )
        val contentV4 = schemaV4.readText()
        assertTrue(contentV4.contains("\"tableName\": \"high_scores\""))
        assertTrue(contentV4.contains("\"tableName\": \"career_profile\""))
        assertTrue(contentV4.contains("\"columnName\": \"dailyBountyEpochDay\""))
        assertTrue(contentV4.contains("\"columnName\": \"dailyBountyProgress\""))
        assertTrue(contentV4.contains("\"columnName\": \"dailyBountyClaimed\""))
        assertTrue(contentV4.contains("\"columnName\": \"loginStreakDays\""))

        val schemaV5 = File("schemas/com.example.data.AtomStrikeDatabase/5.json")
        assertTrue(
            "Expected exported Room schema v5 at ${schemaV5.absolutePath}",
            schemaV5.exists(),
        )
        val contentV5 = schemaV5.readText()
        assertTrue(contentV5.contains("\"tableName\": \"high_scores\""))
        assertTrue(contentV5.contains("\"tableName\": \"career_profile\""))
        assertTrue(contentV5.contains("\"columnName\": \"sfxVolume\""))
        assertTrue(contentV5.contains("\"columnName\": \"reducedFlashAndShake\""))

        val schemaV6 = File("schemas/com.example.data.AtomStrikeDatabase/6.json")
        assertTrue(
            "Expected exported Room schema v6 at ${schemaV6.absolutePath}",
            schemaV6.exists(),
        )
        val contentV6 = schemaV6.readText()
        assertTrue(contentV6.contains("\"tableName\": \"saved_run_checkpoint\""))

        val schemaV7 = File("schemas/com.example.data.AtomStrikeDatabase/7.json")
        assertTrue(
            "Expected exported Room schema v7 at ${schemaV7.absolutePath}",
            schemaV7.exists(),
        )
        val contentV7 = schemaV7.readText()
        assertTrue(contentV7.contains("\"tableName\": \"high_scores\""))
        assertTrue(contentV7.contains("\"tableName\": \"career_profile\""))
        assertTrue(contentV7.contains("\"tableName\": \"monetization_cache\""))

        val schemaV8 = File("schemas/com.example.data.AtomStrikeDatabase/8.json")
        assertTrue(
            "Expected exported Room schema v8 at ${schemaV8.absolutePath}",
            schemaV8.exists(),
        )
        val contentV8 = schemaV8.readText()
        assertTrue(contentV8.contains("\"tableName\": \"monetization_cache\""))
        assertTrue(contentV8.contains("\"columnName\": \"tutorialCompleted\""))

        val schemaV9 = File("schemas/com.example.data.AtomStrikeDatabase/9.json")
        assertTrue(
            "Expected exported Room schema v9 at ${schemaV9.absolutePath}",
            schemaV9.exists(),
        )
        val contentV9 = schemaV9.readText()
        assertTrue(contentV9.contains("\"columnName\": \"alloyBalance\""))
        assertTrue(contentV9.contains("\"columnName\": \"selectedShipName\""))
        assertTrue(contentV9.contains("\"columnName\": \"unlockedShipNames\""))

        val schemaV10 = File("schemas/com.example.data.AtomStrikeDatabase/10.json")
        assertTrue(
            "Expected exported Room schema v10 at ${schemaV10.absolutePath}",
            schemaV10.exists(),
        )
        val contentV10 = schemaV10.readText()
        assertTrue(contentV10.contains("\"tableName\": \"saved_run_checkpoint\""))
        assertTrue(contentV10.contains("\"tableName\": \"monetization_cache\""))
        assertTrue(contentV10.contains("\"tableName\": \"daily_contracts\""))
        assertTrue(contentV10.contains("\"tableName\": \"daily_operations\""))
        assertTrue(contentV10.contains("\"columnName\": \"commandCredits\""))

        assertEquals(9, AtomStrikeDatabase.MIGRATIONS.size)
        assertTrue(AtomStrikeDatabase.MIGRATIONS.contains(AtomStrikeDatabase.MIGRATION_1_2))
        assertTrue(AtomStrikeDatabase.MIGRATIONS.contains(AtomStrikeDatabase.MIGRATION_2_3))
        assertTrue(AtomStrikeDatabase.MIGRATIONS.contains(AtomStrikeDatabase.MIGRATION_3_4))
        assertTrue(AtomStrikeDatabase.MIGRATIONS.contains(AtomStrikeDatabase.MIGRATION_4_5))
        assertTrue(AtomStrikeDatabase.MIGRATIONS.contains(AtomStrikeDatabase.MIGRATION_5_6))
        assertTrue(AtomStrikeDatabase.MIGRATIONS.contains(AtomStrikeDatabase.MIGRATION_6_7))
        assertTrue(AtomStrikeDatabase.MIGRATIONS.contains(AtomStrikeDatabase.MIGRATION_7_8))
        assertTrue(AtomStrikeDatabase.MIGRATIONS.contains(AtomStrikeDatabase.MIGRATION_8_9))
        assertTrue(AtomStrikeDatabase.MIGRATIONS.contains(AtomStrikeDatabase.MIGRATION_9_10))
    }

    @Test
    fun `concurrent preference toggles and run saves preserve every updated field`() =
        runBlocking {
            repository.ensureProfileInitialized()

            val jobs =
                listOf(
                    async(Dispatchers.IO) { repository.selectSkin(SiloSkin.OBSIDIAN_STEALTH) },
                    async(Dispatchers.IO) { repository.selectDifficulty(DifficultyMode.OVERDRIVE) },
                    async(Dispatchers.IO) { repository.selectMap(BattleMap.GLACIER_OUTPOST) },
                    async(Dispatchers.IO) { repository.setSfxEnabled(false) },
                    async(Dispatchers.IO) { repository.setSfxVolume(0.65f) },
                    async(Dispatchers.IO) { repository.setHapticsEnabled(false) },
                    async(Dispatchers.IO) { repository.setReducedFlashAndShake(true) },
                    async(Dispatchers.IO) { repository.setReducedMotionEnabled(true) },
                    async(Dispatchers.IO) {
                        repository.recordCompletedRun(
                            score = 12500,
                            waveReached = 5,
                            kills = 42,
                            bossesDefeated = 1,
                            difficulty = DifficultyMode.OVERDRIVE,
                            skin = SiloSkin.OBSIDIAN_STEALTH,
                        )
                    },
                    async(Dispatchers.IO) {
                        repository.recordCompletedRun(
                            score = 9800,
                            waveReached = 3,
                            kills = 28,
                            bossesDefeated = 0,
                            difficulty = DifficultyMode.HARDCORE,
                            skin = SiloSkin.DESERT_VANGUARD,
                        )
                    },
                )
            jobs.awaitAll()

            val profile = database.careerProfileDao().getProfileOnce()
            assertNotNull(profile)
            profile!!

            assertEquals(SiloSkin.OBSIDIAN_STEALTH.name, profile.selectedSkinName)
            assertEquals(DifficultyMode.OVERDRIVE.name, profile.selectedDifficultyName)
            assertEquals(BattleMap.GLACIER_OUTPOST.name, profile.selectedMapName)
            assertFalse(profile.sfxEnabled)
            assertEquals(0.65f, profile.sfxVolume, 0.0001f)
            assertFalse(profile.hapticsEnabled)
            assertTrue(profile.reducedFlashAndShake)
            assertTrue(profile.reducedMotionEnabled)
            assertEquals(70, profile.totalKills)
            assertEquals(1, profile.totalBossesDefeated)
            assertEquals(5, profile.highestWave)
            assertEquals(12500, profile.highestScore)
            assertEquals(2, profile.totalRuns)

            val scores = repository.topScores.first()
            assertEquals(2, scores.size)
            assertEquals(12500, scores.first().score)
        }

    @Test
    fun `recordCompletedRun rolls back career aggregates if insertScore fails`() =
        runBlocking {
            // Seed an initial valid run so we verify rollback restores prior committed aggregates
            val initialResult =
                repository.recordCompletedRun(
                    score = 1000,
                    waveReached = 2,
                    kills = 10,
                    bossesDefeated = 0,
                    difficulty = DifficultyMode.STANDARD,
                    skin = SiloSkin.DESERT_VANGUARD,
                )
            assertTrue(initialResult.isNewHighScore)

            val failingHighScoreDao =
                object : HighScoreDao {
                    private val delegate = database.highScoreDao()

                    override fun observeTopScores(): Flow<List<HighScoreRecord>> = delegate.observeTopScores()

                    override fun observeScoresByDifficulty(difficulty: String): Flow<List<HighScoreRecord>> =
                        delegate.observeScoresByDifficulty(difficulty)

                    override suspend fun insertScore(record: HighScoreRecord): Long =
                        throw SQLiteException("Simulated storage full during insertScore")

                    override suspend fun clearAll() = delegate.clearAll()
                }

            val failingRepo =
                GameRepository(
                    database = database,
                    highScoreDao = failingHighScoreDao,
                    careerProfileDao = database.careerProfileDao(),
                )

            var caught: SQLiteException? = null
            try {
                failingRepo.recordCompletedRun(
                    score = 99999,
                    waveReached = 10,
                    kills = 200,
                    bossesDefeated = 3,
                    difficulty = DifficultyMode.OVERDRIVE,
                    skin = SiloSkin.SOLAR_TITAN,
                )
            } catch (e: SQLiteException) {
                caught = e
            }

            assertNotNull("Expected SQLiteException to propagate from insertScore", caught)

            val profileAfterRollback = database.careerProfileDao().getProfileOnce()!!
            assertEquals(1000, profileAfterRollback.highestScore)
            assertEquals(2, profileAfterRollback.highestWave)
            assertEquals(10, profileAfterRollback.totalKills)
            assertEquals(0, profileAfterRollback.totalBossesDefeated)
            assertEquals(1, profileAfterRollback.totalRuns)

            val scoresAfterRollback = database.highScoreDao().observeTopScores().first()
            assertEquals(1, scoresAfterRollback.size)
            assertEquals(1000, scoresAfterRollback.single().score)
        }
}
