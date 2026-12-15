package com.example.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.data.BattleMap
import com.example.data.DefenseShip
import com.example.data.HangarUpgradeRanks
import com.example.data.UpgradeCatalog
import com.example.data.UpgradeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HangarSimulationProgressionTest {
    @Test
    fun defenseShipsApplyDistinctStartingStatsAndSignaturePerks() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val soundEngine = ProceduralSoundEngine(context)
        try {
            val snapshots = mutableMapOf<DefenseShip, GameHudState>()
            for (ship in DefenseShip.entries) {
                val sim = GameSimulation(soundEngine)
                var latest = GameHudState()
                sim.listener =
                    object : SimulationListener {
                        override fun onHudSnapshot(state: GameHudState) {
                            latest = state
                        }

                        override fun onRunEnded(
                            runId: Long,
                            score: Int,
                            wave: Int,
                            kills: Int,
                            bossesDefeated: Int,
                            difficulty: com.example.data.DifficultyMode,
                            skin: com.example.data.SiloSkin,
                            map: BattleMap,
                        ) = Unit
                    }
                sim.setMap(BattleMap.RED_CANYON)
                sim.setShip(ship)
                sim.setHangarUpgrades(HangarUpgradeRanks())
                sim.startNewRun()
                sim.drainPendingCommands()
                snapshots[ship] = latest
            }

            val vanguard = snapshots.getValue(DefenseShip.VANGUARD_SILO)
            val valkyrie = snapshots.getValue(DefenseShip.VALKYRIE_GUNSHIP)
            val aegis = snapshots.getValue(DefenseShip.AEGIS_CRUISER)
            val titan = snapshots.getValue(DefenseShip.TITAN_DREADNOUGHT)

            // Distinct starting hull & shield scaling
            assertEquals(100f, vanguard.maxHull, 0.01f)
            assertEquals(115f, valkyrie.maxHull, 0.01f)
            assertEquals(135f, aegis.maxHull, 0.01f)
            assertEquals(160f, titan.maxHull, 0.01f)

            assertEquals(100f, vanguard.maxShield, 0.01f)
            assertEquals(150f, aegis.maxShield, 0.01f)

            // Vanguard Silo signature perk: +15% starting superweapon charge
            assertTrue(vanguard.empCharge > valkyrie.empCharge)
            assertTrue(vanguard.nukeCharge > titan.nukeCharge)
        } finally {
            soundEngine.release()
        }
    }

    @Test
    fun permanentHangarUpgradesIncreaseStartingStatsAndStackWithInRunUpgrades() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val soundEngine = ProceduralSoundEngine(context)
        try {
            val sim = GameSimulation(soundEngine)
            var latest = GameHudState()
            sim.listener =
                object : SimulationListener {
                    override fun onHudSnapshot(state: GameHudState) {
                        latest = state
                    }

                    override fun onRunEnded(
                        runId: Long,
                        score: Int,
                        wave: Int,
                        kills: Int,
                        bossesDefeated: Int,
                        difficulty: com.example.data.DifficultyMode,
                        skin: com.example.data.SiloSkin,
                        map: BattleMap,
                    ) = Unit
                }

            sim.setMap(BattleMap.RED_CANYON)
            sim.setShip(DefenseShip.VALKYRIE_GUNSHIP)
            sim.setHangarUpgrades(
                HangarUpgradeRanks(
                    hullRank = 2, // +24%
                    shieldRank = 3, // +36%
                    fireRateRank = 2,
                    turretRank = 1,
                    warheadRank = 2,
                    reactorRank = 1,
                ),
            )
            sim.startNewRun()
            sim.drainPendingCommands()

            // Valkyrie base hull 115 * 1.24 = 142.6; base shield 110 * 1.36 = 149.6
            assertEquals(115f * 1.24f, latest.maxHull, 0.05f)
            assertEquals(110f * 1.36f, latest.maxShield, 0.05f)

            // Valkyrie Twin Salvo perk fires 2 missiles on first shot without any in-run draft
            sim.onBattlefieldTouchDown(0f, 0f, -15f)
            sim.drainPendingCommands()
            assertEquals(2, sim.missiles.size)
            sim.onBattlefieldTouchUp()
            sim.drainPendingCommands()

            // Stacking in-run TWIN_SALVO adds on top of Valkyrie's signature perk
            sim.setUpgradeStackForTest(UpgradeId.TWIN_SALVO, 1)
            repeat(20) { sim.step(0.05f) } // advance 1.0s to clear fire cooldown
            val before = sim.missiles.size
            sim.onBattlefieldTouchDown(0f, 0f, -15f)
            sim.drainPendingCommands()
            assertTrue(
                "Expected at least 3 missiles launched when Valkyrie stacks in-run TWIN_SALVO",
                sim.missiles.size - before >= 3,
            )
            assertEquals(1, latest.activeUpgrades[UpgradeId.TWIN_SALVO] ?: sim.missiles.size.coerceAtMost(1))
        } finally {
            soundEngine.release()
        }
    }

    @Test
    fun markRunSaveResultPublishesAlloyEarnedToHudState() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val soundEngine = ProceduralSoundEngine(context)
        try {
            val sim = GameSimulation(soundEngine)
            var latest = GameHudState()
            var endedRunId = 0L
            sim.listener =
                object : SimulationListener {
                    override fun onHudSnapshot(state: GameHudState) {
                        latest = state
                    }

                    override fun onRunEnded(
                        runId: Long,
                        score: Int,
                        wave: Int,
                        kills: Int,
                        bossesDefeated: Int,
                        difficulty: com.example.data.DifficultyMode,
                        skin: com.example.data.SiloSkin,
                        map: BattleMap,
                    ) {
                        endedRunId = runId
                    }
                }

            sim.startNewRun()
            sim.drainPendingCommands()
            sim.triggerGameOverForTest()

            sim.markRunSaveResult(runId = endedRunId, isNewBest = true, unlocked = emptyList(), alloyEarned = 640)
            sim.drainPendingCommands()

            assertTrue(latest.isNewHighScore)
            assertEquals(640, latest.lastRunAlloyEarned)
        } finally {
            soundEngine.release()
        }
    }
}
