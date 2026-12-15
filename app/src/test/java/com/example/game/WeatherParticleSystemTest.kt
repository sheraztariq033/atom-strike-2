package com.example.game

import com.example.data.BattleMap
import com.example.data.WeatherPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherParticleSystemTest {
    @Test
    fun resolveProfile_coversDistinctBiomeAndWeatherTypes() {
        val snow = WeatherParticleSystem.resolveProfile(WeatherPhase.CANYON_NOON, BattleMap.GLACIER_OUTPOST)
        val ash = WeatherParticleSystem.resolveProfile(WeatherPhase.TACTICAL_NIGHT, BattleMap.OBSIDIAN_CALDERA)
        val rain = WeatherParticleSystem.resolveProfile(WeatherPhase.TACTICAL_NIGHT, BattleMap.TOKYO)
        val sand = WeatherParticleSystem.resolveProfile(WeatherPhase.SANDSTORM, BattleMap.RED_CANYON)

        assertEquals(WeatherParticleKind.SNOW_FLURRIES, snow.kind)
        assertEquals(WeatherParticleKind.VOLCANIC_ASH, ash.kind)
        assertEquals(WeatherParticleKind.RAIN_STREAKS, rain.kind)
        assertEquals(WeatherParticleKind.SANDSTORM_GRIT, sand.kind)

        // Rain should be fast downward and vertically stretched
        assertTrue("Rain should fall rapidly downward", rain.velY < -10f)
        assertTrue("Rain streak length should greatly exceed width", rain.length > rain.width * 10f)

        // Volcanic ash should drift upward
        assertTrue("Volcanic ash should rise", ash.velY > 0f)

        // Sandstorm grit should be driven horizontally
        assertTrue("Sandstorm grit should blow horizontally", sand.velX > 10f)

        // All combinations must stay within 1..320 active particles and valid alpha
        for (map in BattleMap.entries) {
            for (phase in WeatherPhase.entries) {
                val profile = WeatherParticleSystem.resolveProfile(phase, map)
                assertTrue(
                    "Active count for $map/$phase must be in 1..${WeatherParticleSystem.MAX_PARTICLES}",
                    profile.activeCount in 1..WeatherParticleSystem.MAX_PARTICLES,
                )
                assertTrue("Alpha must be subtle enough not to obscure HUD", profile.alpha in 0.1f..0.6f)
            }
        }
    }

    @Test
    fun update_advancesAndWrapsAll320ParticlesWithinBounds() {
        val system = WeatherParticleSystem(seed = 42)
        val initialX0 = system.instanceData[0]
        val initialY0 = system.instanceData[1]

        repeat(120) { i ->
            system.update(
                dt = 0.05f,
                worldTime = i * 0.05f,
                phase = WeatherPhase.SANDSTORM,
                map = BattleMap.TOKYO,
                dustIntensity = 1.0f,
            )
        }

        assertEquals(320, system.activeProfile.activeCount)
        assertTrue(
            "Particle 0 should have moved after simulation steps",
            system.instanceData[0] != initialX0 || system.instanceData[1] != initialY0,
        )

        for (i in 0 until WeatherParticleSystem.MAX_PARTICLES) {
            val base = i * WeatherParticleSystem.FLOATS_PER_INSTANCE
            val x = system.instanceData[base]
            val y = system.instanceData[base + 1]
            val z = system.instanceData[base + 2]
            assertTrue("Particle $i X=$x out of bounds", x in WeatherParticleSystem.MIN_X..WeatherParticleSystem.MAX_X)
            assertTrue("Particle $i Y=$y out of bounds", y in WeatherParticleSystem.MIN_Y..WeatherParticleSystem.MAX_Y)
            assertTrue("Particle $i Z=$z out of bounds", z in WeatherParticleSystem.MIN_Z..WeatherParticleSystem.MAX_Z)
        }
    }
}
