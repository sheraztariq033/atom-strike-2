package com.example.data

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.random.Random

enum class ContractMetricType {
    KILLS,
    WAVE_REACHED,
    BOSSES_DEFEATED,
    MAP_WAVE_REACHED,
    MAP_KILLS,
}

enum class DailyOpModifier(
    val displayName: String,
    val scoreBonusPercent: Int,
    val aerialSpawnBias: Float = 0f,
    val aerialSpeedMult: Float = 1.0f,
    val armorHpMult: Float = 1.0f,
    val spawnRateMult: Float = 1.0f,
    val earlyMeteorStorms: Boolean = false,
) {
    FAST_AERIAL_WAVES(
        displayName = "Fast Aerial Waves",
        scoreBonusPercent = 25,
        aerialSpawnBias = 0.14f,
        aerialSpeedMult = 1.18f,
    ),
    HEAVY_ARMOR_SURGE(
        displayName = "Heavy Armor Surge",
        scoreBonusPercent = 30,
        armorHpMult = 1.18f,
    ),
    METEOR_BARRAGE(
        displayName = "Meteor Barrage",
        scoreBonusPercent = 25,
        earlyMeteorStorms = true,
    ),
    SWARM_BLITZ(
        displayName = "Swarm Blitz",
        scoreBonusPercent = 20,
        spawnRateMult = 1.16f,
    ),
}

enum class MilestoneBadge(
    val title: String,
    val description: String,
    val shortLabel: String,
) {
    STREAK_7_SILO(
        title = "7-Day Vanguard",
        description = "Completed a full 7-day login streak cycle",
        shortLabel = "7D SILO",
    ),
    DAILY_OP_VICTOR(
        title = "Operation Specialist",
        description = "Completed a Seeded Daily Operation",
        shortLabel = "DAILY OP",
    ),
    CONTRACT_HUNTER(
        title = "Contract Enforcer",
        description = "Claimed 3 Daily Contracts",
        shortLabel = "CONTRACTS",
    ),
    ;

    companion object {
        fun parseSet(serialized: String): Set<MilestoneBadge> {
            if (serialized.isBlank()) return emptySet()
            return serialized
                .split(",")
                .mapNotNull { token ->
                    val trimmed = token.trim()
                    entries.firstOrNull { it.name == trimmed }
                }.toSet()
        }

        fun serializeSet(badges: Set<MilestoneBadge>): String = entries.filter { it in badges }.joinToString(",") { it.name }
    }
}

data class DailyOperationConfig(
    val epochDay: Long,
    val codeName: String,
    val seed: Long,
    val seedDisplayCode: String,
    val map: BattleMap,
    val difficulty: DifficultyMode,
    val modifier: DailyOpModifier,
    val scoreBonusPercent: Int,
)

enum class StreakDayStatus {
    COMPLETED,
    READY_TO_CLAIM,
    LOCKED,
}

data class StreakDayState(
    val dayNumber: Int,
    val rewardCredits: Int,
    val isMilestoneDay: Boolean,
    val status: StreakDayStatus,
)

data class StreakClaimResult(
    val dayNumber: Int,
    val creditsAwarded: Int,
    val newStreak: Int,
    val unlockedBadge: MilestoneBadge?,
)

data class ContractClaimResult(
    val contractId: String,
    val creditsAwarded: Int,
    val unlockedBadge: MilestoneBadge?,
)

object DailyOpsGenerator {
    const val MILLIS_PER_DAY: Long = 86_400_000L

    private val streakRewards = intArrayOf(50, 75, 100, 150, 200, 250, 500)

    private val operationCodeNames =
        listOf(
            "OPERATION IRON SKY",
            "OPERATION AEGIS DAWN",
            "OPERATION CRIMSON VORTEX",
            "OPERATION SOLAR LANCE",
            "OPERATION ZERO HOUR",
            "OPERATION PHANTOM GRID",
            "OPERATION TITAN FALL",
            "OPERATION OBSIDIAN SHIELD",
        )

    private val killTargets =
        listOf(
            Pair(80, 100),
            Pair(120, 100),
            Pair(150, 125),
        )

    private val waveTargets =
        listOf(
            Pair(5, 150),
            Pair(6, 150),
            Pair(8, 175),
        )

    private val bossTargets =
        listOf(
            Pair(1, 175),
            Pair(2, 200),
            Pair(3, 250),
        )

    fun currentUtcEpochDay(nowMillis: Long = System.currentTimeMillis()): Long = Math.floorDiv(nowMillis, MILLIS_PER_DAY)

    fun millisUntilNextUtcMidnight(nowMillis: Long = System.currentTimeMillis()): Long {
        val nextDayStart = (currentUtcEpochDay(nowMillis) + 1L) * MILLIS_PER_DAY
        return (nextDayStart - nowMillis).coerceAtLeast(0L)
    }

    fun formatCountdown(millisRemaining: Long): String {
        val totalSeconds = (millisRemaining / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    fun formatUtcSeedCode(epochDay: Long): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.timeInMillis = epochDay * MILLIS_PER_DAY
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d%02d%02d", year, month, day)
    }

    fun streakRewardCredits(dayNumber: Int): Int {
        val index = (dayNumber - 1).coerceIn(0, streakRewards.lastIndex)
        return streakRewards[index]
    }

    fun computeStreakDayStates(
        profile: CareerProfile,
        todayEpochDay: Long,
    ): List<StreakDayState> {
        val isTodayClaimed = profile.lastStreakRewardClaimedEpochDay == todayEpochDay
        val isTodayActive = profile.lastStreakEpochDay == todayEpochDay
        val isStreakContinuing = profile.lastStreakEpochDay == todayEpochDay - 1L
        val effectiveStreak =
            when {
                isTodayActive -> profile.currentStreak.coerceAtLeast(1)
                isStreakContinuing -> profile.currentStreak + 1
                else -> 1
            }
        val todayCycleDay = ((effectiveStreak - 1) % 7) + 1

        return (1..7).map { day ->
            val status =
                when {
                    day < todayCycleDay -> StreakDayStatus.COMPLETED
                    day == todayCycleDay && isTodayClaimed -> StreakDayStatus.COMPLETED
                    day == todayCycleDay -> StreakDayStatus.READY_TO_CLAIM
                    else -> StreakDayStatus.LOCKED
                }
            StreakDayState(
                dayNumber = day,
                rewardCredits = streakRewardCredits(day),
                isMilestoneDay = day == 7,
                status = status,
            )
        }
    }

    fun generateContracts(epochDay: Long): List<DailyContractRecord> {
        val rng = Random(epochDay * 0x9E3779B97F4A7C15uL.toLong() xor 0x517CC1B727220A95L)

        // Slot 0: Hostile Interception (cumulative kills)
        val (killTarget, killReward) = killTargets[rng.nextInt(killTargets.size)]
        val slot0 =
            DailyContractRecord(
                id = "${epochDay}_0",
                epochDay = epochDay,
                slotIndex = 0,
                templateId = "INTERCEPT_HOSTILES",
                title = "INTERCEPT $killTarget HOSTILES",
                metricType = ContractMetricType.KILLS.name,
                targetMapName = null,
                targetValue = killTarget,
                progress = 0,
                rewardCredits = killReward,
                isClaimed = false,
            )

        // Slot 1: Map-specific Wave Survival
        val targetMap = BattleMap.entries[rng.nextInt(BattleMap.entries.size)]
        val (waveTarget, waveReward) = waveTargets[rng.nextInt(waveTargets.size)]
        val slot1 =
            DailyContractRecord(
                id = "${epochDay}_1",
                epochDay = epochDay,
                slotIndex = 1,
                templateId = "SURVIVE_WAVE_MAP",
                title = "SURVIVE TO WAVE $waveTarget IN ${targetMap.displayName.uppercase(Locale.US)}",
                metricType = ContractMetricType.MAP_WAVE_REACHED.name,
                targetMapName = targetMap.name,
                targetValue = waveTarget,
                progress = 0,
                rewardCredits = waveReward,
                isClaimed = false,
            )

        // Slot 2: Boss Elimination
        val (bossTarget, bossReward) = bossTargets[rng.nextInt(bossTargets.size)]
        val bossNoun = if (bossTarget == 1) "BOSS UNIT" else "BOSS UNITS"
        val slot2 =
            DailyContractRecord(
                id = "${epochDay}_2",
                epochDay = epochDay,
                slotIndex = 2,
                templateId = "DEFEAT_BOSSES",
                title = "DEFEAT $bossTarget $bossNoun",
                metricType = ContractMetricType.BOSSES_DEFEATED.name,
                targetMapName = null,
                targetValue = bossTarget,
                progress = 0,
                rewardCredits = bossReward,
                isClaimed = false,
            )

        return listOf(slot0, slot1, slot2)
    }

    fun generateOperation(epochDay: Long): DailyOperationRecord {
        val seed = epochDay * 0x2545F4914F6CDD1DL xor 0x6C8E9CF570932BD5L
        val rng = Random(seed)
        val map = BattleMap.entries[rng.nextInt(BattleMap.entries.size)]
        val difficultyPool = listOf(DifficultyMode.STANDARD, DifficultyMode.HARDCORE, DifficultyMode.OVERDRIVE)
        val difficulty = difficultyPool[rng.nextInt(difficultyPool.size)]
        val modifier = DailyOpModifier.entries[rng.nextInt(DailyOpModifier.entries.size)]
        val codeName = operationCodeNames[rng.nextInt(operationCodeNames.size)]

        return DailyOperationRecord(
            epochDay = epochDay,
            codeName = codeName,
            seed = seed,
            seedDisplayCode = formatUtcSeedCode(epochDay),
            mapName = map.name,
            difficultyName = difficulty.name,
            modifierId = modifier.name,
            modifierLabel = modifier.displayName,
            scoreBonusPercent = modifier.scoreBonusPercent,
            rewardCredits = 250,
            bestScore = 0,
            bestWave = 0,
            attempts = 0,
            isCompleted = false,
            completionRewardClaimed = false,
        )
    }

    fun toOperationConfig(record: DailyOperationRecord): DailyOperationConfig {
        val map = BattleMap.fromSavedName(record.mapName)
        val difficulty = DifficultyMode.entries.firstOrNull { it.name == record.difficultyName } ?: DifficultyMode.HARDCORE
        val modifier =
            DailyOpModifier.entries.firstOrNull { it.name == record.modifierId }
                ?: DailyOpModifier.FAST_AERIAL_WAVES
        return DailyOperationConfig(
            epochDay = record.epochDay,
            codeName = record.codeName,
            seed = record.seed,
            seedDisplayCode = record.seedDisplayCode,
            map = map,
            difficulty = difficulty,
            modifier = modifier,
            scoreBonusPercent = record.scoreBonusPercent,
        )
    }
}
