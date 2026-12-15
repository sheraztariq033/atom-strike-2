package com.example.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.data.BattleMap
import com.example.data.CareerProfile
import com.example.data.CareerProfileDao
import com.example.data.DifficultyMode
import com.example.data.EnemyArchetype
import com.example.data.GameRepository
import com.example.data.HighScoreDao
import com.example.data.HighScoreRecord
import com.example.data.SiloSkin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GameSimulationPartialCreditTest {
    private data class RecordedRunEvent(
        val score: Int,
        val wave: Int,
        val kills: Int,
        val bossesDefeated: Int,
        val difficulty: DifficultyMode,
        val skin: SiloSkin,
        val map: BattleMap,
    )

    private class FakeHighScoreDao : HighScoreDao {
        private val scores = MutableStateFlow<List<HighScoreRecord>>(emptyList())
        private var nextId = 1L

        val insertedRecords: List<HighScoreRecord>
            get() = scores.value

        override fun observeTopScores(): Flow<List<HighScoreRecord>> = scores.map { list -> list.sortedByDescending { it.score } }

        override fun observeScoresByDifficulty(difficulty: String): Flow<List<HighScoreRecord>> =
            scores.map { list -> list.filter { it.difficultyName == difficulty } }

        override suspend fun insertScore(record: HighScoreRecord): Long {
            val id = if (record.id == 0L) nextId++ else record.id
            scores.value = scores.value + record.copy(id = id)
            return id
        }

        override suspend fun clearAll() {
            scores.value = emptyList()
        }
    }

    private class FakeCareerProfileDao : CareerProfileDao {
        private val profile = MutableStateFlow<CareerProfile?>(null)

        override fun observeProfile(): Flow<CareerProfile?> = profile

        override suspend fun getProfileOnce(): CareerProfile? = profile.value

        override suspend fun insertProfileIfMissing(profile: CareerProfile): Long {
            if (this.profile.value == null) {
                this.profile.value = profile
                return 1L
            }
            return -1L
        }

        override suspend fun updateSelectedSkin(skinName: String) {
            profile.value = (profile.value ?: CareerProfile()).copy(selectedSkinName = skinName)
        }

        override suspend fun updateSelectedDifficulty(difficultyName: String) {
            profile.value = (profile.value ?: CareerProfile()).copy(selectedDifficultyName = difficultyName)
        }

        override suspend fun updateSelectedMap(mapName: String) {
            profile.value = (profile.value ?: CareerProfile()).copy(selectedMapName = mapName)
        }

        override suspend fun updateSfxEnabled(enabled: Boolean) {
            profile.value = (profile.value ?: CareerProfile()).copy(sfxEnabled = enabled)
        }

        override suspend fun updateHapticsEnabled(enabled: Boolean) {
            profile.value = (profile.value ?: CareerProfile()).copy(hapticsEnabled = enabled)
        }

        override suspend fun updateSfxVolume(volume: Float) {
            profile.value = (profile.value ?: CareerProfile()).copy(sfxVolume = volume)
        }

        override suspend fun updateReducedFlashAndShake(enabled: Boolean) {
            profile.value = (profile.value ?: CareerProfile()).copy(reducedFlashAndShake = enabled)
        }

        override suspend fun updateReducedMotionEnabled(enabled: Boolean) {
            profile.value = (profile.value ?: CareerProfile()).copy(reducedMotionEnabled = enabled)
        }

        override suspend fun updateDailyBountyClaimed(
            epochDay: Long,
            progress: Int,
        ) {
            profile.value =
                (profile.value ?: CareerProfile()).copy(
                    dailyBountyEpochDay = epochDay,
                    dailyBountyProgress = progress,
                    dailyBountyClaimed = true,
                )
        }

        override suspend fun updateTutorialCompleted(completed: Boolean) {
            profile.value = (profile.value ?: CareerProfile()).copy(tutorialCompleted = completed)
        }

        override suspend fun updateSelectedShip(shipName: String) {
            profile.value = (profile.value ?: CareerProfile()).copy(selectedShipName = shipName)
        }

        override suspend fun updateShipUnlock(
            alloyBalance: Int,
            unlockedShipNames: String,
        ) {
            profile.value =
                (profile.value ?: CareerProfile()).copy(
                    alloyBalance = alloyBalance,
                    unlockedShipNames = unlockedShipNames,
                )
        }

        override suspend fun updateHangarUpgrades(
            alloyBalance: Int,
            hullUpgradeRank: Int,
            shieldUpgradeRank: Int,
            fireRateUpgradeRank: Int,
            turretUpgradeRank: Int,
            warheadUpgradeRank: Int,
            reactorUpgradeRank: Int,
        ) {
            profile.value =
                (profile.value ?: CareerProfile()).copy(
                    alloyBalance = alloyBalance,
                    hullUpgradeRank = hullUpgradeRank,
                    shieldUpgradeRank = shieldUpgradeRank,
                    fireRateUpgradeRank = fireRateUpgradeRank,
                    turretUpgradeRank = turretUpgradeRank,
                    warheadUpgradeRank = warheadUpgradeRank,
                    reactorUpgradeRank = reactorUpgradeRank,
                )
        }

        override suspend fun recordRunAggregates(
            score: Int,
            waveReached: Int,
            kills: Int,
            bossesDefeated: Int,
            alloyEarned: Int,
            dailyBountyEpochDay: Long,
            dailyBountyProgress: Int,
            dailyBountyClaimed: Boolean,
            loginStreakDays: Int,
        ) {
            val current = profile.value ?: CareerProfile()
            profile.value =
                current.copy(
                    totalKills = current.totalKills + kills,
                    totalBossesDefeated = current.totalBossesDefeated + bossesDefeated,
                    highestWave = maxOf(current.highestWave, waveReached),
                    highestScore = maxOf(current.highestScore, score),
                    totalRuns = current.totalRuns + 1,
                    alloyBalance = current.alloyBalance + alloyEarned,
                    dailyBountyEpochDay = dailyBountyEpochDay,
                    dailyBountyProgress = dailyBountyProgress,
                    dailyBountyClaimed = dailyBountyClaimed,
                    loginStreakDays = loginStreakDays,
                )
        }

        override suspend fun resetCurrentStreak() {
            profile.value = (profile.value ?: CareerProfile()).copy(currentStreak = 0)
        }

        override suspend fun applyStreakRewardClaim(
            creditsDelta: Int,
            currentStreak: Int,
            bestStreak: Int,
            epochDay: Long,
            unlockedBadges: String,
        ) {
            val current = profile.value ?: CareerProfile()
            profile.value =
                current.copy(
                    commandCredits = current.commandCredits + creditsDelta,
                    currentStreak = currentStreak,
                    bestStreak = bestStreak,
                    lastStreakEpochDay = epochDay,
                    lastStreakRewardClaimedEpochDay = epochDay,
                    unlockedBadges = unlockedBadges,
                )
        }

        override suspend fun applyContractRewardClaim(
            creditsDelta: Int,
            unlockedBadges: String,
        ) {
            val current = profile.value ?: CareerProfile()
            profile.value =
                current.copy(
                    commandCredits = current.commandCredits + creditsDelta,
                    completedContractsTotal = current.completedContractsTotal + 1,
                    unlockedBadges = unlockedBadges,
                )
        }

        override suspend fun applyDailyOpsRunUpdates(
            creditsDelta: Int,
            currentStreak: Int,
            bestStreak: Int,
            lastStreakEpochDay: Long,
            completedDailyOpsDelta: Int,
            unlockedBadges: String,
        ) {
            val current = profile.value ?: CareerProfile()
            profile.value =
                current.copy(
                    commandCredits = current.commandCredits + creditsDelta,
                    currentStreak = currentStreak,
                    bestStreak = bestStreak,
                    lastStreakEpochDay = lastStreakEpochDay,
                    completedDailyOpsTotal = current.completedDailyOpsTotal + completedDailyOpsDelta,
                    unlockedBadges = unlockedBadges,
                )
        }
    }

    private lateinit var soundEngine: ProceduralSoundEngine
    private lateinit var simulation: GameSimulation
    private val recordedRuns = mutableListOf<RecordedRunEvent>()
    private var latestHud: GameHudState = GameHudState()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        soundEngine =
            ProceduralSoundEngine(context).apply {
                sfxEnabled = false
                hapticsEnabled = false
            }
        simulation = GameSimulation(soundEngine)
        recordedRuns.clear()
        simulation.listener =
            object : SimulationListener {
                override fun onHudSnapshot(state: GameHudState) {
                    latestHud = state
                }

                override fun onRunEnded(
                    runId: Long,
                    score: Int,
                    wave: Int,
                    kills: Int,
                    bossesDefeated: Int,
                    difficulty: DifficultyMode,
                    skin: SiloSkin,
                    map: BattleMap,
                ) {
                    recordedRuns.add(
                        RecordedRunEvent(score, wave, kills, bossesDefeated, difficulty, skin, map),
                    )
                }
            }
    }

    @After
    fun tearDown() {
        simulation.listener = null
        soundEngine.release()
    }

    private fun scoreKillsWithBoss(
        regularCount: Int = 2,
        includeBoss: Boolean = true,
    ) {
        simulation.enemies.clear()
        simulation.missiles.clear()
        val tx = 0f
        val tz = -12f
        val ty = TerrainHeightfield.getHeight(tx, tz)

        repeat(regularCount) { idx ->
            simulation.enemies.add(
                EnemyUnit(
                    id = 500 + idx,
                    archetype = EnemyArchetype.ARACHNID,
                    x = tx,
                    y = ty,
                    z = tz,
                    hp = 1f,
                    maxHp = 20f,
                    attackCooldown = 10f,
                ),
            )
        }
        if (includeBoss) {
            simulation.enemies.add(
                EnemyUnit(
                    id = 700,
                    archetype = EnemyArchetype.COLOSSUS,
                    x = tx,
                    y = ty,
                    z = tz,
                    hp = 1f,
                    maxHp = 200f,
                    attackCooldown = 10f,
                ),
            )
        }

        simulation.missiles.add(
            MissileProjectile(
                id = 900,
                kind = WarheadKind.STANDARD,
                startX = TerrainHeightfield.SILO_X,
                startY = 3.5f,
                startZ = TerrainHeightfield.SILO_Z,
                targetX = tx,
                targetY = ty,
                targetZ = tz,
                apexHeight = 6f,
                duration = 0.02f,
                damage = 500f,
                blastRadius = 12f,
            ),
        )
        simulation.step(0.05f)
    }

    @Test
    fun pausedExitToMenu_withProgress_recordsPartialRunOnceAndPersistsCareerStats() =
        runTest {
            val highScoreDao = FakeHighScoreDao()
            val profileDao = FakeCareerProfileDao()
            val repository = GameRepository(highScoreDao, profileDao)

            simulation.startNewRun()
            simulation.drainPendingCommands()
            scoreKillsWithBoss(regularCount = 2, includeBoss = true)

            assertTrue("Expected positive score after kills", latestHud.score > 0)
            assertEquals(3, latestHud.kills)

            simulation.togglePause()
            simulation.drainPendingCommands()
            assertEquals(GamePhase.PAUSED, simulation.phase)

            // Confirm exit twice rapidly (double-tap simulation)
            simulation.returnToTitle()
            simulation.returnToTitle()
            simulation.drainPendingCommands()

            assertEquals(GamePhase.TITLE, simulation.phase)
            assertEquals(1, recordedRuns.size)

            val event = recordedRuns.single()
            assertTrue(event.score > 0)
            assertEquals(3, event.kills)
            assertEquals(1, event.bossesDefeated)
            assertEquals(1, event.wave)

            val saveResult =
                repository.recordCompletedRun(
                    score = event.score,
                    waveReached = event.wave,
                    kills = event.kills,
                    bossesDefeated = event.bossesDefeated,
                    difficulty = event.difficulty,
                    skin = event.skin,
                    map = event.map,
                )
            assertTrue(saveResult.isNewHighScore)
            val savedProfile = profileDao.getProfileOnce()!!
            assertEquals(3, savedProfile.totalKills)
            assertEquals(1, savedProfile.totalBossesDefeated)
            assertEquals(event.score, savedProfile.highestScore)
            assertEquals(1, savedProfile.totalRuns)
            assertEquals(1, highScoreDao.insertedRecords.size)
        }

    @Test
    fun pausedRedeploy_withProgress_recordsPreviousRunOnceAndResetsNewRun() {
        simulation.startNewRun()
        simulation.drainPendingCommands()
        scoreKillsWithBoss(regularCount = 3, includeBoss = false)
        val earnedScore = latestHud.score
        assertTrue(earnedScore > 0)
        assertEquals(3, latestHud.kills)

        simulation.togglePause()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PAUSED, simulation.phase)

        // Confirm redeploy twice rapidly
        simulation.startNewRun()
        simulation.startNewRun()
        simulation.drainPendingCommands()

        assertEquals(GamePhase.PLAYING, simulation.phase)
        assertEquals(1, recordedRuns.size)
        assertEquals(earnedScore, recordedRuns.single().score)
        assertEquals(3, recordedRuns.single().kills)
        assertEquals(0, latestHud.score)
        assertEquals(0, latestHud.kills)
        assertEquals(1, latestHud.wave)
    }

    @Test
    fun zeroProgressWave1ExitAndRedeploy_skipsRecordingEmptyRun() {
        simulation.startNewRun()
        simulation.drainPendingCommands()
        simulation.togglePause()
        simulation.drainPendingCommands()

        // Exit on Wave 1 with 0 score and 0 kills
        simulation.returnToTitle()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.TITLE, simulation.phase)
        assertEquals(0, recordedRuns.size)

        // Start a fresh Wave 1 run and redeploy with 0 progress
        simulation.startNewRun()
        simulation.drainPendingCommands()
        simulation.togglePause()
        simulation.drainPendingCommands()
        simulation.startNewRun()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PLAYING, simulation.phase)
        assertEquals(0, recordedRuns.size)
    }

    @Test
    fun returningToTitleAfterGameOver_doesNotDoubleRecordRun() {
        simulation.setTutorialCompleted(true)
        simulation.startNewRun()
        simulation.drainPendingCommands()
        scoreKillsWithBoss(regularCount = 1, includeBoss = false)

        // Trigger game over via lethal enemy shot
        simulation.enemies.clear()
        simulation.enemyShots.clear()
        simulation.enemyShots.add(
            EnemyShot(
                x = TerrainHeightfield.SILO_X,
                y = 2f,
                z = TerrainHeightfield.SILO_Z - 4f,
                targetX = TerrainHeightfield.SILO_X,
                targetY = 1.6f,
                targetZ = TerrainHeightfield.SILO_Z,
                startX = TerrainHeightfield.SILO_X,
                startY = 2f,
                startZ = TerrainHeightfield.SILO_Z - 4f,
                duration = 0.02f,
                damage = 500f,
                isLaserBolt = false,
                source = DefeatSource.MORTAR,
            ),
        )
        simulation.step(0.05f)
        assertEquals(GamePhase.GAME_OVER, simulation.phase)
        assertEquals(1, recordedRuns.size)

        // Exiting from GAME_OVER must not record a second time
        simulation.returnToTitle()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.TITLE, simulation.phase)
        assertEquals(1, recordedRuns.size)
    }
}
