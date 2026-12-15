package com.example.ui

import android.app.Application
import android.database.sqlite.SQLiteException
import androidx.test.core.app.ApplicationProvider
import com.example.data.BattleMap
import com.example.data.CareerProfile
import com.example.data.CareerProfileDao
import com.example.data.DifficultyMode
import com.example.data.GameRepository
import com.example.data.HighScoreDao
import com.example.data.HighScoreRecord
import com.example.data.RunSaveResult
import com.example.data.SiloSkin
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GameViewModelTest {
    private class RecordingRepository(
        private val failOnBootstrap: Boolean = false,
        private val failOnWrites: Boolean = false,
    ) : GameRepository(
            database = null,
            highScoreDao = NoOpHighScoreDao,
            careerProfileDao = NoOpCareerProfileDao,
        ) {
        val sfxWriteHistory = mutableListOf<Boolean>()
        val hapticsWriteHistory = mutableListOf<Boolean>()
        val profileFlow = MutableStateFlow(CareerProfile())

        override val topScores: Flow<List<HighScoreRecord>> = emptyFlow()
        override val careerProfile: Flow<CareerProfile> = profileFlow

        override suspend fun ensureProfileInitialized(): CareerProfile {
            if (failOnBootstrap) throw SQLiteException("Simulated bootstrap failure")
            return profileFlow.value
        }

        override suspend fun selectSkin(skin: SiloSkin) {
            if (failOnWrites) throw SQLiteException("Simulated selectSkin failure")
            profileFlow.value = profileFlow.value.copy(selectedSkinName = skin.name)
        }

        override suspend fun selectDifficulty(difficulty: DifficultyMode) {
            if (failOnWrites) throw SQLiteException("Simulated selectDifficulty failure")
            profileFlow.value = profileFlow.value.copy(selectedDifficultyName = difficulty.name)
        }

        override suspend fun selectMap(map: BattleMap) {
            if (failOnWrites) throw SQLiteException("Simulated selectMap failure")
            profileFlow.value = profileFlow.value.copy(selectedMapName = map.name)
        }

        override suspend fun setSfxEnabled(enabled: Boolean) {
            sfxWriteHistory.add(enabled)
            if (failOnWrites) throw SQLiteException("Simulated setSfxEnabled failure")
            profileFlow.value = profileFlow.value.copy(sfxEnabled = enabled)
        }

        override suspend fun setHapticsEnabled(enabled: Boolean) {
            hapticsWriteHistory.add(enabled)
            if (failOnWrites) throw SQLiteException("Simulated setHapticsEnabled failure")
            profileFlow.value = profileFlow.value.copy(hapticsEnabled = enabled)
        }

        override suspend fun setReducedMotionEnabled(enabled: Boolean) {
            if (failOnWrites) throw SQLiteException("Simulated setReducedMotionEnabled failure")
            profileFlow.value = profileFlow.value.copy(reducedMotionEnabled = enabled)
        }

        override suspend fun claimDailyBounty(): Boolean {
            if (failOnWrites) throw SQLiteException("Simulated claimDailyBounty failure")
            profileFlow.value = profileFlow.value.copy(dailyBountyClaimed = true)
            return true
        }

        override suspend fun recordCompletedRun(
            score: Int,
            waveReached: Int,
            kills: Int,
            bossesDefeated: Int,
            difficulty: DifficultyMode,
            skin: SiloSkin,
            map: BattleMap,
            dailyOperationEpochDay: Long?,
        ): RunSaveResult {
            if (failOnWrites) throw SQLiteException("Simulated recordCompletedRun failure")
            return RunSaveResult(isNewHighScore = true, newlyUnlockedSkins = emptyList())
        }
    }

    private object NoOpHighScoreDao : HighScoreDao {
        override fun observeTopScores(): Flow<List<HighScoreRecord>> = emptyFlow()

        override fun observeScoresByDifficulty(difficulty: String): Flow<List<HighScoreRecord>> = emptyFlow()

        override suspend fun insertScore(record: HighScoreRecord): Long = 0L

        override suspend fun clearAll() = Unit
    }

    private object NoOpCareerProfileDao : CareerProfileDao {
        override fun observeProfile(): Flow<CareerProfile?> = emptyFlow()

        override suspend fun getProfileOnce(): CareerProfile? = null

        override suspend fun insertProfileIfMissing(profile: CareerProfile): Long = 0L

        override suspend fun updateSelectedSkin(skinName: String) = Unit

        override suspend fun updateSelectedDifficulty(difficultyName: String) = Unit

        override suspend fun updateSelectedMap(mapName: String) = Unit

        override suspend fun updateSfxEnabled(enabled: Boolean) = Unit

        override suspend fun updateHapticsEnabled(enabled: Boolean) = Unit

        override suspend fun updateSfxVolume(volume: Float) = Unit

        override suspend fun updateReducedFlashAndShake(enabled: Boolean) = Unit

        override suspend fun updateReducedMotionEnabled(enabled: Boolean) = Unit

        override suspend fun updateTutorialCompleted(completed: Boolean) = Unit

        override suspend fun updateDailyBountyClaimed(
            epochDay: Long,
            progress: Int,
        ) = Unit

        override suspend fun updateSelectedShip(shipName: String) = Unit

        override suspend fun updateShipUnlock(
            alloyBalance: Int,
            unlockedShipNames: String,
        ) = Unit

        override suspend fun updateHangarUpgrades(
            alloyBalance: Int,
            hullUpgradeRank: Int,
            shieldUpgradeRank: Int,
            fireRateUpgradeRank: Int,
            turretUpgradeRank: Int,
            warheadUpgradeRank: Int,
            reactorUpgradeRank: Int,
        ) = Unit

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
        ) = Unit

        override suspend fun resetCurrentStreak() = Unit

        override suspend fun applyStreakRewardClaim(
            creditsDelta: Int,
            currentStreak: Int,
            bestStreak: Int,
            epochDay: Long,
            unlockedBadges: String,
        ) = Unit

        override suspend fun applyContractRewardClaim(
            creditsDelta: Int,
            unlockedBadges: String,
        ) = Unit

        override suspend fun applyDailyOpsRunUpdates(
            creditsDelta: Int,
            currentStreak: Int,
            bestStreak: Int,
            lastStreakEpochDay: Long,
            completedDailyOpsDelta: Int,
            unlockedBadges: String,
        ) = Unit
    }

    @Test
    fun `rapid toggleSfx and toggleHaptics compute alternating states from optimistic profile`() =
        runTest {
            val app = ApplicationProvider.getApplicationContext<Application>()
            val dispatcher = StandardTestDispatcher(testScheduler)
            val repo = RecordingRepository()
            val viewModel =
                GameViewModel(
                    application = app,
                    repositoryProvider = { repo },
                    ioDispatcher = dispatcher,
                    bootstrapDelayMs = 0L,
                )
            advanceUntilIdle()

            // Initial defaults are true
            assertTrue(viewModel.careerProfile.value.sfxEnabled)
            assertTrue(viewModel.careerProfile.value.hapticsEnabled)

            // Rapidly toggle SFX 3 times before coroutines execute
            viewModel.toggleSfx()
            assertFalse(viewModel.careerProfile.value.sfxEnabled)
            viewModel.toggleSfx()
            assertTrue(viewModel.careerProfile.value.sfxEnabled)
            viewModel.toggleSfx()
            assertFalse(viewModel.careerProfile.value.sfxEnabled)

            // Rapidly toggle Haptics 2 times before coroutines execute
            viewModel.toggleHaptics()
            assertFalse(viewModel.careerProfile.value.hapticsEnabled)
            viewModel.toggleHaptics()
            assertTrue(viewModel.careerProfile.value.hapticsEnabled)

            advanceUntilIdle()

            assertEquals(listOf(false, true, false), repo.sfxWriteHistory)
            assertEquals(listOf(false, true), repo.hapticsWriteHistory)
            assertFalse(viewModel.careerProfile.value.sfxEnabled)
            assertTrue(viewModel.careerProfile.value.hapticsEnabled)

            viewModel.soundEngine.release()
        }

    @Test
    fun `viewModel survives SQLiteException during bootstrap and writes without crashing`() =
        runTest {
            val app = ApplicationProvider.getApplicationContext<Application>()
            val dispatcher = StandardTestDispatcher(testScheduler)
            val repo = RecordingRepository(failOnBootstrap = true, failOnWrites = true)
            val viewModel =
                GameViewModel(
                    application = app,
                    repositoryProvider = { repo },
                    ioDispatcher = dispatcher,
                    bootstrapDelayMs = 0L,
                )

            // Bootstrap fails with SQLiteException, must not crash
            advanceUntilIdle()

            // Rapid preference toggles and run-end writes fail with SQLiteException, must not crash
            viewModel.toggleSfx()
            assertFalse(viewModel.careerProfile.value.sfxEnabled)
            viewModel.toggleSfx()
            assertTrue(viewModel.careerProfile.value.sfxEnabled)

            viewModel.toggleHaptics()
            assertFalse(viewModel.careerProfile.value.hapticsEnabled)

            viewModel.equipSkin(SiloSkin.ARCTIC_AEGIS)
            assertEquals(SiloSkin.ARCTIC_AEGIS.name, viewModel.careerProfile.value.selectedSkinName)

            viewModel.selectDifficulty(DifficultyMode.HARDCORE)
            assertEquals(DifficultyMode.HARDCORE.name, viewModel.careerProfile.value.selectedDifficultyName)

            viewModel.selectMap(BattleMap.GLACIER_OUTPOST)
            assertEquals(BattleMap.GLACIER_OUTPOST.name, viewModel.careerProfile.value.selectedMapName)

            viewModel.onRunEnded(
                runId = 1L,
                score = 5000,
                wave = 4,
                kills = 30,
                bossesDefeated = 1,
                difficulty = DifficultyMode.HARDCORE,
                skin = SiloSkin.ARCTIC_AEGIS,
                map = BattleMap.GLACIER_OUTPOST,
            )

            advanceUntilIdle()

            assertEquals(listOf(false, true), repo.sfxWriteHistory)
            assertEquals(listOf(false), repo.hapticsWriteHistory)

            viewModel.soundEngine.release()
        }
}
