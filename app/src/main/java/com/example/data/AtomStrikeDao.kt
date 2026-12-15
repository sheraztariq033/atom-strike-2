package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HighScoreDao {
    @Query("SELECT * FROM high_scores ORDER BY score DESC, waveReached DESC LIMIT 50")
    fun observeTopScores(): Flow<List<HighScoreRecord>>

    @Query("SELECT * FROM high_scores WHERE difficultyName = :difficulty ORDER BY score DESC, waveReached DESC LIMIT 50")
    fun observeScoresByDifficulty(difficulty: String): Flow<List<HighScoreRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScore(record: HighScoreRecord): Long

    @Query("DELETE FROM high_scores")
    suspend fun clearAll()
}

@Dao
interface CareerProfileDao {
    @Query("SELECT * FROM career_profile WHERE id = 1")
    fun observeProfile(): Flow<CareerProfile?>

    @Query("SELECT * FROM career_profile WHERE id = 1")
    suspend fun getProfileOnce(): CareerProfile?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertProfileIfMissing(profile: CareerProfile = CareerProfile()): Long

    @Query("UPDATE career_profile SET selectedSkinName = :skinName WHERE id = 1")
    suspend fun updateSelectedSkin(skinName: String)

    @Query("UPDATE career_profile SET selectedDifficultyName = :difficultyName WHERE id = 1")
    suspend fun updateSelectedDifficulty(difficultyName: String)

    @Query("UPDATE career_profile SET selectedMapName = :mapName WHERE id = 1")
    suspend fun updateSelectedMap(mapName: String)

    @Query("UPDATE career_profile SET sfxEnabled = :enabled WHERE id = 1")
    suspend fun updateSfxEnabled(enabled: Boolean)

    @Query("UPDATE career_profile SET hapticsEnabled = :enabled WHERE id = 1")
    suspend fun updateHapticsEnabled(enabled: Boolean)

    @Query("UPDATE career_profile SET sfxVolume = :volume WHERE id = 1")
    suspend fun updateSfxVolume(volume: Float)

    @Query("UPDATE career_profile SET reducedFlashAndShake = :enabled WHERE id = 1")
    suspend fun updateReducedFlashAndShake(enabled: Boolean)

    @Query("UPDATE career_profile SET reducedMotionEnabled = :enabled WHERE id = 1")
    suspend fun updateReducedMotionEnabled(enabled: Boolean)

    @Query("UPDATE career_profile SET tutorialCompleted = :completed WHERE id = 1")
    suspend fun updateTutorialCompleted(completed: Boolean)

    @Query(
        """
        UPDATE career_profile
        SET dailyBountyEpochDay = :epochDay,
            dailyBountyProgress = :progress,
            dailyBountyClaimed = 1
        WHERE id = 1
        """,
    )
    suspend fun updateDailyBountyClaimed(
        epochDay: Long,
        progress: Int,
    )

    @Query("UPDATE career_profile SET selectedShipName = :shipName WHERE id = 1")
    suspend fun updateSelectedShip(shipName: String)

    @Query("UPDATE career_profile SET alloyBalance = :alloyBalance, unlockedShipNames = :unlockedShipNames WHERE id = 1")
    suspend fun updateShipUnlock(
        alloyBalance: Int,
        unlockedShipNames: String,
    )

    @Query(
        """
        UPDATE career_profile
        SET alloyBalance = :alloyBalance,
            hullUpgradeRank = :hullUpgradeRank,
            shieldUpgradeRank = :shieldUpgradeRank,
            fireRateUpgradeRank = :fireRateUpgradeRank,
            turretUpgradeRank = :turretUpgradeRank,
            warheadUpgradeRank = :warheadUpgradeRank,
            reactorUpgradeRank = :reactorUpgradeRank
        WHERE id = 1
        """,
    )
    suspend fun updateHangarUpgrades(
        alloyBalance: Int,
        hullUpgradeRank: Int,
        shieldUpgradeRank: Int,
        fireRateUpgradeRank: Int,
        turretUpgradeRank: Int,
        warheadUpgradeRank: Int,
        reactorUpgradeRank: Int,
    )

    @Query(
        """
        UPDATE career_profile
        SET totalKills = totalKills + :kills,
            totalBossesDefeated = totalBossesDefeated + :bossesDefeated,
            highestWave = MAX(highestWave, :waveReached),
            highestScore = MAX(highestScore, :score),
            totalRuns = totalRuns + 1,
            alloyBalance = alloyBalance + :alloyEarned,
            dailyBountyEpochDay = :dailyBountyEpochDay,
            dailyBountyProgress = :dailyBountyProgress,
            dailyBountyClaimed = :dailyBountyClaimed,
            loginStreakDays = :loginStreakDays
        WHERE id = 1
        """,
    )
    suspend fun recordRunAggregates(
        score: Int,
        waveReached: Int,
        kills: Int,
        bossesDefeated: Int,
        alloyEarned: Int,
        dailyBountyEpochDay: Long,
        dailyBountyProgress: Int,
        dailyBountyClaimed: Boolean,
        loginStreakDays: Int,
    )

    @Query("UPDATE career_profile SET currentStreak = 0 WHERE id = 1")
    suspend fun resetCurrentStreak()

    @Query(
        """
        UPDATE career_profile
        SET commandCredits = commandCredits + :creditsDelta,
            currentStreak = :currentStreak,
            bestStreak = :bestStreak,
            lastStreakEpochDay = :epochDay,
            lastStreakRewardClaimedEpochDay = :epochDay,
            unlockedBadges = :unlockedBadges
        WHERE id = 1
        """,
    )
    suspend fun applyStreakRewardClaim(
        creditsDelta: Int,
        currentStreak: Int,
        bestStreak: Int,
        epochDay: Long,
        unlockedBadges: String,
    )

    @Query(
        """
        UPDATE career_profile
        SET commandCredits = commandCredits + :creditsDelta,
            completedContractsTotal = completedContractsTotal + 1,
            unlockedBadges = :unlockedBadges
        WHERE id = 1
        """,
    )
    suspend fun applyContractRewardClaim(
        creditsDelta: Int,
        unlockedBadges: String,
    )

    @Query(
        """
        UPDATE career_profile
        SET commandCredits = commandCredits + :creditsDelta,
            currentStreak = :currentStreak,
            bestStreak = :bestStreak,
            lastStreakEpochDay = :lastStreakEpochDay,
            completedDailyOpsTotal = completedDailyOpsTotal + :completedDailyOpsDelta,
            unlockedBadges = :unlockedBadges
        WHERE id = 1
        """,
    )
    suspend fun applyDailyOpsRunUpdates(
        creditsDelta: Int,
        currentStreak: Int,
        bestStreak: Int,
        lastStreakEpochDay: Long,
        completedDailyOpsDelta: Int,
        unlockedBadges: String,
    )
}

@Dao
interface DailyOpsDao {
    @Query("SELECT * FROM daily_contracts WHERE epochDay = :epochDay ORDER BY slotIndex ASC")
    fun observeContractsForDay(epochDay: Long): Flow<List<DailyContractRecord>>

    @Query("SELECT * FROM daily_contracts WHERE epochDay = :epochDay ORDER BY slotIndex ASC")
    suspend fun getContractsForDay(epochDay: Long): List<DailyContractRecord>

    @Query("SELECT * FROM daily_contracts WHERE id = :id LIMIT 1")
    suspend fun getContractById(id: String): DailyContractRecord?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContracts(contracts: List<DailyContractRecord>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContract(contract: DailyContractRecord)

    @Query("DELETE FROM daily_contracts WHERE epochDay < :minEpochDay")
    suspend fun pruneOldContracts(minEpochDay: Long)

    @Query("SELECT * FROM daily_operations WHERE epochDay = :epochDay LIMIT 1")
    fun observeOperationForDay(epochDay: Long): Flow<DailyOperationRecord?>

    @Query("SELECT * FROM daily_operations WHERE epochDay = :epochDay LIMIT 1")
    suspend fun getOperationForDay(epochDay: Long): DailyOperationRecord?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOperation(operation: DailyOperationRecord)
}

@Dao
interface RunCheckpointDao {
    @Query("SELECT * FROM saved_run_checkpoint WHERE id = 1")
    fun observeCheckpoint(): Flow<SavedRunCheckpoint?>

    @Query("SELECT * FROM saved_run_checkpoint WHERE id = 1")
    suspend fun getCheckpointOnce(): SavedRunCheckpoint?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCheckpoint(checkpoint: SavedRunCheckpoint)

    @Query("DELETE FROM saved_run_checkpoint")
    suspend fun clearCheckpoint()
}

@Dao
interface MonetizationCacheDao {
    @Query("SELECT * FROM monetization_cache WHERE id = 1")
    fun observeCache(): Flow<MonetizationCacheEntity?>

    @Query("SELECT * FROM monetization_cache WHERE id = 1")
    suspend fun getCacheOnce(): MonetizationCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCache(cache: MonetizationCacheEntity)

    @Query("DELETE FROM monetization_cache")
    suspend fun clearCache()
}
