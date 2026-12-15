package com.example.data

import androidx.room.withTransaction
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class RunSaveResult(
    val isNewHighScore: Boolean,
    val newlyUnlockedSkins: List<SiloSkin>,
    val alloyEarned: Int = 0,
    val newlyCompletedContracts: List<DailyContractRecord> = emptyList(),
    val streakAdvancedToDay: Int? = null,
    val dailyOpCompleted: Boolean = false,
    val dailyOpBonusCredits: Int = 0,
    val newlyUnlockedBadges: List<MilestoneBadge> = emptyList(),
)

sealed interface PurchaseResult {
    data class Success(
        val profile: CareerProfile,
    ) : PurchaseResult

    data object InsufficientAlloy : PurchaseResult

    data object AlreadyUnlocked : PurchaseResult

    data object MaxRankReached : PurchaseResult
}

data class DailySyncSnapshot(
    val epochDay: Long,
    val profile: CareerProfile,
    val contracts: List<DailyContractRecord>,
    val operation: DailyOperationRecord,
)

@OptIn(ExperimentalCoroutinesApi::class)
open class GameRepository(
    private val database: AtomStrikeDatabase?,
    private val highScoreDao: HighScoreDao,
    private val careerProfileDao: CareerProfileDao,
    private val runCheckpointDao: RunCheckpointDao? = null,
    private val dailyOpsDao: DailyOpsDao = InMemoryDailyOpsDao(),
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val epochDayProvider: (() -> Long)? = null,
) {
    private val checkpointMutex = Mutex()
    private val writeMutex = Mutex()

    constructor(
        database: AtomStrikeDatabase,
        epochDayProvider: (() -> Long)? = null,
    ) : this(
        database = database,
        highScoreDao = database.highScoreDao(),
        careerProfileDao = database.careerProfileDao(),
        runCheckpointDao = database.runCheckpointDao(),
        dailyOpsDao = database.dailyOpsDao(),
        clockMillis =
            if (epochDayProvider != null) {
                { epochDayProvider() * DailyOpsGenerator.MILLIS_PER_DAY }
            } else {
                { System.currentTimeMillis() }
            },
        epochDayProvider = epochDayProvider,
    )

    constructor(
        highScoreDao: HighScoreDao,
        careerProfileDao: CareerProfileDao,
        dailyOpsDao: DailyOpsDao = InMemoryDailyOpsDao(),
        clockMillis: () -> Long = { System.currentTimeMillis() },
    ) : this(
        database = null,
        highScoreDao = highScoreDao,
        careerProfileDao = careerProfileDao,
        dailyOpsDao = dailyOpsDao,
        clockMillis = clockMillis,
        epochDayProvider = null,
    )

    constructor(
        highScoreDao: HighScoreDao,
        careerProfileDao: CareerProfileDao,
        epochDayProvider: () -> Long,
    ) : this(
        database = null,
        highScoreDao = highScoreDao,
        careerProfileDao = careerProfileDao,
        dailyOpsDao = InMemoryDailyOpsDao(),
        clockMillis = { epochDayProvider() * DailyOpsGenerator.MILLIS_PER_DAY },
        epochDayProvider = epochDayProvider,
    )

    private fun currentEpochDay(): Long = epochDayProvider?.invoke() ?: DailyOpsGenerator.currentUtcEpochDay(clockMillis())

    private val _activeEpochDay = MutableStateFlow(currentEpochDay())
    open val activeEpochDay: StateFlow<Long> = _activeEpochDay.asStateFlow()

    open val topScores: Flow<List<HighScoreRecord>> = highScoreDao.observeTopScores()

    open fun observeScores(difficulty: DifficultyMode?): Flow<List<HighScoreRecord>> =
        if (difficulty == null) {
            highScoreDao.observeTopScores()
        } else {
            highScoreDao.observeScoresByDifficulty(difficulty.name)
        }

    open val careerProfile: Flow<CareerProfile> =
        careerProfileDao
            .observeProfile()
            .map { it ?: CareerProfile() }

    open val savedCheckpoint: Flow<RunCheckpoint?> =
        runCheckpointDao
            ?.observeCheckpoint()
            ?.map { entity ->
                if (entity == null) {
                    null
                } else {
                    val decoded = RunCheckpointCodec.fromEntityOrNull(entity)
                    if (decoded == null) {
                        checkpointMutex.withLock {
                            runCheckpointDao.clearCheckpoint()
                        }
                    }
                    decoded
                }
            } ?: flowOf(null)

    open val dailyContracts: Flow<List<DailyContractRecord>> =
        _activeEpochDay.flatMapLatest { day ->
            dailyOpsDao.observeContractsForDay(day)
        }

    open val dailyOperation: Flow<DailyOperationRecord?> =
        _activeEpochDay.flatMapLatest { day ->
            dailyOpsDao.observeOperationForDay(day)
        }

    open suspend fun saveCheckpoint(checkpoint: RunCheckpoint) {
        val dao = runCheckpointDao ?: return
        checkpointMutex.withLock {
            dao.upsertCheckpoint(RunCheckpointCodec.toEntity(checkpoint))
        }
    }

    open suspend fun clearCheckpoint() {
        val dao = runCheckpointDao ?: return
        checkpointMutex.withLock {
            dao.clearCheckpoint()
        }
    }

    open suspend fun loadValidCheckpointOnce(): RunCheckpoint? {
        val dao = runCheckpointDao ?: return null
        return checkpointMutex.withLock {
            val entity = dao.getCheckpointOnce() ?: return@withLock null
            val decoded = RunCheckpointCodec.fromEntityOrNull(entity)
            if (decoded == null) {
                dao.clearCheckpoint()
            }
            decoded
        }
    }

    companion object {
        fun calculateAlloyEarned(
            waveReached: Int,
            kills: Int,
            bossesDefeated: Int,
            difficulty: DifficultyMode,
        ): Int {
            val safeWave = waveReached.coerceAtLeast(0)
            val safeKills = kills.coerceAtLeast(0)
            val safeBosses = bossesDefeated.coerceAtLeast(0)
            if (safeWave == 0 && safeKills == 0 && safeBosses == 0) return 0
            val base = safeWave * 35 + safeKills * 2 + safeBosses * 120
            return (base * difficulty.scoreMultiplier).toInt().coerceAtLeast(25)
        }
    }

    open suspend fun ensureProfileInitialized(): CareerProfile {
        careerProfileDao.insertProfileIfMissing(CareerProfile())
        val existing = careerProfileDao.getProfileOnce() ?: CareerProfile()
        val migratedMap = BattleMap.fromSavedName(existing.selectedMapName)
        if (existing.selectedMapName != migratedMap.name) {
            careerProfileDao.updateSelectedMap(migratedMap.name)
            return existing.copy(selectedMapName = migratedMap.name)
        }
        return existing
    }

    open suspend fun ensureDailyStateSynced(nowMillis: Long = clockMillis()): DailySyncSnapshot {
        val today = DailyOpsGenerator.currentUtcEpochDay(nowMillis)
        var profile = ensureProfileInitialized()

        // Reset streak if player missed more than one UTC calendar day
        if (profile.lastStreakEpochDay != -1L && today - profile.lastStreakEpochDay > 1L && profile.currentStreak != 0) {
            careerProfileDao.resetCurrentStreak()
            profile = profile.copy(currentStreak = 0)
        }

        // Ensure today's 3 deterministic contracts exist
        var contracts = dailyOpsDao.getContractsForDay(today)
        if (contracts.size < 3) {
            val generated = DailyOpsGenerator.generateContracts(today)
            val existingById = contracts.associateBy { it.id }
            val merged = generated.map { existingById[it.id] ?: it }
            dailyOpsDao.upsertContracts(merged)
            dailyOpsDao.pruneOldContracts(today - 7L)
            contracts = merged
        }

        // Ensure today's deterministic Daily Operation exists
        var operation = dailyOpsDao.getOperationForDay(today)
        if (operation == null) {
            operation = DailyOpsGenerator.generateOperation(today)
            dailyOpsDao.upsertOperation(operation)
        }

        if (_activeEpochDay.value != today) {
            _activeEpochDay.value = today
        }

        return DailySyncSnapshot(
            epochDay = today,
            profile = profile,
            contracts = contracts,
            operation = operation,
        )
    }

    open suspend fun claimDailyStreakReward(nowMillis: Long = clockMillis()): StreakClaimResult? {
        val claimBlock: suspend () -> StreakClaimResult? = {
            val sync = ensureDailyStateSynced(nowMillis)
            val today = sync.epochDay
            val current = sync.profile

            if (current.lastStreakRewardClaimedEpochDay == today) {
                null
            } else {
                val (nextStreak, nextBestStreak) = advanceStreakForDay(current, today)
                val dayInCycle = ((nextStreak - 1) % 7) + 1
                val rewardCredits = DailyOpsGenerator.streakRewardCredits(dayInCycle)

                val existingBadges = MilestoneBadge.parseSet(current.unlockedBadges)
                val newlyUnlockedBadge =
                    if (dayInCycle == 7 && MilestoneBadge.STREAK_7_SILO !in existingBadges) {
                        MilestoneBadge.STREAK_7_SILO
                    } else {
                        null
                    }
                val updatedBadges =
                    if (newlyUnlockedBadge != null) {
                        MilestoneBadge.serializeSet(existingBadges + newlyUnlockedBadge)
                    } else {
                        current.unlockedBadges
                    }

                careerProfileDao.applyStreakRewardClaim(
                    creditsDelta = rewardCredits,
                    currentStreak = nextStreak,
                    bestStreak = nextBestStreak,
                    epochDay = today,
                    unlockedBadges = updatedBadges,
                )

                StreakClaimResult(
                    dayNumber = dayInCycle,
                    creditsAwarded = rewardCredits,
                    newStreak = nextStreak,
                    unlockedBadge = newlyUnlockedBadge,
                )
            }
        }
        return if (database != null) {
            database.withTransaction { claimBlock() }
        } else {
            claimBlock()
        }
    }

    open suspend fun claimContractReward(
        contractId: String,
        nowMillis: Long = clockMillis(),
    ): ContractClaimResult? {
        val claimBlock: suspend () -> ContractClaimResult? = {
            val sync = ensureDailyStateSynced(nowMillis)
            val contract = dailyOpsDao.getContractById(contractId)
            if (contract == null || !contract.isClaimable) {
                null
            } else {
                dailyOpsDao.upsertContract(contract.copy(isClaimed = true))

                val current = sync.profile
                val nextClaimedTotal = current.completedContractsTotal + 1
                val existingBadges = MilestoneBadge.parseSet(current.unlockedBadges)
                val newlyUnlockedBadge =
                    if (nextClaimedTotal >= 3 && MilestoneBadge.CONTRACT_HUNTER !in existingBadges) {
                        MilestoneBadge.CONTRACT_HUNTER
                    } else {
                        null
                    }
                val updatedBadges =
                    if (newlyUnlockedBadge != null) {
                        MilestoneBadge.serializeSet(existingBadges + newlyUnlockedBadge)
                    } else {
                        current.unlockedBadges
                    }

                careerProfileDao.applyContractRewardClaim(
                    creditsDelta = contract.rewardCredits,
                    unlockedBadges = updatedBadges,
                )

                ContractClaimResult(
                    contractId = contract.id,
                    creditsAwarded = contract.rewardCredits,
                    unlockedBadge = newlyUnlockedBadge,
                )
            }
        }
        return if (database != null) {
            database.withTransaction { claimBlock() }
        } else {
            claimBlock()
        }
    }

    open suspend fun selectSkin(skin: SiloSkin) {
        careerProfileDao.insertProfileIfMissing(CareerProfile())
        careerProfileDao.updateSelectedSkin(skin.name)
    }

    open suspend fun selectDifficulty(difficulty: DifficultyMode) {
        careerProfileDao.insertProfileIfMissing(CareerProfile())
        careerProfileDao.updateSelectedDifficulty(difficulty.name)
    }

    open suspend fun selectMap(map: BattleMap) {
        careerProfileDao.insertProfileIfMissing(CareerProfile())
        careerProfileDao.updateSelectedMap(map.name)
    }

    open suspend fun setSfxEnabled(enabled: Boolean) {
        careerProfileDao.insertProfileIfMissing(CareerProfile())
        careerProfileDao.updateSfxEnabled(enabled)
    }

    open suspend fun setHapticsEnabled(enabled: Boolean) {
        careerProfileDao.insertProfileIfMissing(CareerProfile())
        careerProfileDao.updateHapticsEnabled(enabled)
    }

    open suspend fun setTutorialCompleted(completed: Boolean) {
        careerProfileDao.insertProfileIfMissing(CareerProfile())
        careerProfileDao.updateTutorialCompleted(completed)
    }

    open suspend fun setSfxVolume(volume: Float) {
        val clamped = if (volume.isNaN()) 0f else volume.coerceIn(0f, 1f)
        careerProfileDao.insertProfileIfMissing(CareerProfile())
        careerProfileDao.updateSfxVolume(clamped)
    }

    open suspend fun setReducedFlashAndShake(enabled: Boolean) {
        careerProfileDao.insertProfileIfMissing(CareerProfile())
        careerProfileDao.updateReducedFlashAndShake(enabled)
    }

    open suspend fun setReducedMotionEnabled(enabled: Boolean) {
        careerProfileDao.insertProfileIfMissing(CareerProfile())
        careerProfileDao.updateReducedMotionEnabled(enabled)
    }

    open suspend fun selectShip(ship: DefenseShip): CareerProfile =
        writeMutex.withLock {
            val block: suspend () -> CareerProfile = {
                val current = ensureProfileInitialized()
                if (ship !in current.unlockedShips()) {
                    current
                } else {
                    careerProfileDao.updateSelectedShip(ship.name)
                    current.copy(selectedShipName = ship.name)
                }
            }
            if (database != null) {
                database.withTransaction { block() }
            } else {
                block()
            }
        }

    open suspend fun unlockShip(ship: DefenseShip): PurchaseResult =
        writeMutex.withLock {
            val block: suspend () -> PurchaseResult = {
                val current = ensureProfileInitialized()
                val unlocked = current.unlockedShips()
                if (ship in unlocked) {
                    PurchaseResult.AlreadyUnlocked
                } else if (current.alloyBalance < ship.alloyCost) {
                    PurchaseResult.InsufficientAlloy
                } else {
                    val nextAlloy = (current.alloyBalance - ship.alloyCost).coerceAtLeast(0)
                    val nextUnlocked = (unlocked + ship).joinToString(",") { it.name }
                    careerProfileDao.updateShipUnlock(nextAlloy, nextUnlocked)
                    PurchaseResult.Success(
                        current.copy(
                            alloyBalance = nextAlloy,
                            unlockedShipNames = nextUnlocked,
                        ),
                    )
                }
            }
            if (database != null) {
                database.withTransaction { block() }
            } else {
                block()
            }
        }

    open suspend fun purchaseHangarUpgrade(upgrade: HangarUpgrade): PurchaseResult =
        writeMutex.withLock {
            val block: suspend () -> PurchaseResult = {
                val current = ensureProfileInitialized()
                val currentRank = current.upgradeRank(upgrade)
                val cost = upgrade.costForNextRank(currentRank)
                if (cost == null) {
                    PurchaseResult.MaxRankReached
                } else if (current.alloyBalance < cost) {
                    PurchaseResult.InsufficientAlloy
                } else {
                    val updated =
                        current
                            .withUpgradeRank(upgrade, currentRank + 1)
                            .copy(alloyBalance = (current.alloyBalance - cost).coerceAtLeast(0))
                    careerProfileDao.updateHangarUpgrades(
                        alloyBalance = updated.alloyBalance,
                        hullUpgradeRank = updated.hullUpgradeRank,
                        shieldUpgradeRank = updated.shieldUpgradeRank,
                        fireRateUpgradeRank = updated.fireRateUpgradeRank,
                        turretUpgradeRank = updated.turretUpgradeRank,
                        warheadUpgradeRank = updated.warheadUpgradeRank,
                        reactorUpgradeRank = updated.reactorUpgradeRank,
                    )
                    PurchaseResult.Success(updated)
                }
            }
            if (database != null) {
                database.withTransaction { block() }
            } else {
                block()
            }
        }

    open suspend fun claimDailyBounty(): Boolean {
        val claimBlock: suspend () -> Boolean = {
            val current = ensureProfileInitialized()
            val today = currentEpochDay()
            val state = DailyBountyCatalog.resolveState(current, today)
            if (!state.isClaimable) {
                false
            } else {
                careerProfileDao.updateDailyBountyClaimed(
                    epochDay = today,
                    progress = state.progress,
                )
                true
            }
        }
        return if (database != null) {
            database.withTransaction { claimBlock() }
        } else {
            claimBlock()
        }
    }

    open suspend fun recordCompletedRun(
        score: Int,
        waveReached: Int,
        kills: Int,
        bossesDefeated: Int,
        difficulty: DifficultyMode,
        skin: SiloSkin,
        map: BattleMap = BattleMap.NEW_YORK,
        dailyOperationEpochDay: Long? = null,
    ): RunSaveResult {
        val runBlock: suspend () -> RunSaveResult = {
            val sync = ensureDailyStateSynced()
            val today = sync.epochDay
            val before = sync.profile
            val previouslyUnlocked =
                SiloSkin.entries
                    .filter {
                        it.isUnlocked(before.highestWave, before.totalBossesDefeated, before.totalKills)
                    }.toSet()

            val alloyEarned = calculateAlloyEarned(waveReached, kills, bossesDefeated, difficulty)

            // Advance login streak once per UTC day on first completed run
            val streakWasAlreadyActiveToday = before.lastStreakEpochDay == today
            val (nextStreak, nextBestStreak) = advanceStreakForDay(before, today)
            val streakAdvancedToDay =
                if (!streakWasAlreadyActiveToday) {
                    ((nextStreak - 1) % 7) + 1
                } else {
                    null
                }

            // Evaluate daily contracts
            val newlyCompletedContracts = mutableListOf<DailyContractRecord>()
            val updatedContracts =
                sync.contracts.map { contract ->
                    val nextProgress =
                        evaluateContractProgress(
                            contract = contract,
                            kills = kills,
                            waveReached = waveReached,
                            bossesDefeated = bossesDefeated,
                            map = map,
                        )
                    if (nextProgress != contract.progress) {
                        val updatedContract = contract.copy(progress = nextProgress)
                        if (!contract.isCompleted && updatedContract.isCompleted) {
                            newlyCompletedContracts.add(updatedContract)
                        }
                        updatedContract
                    } else {
                        contract
                    }
                }
            if (updatedContracts != sync.contracts) {
                dailyOpsDao.upsertContracts(updatedContracts)
            }

            // Evaluate Seeded Daily Operation completion
            var dailyOpCompletedNow = false
            var dailyOpBonusCredits = 0
            var completedDailyOpsDelta = 0
            val newlyUnlockedBadges = mutableListOf<MilestoneBadge>()
            var badgeSet = MilestoneBadge.parseSet(before.unlockedBadges)

            if (dailyOperationEpochDay != null) {
                val opRecord =
                    dailyOpsDao.getOperationForDay(dailyOperationEpochDay)
                        ?: DailyOpsGenerator.generateOperation(dailyOperationEpochDay)
                val firstCompletion = !opRecord.isCompleted && (score > 0 || waveReached >= 1)
                val updatedOp =
                    opRecord.copy(
                        attempts = opRecord.attempts + 1,
                        bestScore = maxOf(opRecord.bestScore, score),
                        bestWave = maxOf(opRecord.bestWave, waveReached),
                        isCompleted = opRecord.isCompleted || firstCompletion,
                        completionRewardClaimed = opRecord.completionRewardClaimed || firstCompletion,
                    )
                dailyOpsDao.upsertOperation(updatedOp)
                if (firstCompletion) {
                    dailyOpCompletedNow = true
                    dailyOpBonusCredits = opRecord.rewardCredits
                    completedDailyOpsDelta = 1
                    if (MilestoneBadge.DAILY_OP_VICTOR !in badgeSet) {
                        badgeSet = badgeSet + MilestoneBadge.DAILY_OP_VICTOR
                        newlyUnlockedBadges.add(MilestoneBadge.DAILY_OP_VICTOR)
                    }
                }
            }

            // Evaluate inline Daily Bounty & login streak counter
            val sameDay = before.dailyBountyEpochDay == today
            val consecutiveDay = before.dailyBountyEpochDay == today - 1L
            val nextStreakDays =
                when {
                    sameDay -> before.loginStreakDays.coerceAtLeast(1)
                    consecutiveDay -> before.loginStreakDays + 1
                    else -> 1
                }
            val baseProgress = if (sameDay) before.dailyBountyProgress else 0
            val alreadyClaimed = sameDay && before.dailyBountyClaimed
            val todayBounty = DailyBountyCatalog.forEpochDay(today)
            val nextBountyProgress =
                todayBounty.advanceProgress(
                    currentProgress = baseProgress,
                    kills = kills,
                    waveReached = waveReached,
                    bossesDefeated = bossesDefeated,
                    score = score,
                )

            careerProfileDao.recordRunAggregates(
                score = score,
                waveReached = waveReached,
                kills = kills,
                bossesDefeated = bossesDefeated,
                alloyEarned = alloyEarned,
                dailyBountyEpochDay = today,
                dailyBountyProgress = nextBountyProgress,
                dailyBountyClaimed = alreadyClaimed,
                loginStreakDays = nextStreakDays,
            )

            careerProfileDao.applyDailyOpsRunUpdates(
                creditsDelta = dailyOpBonusCredits,
                currentStreak = nextStreak,
                bestStreak = nextBestStreak,
                lastStreakEpochDay = today,
                completedDailyOpsDelta = completedDailyOpsDelta,
                unlockedBadges = MilestoneBadge.serializeSet(badgeSet),
            )

            if (score > 0) {
                highScoreDao.insertScore(
                    HighScoreRecord(
                        score = score,
                        waveReached = waveReached,
                        kills = kills,
                        bossesDefeated = bossesDefeated,
                        difficultyName = difficulty.name,
                        skinName = skin.name,
                        mapName = map.name,
                    ),
                )
            }

            val updated =
                careerProfileDao.getProfileOnce() ?: before.copy(
                    totalKills = before.totalKills + kills,
                    totalBossesDefeated = before.totalBossesDefeated + bossesDefeated,
                    highestWave = maxOf(before.highestWave, waveReached),
                    highestScore = maxOf(before.highestScore, score),
                    totalRuns = before.totalRuns + 1,
                    alloyBalance = before.alloyBalance + alloyEarned,
                )

            val nowUnlocked =
                SiloSkin.entries.filter {
                    it.isUnlocked(updated.highestWave, updated.totalBossesDefeated, updated.totalKills) &&
                        it !in previouslyUnlocked
                }

            RunSaveResult(
                isNewHighScore = score > before.highestScore && score > 0,
                newlyUnlockedSkins = nowUnlocked,
                alloyEarned = alloyEarned,
                newlyCompletedContracts = newlyCompletedContracts,
                streakAdvancedToDay = streakAdvancedToDay,
                dailyOpCompleted = dailyOpCompletedNow,
                dailyOpBonusCredits = dailyOpBonusCredits,
                newlyUnlockedBadges = newlyUnlockedBadges,
            )
        }

        return if (database != null) {
            database.withTransaction { runBlock() }
        } else {
            runBlock()
        }
    }

    private fun advanceStreakForDay(
        profile: CareerProfile,
        today: Long,
    ): Pair<Int, Int> {
        val nextStreak =
            when {
                profile.lastStreakEpochDay == today -> profile.currentStreak.coerceAtLeast(1)
                profile.lastStreakEpochDay == today - 1L -> profile.currentStreak + 1
                else -> 1
            }
        return nextStreak to maxOf(profile.bestStreak, nextStreak)
    }

    private fun evaluateContractProgress(
        contract: DailyContractRecord,
        kills: Int,
        waveReached: Int,
        bossesDefeated: Int,
        map: BattleMap,
    ): Int {
        val metric =
            ContractMetricType.entries.firstOrNull { it.name == contract.metricType }
                ?: return contract.progress
        val updated =
            when (metric) {
                ContractMetricType.KILLS -> {
                    contract.progress + kills
                }

                ContractMetricType.WAVE_REACHED -> {
                    maxOf(contract.progress, waveReached)
                }

                ContractMetricType.BOSSES_DEFEATED -> {
                    contract.progress + bossesDefeated
                }

                ContractMetricType.MAP_WAVE_REACHED -> {
                    if (contract.targetMapName == map.name) {
                        maxOf(contract.progress, waveReached)
                    } else {
                        contract.progress
                    }
                }

                ContractMetricType.MAP_KILLS -> {
                    if (contract.targetMapName == map.name) {
                        contract.progress + kills
                    } else {
                        contract.progress
                    }
                }
            }
        return updated.coerceAtMost(contract.targetValue)
    }
}

private class InMemoryDailyOpsDao : DailyOpsDao {
    private val contracts = MutableStateFlow<Map<String, DailyContractRecord>>(emptyMap())
    private val operations = MutableStateFlow<Map<Long, DailyOperationRecord>>(emptyMap())

    override fun observeContractsForDay(epochDay: Long): Flow<List<DailyContractRecord>> =
        contracts.map { map ->
            map.values.filter { it.epochDay == epochDay }.sortedBy { it.slotIndex }
        }

    override suspend fun getContractsForDay(epochDay: Long): List<DailyContractRecord> =
        contracts.value.values
            .filter { it.epochDay == epochDay }
            .sortedBy { it.slotIndex }

    override suspend fun getContractById(id: String): DailyContractRecord? = contracts.value[id]

    override suspend fun upsertContracts(contracts: List<DailyContractRecord>) {
        val next = this.contracts.value.toMutableMap()
        contracts.forEach { next[it.id] = it }
        this.contracts.value = next
    }

    override suspend fun upsertContract(contract: DailyContractRecord) {
        val next = this.contracts.value.toMutableMap()
        next[contract.id] = contract
        this.contracts.value = next
    }

    override suspend fun pruneOldContracts(minEpochDay: Long) {
        this.contracts.value = this.contracts.value.filterValues { it.epochDay >= minEpochDay }
    }

    override fun observeOperationForDay(epochDay: Long): Flow<DailyOperationRecord?> = operations.map { it[epochDay] }

    override suspend fun getOperationForDay(epochDay: Long): DailyOperationRecord? = operations.value[epochDay]

    override suspend fun upsertOperation(operation: DailyOperationRecord) {
        val next = this.operations.value.toMutableMap()
        next[operation.epochDay] = operation
        this.operations.value = next
    }
}
