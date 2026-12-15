package com.example

import com.example.data.CareerMilestoneLadder
import com.example.data.CareerProfile
import com.example.data.DailyBountyCatalog
import com.example.data.DailyBountyMetric
import com.example.data.MILLIS_PER_UTC_DAY
import com.example.data.MilestoneTier
import com.example.data.currentUtcEpochDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyBountyAndMilestonesTest {
    @Test
    fun dailyBountyCatalog_isDeterministicPerUtcEpochDay() {
        val dayA = DailyBountyCatalog.forEpochDay(20_000L)
        val dayARepeat = DailyBountyCatalog.forEpochDay(20_000L)
        val dayB = DailyBountyCatalog.forEpochDay(20_001L)

        assertEquals(dayA, dayARepeat)
        assertEquals(DailyBountyMetric.KILLS, dayA.metric)
        assertEquals(DailyBountyMetric.WAVE_REACHED, dayB.metric)
        assertEquals(20_000L, currentUtcEpochDay(20_000L * MILLIS_PER_UTC_DAY + 43_200_000L))
    }

    @Test
    fun dailyBountyState_resetsProgressOnNewDayWhilePreservingYesterdayStreak() {
        val profile =
            CareerProfile(
                dailyBountyEpochDay = 20_000L,
                dailyBountyProgress = 80,
                dailyBountyClaimed = true,
                loginStreakDays = 4,
            )

        val sameDay = DailyBountyCatalog.resolveState(profile, 20_000L)
        assertEquals(80, sameDay.progress)
        assertTrue(sameDay.isClaimed)
        assertFalse(sameDay.isClaimable)
        assertEquals(4, sameDay.displayedStreakDays)

        val nextDay = DailyBountyCatalog.resolveState(profile, 20_001L)
        assertEquals(0, nextDay.progress)
        assertFalse(nextDay.isClaimed)
        assertEquals(4, nextDay.displayedStreakDays)

        val lapsedDay = DailyBountyCatalog.resolveState(profile, 20_003L)
        assertEquals(0, lapsedDay.displayedStreakDays)
    }

    @Test
    fun careerMilestoneLadder_computesBronzeSilverGoldObsidianFromCareerProfile() {
        val emptySummary = CareerMilestoneLadder.evaluate(CareerProfile())
        assertEquals(0, emptySummary.unlockedCount)
        assertEquals(16, emptySummary.totalCount)
        emptySummary.categories.forEach { category ->
            assertNull(category.highestUnlockedTier)
        }

        val veteranProfile =
            CareerProfile(
                totalKills = 5_200, // Obsidian (4/4)
                totalBossesDefeated = 16, // Gold (3/4)
                highestWave = 11, // Silver (2/4)
                totalRuns = 4, // Bronze (1/4)
            )
        val summary = CareerMilestoneLadder.evaluate(veteranProfile)
        assertEquals(10, summary.unlockedCount)
        assertEquals(16, summary.totalCount)

        val byId = summary.categories.associateBy { it.id }
        assertEquals(MilestoneTier.OBSIDIAN, byId.getValue("kills").highestUnlockedTier)
        assertNull(byId.getValue("kills").nextTier)
        assertEquals(MilestoneTier.GOLD, byId.getValue("bosses").highestUnlockedTier)
        assertEquals(MilestoneTier.SILVER, byId.getValue("wave").highestUnlockedTier)
        assertEquals(MilestoneTier.BRONZE, byId.getValue("runs").highestUnlockedTier)
    }
}
