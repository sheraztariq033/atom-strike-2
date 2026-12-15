package com.example

import com.example.data.BattleMap
import com.example.data.CareerProfile
import com.example.data.CareerProfileDao
import com.example.data.ContractMetricType
import com.example.data.DailyContractRecord
import com.example.data.DailyOperationRecord
import com.example.data.DailyOpsDao
import com.example.data.DailyOpsGenerator
import com.example.data.DifficultyMode
import com.example.data.GameRepository
import com.example.data.HighScoreDao
import com.example.data.HighScoreRecord
import com.example.data.MilestoneBadge
import com.example.data.SiloSkin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyOpsRepositoryTest {
    private class FakeHighScoreDao : HighScoreDao {
        private val records = MutableStateFlow<List<HighScoreRecord>>(emptyList())
        private var nextId = 1L

        override fun observeTopScores(): Flow<List<HighScoreRecord>> = records.map { it.sortedByDescending { r -> r.score }.take(50) }

        override fun observeScoresByDifficulty(difficulty: String): Flow<List<HighScoreRecord>> =
            records.map { list ->
                list
                    .filter { it.difficultyName == difficulty }
                    .sortedByDescending { it.score }
                    .take(30)
            }

        override suspend fun insertScore(record: HighScoreRecord): Long {
            val id = nextId++
            records.value = records.value + record.copy(id = id)
            return id
        }

        override suspend fun clearAll() {
            records.value = emptyList()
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

        override suspend fun updateSfxVolume(volume: Float) {
            profile.value = (profile.value ?: CareerProfile()).copy(sfxVolume = volume)
        }

        override suspend fun updateHapticsEnabled(enabled: Boolean) {
            profile.value = (profile.value ?: CareerProfile()).copy(hapticsEnabled = enabled)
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

    private class FakeDailyOpsDao : DailyOpsDao {
        private val contracts = MutableStateFlow<List<DailyContractRecord>>(emptyList())
        private val operations = MutableStateFlow<Map<Long, DailyOperationRecord>>(emptyMap())

        override fun observeContractsForDay(epochDay: Long): Flow<List<DailyContractRecord>> =
            contracts.map { list -> list.filter { it.epochDay == epochDay }.sortedBy { it.slotIndex } }

        override suspend fun getContractsForDay(epochDay: Long): List<DailyContractRecord> =
            contracts.value.filter { it.epochDay == epochDay }.sortedBy { it.slotIndex }

        override suspend fun getContractById(id: String): DailyContractRecord? = contracts.value.firstOrNull { it.id == id }

        override suspend fun upsertContracts(contracts: List<DailyContractRecord>) {
            val ids = contracts.map { it.id }.toSet()
            this.contracts.value = this.contracts.value.filterNot { it.id in ids } + contracts
        }

        override suspend fun upsertContract(contract: DailyContractRecord) {
            this.contracts.value = this.contracts.value.filterNot { it.id == contract.id } + contract
        }

        override suspend fun pruneOldContracts(minEpochDay: Long) {
            this.contracts.value = this.contracts.value.filter { it.epochDay >= minEpochDay }
        }

        override fun observeOperationForDay(epochDay: Long): Flow<DailyOperationRecord?> = operations.map { it[epochDay] }

        override suspend fun getOperationForDay(epochDay: Long): DailyOperationRecord? = operations.value[epochDay]

        override suspend fun upsertOperation(operation: DailyOperationRecord) {
            operations.value = operations.value + (operation.epochDay to operation)
        }
    }

    @Test
    fun generator_isDeterministicPerUtcDayAndDistinctAcrossDays() {
        val dayA = 20_500L
        val dayB = 20_501L

        val contractsA1 = DailyOpsGenerator.generateContracts(dayA)
        val contractsA2 = DailyOpsGenerator.generateContracts(dayA)
        assertEquals(3, contractsA1.size)
        assertEquals(contractsA1, contractsA2)

        val opA1 = DailyOpsGenerator.generateOperation(dayA)
        val opA2 = DailyOpsGenerator.generateOperation(dayA)
        assertEquals(opA1, opA2)
        assertEquals(8, opA1.seedDisplayCode.length)

        val opB = DailyOpsGenerator.generateOperation(dayB)
        assertTrue(opA1.seedDisplayCode != opB.seedDisplayCode)
        assertTrue(opA1.seed != opB.seed)
    }

    @Test
    fun recordCompletedRun_advancesContractsAndAwardsCreditsAndBadgesOnClaim() =
        runTest {
            val dayEpoch = 20_510L
            val nowMillis = dayEpoch * DailyOpsGenerator.MILLIS_PER_DAY + 3_600_000L
            val dailyDao = FakeDailyOpsDao()
            val repo =
                GameRepository(
                    highScoreDao = FakeHighScoreDao(),
                    careerProfileDao = FakeCareerProfileDao(),
                    dailyOpsDao = dailyDao,
                    clockMillis = { nowMillis },
                )

            repo.ensureDailyStateSynced()
            val initialContracts = repo.dailyContracts.first { it.size == 3 }
            val waveContract = initialContracts.first { it.metricType == ContractMetricType.MAP_WAVE_REACHED.name }
            val targetMap = BattleMap.entries.first { it.name == waveContract.targetMapName }

            // Complete a strong run on the contract's required map
            val saveResult =
                repo.recordCompletedRun(
                    score = 85_000,
                    waveReached = waveContract.targetValue + 2,
                    kills = 180,
                    bossesDefeated = 3,
                    difficulty = DifficultyMode.HARDCORE,
                    skin = SiloSkin.DESERT_VANGUARD,
                    map = targetMap,
                )

            assertEquals(3, saveResult.newlyCompletedContracts.size)
            assertEquals(1, saveResult.streakAdvancedToDay)

            val updatedContracts = dailyDao.getContractsForDay(dayEpoch)
            assertTrue(updatedContracts.all { it.isCompleted && !it.isClaimed })

            // Claim all 3 contracts and confirm credits + CONTRACT_HUNTER badge
            var expectedCredits = 0
            var contractHunterUnlocked = false
            updatedContracts.forEach { contract ->
                val claim = repo.claimContractReward(contract.id)
                assertNotNull(claim)
                assertEquals(contract.rewardCredits, claim!!.creditsAwarded)
                expectedCredits += contract.rewardCredits
                if (claim.unlockedBadge == MilestoneBadge.CONTRACT_HUNTER) {
                    contractHunterUnlocked = true
                }
            }
            assertTrue(contractHunterUnlocked)

            // Duplicate claim must be rejected
            assertNull(repo.claimContractReward(updatedContracts.first().id))

            val profile = repo.careerProfile.first()
            assertEquals(expectedCredits, profile.commandCredits)
            assertEquals(3, profile.completedContractsTotal)
            assertTrue(MilestoneBadge.CONTRACT_HUNTER in MilestoneBadge.parseSet(profile.unlockedBadges))
        }

    @Test
    fun streak_incrementsOncePerUtcDay_resetsAfterMissedDay_andUnlocksDay7Badge() =
        runTest {
            var currentDay = 20_520L
            val repo =
                GameRepository(
                    highScoreDao = FakeHighScoreDao(),
                    careerProfileDao = FakeCareerProfileDao(),
                    dailyOpsDao = FakeDailyOpsDao(),
                    clockMillis = { currentDay * DailyOpsGenerator.MILLIS_PER_DAY + 1_000L },
                )

            // Day 1: run advances streak to 1; second run on same UTC day does NOT increment again
            val firstRun = repo.recordCompletedRun(10_000, 3, 20, 0, DifficultyMode.STANDARD, SiloSkin.DESERT_VANGUARD, BattleMap.TOKYO)
            assertEquals(1, firstRun.streakAdvancedToDay)
            val secondRunSameDay =
                repo.recordCompletedRun(
                    12_000,
                    4,
                    25,
                    0,
                    DifficultyMode.STANDARD,
                    SiloSkin.DESERT_VANGUARD,
                    BattleMap.TOKYO,
                )
            assertNull(secondRunSameDay.streakAdvancedToDay)

            // Claim Day 1 streak reward once; duplicate claim returns null
            val day1Claim = repo.claimDailyStreakReward()
            assertNotNull(day1Claim)
            assertEquals(1, day1Claim!!.dayNumber)
            assertEquals(DailyOpsGenerator.streakRewardCredits(1), day1Claim.creditsAwarded)
            assertNull(repo.claimDailyStreakReward())

            // Consecutive days 2..7
            var unlockedDay7Badge = false
            for (day in 2..7) {
                currentDay += 1L
                val claim = repo.claimDailyStreakReward()
                assertNotNull(claim)
                assertEquals(day, claim!!.dayNumber)
                assertEquals(DailyOpsGenerator.streakRewardCredits(day), claim.creditsAwarded)
                if (claim.unlockedBadge == MilestoneBadge.STREAK_7_SILO) {
                    unlockedDay7Badge = true
                }
            }
            assertTrue(unlockedDay7Badge)
            val day7Profile = repo.careerProfile.first()
            assertEquals(7, day7Profile.currentStreak)
            assertEquals(7, day7Profile.bestStreak)
            assertTrue(MilestoneBadge.STREAK_7_SILO in MilestoneBadge.parseSet(day7Profile.unlockedBadges))

            // Miss 1 UTC day (jump +2 days) -> streak resets to 1 on next activity
            currentDay += 2L
            val afterMissRun = repo.recordCompletedRun(5_000, 2, 10, 0, DifficultyMode.STANDARD, SiloSkin.DESERT_VANGUARD, BattleMap.TOKYO)
            assertEquals(1, afterMissRun.streakAdvancedToDay)
            val resetProfile = repo.careerProfile.first()
            assertEquals(1, resetProfile.currentStreak)
            assertEquals(7, resetProfile.bestStreak)
        }

    @Test
    fun dailyOperation_completionAwardsBonusCreditsAndBadgeOnlyOncePerDay() =
        runTest {
            val epochDay = 20_540L
            val dailyDao = FakeDailyOpsDao()
            val repo =
                GameRepository(
                    highScoreDao = FakeHighScoreDao(),
                    careerProfileDao = FakeCareerProfileDao(),
                    dailyOpsDao = dailyDao,
                    clockMillis = { epochDay * DailyOpsGenerator.MILLIS_PER_DAY + 60_000L },
                )

            repo.ensureDailyStateSynced()
            val opRecord = DailyOpsGenerator.generateOperation(epochDay)
            val opConfig = DailyOpsGenerator.toOperationConfig(opRecord)

            // Run that reaches wave >= 3 completes the Daily Operation
            val completionResult =
                repo.recordCompletedRun(
                    score = 62_000,
                    waveReached = 6,
                    kills = 48,
                    bossesDefeated = 1,
                    difficulty = opConfig.difficulty,
                    skin = SiloSkin.DESERT_VANGUARD,
                    map = opConfig.map,
                    dailyOperationEpochDay = epochDay,
                )

            assertEquals(opRecord.rewardCredits, completionResult.dailyOpBonusCredits)
            assertTrue(MilestoneBadge.DAILY_OP_VICTOR in completionResult.newlyUnlockedBadges)

            val storedOp = dailyDao.getOperationForDay(epochDay)
            assertNotNull(storedOp)
            assertTrue(storedOp!!.isCompleted)
            assertEquals(62_000, storedOp.bestScore)
            assertEquals(6, storedOp.bestWave)

            // Second completion on the same day updates bestScore if higher, but does not re-award bonus credits
            val replayResult =
                repo.recordCompletedRun(
                    score = 90_000,
                    waveReached = 8,
                    kills = 70,
                    bossesDefeated = 2,
                    difficulty = opConfig.difficulty,
                    skin = SiloSkin.DESERT_VANGUARD,
                    map = opConfig.map,
                    dailyOperationEpochDay = epochDay,
                )
            assertEquals(0, replayResult.dailyOpBonusCredits)
            assertEquals(90_000, dailyDao.getOperationForDay(epochDay)!!.bestScore)
        }
}
