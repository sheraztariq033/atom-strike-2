package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.data.BattleMap
import com.example.data.DifficultyMode
import com.example.data.SiloSkin
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.game.GameSimulation
import com.example.game.SimulationListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GameSimulationMonetizationHooksTest {
    @Test
    fun secondWindRevive_restoresSiloOncePerRunAndResumesPlaying() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val soundEngine = ProceduralSoundEngine(context)
        val sim = GameSimulation(soundEngine)
        var latestHud = GameHudState()
        sim.listener =
            object : SimulationListener {
                override fun onHudSnapshot(state: GameHudState) {
                    latestHud = state
                }

                override fun onRunEnded(
                    runId: Long,
                    score: Int,
                    wave: Int,
                    kills: Int,
                    bossesDefeated: Int,
                    difficulty: DifficultyMode,
                    skin: SiloSkin,
                    map: BattleMap,
                ) = Unit
            }

        sim.startNewRun()
        sim.drainPendingCommands()
        assertEquals(GamePhase.PLAYING, latestHud.phase)

        sim.triggerGameOverForTest()
        assertEquals(GamePhase.GAME_OVER, latestHud.phase)
        assertTrue(latestHud.canUseSecondWindRevive)

        sim.reviveSecondWind()
        sim.drainPendingCommands()
        assertEquals(GamePhase.PLAYING, latestHud.phase)
        assertTrue(latestHud.hull > 0f)
        assertEquals(latestHud.maxShield, latestHud.shield, 0.01f)

        // Second game over in the same run must not allow another Second Wind revive
        sim.triggerGameOverForTest()
        assertEquals(GamePhase.GAME_OVER, latestHud.phase)
        assertFalse(latestHud.canUseSecondWindRevive)

        soundEngine.release()
    }

    @Test
    fun grantBonusDraftReroll_rerollsUpgradeChoicesWhenFreeRerollsExhausted() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val soundEngine = ProceduralSoundEngine(context)
        val sim = GameSimulation(soundEngine)
        var latestHud = GameHudState()
        sim.listener =
            object : SimulationListener {
                override fun onHudSnapshot(state: GameHudState) {
                    latestHud = state
                }

                override fun onRunEnded(
                    runId: Long,
                    score: Int,
                    wave: Int,
                    kills: Int,
                    bossesDefeated: Int,
                    difficulty: DifficultyMode,
                    skin: SiloSkin,
                    map: BattleMap,
                ) = Unit
            }

        sim.startNewRun()
        sim.drainPendingCommands()
        sim.enterUpgradeDraftForTest(rerolls = 0)
        assertEquals(GamePhase.UPGRADE_DRAFT, latestHud.phase)
        assertTrue(latestHud.canUseRewardedReroll)
        val initialIds = latestHud.upgradeChoices.map { it.id }.toSet()

        sim.grantBonusDraftReroll()
        sim.drainPendingCommands()
        val rerolledIds = latestHud.upgradeChoices.map { it.id }.toSet()
        assertEquals(3, rerolledIds.size)
        assertNotEquals(initialIds, rerolledIds)

        soundEngine.release()
    }
}
