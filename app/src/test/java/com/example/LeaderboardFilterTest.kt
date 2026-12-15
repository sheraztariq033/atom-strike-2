package com.example

import com.example.data.BattleMap
import com.example.data.DifficultyMode
import com.example.data.HighScoreRecord
import com.example.data.SiloSkin
import com.example.ui.resolveBattleMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LeaderboardFilterTest {
    @Test
    fun resolveBattleMap_returnsMatchingMapOrNullForLegacy() {
        assertEquals(BattleMap.NEW_YORK, resolveBattleMap(BattleMap.NEW_YORK.name))
        assertEquals(BattleMap.TOKYO, resolveBattleMap(BattleMap.TOKYO.name))
        assertEquals(BattleMap.LONDON, resolveBattleMap(BattleMap.LONDON.name))
        assertEquals(BattleMap.PARIS, resolveBattleMap(BattleMap.PARIS.name))
        assertEquals(BattleMap.EMERALD_WASTELAND, resolveBattleMap(BattleMap.EMERALD_WASTELAND.name))
        // Legacy city names migrate cleanly to their real-world equivalents
        assertEquals(BattleMap.TOKYO, resolveBattleMap("NEO_TOKYO"))
        assertEquals(BattleMap.NEW_YORK, resolveBattleMap("SOLAR_CITADEL"))
        assertEquals(BattleMap.LONDON, resolveBattleMap("IRON_METROPOLIS"))
        assertEquals(BattleMap.PARIS, resolveBattleMap("NEON_MEGACITY"))
        assertNull(resolveBattleMap(""))
        assertNull(resolveBattleMap("REMOVED_MAP"))
    }

    @Test
    fun highScoreRecord_defaultsMapNameToEmptyForLegacyRows() {
        val record =
            HighScoreRecord(
                score = 50_000,
                waveReached = 8,
                kills = 110,
                bossesDefeated = 1,
                difficultyName = DifficultyMode.STANDARD.name,
                skinName = SiloSkin.DESERT_VANGUARD.name,
            )
        assertEquals("", record.mapName)
        assertNull(resolveBattleMap(record.mapName))
    }
}
