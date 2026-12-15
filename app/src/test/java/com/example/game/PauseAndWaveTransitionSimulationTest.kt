package com.example.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.data.BattleMap
import com.example.data.DifficultyMode
import com.example.data.SiloSkin
import com.example.data.SuperweaponType
import com.example.data.UpgradeId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PauseAndWaveTransitionSimulationTest {
    private lateinit var soundEngine: ProceduralSoundEngine
    private lateinit var simulation: GameSimulation
    private var latestHud: GameHudState = GameHudState()
    private var latestNukeFlashAlpha: Float = 0f
    private var hudEmitCount: Int = 0

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        soundEngine =
            ProceduralSoundEngine(context).apply {
                sfxEnabled = false
                hapticsEnabled = false
            }
        simulation = GameSimulation(soundEngine)
        simulation.listener =
            object : SimulationListener {
                override fun onHudSnapshot(state: GameHudState) {
                    latestHud = state
                    hudEmitCount++
                }

                override fun onNukeFlashAlpha(alpha: Float) {
                    latestNukeFlashAlpha = alpha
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
        simulation.startNewRun()
        simulation.drainPendingCommands()
        hudEmitCount = 0
    }

    @After
    fun tearDown() {
        simulation.listener = null
        soundEngine.release()
    }

    @Test
    fun pauseAndResumeFromUpgradeDraft_restoresUpgradeDraftAndSameChoices() {
        simulation.openUpgradeDraft()
        assertEquals(GamePhase.UPGRADE_DRAFT, simulation.phase)
        val initialChoices = latestHud.upgradeChoices
        assertEquals(3, initialChoices.size)

        // Pause via togglePause
        simulation.togglePause()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PAUSED, simulation.phase)
        assertEquals(GamePhase.PAUSED, latestHud.phase)

        // Calling pauseIfPlaying() while already paused must not overwrite pausedReturnPhase
        simulation.pauseIfPlaying()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PAUSED, simulation.phase)

        // Resume via togglePause restores UPGRADE_DRAFT and exact same 3 choices
        simulation.togglePause()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.UPGRADE_DRAFT, simulation.phase)
        assertEquals(GamePhase.UPGRADE_DRAFT, latestHud.phase)
        assertEquals(initialChoices, latestHud.upgradeChoices)

        // Calling pauseIfPlaying() during UPGRADE_DRAFT leaves draft intact
        simulation.pauseIfPlaying()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.UPGRADE_DRAFT, simulation.phase)
        assertEquals(initialChoices, latestHud.upgradeChoices)
    }

    @Test
    fun startNewRunAndReturnToTitle_resetPausedReturnPhaseToPlaying() {
        simulation.openUpgradeDraft()
        simulation.togglePause()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PAUSED, simulation.phase)

        // Starting a new run resets pausedReturnPhase so pausing/resuming goes back to PLAYING
        simulation.startNewRun()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PLAYING, simulation.phase)

        simulation.togglePause()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PAUSED, simulation.phase)

        simulation.togglePause()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PLAYING, simulation.phase)

        // Same after returnToTitle
        simulation.openUpgradeDraft()
        simulation.togglePause()
        simulation.drainPendingCommands()
        simulation.returnToTitle()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.TITLE, simulation.phase)
    }

    @Test
    fun stepInPausedAndUpgradeDraft_freezesTimersAndFadesNukeFlashWithinOneSecond() {
        simulation.setReducedMotion(false)
        assertTrue(simulation.triggerFlash(0.94f))
        simulation.triggerCameraShake(1.4f)
        simulation.setSlowMoTimerForTest(1.25f)
        simulation.setSiloRecoilForTest(0.9f)

        val worldTimeBefore = simulation.worldTime
        val slowMoBefore = simulation.getSlowMoTimerForTest()
        val shakeBefore = simulation.cameraShake
        val recoilBefore = simulation.siloRecoil

        // Pause active gameplay
        simulation.togglePause()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PAUSED, simulation.phase)
        hudEmitCount = 0

        // Advance 20 frames of 0.05s (1.0 second total)
        repeat(20) {
            simulation.step(0.05f)
        }

        // Combat timers & trauma must stay frozen
        assertEquals(worldTimeBefore, simulation.worldTime, 0.0001f)
        assertEquals(slowMoBefore, simulation.getSlowMoTimerForTest(), 0.0001f)
        assertEquals(shakeBefore, simulation.cameraShake, 0.0001f)
        assertEquals(recoilBefore, simulation.siloRecoil, 0.0001f)

        // Nuke flash must have faded cleanly to zero and emitted HUD updates while changing
        assertEquals(0f, simulation.nukeFlashAlpha, 0.0001f)
        assertEquals(0f, latestNukeFlashAlpha, 0.0001f)
        assertTrue("Expected HUD emissions while nukeFlashAlpha decayed", hudEmitCount > 0)

        // Idle paused frames after flash reaches zero should not spam emitHudNow()
        val emitsAfterZero = hudEmitCount
        repeat(5) { simulation.step(0.05f) }
        assertEquals(emitsAfterZero, hudEmitCount)

        // Same guarantees in UPGRADE_DRAFT
        simulation.togglePause()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PLAYING, simulation.phase)
        repeat(10) { simulation.step(0.05f) } // advance flashClockSec past 0.40s cooldown
        assertTrue(simulation.triggerFlash(0.94f))
        simulation.setSlowMoTimerForTest(0.8f)
        simulation.triggerCameraShake(1.1f)
        simulation.setSiloRecoilForTest(0.7f)

        val draftWorldTimeBefore = simulation.worldTime
        val draftShakeBefore = simulation.cameraShake
        val draftRecoilBefore = simulation.siloRecoil
        simulation.openUpgradeDraft()
        assertEquals(GamePhase.UPGRADE_DRAFT, simulation.phase)

        repeat(20) { simulation.step(0.05f) }

        assertEquals(draftWorldTimeBefore, simulation.worldTime, 0.0001f)
        assertEquals(0.8f, simulation.getSlowMoTimerForTest(), 0.0001f)
        assertEquals(draftShakeBefore, simulation.cameraShake, 0.0001f)
        assertEquals(draftRecoilBefore, simulation.siloRecoil, 0.0001f)
        assertEquals(0f, simulation.nukeFlashAlpha, 0.0001f)
        assertEquals(0f, latestNukeFlashAlpha, 0.0001f)
    }

    @Test
    fun openUpgradeDraft_refundsProportionalOrbitalLaserChargeAndResetsRemaining() {
        simulation.setOrbitalLaserStateForTest(
            active = true,
            remainingSeconds = 2.4f,
            currentLaserCharge = 0f,
        )

        simulation.openUpgradeDraft()

        assertEquals(GamePhase.UPGRADE_DRAFT, simulation.phase)
        assertFalse(simulation.orbitalLaserActive)
        assertEquals(0f, simulation.getOrbitalLaserRemainingForTest(), 0.0001f)
        val expectedCharge = 0.5f * SuperweaponType.ORBITAL_LASER.chargeRequired
        assertEquals(expectedCharge, simulation.getLaserChargeForTest(), 0.01f)
        assertEquals(0.5f, latestHud.laserCharge, 0.001f)
    }

    @Test
    fun openUpgradeDraftAndBeginWave_clearEnemyShotsAndMeteors_withoutClearingMissilesCratersOrUpgrades() {
        simulation.setUpgradeStackForTest(UpgradeId.TWIN_SALVO, 2)
        simulation.enemyShots.add(
            EnemyShot(
                x = 0f,
                y = 2f,
                z = -10f,
                targetX = 0f,
                targetY = 1f,
                targetZ = 14f,
                startX = 0f,
                startY = 2f,
                startZ = -10f,
                duration = 1.0f,
                damage = 12f,
                isLaserBolt = false,
            ),
        )
        simulation.meteors.add(
            MeteorStrike(
                id = 999,
                targetX = 0f,
                targetY = 0f,
                targetZ = 14f,
                startX = -5f,
                startY = 30f,
                startZ = -5f,
                duration = 2.0f,
            ),
        )
        simulation.setMeteorStormActiveForTest(true)
        simulation.missiles.add(
            MissileProjectile(
                id = 1000,
                kind = WarheadKind.STANDARD,
                startX = 0f,
                startY = 3f,
                startZ = 14f,
                targetX = 0f,
                targetY = 0f,
                targetZ = -10f,
                apexHeight = 12f,
                duration = 1.0f,
                damage = 50f,
                blastRadius = 4f,
            ),
        )
        simulation.craters.add(ScorchCrater(x = 1f, z = -5f, radius = 2.5f))

        simulation.openUpgradeDraft()

        assertTrue(simulation.enemyShots.isEmpty())
        assertTrue(simulation.meteors.isEmpty())
        assertFalse(latestHud.meteorStormActive)
        // Must NOT clear missiles, craters, or activeUpgrades
        assertEquals(1, simulation.missiles.size)
        assertEquals(1, simulation.craters.size)
        assertEquals(2, latestHud.activeUpgrades[UpgradeId.TWIN_SALVO])

        // Re-populate stray hazards before transitioning to next wave via skipUpgradeDraft -> beginWave
        simulation.enemyShots.add(
            EnemyShot(
                x = 1f,
                y = 2f,
                z = -8f,
                targetX = 0f,
                targetY = 1f,
                targetZ = 14f,
                startX = 1f,
                startY = 2f,
                startZ = -8f,
                duration = 1.0f,
                damage = 12f,
                isLaserBolt = true,
            ),
        )
        simulation.meteors.add(
            MeteorStrike(
                id = 1001,
                targetX = 0f,
                targetY = 0f,
                targetZ = 14f,
                startX = -4f,
                startY = 25f,
                startZ = -4f,
                duration = 2.0f,
            ),
        )
        simulation.setMeteorStormActiveForTest(true)

        simulation.skipUpgradeDraft()
        simulation.drainPendingCommands()

        assertEquals(GamePhase.PLAYING, simulation.phase)
        assertTrue(simulation.enemyShots.isEmpty())
        assertTrue(simulation.meteors.isEmpty())
        assertFalse(latestHud.meteorStormActive)
    }
}
