package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.game.GamePhase

@Entity(tableName = "high_scores")
data class HighScoreRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val score: Int,
    val waveReached: Int,
    val kills: Int,
    val bossesDefeated: Int,
    val difficultyName: String,
    val skinName: String,
    val mapName: String = "",
    val timestampMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "career_profile")
data class CareerProfile(
    @PrimaryKey val id: Int = 1,
    val totalKills: Int = 0,
    val totalBossesDefeated: Int = 0,
    val highestWave: Int = 0,
    val highestScore: Int = 0,
    val totalRuns: Int = 0,
    val selectedSkinName: String = SiloSkin.DESERT_VANGUARD.name,
    val selectedDifficultyName: String = DifficultyMode.STANDARD.name,
    val selectedMapName: String = BattleMap.NEW_YORK.name,
    val sfxEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val reducedMotionEnabled: Boolean = false,
    val dailyBountyEpochDay: Long = 0L,
    val dailyBountyProgress: Int = 0,
    val dailyBountyClaimed: Boolean = false,
    val loginStreakDays: Int = 0,
    val sfxVolume: Float = 1.0f,
    val reducedFlashAndShake: Boolean = false,
    val tutorialCompleted: Boolean = false,
    val alloyBalance: Int = 0,
    val selectedShipName: String = DefenseShip.VANGUARD_SILO.name,
    val unlockedShipNames: String = DefenseShip.VANGUARD_SILO.name,
    val hullUpgradeRank: Int = 0,
    val shieldUpgradeRank: Int = 0,
    val fireRateUpgradeRank: Int = 0,
    val turretUpgradeRank: Int = 0,
    val warheadUpgradeRank: Int = 0,
    val reactorUpgradeRank: Int = 0,
    val commandCredits: Int = 0,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val lastStreakEpochDay: Long = -1L,
    val lastStreakRewardClaimedEpochDay: Long = -1L,
    val completedContractsTotal: Int = 0,
    val completedDailyOpsTotal: Int = 0,
    val unlockedBadges: String = "",
) {
    fun unlockedShips(): Set<DefenseShip> {
        val parsed =
            unlockedShipNames
                .split(',')
                .mapNotNull { token ->
                    val trimmed = token.trim()
                    DefenseShip.entries.firstOrNull { it.name == trimmed }
                }.toSet()
        return parsed + DefenseShip.VANGUARD_SILO
    }

    fun selectedShip(): DefenseShip {
        val unlocked = unlockedShips()
        val candidate = DefenseShip.entries.firstOrNull { it.name == selectedShipName }
        return if (candidate != null && candidate in unlocked) candidate else DefenseShip.VANGUARD_SILO
    }

    fun upgradeRank(upgrade: HangarUpgrade): Int =
        when (upgrade) {
            HangarUpgrade.REINFORCED_HULL -> hullUpgradeRank
            HangarUpgrade.AEGIS_CAPACITOR -> shieldUpgradeRank
            HangarUpgrade.AUTOLOADER_SERVOS -> fireRateUpgradeRank
            HangarUpgrade.TURRET_SERVOS -> turretUpgradeRank
            HangarUpgrade.WARHEAD_ALLOY -> warheadUpgradeRank
            HangarUpgrade.REACTOR_CORE -> reactorUpgradeRank
        }.coerceIn(0, upgrade.maxRank)

    fun withUpgradeRank(
        upgrade: HangarUpgrade,
        newRank: Int,
    ): CareerProfile {
        val clamped = newRank.coerceIn(0, upgrade.maxRank)
        return when (upgrade) {
            HangarUpgrade.REINFORCED_HULL -> copy(hullUpgradeRank = clamped)
            HangarUpgrade.AEGIS_CAPACITOR -> copy(shieldUpgradeRank = clamped)
            HangarUpgrade.AUTOLOADER_SERVOS -> copy(fireRateUpgradeRank = clamped)
            HangarUpgrade.TURRET_SERVOS -> copy(turretUpgradeRank = clamped)
            HangarUpgrade.WARHEAD_ALLOY -> copy(warheadUpgradeRank = clamped)
            HangarUpgrade.REACTOR_CORE -> copy(reactorUpgradeRank = clamped)
        }
    }

    fun hangarUpgradesSnapshot(): HangarUpgradeRanks =
        HangarUpgradeRanks(
            hullRank = hullUpgradeRank.coerceIn(0, HangarUpgrade.REINFORCED_HULL.maxRank),
            shieldRank = shieldUpgradeRank.coerceIn(0, HangarUpgrade.AEGIS_CAPACITOR.maxRank),
            fireRateRank = fireRateUpgradeRank.coerceIn(0, HangarUpgrade.AUTOLOADER_SERVOS.maxRank),
            turretRank = turretUpgradeRank.coerceIn(0, HangarUpgrade.TURRET_SERVOS.maxRank),
            warheadRank = warheadUpgradeRank.coerceIn(0, HangarUpgrade.WARHEAD_ALLOY.maxRank),
            reactorRank = reactorUpgradeRank.coerceIn(0, HangarUpgrade.REACTOR_CORE.maxRank),
        )
}

@Entity(tableName = "monetization_cache")
data class MonetizationCacheEntity(
    @PrimaryKey val id: Int = 1,
    val uid: String = "",
    val pilotDisplayName: String = "",
    val isSignedIn: Boolean = false,
    val atomCores: Int = 0,
    val removeAdsOwned: Boolean = false,
    val ownedSkinsCsv: String = "",
    val bonusDraftRerolls: Int = 0,
    val lastSyncedEpochMs: Long = 0L,
) {
    fun ownedSkinsSet(): Set<String> =
        ownedSkinsCsv
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    companion object {
        fun encodeSkins(skins: Collection<String>): String =
            skins
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .sorted()
                .joinToString(",")
    }
}

@Entity(tableName = "saved_run_checkpoint")
data class SavedRunCheckpoint(
    @PrimaryKey val id: Int = 1,
    val mapName: String,
    val skinName: String,
    val difficultyName: String,
    val warheadModeName: String,
    val wave: Int,
    val score: Int,
    val kills: Int,
    val bossesDefeated: Int,
    val hull: Float,
    val maxHull: Float,
    val shield: Float,
    val maxShield: Float,
    val empCharge: Float,
    val laserCharge: Float,
    val nukeCharge: Float,
    val upgradeStacksEncoded: String,
    val activePhaseName: String,
    val pendingUpgradeChoicesEncoded: String,
    val savedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "daily_contracts")
data class DailyContractRecord(
    @PrimaryKey val id: String,
    val epochDay: Long,
    val slotIndex: Int,
    val templateId: String,
    val title: String,
    val metricType: String,
    val targetMapName: String? = null,
    val targetValue: Int,
    val progress: Int = 0,
    val rewardCredits: Int,
    val isClaimed: Boolean = false,
) {
    val isCompleted: Boolean
        get() = progress >= targetValue

    val isClaimable: Boolean
        get() = isCompleted && !isClaimed
}

@Entity(tableName = "daily_operations")
data class DailyOperationRecord(
    @PrimaryKey val epochDay: Long,
    val codeName: String,
    val seed: Long,
    val seedDisplayCode: String,
    val mapName: String,
    val difficultyName: String,
    val modifierId: String,
    val modifierLabel: String,
    val scoreBonusPercent: Int,
    val rewardCredits: Int = 250,
    val bestScore: Int = 0,
    val bestWave: Int = 0,
    val attempts: Int = 0,
    val isCompleted: Boolean = false,
    val completionRewardClaimed: Boolean = false,
)

data class RunCheckpoint(
    val map: BattleMap,
    val skin: SiloSkin,
    val difficulty: DifficultyMode,
    val warheadMode: WarheadMode,
    val wave: Int,
    val score: Int,
    val kills: Int,
    val bossesDefeated: Int,
    val hull: Float,
    val maxHull: Float,
    val shield: Float,
    val maxShield: Float,
    val empCharge: Float,
    val laserCharge: Float,
    val nukeCharge: Float,
    val upgradeStacks: Map<UpgradeId, Int>,
    val activePhase: GamePhase,
    val pendingUpgradeChoices: List<UpgradeId>,
    val savedAtMs: Long = System.currentTimeMillis(),
)

object RunCheckpointCodec {
    private val maxStacksById: Map<UpgradeId, Int> =
        UpgradeCatalog.all.associate { it.id to it.maxStacks }

    fun toEntity(checkpoint: RunCheckpoint): SavedRunCheckpoint {
        val stacksEncoded =
            checkpoint.upgradeStacks.entries
                .filter { it.value > 0 }
                .sortedBy { it.key.ordinal }
                .joinToString(",") { "${it.key.name}:${it.value}" }

        val choicesEncoded =
            checkpoint.pendingUpgradeChoices
                .joinToString(",") { it.name }

        return SavedRunCheckpoint(
            id = 1,
            mapName = checkpoint.map.name,
            skinName = checkpoint.skin.name,
            difficultyName = checkpoint.difficulty.name,
            warheadModeName = checkpoint.warheadMode.name,
            wave = checkpoint.wave,
            score = checkpoint.score,
            kills = checkpoint.kills,
            bossesDefeated = checkpoint.bossesDefeated,
            hull = checkpoint.hull,
            maxHull = checkpoint.maxHull,
            shield = checkpoint.shield,
            maxShield = checkpoint.maxShield,
            empCharge = checkpoint.empCharge,
            laserCharge = checkpoint.laserCharge,
            nukeCharge = checkpoint.nukeCharge,
            upgradeStacksEncoded = stacksEncoded,
            activePhaseName = checkpoint.activePhase.name,
            pendingUpgradeChoicesEncoded = choicesEncoded,
            savedAtMs = checkpoint.savedAtMs,
        )
    }

    fun fromEntityOrNull(entity: SavedRunCheckpoint): RunCheckpoint? {
        val map = BattleMap.entries.firstOrNull { it.name == entity.mapName } ?: return null
        val skin = SiloSkin.entries.firstOrNull { it.name == entity.skinName } ?: return null
        val difficulty = DifficultyMode.entries.firstOrNull { it.name == entity.difficultyName } ?: return null
        val warheadMode = WarheadMode.entries.firstOrNull { it.name == entity.warheadModeName } ?: return null
        val phase = GamePhase.entries.firstOrNull { it.name == entity.activePhaseName } ?: return null
        if (phase != GamePhase.PLAYING && phase != GamePhase.PAUSED && phase != GamePhase.UPGRADE_DRAFT) {
            return null
        }

        if (entity.wave < 1 || entity.score < 0 || entity.kills < 0 || entity.bossesDefeated < 0) {
            return null
        }
        val floats =
            floatArrayOf(
                entity.hull,
                entity.maxHull,
                entity.shield,
                entity.maxShield,
                entity.empCharge,
                entity.laserCharge,
                entity.nukeCharge,
            )
        if (floats.any { it.isNaN() || it.isInfinite() }) return null
        if (entity.maxHull <= 0f || entity.hull <= 0f || entity.maxShield < 0f || entity.shield < 0f) {
            return null
        }
        if (entity.empCharge < 0f || entity.laserCharge < 0f || entity.nukeCharge < 0f) {
            return null
        }

        val stacks = decodeUpgradeStacks(entity.upgradeStacksEncoded) ?: return null
        val choices = decodeUpgradeChoices(entity.pendingUpgradeChoicesEncoded) ?: return null
        if (phase == GamePhase.UPGRADE_DRAFT && choices.isEmpty()) {
            return null
        }

        return RunCheckpoint(
            map = map,
            skin = skin,
            difficulty = difficulty,
            warheadMode = warheadMode,
            wave = entity.wave,
            score = entity.score,
            kills = entity.kills,
            bossesDefeated = entity.bossesDefeated,
            hull = entity.hull.coerceAtMost(entity.maxHull),
            maxHull = entity.maxHull,
            shield = entity.shield.coerceAtMost(entity.maxShield),
            maxShield = entity.maxShield,
            empCharge = entity.empCharge,
            laserCharge = entity.laserCharge,
            nukeCharge = entity.nukeCharge,
            upgradeStacks = stacks,
            activePhase = phase,
            pendingUpgradeChoices = choices,
            savedAtMs = entity.savedAtMs,
        )
    }

    private fun decodeUpgradeStacks(encoded: String): Map<UpgradeId, Int>? {
        if (encoded.isBlank()) return emptyMap()
        val result = LinkedHashMap<UpgradeId, Int>()
        for (token in encoded.split(",")) {
            val parts = token.split(":")
            if (parts.size != 2) return null
            val id = UpgradeId.entries.firstOrNull { it.name == parts[0].trim() } ?: return null
            val count = parts[1].trim().toIntOrNull() ?: return null
            val maxAllowed = maxStacksById[id] ?: return null
            if (count <= 0 || count > maxAllowed) return null
            result[id] = count
        }
        return result
    }

    private fun decodeUpgradeChoices(encoded: String): List<UpgradeId>? {
        if (encoded.isBlank()) return emptyList()
        val result = ArrayList<UpgradeId>()
        for (token in encoded.split(",")) {
            val id = UpgradeId.entries.firstOrNull { it.name == token.trim() } ?: return null
            result.add(id)
        }
        return result
    }
}
