package com.example.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.data.BattleMap
import com.example.data.DifficultyMode
import com.example.data.SiloSkin
import com.example.data.SuperweaponType
import com.example.data.WarheadMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GameSimulationWave1AndInputBufferTest {
    private lateinit var soundEngine: ProceduralSoundEngine
    private lateinit var simulation: GameSimulation
    private val latestHud = AtomicReference<GameHudState?>(null)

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
                    latestHud.set(state)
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
    }

    @After
    fun tearDown() {
        simulation.listener = null
        soundEngine.release()
    }

    @Test
    fun salvosFiredInRunTracksWave1FiringAndResetsOnNewRun() {
        simulation.startNewRun()
        simulation.drainPendingCommands()
        assertEquals(0, latestHud.get()?.salvosFiredInRun)

        // First salvo
        simulation.onBattlefieldTouchDown(0f, 0f, -12f)
        simulation.onBattlefieldTouchUp()
        simulation.drainPendingCommands()
        simulation.emitHudNow()
        assertEquals(1, latestHud.get()?.salvosFiredInRun)

        // Advance past cooldown and fire second salvo
        repeat(15) { simulation.step(0.04f) }
        simulation.onBattlefieldTouchDown(2f, 0f, -14f)
        simulation.onBattlefieldTouchUp()
        simulation.drainPendingCommands()
        simulation.emitHudNow()
        assertEquals(2, latestHud.get()?.salvosFiredInRun)

        // Restart resets counter
        simulation.startNewRun()
        simulation.drainPendingCommands()
        assertEquals(0, latestHud.get()?.salvosFiredInRun)
    }

    @Test
    fun tapWithin180MsOfReloadCompletionBuffersAndFiresAutomatically() {
        // Use RED_CANYON (fireRateMultiplier = 1.0f) so Thermobaric cooldown is 0.44s
        simulation.setMap(BattleMap.RED_CANYON)
        simulation.startNewRun()
        simulation.drainPendingCommands()

        // Fire first salvo -> fireCooldown = 0.44s
        simulation.onBattlefieldTouchDown(0f, 0f, -12f)
        simulation.onBattlefieldTouchUp()
        simulation.drainPendingCommands()
        assertEquals(1, simulation.missiles.size)

        // Advance 0.30s -> remaining fireCooldown = 0.14s (within 0.18s buffer window)
        repeat(6) { simulation.step(0.05f) }
        assertEquals(1, simulation.missiles.size)

        // Quick tap at a new target and immediately lift finger
        simulation.onBattlefieldTouchDown(5.5f, 0f, -16.5f)
        simulation.onBattlefieldTouchUp()
        simulation.drainPendingCommands()

        // Should be buffered, not fired yet
        assertEquals(1, simulation.missiles.size)
        val bufferedSnapshot = latestHud.get()
        assertNotNull(bufferedSnapshot)
        assertTrue(bufferedSnapshot!!.bufferedFireActive)
        assertEquals(1, bufferedSnapshot.bufferedInputSeq)

        // Advance 0.16s so fireCooldown finishes -> buffered salvo fires automatically
        repeat(4) { simulation.step(0.04f) }
        assertEquals(2, simulation.missiles.size)
        val secondMissile = simulation.missiles[1]
        assertEquals(5.5f, secondMissile.targetX, 0.05f)
        assertEquals(-16.5f, secondMissile.targetZ, 0.05f)
        simulation.emitHudNow()
        assertFalse(latestHud.get()!!.bufferedFireActive)
    }

    @Test
    fun tapOutside180MsWindowIsNotBuffered() {
        simulation.setMap(BattleMap.RED_CANYON)
        simulation.startNewRun()
        simulation.drainPendingCommands()

        // Fire first salvo -> fireCooldown = 0.44s
        simulation.onBattlefieldTouchDown(0f, 0f, -12f)
        simulation.onBattlefieldTouchUp()
        simulation.drainPendingCommands()
        assertEquals(1, simulation.missiles.size)

        // Advance only 0.10s -> remaining fireCooldown = 0.34s (> 0.18s)
        repeat(2) { simulation.step(0.05f) }

        // Quick tap and release
        simulation.onBattlefieldTouchDown(4f, 0f, -15f)
        simulation.onBattlefieldTouchUp()
        simulation.drainPendingCommands()
        assertFalse(latestHud.get()!!.bufferedFireActive)

        // Advance past full cooldown -> no second salvo should fire
        repeat(10) { simulation.step(0.04f) }
        assertEquals(1, simulation.missiles.size)
    }

    @Test
    fun underchargedSuperweaponTapEmitsChargingNoticeWithPercentAndExpires() {
        simulation.startNewRun()
        simulation.drainPendingCommands()

        // Starting charges with default Vanguard Silo (+15% starting charge perk):
        // empCharge = 65/100 (65%), laserCharge = 56/140 (40%), nukeCharge = 58/220 (26%)
        simulation.activateSuperweapon(SuperweaponType.EMP_PULSE)
        simulation.drainPendingCommands()

        val empNotice = latestHud.get()?.chargingNotice
        assertNotNull(empNotice)
        assertEquals(SuperweaponType.EMP_PULSE, empNotice?.type)
        assertEquals(65, empNotice?.percent)

        simulation.activateSuperweapon(SuperweaponType.ORBITAL_LASER)
        simulation.drainPendingCommands()
        val beamNotice = latestHud.get()?.chargingNotice
        assertNotNull(beamNotice)
        assertEquals(SuperweaponType.ORBITAL_LASER, beamNotice?.type)
        assertEquals(40, beamNotice?.percent)

        // Advance past CHARGING_NOTICE_DURATION_SEC (2.0s)
        repeat(50) { simulation.step(0.045f) }
        simulation.emitHudNow()
        assertNull(latestHud.get()?.chargingNotice)
    }

    @Test
    fun trajectoryArcApexAndParabolaMatchLaunchedMissileCurve() {
        val sx = TerrainHeightfield.SILO_X
        val sy = 3.4f
        val sz = TerrainHeightfield.SILO_Z - 0.4f
        val tx = 4f
        val ty = 0.5f
        val tz = -14f

        val heApex = RayPickingMath.computeMissileApex(sx, sz, tx, tz, WarheadKind.STANDARD)
        val cryoApex = RayPickingMath.computeMissileApex(sx, sz, tx, tz, WarheadKind.CRYO)
        val railApex = RayPickingMath.computeMissileApex(sx, sz, tx, tz, WarheadKind.RAIL)

        assertEquals(heApex, cryoApex, 0.0001f)
        assertTrue("Rail-Lance trajectory should be flatter than HE/Cryo", railApex < heApex)

        // Verify launched missile uses exact same apex
        simulation.startNewRun()
        simulation.drainPendingCommands()
        simulation.enemies.clear()
        simulation.fuelDepots.clear()
        simulation.selectWarheadMode(WarheadMode.RAIL_LANCE)
        simulation.onBattlefieldTouchDown(tx, ty, tz)
        simulation.onBattlefieldTouchUp()
        simulation.drainPendingCommands()

        assertEquals(1, simulation.missiles.size)
        assertEquals(railApex, simulation.missiles[0].apexHeight, 0.001f)

        // Verify parabola endpoints and midpoint elevation
        val pt = FloatArray(3)
        RayPickingMath.sampleParabolaPoint(sx, sy, sz, tx, ty, tz, heApex, 0f, pt)
        assertEquals(sx, pt[0], 0.0001f)
        assertEquals(sy, pt[1], 0.0001f)
        assertEquals(sz, pt[2], 0.0001f)

        RayPickingMath.sampleParabolaPoint(sx, sy, sz, tx, ty, tz, heApex, 1f, pt)
        assertEquals(tx, pt[0], 0.0001f)
        assertEquals(ty, pt[1], 0.0001f)
        assertEquals(tz, pt[2], 0.0001f)

        RayPickingMath.sampleParabolaPoint(sx, sy, sz, tx, ty, tz, heApex, 0.5f, pt)
        assertEquals((sy + ty) * 0.5f + heApex, pt[1], 0.0001f)
    }
}
