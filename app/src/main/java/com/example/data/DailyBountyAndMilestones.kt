package com.example.data

const val MILLIS_PER_UTC_DAY: Long = 86_400_000L

fun currentUtcEpochDay(nowMs: Long = System.currentTimeMillis()): Long {
    val quotient = nowMs / MILLIS_PER_UTC_DAY
    return if (nowMs < 0L && nowMs % MILLIS_PER_UTC_DAY != 0L) quotient - 1L else quotient
}

enum class DailyBountyMetric {
    KILLS,
    WAVE_REACHED,
    BOSSES_DEFEATED,
    SCORE,
}

data class DailyBountyDefinition(
    val id: String,
    val title: String,
    val metric: DailyBountyMetric,
    val target: Int,
) {
    fun advanceProgress(
        currentProgress: Int,
        kills: Int,
        waveReached: Int,
        bossesDefeated: Int,
        score: Int,
    ): Int {
        val safeCurrent = currentProgress.coerceIn(0, target)
        val updated =
            when (metric) {
                DailyBountyMetric.KILLS -> safeCurrent + kills.coerceAtLeast(0)
                DailyBountyMetric.BOSSES_DEFEATED -> safeCurrent + bossesDefeated.coerceAtLeast(0)
                DailyBountyMetric.WAVE_REACHED -> maxOf(safeCurrent, waveReached.coerceAtLeast(0))
                DailyBountyMetric.SCORE -> safeCurrent + score.coerceAtLeast(0)
            }
        return updated.coerceIn(0, target)
    }
}

data class DailyBountyState(
    val epochDay: Long,
    val definition: DailyBountyDefinition,
    val progress: Int,
    val isClaimed: Boolean,
    val displayedStreakDays: Int,
) {
    val isCompleted: Boolean
        get() = progress >= definition.target

    val isClaimable: Boolean
        get() = isCompleted && !isClaimed

    val progressFraction: Float
        get() = if (definition.target <= 0) 1f else (progress.toFloat() / definition.target.toFloat()).coerceIn(0f, 1f)
}

object DailyBountyCatalog {
    val definitions: List<DailyBountyDefinition> =
        listOf(
            DailyBountyDefinition(
                id = "intercept_80_hostiles",
                title = "INTERCEPT 80 HOSTILES",
                metric = DailyBountyMetric.KILLS,
                target = 80,
            ),
            DailyBountyDefinition(
                id = "reach_wave_8",
                title = "REACH WAVE 8",
                metric = DailyBountyMetric.WAVE_REACHED,
                target = 8,
            ),
            DailyBountyDefinition(
                id = "defeat_2_bosses",
                title = "DEFEAT 2 COLOSSUS BOSSES",
                metric = DailyBountyMetric.BOSSES_DEFEATED,
                target = 2,
            ),
            DailyBountyDefinition(
                id = "score_50k",
                title = "SCORE 50,000 POINTS",
                metric = DailyBountyMetric.SCORE,
                target = 50_000,
            ),
            DailyBountyDefinition(
                id = "intercept_120_hostiles",
                title = "INTERCEPT 120 HOSTILES",
                metric = DailyBountyMetric.KILLS,
                target = 120,
            ),
            DailyBountyDefinition(
                id = "reach_wave_12",
                title = "REACH WAVE 12",
                metric = DailyBountyMetric.WAVE_REACHED,
                target = 12,
            ),
            DailyBountyDefinition(
                id = "defeat_3_bosses",
                title = "DEFEAT 3 COLOSSUS BOSSES",
                metric = DailyBountyMetric.BOSSES_DEFEATED,
                target = 3,
            ),
            DailyBountyDefinition(
                id = "score_100k",
                title = "SCORE 100,000 POINTS",
                metric = DailyBountyMetric.SCORE,
                target = 100_000,
            ),
        )

    fun forEpochDay(epochDay: Long): DailyBountyDefinition {
        val size = definitions.size.toLong()
        val index = (((epochDay % size) + size) % size).toInt()
        return definitions[index]
    }

    fun resolveState(
        profile: CareerProfile,
        epochDay: Long = currentUtcEpochDay(),
    ): DailyBountyState {
        val definition = forEpochDay(epochDay)
        val sameDay = profile.dailyBountyEpochDay == epochDay
        val progress = if (sameDay) profile.dailyBountyProgress.coerceIn(0, definition.target) else 0
        val isClaimed = sameDay && profile.dailyBountyClaimed
        val displayedStreakDays =
            when {
                profile.loginStreakDays <= 0 -> {
                    0
                }

                profile.dailyBountyEpochDay == epochDay || profile.dailyBountyEpochDay == epochDay - 1L -> {
                    profile.loginStreakDays
                }

                else -> {
                    0
                }
            }
        return DailyBountyState(
            epochDay = epochDay,
            definition = definition,
            progress = progress,
            isClaimed = isClaimed,
            displayedStreakDays = displayedStreakDays,
        )
    }
}

enum class MilestoneTier(
    val label: String,
    val accentHex: Long,
) {
    BRONZE("BRONZE", 0xFFCD7F32),
    SILVER("SILVER", 0xFFC0D0E0),
    GOLD("GOLD", 0xFFFFD166),
    OBSIDIAN("OBSIDIAN", 0xFFB388FF),
}

data class CareerMilestoneTierStatus(
    val tier: MilestoneTier,
    val target: Int,
    val unlocked: Boolean,
)

data class CareerMilestoneCategory(
    val id: String,
    val title: String,
    val unitLabel: String,
    val currentValue: Int,
    val tiers: List<CareerMilestoneTierStatus>,
) {
    val unlockedCount: Int
        get() = tiers.count { it.unlocked }

    val highestUnlockedTier: MilestoneTier?
        get() = tiers.lastOrNull { it.unlocked }?.tier

    val nextTier: CareerMilestoneTierStatus?
        get() = tiers.firstOrNull { !it.unlocked }

    val progressToNextFraction: Float
        get() {
            val next = nextTier ?: return 1f
            return if (next.target <= 0) 1f else (currentValue.toFloat() / next.target.toFloat()).coerceIn(0f, 1f)
        }
}

data class CareerMilestoneSummary(
    val categories: List<CareerMilestoneCategory>,
) {
    val unlockedCount: Int
        get() = categories.sumOf { it.unlockedCount }

    val totalCount: Int
        get() = categories.sumOf { it.tiers.size }
}

object CareerMilestoneLadder {
    fun evaluate(profile: CareerProfile): CareerMilestoneSummary {
        val categories =
            listOf(
                buildCategory(
                    id = "kills",
                    title = "HOSTILES NEUTRALIZED",
                    unitLabel = "Kills",
                    currentValue = profile.totalKills,
                    targets = listOf(100, 500, 1_500, 5_000),
                ),
                buildCategory(
                    id = "bosses",
                    title = "COLOSSUS SLAYER",
                    unitLabel = "Bosses",
                    currentValue = profile.totalBossesDefeated,
                    targets = listOf(1, 5, 15, 40),
                ),
                buildCategory(
                    id = "wave",
                    title = "WAVE VANGUARD",
                    unitLabel = "Best Wave",
                    currentValue = profile.highestWave,
                    targets = listOf(5, 10, 15, 25),
                ),
                buildCategory(
                    id = "runs",
                    title = "SORTIE VETERAN",
                    unitLabel = "Sorties",
                    currentValue = profile.totalRuns,
                    targets = listOf(3, 10, 25, 60),
                ),
            )
        return CareerMilestoneSummary(categories = categories)
    }

    private fun buildCategory(
        id: String,
        title: String,
        unitLabel: String,
        currentValue: Int,
        targets: List<Int>,
    ): CareerMilestoneCategory {
        val safeValue = currentValue.coerceAtLeast(0)
        val tierStatuses =
            MilestoneTier.entries.zip(targets) { tier, target ->
                CareerMilestoneTierStatus(
                    tier = tier,
                    target = target,
                    unlocked = safeValue >= target,
                )
            }
        return CareerMilestoneCategory(
            id = id,
            title = title,
            unitLabel = unitLabel,
            currentValue = safeValue,
            tiers = tierStatuses,
        )
    }
}
