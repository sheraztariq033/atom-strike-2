package com.example.game

import androidx.annotation.VisibleForTesting
import com.example.audio.HapticEvent
import com.example.audio.ProceduralSoundEngine
import com.example.audio.SoundEffect
import com.example.data.BattleMap
import com.example.data.DailyOperationConfig
import com.example.data.DefenseShip
import com.example.data.DifficultyMode
import com.example.data.EliteTrait
import com.example.data.EnemyArchetype
import com.example.data.HangarUpgradeRanks
import com.example.data.MilestoneBadge
import com.example.data.OverclockCatalog
import com.example.data.RunCheckpoint
import com.example.data.SiloSkin
import com.example.data.SuperweaponType
import com.example.data.UpgradeCatalog
import com.example.data.UpgradeDefinition
import com.example.data.UpgradeId
import com.example.data.WarheadMode
import com.example.data.WaveMutator
import com.example.data.WeatherPhase
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

interface SimulationListener {
    fun onHudSnapshot(state: GameHudState)

    fun onProjectedOverlaySnapshot(state: ProjectedOverlayState) {}

    fun onNukeFlashAlpha(alpha: Float) {}

    fun onRunEnded(
        runId: Long,
        score: Int,
        wave: Int,
        kills: Int,
        bossesDefeated: Int,
        difficulty: DifficultyMode,
        skin: SiloSkin,
        map: BattleMap,
    )

    fun onCheckpointReady(checkpoint: RunCheckpoint) {}

    fun onOnboardingCompleted() {}
}

class GameSimulation(
    private val soundEngine: ProceduralSoundEngine,
) {
    sealed interface SimulationCommand {
        data class SetSkin(
            val skin: SiloSkin,
        ) : SimulationCommand

        data class SetShip(
            val ship: DefenseShip,
        ) : SimulationCommand

        data class SetHangarUpgrades(
            val upgrades: HangarUpgradeRanks,
        ) : SimulationCommand

        data class SetMap(
            val map: BattleMap,
        ) : SimulationCommand

        data class SelectMap(
            val map: BattleMap,
        ) : SimulationCommand

        data object RerollDistrict : SimulationCommand

        data class SetDistrictSeed(
            val seed: Long,
        ) : SimulationCommand

        data class SetAutoRandomizeDistrict(
            val enabled: Boolean,
        ) : SimulationCommand

        data class SetDifficulty(
            val mode: DifficultyMode,
        ) : SimulationCommand

        data class SetTutorialCompleted(
            val completed: Boolean,
        ) : SimulationCommand

        data object SkipOnboarding : SimulationCommand

        data class SelectWarheadMode(
            val mode: WarheadMode,
        ) : SimulationCommand

        data class MarkRunSaveResult(
            val runId: Long,
            val isNewBest: Boolean,
            val unlocked: List<SiloSkin>,
            val alloyEarned: Int = 0,
            val completedContractTitles: List<String> = emptyList(),
            val streakAdvancedToDay: Int? = null,
            val dailyOpBonusCredits: Int = 0,
            val unlockedBadges: List<MilestoneBadge> = emptyList(),
        ) : SimulationCommand

        data object ReturnToTitle : SimulationCommand

        data class StartNewRun(
            val forceOnboarding: Boolean = false,
        ) : SimulationCommand

        data class StartDailyOperation(
            val config: DailyOperationConfig,
        ) : SimulationCommand

        data class RestoreCheckpoint(
            val checkpoint: RunCheckpoint,
        ) : SimulationCommand

        data object RequestCheckpoint : SimulationCommand

        data object TogglePause : SimulationCommand

        data object PauseIfPlaying : SimulationCommand

        data class SetReducedMotion(
            val enabled: Boolean,
            val clearedFlash: Boolean,
        ) : SimulationCommand

        data class SelectUpgrade(
            val upgrade: UpgradeDefinition,
        ) : SimulationCommand

        data object RerollUpgradeDraft : SimulationCommand

        data object GrantBonusDraftReroll : SimulationCommand

        data object SkipUpgradeDraft : SimulationCommand

        data object ReviveSecondWind : SimulationCommand

        data class ActivateSuperweapon(
            val type: SuperweaponType,
        ) : SimulationCommand

        data class TouchDown(
            val worldX: Float,
            val worldY: Float,
            val worldZ: Float,
        ) : SimulationCommand

        data class TouchMove(
            val worldX: Float,
            val worldY: Float,
            val worldZ: Float,
        ) : SimulationCommand

        data class RayDown(
            val ox: Float,
            val oy: Float,
            val oz: Float,
            val dx: Float,
            val dy: Float,
            val dz: Float,
        ) : SimulationCommand

        data class RayMove(
            val ox: Float,
            val oy: Float,
            val oz: Float,
            val dx: Float,
            val dy: Float,
            val dz: Float,
        ) : SimulationCommand

        data class SecondaryTapRay(
            val ox: Float,
            val oy: Float,
            val oz: Float,
            val dx: Float,
            val dy: Float,
            val dz: Float,
        ) : SimulationCommand

        data class ScreenTouchDown(
            val screenX: Float,
            val screenY: Float,
        ) : SimulationCommand

        data class ScreenTouchMove(
            val screenX: Float,
            val screenY: Float,
        ) : SimulationCommand

        data class ScreenSecondaryTap(
            val screenX: Float,
            val screenY: Float,
        ) : SimulationCommand

        data object TouchUp : SimulationCommand

        data class SetReticleFocusActive(
            val active: Boolean,
        ) : SimulationCommand

        data class MoveReticle(
            val dx: Float,
            val dz: Float,
        ) : SimulationCommand

        data class CycleReticleTarget(
            val direction: Int,
            val wrap: Boolean,
        ) : SimulationCommand

        data object FireAtReticle : SimulationCommand

        data object RedirectOrbitalBeamToReticle : SimulationCommand

        data object ToggleOrbitalLaserAutoSweep : SimulationCommand
    }

    private val commandQueue = ConcurrentLinkedQueue<SimulationCommand>()
    private val lock = Any()
    private var secondWindUsedThisRun: Boolean = false
    private var currentRunId: String = "run_0"
    private var runSequence: Int = 0

    @Volatile
    var listener: SimulationListener? = null

    /** Provided by AtomStrikeRenderer to project 3D world coords into normalized [0..1] screen coords. */
    @Volatile
    var screenProjector: ((Float, Float, Float, FloatArray) -> Boolean)? = null

    /** Provided by AtomStrikeRenderer to raycast screen (x, y) coords onto 3D terrain on the GL thread. */
    @Volatile
    var screenRaycaster: ((Float, Float, FloatArray) -> Boolean)? = null

    /** Provided by AtomStrikeRenderer to unproject screen (x, y) coords into a 3D world ray on the GL thread. */
    @Volatile
    var screenRayUnprojector: ((Float, Float, FloatArray) -> Boolean)? = null

    @Volatile
    var phase: GamePhase = GamePhase.TITLE
        private set
    private var pausedReturnPhase: GamePhase = GamePhase.PLAYING

    var selectedSkin: SiloSkin = SiloSkin.DESERT_VANGUARD
        private set
    var selectedShip: DefenseShip = DefenseShip.VANGUARD_SILO
        private set
    var hangarUpgrades: HangarUpgradeRanks = HangarUpgradeRanks()
        private set
    var selectedMap: BattleMap = BattleMap.NEW_YORK
        private set
    var activeSeed: Long = TerrainHeightfield.DEFAULT_SEED
        private set
    var autoRandomizeDistrict: Boolean = true
        private set
    var difficulty: DifficultyMode = DifficultyMode.STANDARD
        private set
    var warheadMode: WarheadMode = WarheadMode.THERMOBARIC
        private set

    @Volatile
    var activeDailyOperation: DailyOperationConfig? = null
        private set
    private var runRandom: Random = Random.Default

    // World time, cinematic slow-mo & camera trauma
    @Volatile
    var reducedFlashAndShake: Boolean = false

    @Volatile
    var reducedMotionEnabled: Boolean = false
        private set
    var worldTime: Float = 0f
        private set

    @Volatile
    var cameraShake: Float = 0f
        internal set

    @Volatile
    var nukeFlashAlpha: Float = 0f
        private set
    var siloRecoil: Float = 0f
        private set
    private var slowMoTimer: Float = 0f
    private var flashClockSec: Float = 0f
    private var lastFlashTimeSec: Float = Float.NEGATIVE_INFINITY
    private val recentFlashTimes = ArrayDeque<Float>()

    companion object {
        internal const val MIN_FLASH_COOLDOWN_SEC = 0.40f
        internal const val MAX_FLASHES_PER_SECOND = 2
        internal const val DEFAULT_MAX_FLASH_ALPHA = 0.45f
        internal const val ORBITAL_LASER_VOLUME = 0.8f
        internal const val FIRE_INPUT_BUFFER_SEC = 0.18f
        internal const val CHARGING_NOTICE_DURATION_SEC = 2.0f
        internal const val OVERDRIVE_COMBO_STEP = 8
        internal const val OVERDRIVE_FIRE_RATE_MULT = 2.0f
        internal const val RAIL_CRIT_MULT = 1.25f
        private const val OVERDRIVE_CALLOUT = "OVERDRIVE FEVER! 2x FIRE RATE & SCORE"
        internal const val MAX_WAVE_SPAWN_CAP = 48
        internal const val MAX_CONCURRENT_ENEMIES = 32
        internal const val MAX_WAVE_SPEED_BONUS = 0.35f
        internal const val MAX_WAVE_CADENCE_BONUS = 0.30f

        internal fun waveSpeedMultiplier(waveNum: Int): Float =
            1f + ((waveNum - 5).coerceAtLeast(0) * 0.025f).coerceAtMost(MAX_WAVE_SPEED_BONUS)

        internal fun waveAttackCadenceMultiplier(waveNum: Int): Float =
            1f + ((waveNum - 5).coerceAtLeast(0) * 0.02f).coerceAtMost(MAX_WAVE_CADENCE_BONUS)

        internal fun waveDamageMultiplier(waveNum: Int): Float = 1f + ((waveNum - 1).coerceAtLeast(0) / 5) * 0.05f
    }

    fun setReducedMotion(enabled: Boolean) {
        reducedMotionEnabled = enabled
        var clearedFlash = false
        if (enabled) {
            cameraShake = 0f
            if (nukeFlashAlpha > 0f) {
                nukeFlashAlpha = 0f
                clearedFlash = true
            }
        }
        if (clearedFlash) {
            listener?.onNukeFlashAlpha(0f)
        }
        commandQueue.offer(SimulationCommand.SetReducedMotion(enabled, clearedFlash))
    }

    internal fun triggerCameraShake(amount: Float) {
        if (reducedMotionEnabled) {
            cameraShake = 0f
            return
        }
        cameraShake = maxOf(cameraShake, amount)
    }

    /**
     * Triggers a screen flash while respecting reduced-motion mode and WCAG 2.3.1 (G19):
     * suppresses flashes completely when reduced motion is active, and in default mode enforces
     * a minimum cooldown and strictly fewer than 3 flashes in any 1-second window.
     */
    internal fun triggerFlash(requestedAlpha: Float): Boolean {
        if (reducedMotionEnabled) {
            nukeFlashAlpha = 0f
            return false
        }
        while (recentFlashTimes.isNotEmpty() && flashClockSec - recentFlashTimes.first() >= 1.0f) {
            recentFlashTimes.removeFirst()
        }
        if (recentFlashTimes.size >= MAX_FLASHES_PER_SECOND) {
            return false
        }
        if (lastFlashTimeSec.isFinite() && (flashClockSec - lastFlashTimeSec) < MIN_FLASH_COOLDOWN_SEC) {
            return false
        }
        recentFlashTimes.addLast(flashClockSec)
        lastFlashTimeSec = flashClockSec
        nukeFlashAlpha = maxOf(nukeFlashAlpha, requestedAlpha.coerceAtMost(DEFAULT_MAX_FLASH_ALPHA))
        return true
    }

    val shieldFraction: Float
        get() = (shield / maxShield.coerceAtLeast(1f)).coerceIn(0f, 1f)

    // Flank CIWS auto-turret yaw angles
    var leftTurretYaw: Float = 0f
        private set
    var rightTurretYaw: Float = 0f
        private set

    // Live finger aim preview state (read by renderer)
    var pointerActive: Boolean = false
        private set
    var pointerTargetX: Float = 0f
        private set
    var pointerTargetY: Float = 0f
        private set
    var pointerTargetZ: Float = -12f
        private set
    private var pointerLockedAerial: Boolean = false
    private var hasPointerRay: Boolean = false
    private var pointerRayOx: Float = 0f
    private var pointerRayOy: Float = 0f
    private var pointerRayOz: Float = 0f
    private var pointerRayDx: Float = 0f
    private var pointerRayDy: Float = 0f
    private var pointerRayDz: Float = -1f

    // Pre-allocated scratch buffers for zero-allocation ray picking under lock
    private val scratchRayMetrics = FloatArray(3)
    private val scratchRayTarget = FloatArray(3)
    private val scratchTerrainHit = FloatArray(3)

    // Assistive keyboard/D-pad/TalkBack tactical reticle & target-lock state
    var reticleActive: Boolean = false
        private set
    var reticleX: Float = 0f
        private set
    var reticleY: Float = 0f
        private set
    var reticleZ: Float = -12f
        private set
    var lockedTargetId: Int? = null
        private set
    var lockedTargetLabel: String? = null
        private set

    @Volatile
    private var lockedTargetIndex: Int = -1

    @Volatile
    private var availableTargetCount: Int = 0

    private data class LockableTarget(
        val id: Int,
        val label: String,
        val x: Float,
        val y: Float,
        val z: Float,
    )

    val currentPreviewRadius: Float
        get() = 4.6f * (1f + stacks(UpgradeId.THERMOBARIC_BLAST) * 0.25f) * warheadMode.radiusMult * selectedMap.blastRadiusMultiplier

    // Static scenic terrain dressing (boulders + outpost radar towers), refreshed on map switch
    var canyonProps: List<CanyonProp> = buildCanyonProps()
        private set

    // Active world entities (owned exclusively by the GL thread)
    val enemies = mutableListOf<EnemyUnit>()
    val missiles = mutableListOf<MissileProjectile>()
    val enemyShots = mutableListOf<EnemyShot>()
    val supplyPods = mutableListOf<SupplyPod>()
    val fuelDepots = mutableListOf<FuelDepot>()
    val meteors = mutableListOf<MeteorStrike>()
    val explosions = mutableListOf<ExplosionVfx>()
    val shockwaves = mutableListOf<ShockwaveRing>()
    val particles = mutableListOf<DebrisParticle>()
    val tracers = mutableListOf<BeamTracer>()
    val craters = mutableListOf<ScorchCrater>()
    val shieldRipples = mutableListOf<ShieldRipple>()
    val reticles = mutableListOf<TargetReticle>()
    private val floatingTexts = mutableListOf<FloatingTextEvent>()

    // GPU-instanced weather particle system (up to 320 biome/weather-driven particles)
    val weatherParticles = WeatherParticleSystem()

    // Atmosphere & weather
    var weatherPhase: WeatherPhase = WeatherPhase.CANYON_NOON
        private set
    val atmosphere = AtmosphereParams()
    private val targetAtmosphere = AtmosphereParams()

    // Orbital laser live state
    @Volatile
    var orbitalLaserActive: Boolean = false
        private set
    var orbitalLaserX: Float = 0f
        private set
    var orbitalLaserZ: Float = -12f
        private set
    var orbitalLaserTargetX: Float = 0f
        private set
    var orbitalLaserTargetZ: Float = -12f
        private set
    var orbitalLaserAutoSweep: Boolean = false
        private set
    private var orbitalLaserRemaining: Float = 0f
    private var orbitalDamageTick: Float = 0f

    // Player stats & wave state
    private var activeRunId: Long = 0L
    private var wave: Int = 1
    private var score: Int = 0
    private var kills: Int = 0
    private var bossesDefeated: Int = 0
    private var runRecorded: Boolean = false
    private var combo: Int = 0
    private var nextOverdriveCombo: Int = OVERDRIVE_COMBO_STEP
    private var peakCombo: Int = 0
    private var comboTimer: Float = 0f
    var overdriveTimer: Float = 0f
        private set
    private val overdriveDuration = 7.5f

    private var hull: Float = 100f
    private var maxHull: Float = 100f
    private var shield: Float = 100f
    private var maxShield: Float = 100f
    private var shieldRegenDelay: Float = 0f

    // Ordnance & upgrade stacks
    private val upgradeStacks = mutableMapOf<UpgradeId, Int>()
    private var activeUpgradesSnapshot: Map<UpgradeId, Int> = emptyMap()
    private var currentUpgradeChoices: List<UpgradeDefinition> = emptyList()
    private var draftRerollsRemaining: Int = 0
    private var fireCooldown: Float = 0f
    private var turretCooldownLeft: Float = 0.25f
    private var turretCooldownRight: Float = 0.5f
    private var salvosFiredInRun: Int = 0
    private var hasBufferedFire: Boolean = false
    private var bufferedFireTimer: Float = 0f
    private var bufferedFireX: Float = 0f
    private var bufferedFireY: Float = 0f
    private var bufferedFireZ: Float = 0f
    private var bufferedFireSkipLegacyAssist: Boolean = false
    private var bufferedFireIsAerialLock: Boolean = false
    private var bufferedInputSeq: Int = 0

    // Superweapon charges
    private var empCharge: Float = 45f
    private var laserCharge: Float = 35f
    private var nukeCharge: Float = 20f

    private data class SpawnEntry(
        val archetype: EnemyArchetype,
        val eliteTrait: EliteTrait? = null,
    )

    // Spawner & wave mutator bookkeeping
    private var nextEntityId: Int = 1
    private val pendingSpawns = ArrayDeque<SpawnEntry>()
    private val pendingVolatileBlasts = ArrayDeque<FloatArray>()
    private var runMutatorSeed: Int = 0
    private var activeWaveMutators: List<WaveMutator> = emptyList()
    private var spawnTimer: Float = 0f
    private var supplyPodTimer: Float = 9f
    private var meteorStormActive: Boolean = false
    private var meteorStormTimer: Float = 0f
    private var meteorDropTimer: Float = 0f
    private var waveBannerText: String? = null
    private var waveBannerTimer: Float = 0f
    private var calloutBanner: String? = null
    private var calloutTimer: Float = 0f
    private var chargingNotice: SuperweaponChargingNotice? = null
    private var chargingNoticeTimer: Float = 0f
    private var attractDemoTimer: Float = 1.6f

    // Debrief extras
    private var isNewHighScore: Boolean = false
    private var newlyUnlockedSkins: List<SiloSkin> = emptyList()
    private var lastRunAlloyEarned: Int = 0
    private var newlyCompletedContractTitles: List<String> = emptyList()
    private var streakAdvancedToDay: Int? = null
    private var dailyOpBonusCredits: Int = 0
    private var newlyUnlockedBadges: List<MilestoneBadge> = emptyList()
    private var defeatSource: DefeatSource? = null

    // Interactive Wave 1 guided onboarding state machine
    var tutorialCompleted: Boolean = false
        private set
    var onboardingStep: OnboardingStep? = null
        private set
    private var onboardingDragSalvosFired: Int = 0
    private var pointerDraggedDuringTouch: Boolean = false
    private var pointerDownX: Float = 0f
    private var pointerDownZ: Float = 0f

    private var hudEmitAccumulator: Float = 0f
    private val scratchProj = FloatArray(2)
    private val scratchRayHit = FloatArray(3)
    private val scratchScreenRay = FloatArray(6)

    init {
        applyWeatherTarget(WeatherPhase.CANYON_NOON, instant = true)
    }

    private fun buildCanyonProps(): List<CanyonProp> {
        if (selectedMap.isCity) {
            return CityLayoutGenerator.generate(selectedMap, activeSeed) { x, z ->
                TerrainHeightfield.getHeight(x, z, selectedMap, activeSeed)
            }
        }

        val list = mutableListOf<CanyonProp>()

        fun addProp(
            x: Float,
            z: Float,
            sx: Float,
            sy: Float,
            sz: Float,
            yaw: Float,
            kind: PropKind,
            variant: Int = 0,
        ) {
            list.add(CanyonProp(x, TerrainHeightfield.getHeight(x, z, selectedMap, activeSeed), z, sx, sy, sz, yaw, kind, variant))
        }

        when (selectedMap) {
            BattleMap.GLACIER_OUTPOST -> {
                addProp(-14.8f, 9.5f, 1.15f, 1.35f, 1.15f, 22f, PropKind.RADAR_TOWER)
                addProp(14.5f, 5.2f, 1.0f, 1.2f, 1.0f, -35f, PropKind.RADAR_TOWER)
                val crystals =
                    arrayOf(
                        floatArrayOf(15.5f, -5.5f, 2.2f, 5.8f, 2.2f, 18f),
                        floatArrayOf(17.8f, -15.5f, 2.8f, 7.6f, 2.6f, 64f),
                        floatArrayOf(14.2f, -25.0f, 2.1f, 5.2f, 2.1f, 112f),
                        floatArrayOf(-17.8f, -6.5f, 2.6f, 6.8f, 2.4f, 45f),
                        floatArrayOf(-19.5f, -19.5f, 3.1f, 8.4f, 2.9f, 140f),
                        floatArrayOf(-14.8f, -29.0f, 2.2f, 5.6f, 2.2f, 82f),
                        floatArrayOf(11.6f, -6.2f, 1.5f, 3.8f, 1.5f, 32f),
                        floatArrayOf(-12.6f, -14.8f, 1.4f, 3.5f, 1.4f, 95f),
                        floatArrayOf(7.2f, -34.0f, 2.5f, 6.4f, 2.3f, 15f),
                        floatArrayOf(-7.8f, -35.5f, 2.7f, 6.9f, 2.5f, 128f),
                    )
                for (c in crystals) addProp(c[0], c[1], c[2], c[3], c[4], c[5], PropKind.CRYSTAL_SPIRE)
            }

            BattleMap.OBSIDIAN_CALDERA -> {
                addProp(-14.8f, 9.5f, 1.15f, 1.35f, 1.15f, 22f, PropKind.RADAR_TOWER)
                addProp(14.5f, 5.2f, 1.0f, 1.2f, 1.0f, -35f, PropKind.RADAR_TOWER)
                val vents =
                    arrayOf(
                        floatArrayOf(15.5f, -5.8f, 2.6f, 3.4f, 2.6f, 18f),
                        floatArrayOf(17.5f, -17.5f, 3.2f, 4.6f, 3.2f, 64f),
                        floatArrayOf(-17.6f, -7.2f, 2.8f, 3.8f, 2.8f, 45f),
                        floatArrayOf(-18.8f, -21.0f, 3.4f, 5.0f, 3.4f, 140f),
                        floatArrayOf(8.2f, -33.5f, 2.9f, 4.2f, 2.9f, 15f),
                        floatArrayOf(-8.5f, -35.0f, 3.0f, 4.4f, 3.0f, 128f),
                    )
                for (v in vents) addProp(v[0], v[1], v[2], v[3], v[4], v[5], PropKind.LAVA_VENT)
                val rocks =
                    arrayOf(
                        floatArrayOf(13.8f, -24.5f, 2.5f, 1.8f, 2.2f, 112f),
                        floatArrayOf(-14.5f, -29.0f, 2.4f, 1.7f, 2.3f, 82f),
                        floatArrayOf(11.4f, -6.2f, 1.8f, 1.35f, 1.7f, 32f),
                        floatArrayOf(-12.6f, -14.8f, 1.7f, 1.25f, 1.6f, 95f),
                    )
                for (r in rocks) addProp(r[0], r[1], r[2], r[3], r[4], r[5], PropKind.BOULDER)
            }

            BattleMap.EMERALD_WASTELAND -> {
                addProp(-14.8f, 9.5f, 1.15f, 1.35f, 1.15f, 22f, PropKind.RADAR_TOWER)
                addProp(14.5f, 5.2f, 1.0f, 1.2f, 1.0f, -35f, PropKind.RADAR_TOWER)
                val ruins =
                    arrayOf(
                        floatArrayOf(15.6f, -5.5f, 2.2f, 5.8f, 2.2f, 12f),
                        floatArrayOf(17.5f, -16.0f, 2.6f, 7.2f, 2.6f, -15f),
                        floatArrayOf(-17.5f, -6.5f, 2.4f, 6.4f, 2.4f, 24f),
                        floatArrayOf(-19.0f, -19.5f, 2.8f, 7.8f, 2.8f, -20f),
                        floatArrayOf(13.6f, -26.5f, 2.2f, 5.4f, 2.2f, 35f),
                        floatArrayOf(-14.2f, -29.5f, 2.3f, 5.9f, 2.3f, -28f),
                        floatArrayOf(7.4f, -34.0f, 2.5f, 6.8f, 2.5f, 8f),
                    )
                for (r in ruins) addProp(r[0], r[1], r[2], r[3], r[4], r[5], PropKind.ANCIENT_RUIN)
                val rocks =
                    arrayOf(
                        floatArrayOf(11.4f, -6.2f, 1.8f, 1.25f, 1.7f, 32f),
                        floatArrayOf(-12.6f, -14.8f, 1.6f, 1.15f, 1.5f, 95f),
                        floatArrayOf(-7.5f, -35.0f, 2.9f, 2.1f, 2.6f, 128f),
                    )
                for (r in rocks) addProp(r[0], r[1], r[2], r[3], r[4], r[5], PropKind.BOULDER)
            }

            BattleMap.RED_CANYON -> {
                addProp(-14.8f, 9.5f, 1.15f, 1.35f, 1.15f, 22f, PropKind.RADAR_TOWER)
                addProp(14.5f, 5.2f, 1.0f, 1.2f, 1.0f, -35f, PropKind.RADAR_TOWER)
                val boulderCoords =
                    arrayOf(
                        floatArrayOf(15.5f, -5.5f, 2.8f, 1.9f, 2.4f, 18f),
                        floatArrayOf(17.2f, -15.0f, 3.4f, 2.6f, 3.1f, 64f),
                        floatArrayOf(13.8f, -24.5f, 2.5f, 1.6f, 2.2f, 112f),
                        floatArrayOf(-17.8f, -6.5f, 3.1f, 2.1f, 2.7f, 45f),
                        floatArrayOf(-19.2f, -19.5f, 3.8f, 2.9f, 3.2f, 140f),
                        floatArrayOf(-14.5f, -29.0f, 2.4f, 1.7f, 2.3f, 82f),
                        floatArrayOf(11.4f, -6.2f, 1.8f, 1.25f, 1.7f, 32f),
                        floatArrayOf(-12.6f, -14.8f, 1.6f, 1.15f, 1.5f, 95f),
                        floatArrayOf(6.8f, -33.5f, 2.6f, 1.9f, 2.1f, 15f),
                        floatArrayOf(-7.5f, -35.0f, 2.9f, 2.1f, 2.6f, 128f),
                        floatArrayOf(19.5f, 3.2f, 3.2f, 2.2f, 2.9f, 55f),
                        floatArrayOf(-18.5f, 12.0f, 2.6f, 1.8f, 2.4f, 70f),
                    )
                for (b in boulderCoords) addProp(b[0], b[1], b[2], b[3], b[4], b[5], PropKind.BOULDER)
            }

            else -> {
                Unit
            }
        }
        return list
    }

    private fun nextDistinctSeed(current: Long): Long {
        var candidate = Random.nextLong(1L, 0x1000000L)
        if (candidate == (current and 0xFFFFFFL)) {
            candidate = ((candidate + 0x5A3C7L) and 0xFFFFFFL).coerceAtLeast(1L)
        }
        return candidate
    }

    fun setSkin(skin: SiloSkin) {
        commandQueue.offer(SimulationCommand.SetSkin(skin))
    }

    fun setShip(ship: DefenseShip) {
        commandQueue.offer(SimulationCommand.SetShip(ship))
    }

    fun setHangarUpgrades(upgrades: HangarUpgradeRanks) {
        commandQueue.offer(SimulationCommand.SetHangarUpgrades(upgrades))
    }

    fun setMap(map: BattleMap) {
        commandQueue.offer(SimulationCommand.SetMap(map))
    }

    fun selectMap(map: BattleMap) {
        commandQueue.offer(SimulationCommand.SelectMap(map))
    }

    fun rerollDistrict() {
        commandQueue.offer(SimulationCommand.RerollDistrict)
    }

    fun setDistrictSeed(seed: Long) {
        commandQueue.offer(SimulationCommand.SetDistrictSeed(seed))
    }

    fun setAutoRandomizeDistrict(enabled: Boolean) {
        commandQueue.offer(SimulationCommand.SetAutoRandomizeDistrict(enabled))
    }

    fun setDifficulty(mode: DifficultyMode) {
        commandQueue.offer(SimulationCommand.SetDifficulty(mode))
    }

    fun setTutorialCompleted(completed: Boolean) {
        commandQueue.offer(SimulationCommand.SetTutorialCompleted(completed))
    }

    fun skipOnboarding() {
        commandQueue.offer(SimulationCommand.SkipOnboarding)
    }

    fun selectWarheadMode(mode: WarheadMode) {
        commandQueue.offer(SimulationCommand.SelectWarheadMode(mode))
    }

    fun markRunSaveResult(
        runId: Long,
        isNewBest: Boolean,
        unlocked: List<SiloSkin>,
        alloyEarned: Int = 0,
        completedContractTitles: List<String> = emptyList(),
        streakAdvancedToDay: Int? = null,
        dailyOpBonusCredits: Int = 0,
        unlockedBadges: List<MilestoneBadge> = emptyList(),
    ) {
        commandQueue.offer(
            SimulationCommand.MarkRunSaveResult(
                runId = runId,
                isNewBest = isNewBest,
                unlocked = unlocked.toList(),
                alloyEarned = alloyEarned,
                completedContractTitles = completedContractTitles.toList(),
                streakAdvancedToDay = streakAdvancedToDay,
                dailyOpBonusCredits = dailyOpBonusCredits,
                unlockedBadges = unlockedBadges.toList(),
            ),
        )
    }

    fun returnToTitle() {
        commandQueue.offer(SimulationCommand.ReturnToTitle)
    }

    fun startNewRun(forceOnboarding: Boolean = false) {
        commandQueue.offer(SimulationCommand.StartNewRun(forceOnboarding))
    }

    fun restoreCheckpoint(checkpoint: RunCheckpoint) {
        commandQueue.offer(SimulationCommand.RestoreCheckpoint(checkpoint))
    }

    fun requestCheckpoint() {
        commandQueue.offer(SimulationCommand.RequestCheckpoint)
    }

    fun startDailyOperation(config: DailyOperationConfig) {
        commandQueue.offer(SimulationCommand.StartDailyOperation(config))
    }

    fun togglePause() {
        commandQueue.offer(SimulationCommand.TogglePause)
    }

    fun pauseIfPlaying() {
        commandQueue.offer(SimulationCommand.PauseIfPlaying)
    }

    fun selectUpgrade(upgrade: UpgradeDefinition) {
        commandQueue.offer(SimulationCommand.SelectUpgrade(upgrade))
    }

    fun rerollUpgradeDraft() {
        commandQueue.offer(SimulationCommand.RerollUpgradeDraft)
    }

    fun grantBonusDraftReroll() {
        commandQueue.offer(SimulationCommand.GrantBonusDraftReroll)
    }

    fun skipUpgradeDraft() {
        commandQueue.offer(SimulationCommand.SkipUpgradeDraft)
    }

    fun reviveSecondWind() {
        commandQueue.offer(SimulationCommand.ReviveSecondWind)
    }

    fun activateSuperweapon(type: SuperweaponType) {
        commandQueue.offer(SimulationCommand.ActivateSuperweapon(type))
    }

    fun onBattlefieldRayDown(
        ox: Float,
        oy: Float,
        oz: Float,
        dx: Float,
        dy: Float,
        dz: Float,
    ) {
        commandQueue.offer(SimulationCommand.RayDown(ox, oy, oz, dx, dy, dz))
    }

    fun onBattlefieldRayMove(
        ox: Float,
        oy: Float,
        oz: Float,
        dx: Float,
        dy: Float,
        dz: Float,
    ) {
        commandQueue.offer(SimulationCommand.RayMove(ox, oy, oz, dx, dy, dz))
    }

    fun onBattlefieldSecondaryTapRay(
        ox: Float,
        oy: Float,
        oz: Float,
        dx: Float,
        dy: Float,
        dz: Float,
    ) {
        commandQueue.offer(SimulationCommand.SecondaryTapRay(ox, oy, oz, dx, dy, dz))
    }

    fun onBattlefieldTouchDown(
        worldX: Float,
        worldY: Float,
        worldZ: Float,
    ) {
        commandQueue.offer(SimulationCommand.TouchDown(worldX, worldY, worldZ))
    }

    fun onBattlefieldTouchMove(
        worldX: Float,
        worldY: Float,
        worldZ: Float,
    ) {
        commandQueue.offer(SimulationCommand.TouchMove(worldX, worldY, worldZ))
    }

    fun onBattlefieldScreenTouchDown(
        screenX: Float,
        screenY: Float,
    ) {
        commandQueue.offer(SimulationCommand.ScreenTouchDown(screenX, screenY))
    }

    fun onBattlefieldScreenTouchMove(
        screenX: Float,
        screenY: Float,
    ) {
        commandQueue.offer(SimulationCommand.ScreenTouchMove(screenX, screenY))
    }

    fun onBattlefieldScreenSecondaryTap(
        screenX: Float,
        screenY: Float,
    ) {
        commandQueue.offer(SimulationCommand.ScreenSecondaryTap(screenX, screenY))
    }

    fun onBattlefieldTouchUp() {
        commandQueue.offer(SimulationCommand.TouchUp)
    }

    fun setReticleFocusActive(active: Boolean) {
        commandQueue.offer(SimulationCommand.SetReticleFocusActive(active))
    }

    fun moveReticle(
        dx: Float,
        dz: Float,
    ) {
        commandQueue.offer(SimulationCommand.MoveReticle(dx, dz))
    }

    fun cycleReticleTarget(
        direction: Int,
        wrap: Boolean = true,
    ): Boolean {
        if (phase != GamePhase.PLAYING) return false
        val count = availableTargetCount
        val currentIdx = lockedTargetIndex
        val willConsume =
            if (count <= 0) {
                false
            } else if (direction >= 0) {
                currentIdx < 0 || currentIdx + 1 < count || wrap
            } else {
                if (currentIdx < 0) wrap else (currentIdx - 1 >= 0 || wrap)
            }
        commandQueue.offer(SimulationCommand.CycleReticleTarget(direction, wrap))
        return willConsume
    }

    fun fireAtReticle() {
        commandQueue.offer(SimulationCommand.FireAtReticle)
    }

    fun redirectOrbitalBeamToReticle(): Boolean {
        if (phase != GamePhase.PLAYING || !orbitalLaserActive) return false
        commandQueue.offer(SimulationCommand.RedirectOrbitalBeamToReticle)
        return true
    }

    fun toggleOrbitalLaserAutoSweep() {
        commandQueue.offer(SimulationCommand.ToggleOrbitalLaserAutoSweep)
    }

    /**
     * Drains all queued commands in strict FIFO order on the GL thread.
     * Consecutive pending move commands are coalesced to avoid redundant raycasts while
     * preserving exact ordering relative to TouchDown, TouchUp, and HUD commands.
     */
    fun drainPendingCommands() {
        while (true) {
            var command = commandQueue.poll() ?: break
            if (command is SimulationCommand.ScreenTouchMove) {
                while (commandQueue.peek() is SimulationCommand.ScreenTouchMove) {
                    command = commandQueue.poll() ?: break
                }
            } else if (command is SimulationCommand.TouchMove) {
                while (commandQueue.peek() is SimulationCommand.TouchMove) {
                    command = commandQueue.poll() ?: break
                }
            } else if (command is SimulationCommand.RayMove) {
                while (commandQueue.peek() is SimulationCommand.RayMove) {
                    command = commandQueue.poll() ?: break
                }
            }
            executeCommand(command)
        }
    }

    private fun executeCommand(command: SimulationCommand) {
        when (command) {
            is SimulationCommand.SetSkin -> {
                applySetSkin(command.skin)
            }

            is SimulationCommand.SetShip -> {
                applySetShip(command.ship)
            }

            is SimulationCommand.SetHangarUpgrades -> {
                applySetHangarUpgrades(command.upgrades)
            }

            is SimulationCommand.SetMap -> {
                applySetMap(command.map)
            }

            is SimulationCommand.SelectMap -> {
                applySelectMap(command.map)
            }

            SimulationCommand.RerollDistrict -> {
                applyRerollDistrict()
            }

            is SimulationCommand.SetDistrictSeed -> {
                applySetDistrictSeed(command.seed)
            }

            is SimulationCommand.SetAutoRandomizeDistrict -> {
                applySetAutoRandomizeDistrict(command.enabled)
            }

            is SimulationCommand.SetDifficulty -> {
                applySetDifficulty(command.mode)
            }

            is SimulationCommand.SetTutorialCompleted -> {
                applySetTutorialCompleted(command.completed)
            }

            SimulationCommand.SkipOnboarding -> {
                applySkipOnboarding()
            }

            is SimulationCommand.SelectWarheadMode -> {
                applySelectWarheadMode(command.mode)
            }

            is SimulationCommand.MarkRunSaveResult -> {
                applyMarkRunSaveResult(
                    runId = command.runId,
                    isNewBest = command.isNewBest,
                    unlocked = command.unlocked,
                    alloyEarned = command.alloyEarned,
                    completedContractTitles = command.completedContractTitles,
                    streakDay = command.streakAdvancedToDay,
                    dailyOpCredits = command.dailyOpBonusCredits,
                    unlockedBadges = command.unlockedBadges,
                )
            }

            SimulationCommand.ReturnToTitle -> {
                applyReturnToTitle()
            }

            is SimulationCommand.StartNewRun -> {
                applyStartNewRun(forceOnboarding = command.forceOnboarding, dailyOperation = null)
            }

            is SimulationCommand.StartDailyOperation -> {
                applyStartNewRun(forceOnboarding = false, dailyOperation = command.config)
            }

            is SimulationCommand.RestoreCheckpoint -> {
                applyRestoreCheckpoint(command.checkpoint)
            }

            SimulationCommand.RequestCheckpoint -> {
                captureCheckpointLocked()?.let { listener?.onCheckpointReady(it) }
            }

            SimulationCommand.TogglePause -> {
                applyTogglePause()
            }

            SimulationCommand.PauseIfPlaying -> {
                applyPauseIfPlaying()
            }

            is SimulationCommand.SetReducedMotion -> {
                applySetReducedMotion(command.enabled, command.clearedFlash)
            }

            is SimulationCommand.SelectUpgrade -> {
                applySelectUpgrade(command.upgrade)
            }

            SimulationCommand.RerollUpgradeDraft -> {
                applyRerollUpgradeDraft()
            }

            SimulationCommand.GrantBonusDraftReroll -> {
                applyGrantBonusDraftReroll()
            }

            SimulationCommand.SkipUpgradeDraft -> {
                applySkipUpgradeDraft()
            }

            SimulationCommand.ReviveSecondWind -> {
                applyReviveSecondWind()
            }

            is SimulationCommand.ActivateSuperweapon -> {
                applyActivateSuperweapon(command.type)
            }

            is SimulationCommand.RayDown -> {
                applyBattlefieldRayDown(
                    command.ox,
                    command.oy,
                    command.oz,
                    command.dx,
                    command.dy,
                    command.dz,
                )
            }

            is SimulationCommand.RayMove -> {
                applyBattlefieldRayMove(
                    command.ox,
                    command.oy,
                    command.oz,
                    command.dx,
                    command.dy,
                    command.dz,
                )
            }

            is SimulationCommand.SecondaryTapRay -> {
                applyBattlefieldSecondaryTapRay(
                    command.ox,
                    command.oy,
                    command.oz,
                    command.dx,
                    command.dy,
                    command.dz,
                )
            }

            is SimulationCommand.TouchDown -> {
                applyBattlefieldTouchDown(command.worldX, command.worldY, command.worldZ)
            }

            is SimulationCommand.TouchMove -> {
                applyBattlefieldTouchMove(command.worldX, command.worldY, command.worldZ)
            }

            is SimulationCommand.ScreenTouchDown -> {
                val unprojector = screenRayUnprojector
                if (unprojector != null) {
                    if (unprojector(command.screenX, command.screenY, scratchScreenRay)) {
                        applyBattlefieldRayDown(
                            scratchScreenRay[0],
                            scratchScreenRay[1],
                            scratchScreenRay[2],
                            scratchScreenRay[3],
                            scratchScreenRay[4],
                            scratchScreenRay[5],
                        )
                    }
                } else {
                    val raycaster = screenRaycaster
                    if (raycaster != null && raycaster(command.screenX, command.screenY, scratchRayHit)) {
                        applyBattlefieldTouchDown(scratchRayHit[0], scratchRayHit[1], scratchRayHit[2])
                    }
                }
            }

            is SimulationCommand.ScreenTouchMove -> {
                val unprojector = screenRayUnprojector
                if (unprojector != null) {
                    if (unprojector(command.screenX, command.screenY, scratchScreenRay)) {
                        applyBattlefieldRayMove(
                            scratchScreenRay[0],
                            scratchScreenRay[1],
                            scratchScreenRay[2],
                            scratchScreenRay[3],
                            scratchScreenRay[4],
                            scratchScreenRay[5],
                        )
                    }
                } else {
                    val raycaster = screenRaycaster
                    if (raycaster != null && raycaster(command.screenX, command.screenY, scratchRayHit)) {
                        applyBattlefieldTouchMove(scratchRayHit[0], scratchRayHit[1], scratchRayHit[2])
                    }
                }
            }

            is SimulationCommand.ScreenSecondaryTap -> {
                val unprojector = screenRayUnprojector
                if (unprojector != null && unprojector(command.screenX, command.screenY, scratchScreenRay)) {
                    applyBattlefieldSecondaryTapRay(
                        scratchScreenRay[0],
                        scratchScreenRay[1],
                        scratchScreenRay[2],
                        scratchScreenRay[3],
                        scratchScreenRay[4],
                        scratchScreenRay[5],
                    )
                }
            }

            SimulationCommand.TouchUp -> {
                applyBattlefieldTouchUp()
            }

            is SimulationCommand.SetReticleFocusActive -> {
                applySetReticleFocusActive(command.active)
            }

            is SimulationCommand.MoveReticle -> {
                applyMoveReticle(command.dx, command.dz)
            }

            is SimulationCommand.CycleReticleTarget -> {
                applyCycleReticleTarget(command.direction, command.wrap)
            }

            SimulationCommand.FireAtReticle -> {
                applyFireAtReticle()
            }

            SimulationCommand.RedirectOrbitalBeamToReticle -> {
                applyRedirectOrbitalBeamToReticle()
            }

            SimulationCommand.ToggleOrbitalLaserAutoSweep -> {
                applyToggleOrbitalLaserAutoSweep()
            }
        }
    }

    private fun applySetSkin(skin: SiloSkin) {
        selectedSkin = skin
        emitHudNow()
    }

    private fun applySetShip(ship: DefenseShip) {
        selectedShip = ship
        emitHudNow()
    }

    private fun applySetHangarUpgrades(upgrades: HangarUpgradeRanks) {
        hangarUpgrades = upgrades
    }

    private fun applySetMap(map: BattleMap) {
        if (selectedMap == map) return
        applyMapSelection(map)
        emitHudNow()
    }

    private fun applySelectMap(map: BattleMap) {
        applyMapSelection(map)
        soundEngine.play(SoundEffect.UI_CLICK, 0.7f, 0.04f)
        emitHudNow()
    }

    private fun applyMapSelection(map: BattleMap) {
        selectedMap = map
        TerrainHeightfield.activeMap = map
        TerrainHeightfield.activeSeed = activeSeed
        canyonProps = buildCanyonProps()
        craters.clear()
        applyWeatherTarget(weatherPhase, instant = false)
    }

    private fun applyRerollDistrict() {
        activeSeed = nextDistinctSeed(activeSeed)
        TerrainHeightfield.activeMap = selectedMap
        TerrainHeightfield.activeSeed = activeSeed
        canyonProps = buildCanyonProps()
        craters.clear()
        soundEngine.play(SoundEffect.UI_CLICK, 0.7f, 0.05f)
        emitHudNow()
    }

    private fun applySetDistrictSeed(seed: Long) {
        activeSeed = seed and 0xFFFFFFL
        TerrainHeightfield.activeMap = selectedMap
        TerrainHeightfield.activeSeed = activeSeed
        canyonProps = buildCanyonProps()
        craters.clear()
        emitHudNow()
    }

    private fun applySetAutoRandomizeDistrict(enabled: Boolean) {
        autoRandomizeDistrict = enabled
        emitHudNow()
    }

    private fun applySetDifficulty(mode: DifficultyMode) {
        difficulty = mode
        emitHudNow()
    }

    private fun applySetTutorialCompleted(completed: Boolean) {
        tutorialCompleted = completed
    }

    private fun applySkipOnboarding() {
        if (onboardingStep == null) return
        onboardingStep = null
        onboardingDragSalvosFired = 0
        pointerDraggedDuringTouch = false
        tutorialCompleted = true
        emitHudNow()
        listener?.onOnboardingCompleted()
    }

    private fun applySetReducedMotion(
        enabled: Boolean,
        clearedFlash: Boolean,
    ) {
        reducedMotionEnabled = enabled
        var shouldEmitHud = clearedFlash
        if (enabled) {
            cameraShake = 0f
            if (nukeFlashAlpha > 0f) {
                nukeFlashAlpha = 0f
                shouldEmitHud = true
            }
        }
        if (shouldEmitHud) {
            emitHudNow()
        }
    }

    private fun applySelectWarheadMode(mode: WarheadMode) {
        warheadMode = mode
        soundEngine.play(SoundEffect.UI_CLICK, 0.7f, 0.06f)
        emitHudNow()
    }

    private fun applyMarkRunSaveResult(
        runId: Long,
        isNewBest: Boolean,
        unlocked: List<SiloSkin>,
        alloyEarned: Int,
        completedContractTitles: List<String>,
        streakDay: Int?,
        dailyOpCredits: Int,
        unlockedBadges: List<MilestoneBadge>,
    ) {
        if (phase != GamePhase.GAME_OVER || runId != activeRunId) {
            return
        }
        isNewHighScore = isNewBest
        newlyUnlockedSkins = unlocked
        lastRunAlloyEarned = alloyEarned
        newlyCompletedContractTitles = completedContractTitles
        streakAdvancedToDay = streakDay
        dailyOpBonusCredits = dailyOpCredits
        newlyUnlockedBadges = unlockedBadges
        emitHudNow()
    }

    private fun isActiveRunPhase(): Boolean = phase == GamePhase.PLAYING || phase == GamePhase.PAUSED || phase == GamePhase.UPGRADE_DRAFT

    private fun hasRecordedRunProgress(): Boolean = score > 0 || kills > 0 || bossesDefeated > 0 || wave > 1

    private fun finalizeActiveRunIfProgressed() {
        if (!isActiveRunPhase() || runRecorded || !hasRecordedRunProgress()) return
        runRecorded = true
        listener?.onRunEnded(activeRunId, score, wave, kills, bossesDefeated, difficulty, selectedSkin, selectedMap)
    }

    private fun applyReturnToTitle() {
        finalizeActiveRunIfProgressed()
        activeRunId += 1L
        phase = GamePhase.TITLE
        pausedReturnPhase = GamePhase.PLAYING
        activeDailyOperation = null
        runRandom = Random.Default
        clearDynamicEntities()
        onboardingStep = null
        onboardingDragSalvosFired = 0
        pointerDraggedDuringTouch = false
        activeWaveMutators = emptyList()
        currentUpgradeChoices = emptyList()
        draftRerollsRemaining = 0
        orbitalLaserActive = false
        orbitalLaserRemaining = 0f
        orbitalLaserAutoSweep = false
        soundEngine.stopCombatStreams()
        reticleActive = false
        lockedTargetId = null
        lockedTargetLabel = null
        lockedTargetIndex = -1
        availableTargetCount = 0
        meteorStormActive = false
        overdriveTimer = 0f
        combo = 0
        nextOverdriveCombo = OVERDRIVE_COMBO_STEP
        comboTimer = 0f
        slowMoTimer = 0f
        waveBannerText = null
        calloutBanner = null
        chargingNotice = null
        chargingNoticeTimer = 0f
        salvosFiredInRun = 0
        clearBufferedFire()
        isNewHighScore = false
        newlyUnlockedSkins = emptyList()
        peakCombo = 0
        defeatSource = null
        newlyCompletedContractTitles = emptyList()
        streakAdvancedToDay = null
        dailyOpBonusCredits = 0
        newlyUnlockedBadges = emptyList()
        applyWeatherTarget(WeatherPhase.CANYON_NOON, instant = false)
        emitHudNow()
    }

    private fun applyStartNewRun(
        forceOnboarding: Boolean = false,
        dailyOperation: DailyOperationConfig? = null,
    ) {
        finalizeActiveRunIfProgressed()
        activeRunId += 1L
        activeDailyOperation = dailyOperation
        if (dailyOperation != null) {
            applyMapSelection(dailyOperation.map)
            difficulty = dailyOperation.difficulty
            runRandom = Random(dailyOperation.seed)
        } else {
            runRandom = Random.Default
        }
        clearDynamicEntities()
        if (autoRandomizeDistrict && selectedMap.isCity) {
            activeSeed = nextDistinctSeed(activeSeed)
        }
        TerrainHeightfield.activeMap = selectedMap
        TerrainHeightfield.activeSeed = activeSeed
        if (selectedMap.isCity) {
            canyonProps = buildCanyonProps()
        }
        wave = 1
        score = 0
        kills = 0
        bossesDefeated = 0
        runRecorded = false
        combo = 0
        nextOverdriveCombo = OVERDRIVE_COMBO_STEP
        peakCombo = 0
        comboTimer = 0f
        overdriveTimer = 0f
        slowMoTimer = 0f
        runMutatorSeed = runRandom.nextInt(WaveMutator.entries.size)
        activeWaveMutators = emptyList()
        warheadMode = WarheadMode.THERMOBARIC
        maxHull = 100f * selectedMap.hullMultiplier * selectedShip.hullMultiplier * (1f + hangarUpgrades.hullBonus())
        hull = maxHull
        maxShield = 100f * selectedMap.shieldMultiplier * selectedShip.shieldMultiplier * (1f + hangarUpgrades.shieldBonus())
        shield = maxShield
        shieldRegenDelay = 0f
        upgradeStacks.clear()
        activeUpgradesSnapshot = emptyMap()
        currentUpgradeChoices = emptyList()
        draftRerollsRemaining = 0
        fireCooldown = 0f
        salvosFiredInRun = 0
        clearBufferedFire()
        bufferedInputSeq = 0
        chargingNotice = null
        chargingNoticeTimer = 0f
        val bonusFrac = selectedShip.startingChargeBonusFraction
        empCharge =
            (50f + SuperweaponType.EMP_PULSE.chargeRequired * bonusFrac)
                .coerceAtMost(SuperweaponType.EMP_PULSE.chargeRequired)
        laserCharge =
            (35f + SuperweaponType.ORBITAL_LASER.chargeRequired * bonusFrac)
                .coerceAtMost(SuperweaponType.ORBITAL_LASER.chargeRequired)
        nukeCharge =
            (25f + SuperweaponType.ATOM_STRIKE.chargeRequired * bonusFrac)
                .coerceAtMost(SuperweaponType.ATOM_STRIKE.chargeRequired)
        orbitalLaserActive = false
        orbitalLaserAutoSweep = false
        orbitalLaserRemaining = 0f
        soundEngine.stopOrbitalLaserLoop()
        orbitalLaserX = 0f
        orbitalLaserZ = -12f
        orbitalLaserTargetX = 0f
        orbitalLaserTargetZ = -12f
        reticleActive = false
        reticleX = 0f
        reticleZ = -12f
        reticleY = TerrainHeightfield.getHeight(reticleX, reticleZ)
        lockedTargetId = null
        lockedTargetLabel = null
        lockedTargetIndex = -1
        availableTargetCount = 0
        isNewHighScore = false
        newlyUnlockedSkins = emptyList()
        lastRunAlloyEarned = 0
        newlyCompletedContractTitles = emptyList()
        streakAdvancedToDay = null
        dailyOpBonusCredits = 0
        newlyUnlockedBadges = emptyList()
        onboardingStep = if (dailyOperation == null && (forceOnboarding || !tutorialCompleted)) OnboardingStep.DRAG_FIRE else null
        onboardingDragSalvosFired = 0
        pointerDraggedDuringTouch = false
        defeatSource = null
        pausedReturnPhase = GamePhase.PLAYING
        secondWindUsedThisRun = false
        runSequence += 1
        currentRunId = "run_${System.currentTimeMillis()}_$runSequence"
        phase = GamePhase.PLAYING
        beginWave(1)
        emitHudNow()
    }

    @VisibleForTesting
    fun captureCheckpoint(): RunCheckpoint? = captureCheckpointLocked()

    private fun captureCheckpointLocked(): RunCheckpoint? {
        if (phase != GamePhase.PLAYING && phase != GamePhase.PAUSED && phase != GamePhase.UPGRADE_DRAFT) {
            return null
        }
        return RunCheckpoint(
            map = selectedMap,
            skin = selectedSkin,
            difficulty = difficulty,
            warheadMode = warheadMode,
            wave = wave,
            score = score,
            kills = kills,
            bossesDefeated = bossesDefeated,
            hull = hull,
            maxHull = maxHull,
            shield = shield,
            maxShield = maxShield,
            empCharge = empCharge,
            laserCharge = laserCharge,
            nukeCharge = nukeCharge,
            upgradeStacks = upgradeStacks.toMap(),
            activePhase = phase,
            pendingUpgradeChoices =
                if (phase == GamePhase.UPGRADE_DRAFT) {
                    currentUpgradeChoices.map { it.id }
                } else {
                    emptyList()
                },
        )
    }

    private fun applyRestoreCheckpoint(checkpoint: RunCheckpoint) {
        activeRunId += 1L
        clearDynamicEntities()
        selectedMap = checkpoint.map
        TerrainHeightfield.activeMap = checkpoint.map
        canyonProps = buildCanyonProps()
        craters.clear()
        selectedSkin = checkpoint.skin
        difficulty = checkpoint.difficulty
        warheadMode = checkpoint.warheadMode
        wave = checkpoint.wave.coerceAtLeast(1)
        score = checkpoint.score.coerceAtLeast(0)
        kills = checkpoint.kills.coerceAtLeast(0)
        bossesDefeated = checkpoint.bossesDefeated.coerceAtLeast(0)
        combo = 0
        nextOverdriveCombo = OVERDRIVE_COMBO_STEP
        peakCombo = 0
        comboTimer = 0f
        overdriveTimer = 0f
        slowMoTimer = 0f
        pausedReturnPhase = GamePhase.PLAYING
        maxHull = checkpoint.maxHull.coerceAtLeast(1f)
        hull = checkpoint.hull.coerceIn(1f, maxHull)
        maxShield = checkpoint.maxShield.coerceAtLeast(0f)
        shield = checkpoint.shield.coerceIn(0f, maxShield)
        shieldRegenDelay = 0f
        upgradeStacks.clear()
        upgradeStacks.putAll(checkpoint.upgradeStacks)
        activeUpgradesSnapshot = upgradeStacks.toMap()
        fireCooldown = 0f
        salvosFiredInRun = if (wave > 1) 1 else 0
        clearBufferedFire()
        bufferedInputSeq = 0
        chargingNotice = null
        chargingNoticeTimer = 0f
        empCharge = checkpoint.empCharge.coerceAtLeast(0f)
        laserCharge = checkpoint.laserCharge.coerceAtLeast(0f)
        nukeCharge = checkpoint.nukeCharge.coerceAtLeast(0f)
        orbitalLaserActive = false
        orbitalLaserRemaining = 0f
        pointerActive = false
        pointerLockedAerial = false
        hasPointerRay = false
        isNewHighScore = false
        newlyUnlockedSkins = emptyList()
        defeatSource = null
        waveBannerText = null
        calloutBanner = null

        if (checkpoint.activePhase == GamePhase.UPGRADE_DRAFT) {
            val catalogById = (UpgradeCatalog.all + OverclockCatalog.all).associateBy { it.id }
            val restoredChoices = checkpoint.pendingUpgradeChoices.mapNotNull { catalogById[it] }
            if (restoredChoices.isNotEmpty()) {
                currentUpgradeChoices = restoredChoices
                draftRerollsRemaining = 1
                phase = GamePhase.UPGRADE_DRAFT
                val cycleIdx = ((wave - 1) / 2) % WeatherPhase.entries.size
                applyWeatherTarget(WeatherPhase.entries[cycleIdx], instant = true)
            } else {
                currentUpgradeChoices = emptyList()
                draftRerollsRemaining = 0
                phase = GamePhase.PLAYING
                beginWave(wave)
            }
        } else {
            currentUpgradeChoices = emptyList()
            draftRerollsRemaining = 0
            phase = GamePhase.PLAYING
            beginWave(wave)
        }
        emitHudNow()
    }

    private fun applyTogglePause() {
        when (phase) {
            GamePhase.PLAYING, GamePhase.UPGRADE_DRAFT -> {
                pausedReturnPhase = phase
                phase = GamePhase.PAUSED
                pointerActive = false
                clearBufferedFire()
                soundEngine.stopCombatStreams()
                emitHudNow()
            }

            GamePhase.PAUSED -> {
                phase = pausedReturnPhase
                if (phase == GamePhase.PLAYING && orbitalLaserActive) {
                    soundEngine.startOrbitalLaserLoop(ORBITAL_LASER_VOLUME)
                }
                emitHudNow()
            }

            else -> {
                Unit
            }
        }
    }

    private fun applyPauseIfPlaying() {
        if (phase == GamePhase.PLAYING) {
            pausedReturnPhase = GamePhase.PLAYING
            phase = GamePhase.PAUSED
            pointerActive = false
            clearBufferedFire()
            soundEngine.stopCombatStreams()
            emitHudNow()
        }
    }

    private fun applySelectUpgrade(upgrade: UpgradeDefinition) {
        if (phase != GamePhase.UPGRADE_DRAFT) return
        val prev = upgradeStacks[upgrade.id] ?: 0
        upgradeStacks[upgrade.id] =
            if (upgrade.isOverclock) {
                prev + 1
            } else {
                (prev + 1).coerceAtMost(upgrade.maxStacks)
            }
        activeUpgradesSnapshot = upgradeStacks.toMap()

        when (upgrade.id) {
            UpgradeId.AEGIS_CAPACITOR -> {
                maxShield += 40f
                shield = (shield + 50f).coerceAtMost(maxShield)
            }

            UpgradeId.OVERCLOCK_AEGIS_SURGE -> {
                maxShield += 30f
                shield = (shield + 35f).coerceAtMost(maxShield)
            }

            UpgradeId.REPAIR_NANOBOTS -> {
                maxHull += 25f
                hull = (hull + maxHull * 0.45f).coerceAtMost(maxHull)
            }

            else -> {
                Unit
            }
        }

        soundEngine.play(SoundEffect.UPGRADE_CHIME, 0.9f, 0.03f)
        soundEngine.triggerHaptic(HapticEvent.TAP_FIRE)
        currentUpgradeChoices = emptyList()
        draftRerollsRemaining = 0
        phase = GamePhase.PLAYING
        wave += 1
        beginWave(wave)
        emitHudNow()
        captureCheckpointLocked()?.let { listener?.onCheckpointReady(it) }
    }

    private fun applyRerollUpgradeDraft() {
        if (phase != GamePhase.UPGRADE_DRAFT || draftRerollsRemaining <= 0) return
        val eligible = eligibleUpgrades()
        if (eligible.size <= 3) return

        val currentIds = currentUpgradeChoices.map { it.id }.toSet()
        val freshPool = eligible.filter { it.id !in currentIds }.shuffled(runRandom)
        currentUpgradeChoices =
            if (freshPool.size >= 3) {
                freshPool.take(3)
            } else {
                val remainder = eligible.filter { it.id in currentIds }.shuffled(runRandom).take(3 - freshPool.size)
                freshPool + remainder
            }
        draftRerollsRemaining = (draftRerollsRemaining - 1).coerceAtLeast(0)
        soundEngine.play(SoundEffect.UI_CLICK, 0.75f, 0.05f)
        soundEngine.triggerHaptic(HapticEvent.TAP_FIRE)
        emitHudNow()
    }

    private fun applyGrantBonusDraftReroll() {
        if (phase != GamePhase.UPGRADE_DRAFT) return
        if (eligibleUpgrades().size <= 3) return
        draftRerollsRemaining += 1
        applyRerollUpgradeDraft()
    }

    private fun applyReviveSecondWind() {
        if (phase != GamePhase.GAME_OVER || secondWindUsedThisRun) return
        secondWindUsedThisRun = true
        hull = (maxHull * 0.65f).coerceAtLeast(1f)
        shield = maxShield
        shieldRegenDelay = 0f
        enemyShots.clear()
        meteors.clear()
        for (enemy in enemies) {
            enemy.stunTimer = maxOf(enemy.stunTimer, 2.5f)
        }
        phase = GamePhase.PLAYING
        showCallout("SECOND WIND · SILO RESTORED")
        soundEngine.play(SoundEffect.UPGRADE_CHIME, 0.95f, 0.03f)
        soundEngine.triggerHaptic(HapticEvent.TAP_FIRE)
        emitHudNow()
    }

    private fun canUseRewardedDraftReroll(): Boolean =
        phase == GamePhase.UPGRADE_DRAFT && draftRerollsRemaining == 0 && eligibleUpgrades().size > 3

    private fun computeDebriefAtomCores(): Int {
        if (score <= 0 && wave <= 1 && kills <= 0) return 0
        val waveBonus = wave * 25
        val killBonus = kills * 2
        val bossBonus = bossesDefeated * 60
        return (waveBonus + killBonus + bossBonus).coerceAtLeast(25)
    }

    @VisibleForTesting
    internal fun enterUpgradeDraftForTest(rerolls: Int = 0) {
        val eligible = eligibleUpgrades()
        currentUpgradeChoices = eligible.take(3)
        draftRerollsRemaining = rerolls
        phase = GamePhase.UPGRADE_DRAFT
        emitHudNow()
    }

    private fun applySkipUpgradeDraft() {
        if (phase != GamePhase.UPGRADE_DRAFT) return
        shield = (shield + maxShield * 0.15f).coerceAtMost(maxShield)
        currentUpgradeChoices = emptyList()
        draftRerollsRemaining = 0
        soundEngine.play(SoundEffect.UI_CLICK, 0.75f, 0.04f)
        soundEngine.triggerHaptic(HapticEvent.TAP_FIRE)
        phase = GamePhase.PLAYING
        wave += 1
        beginWave(wave)
        emitHudNow()
        captureCheckpointLocked()?.let { listener?.onCheckpointReady(it) }
    }

    private fun eligibleStandardUpgrades(): List<UpgradeDefinition> =
        UpgradeCatalog.all.filter { def ->
            (upgradeStacks[def.id] ?: 0) < def.maxStacks
        }

    private fun eligibleUpgrades(): List<UpgradeDefinition> {
        val standard = eligibleStandardUpgrades()
        return if (standard.size >= 4) {
            standard
        } else {
            standard + OverclockCatalog.all
        }
    }

    private fun canRerollCurrentDraft(): Boolean =
        phase == GamePhase.UPGRADE_DRAFT && draftRerollsRemaining > 0 && eligibleUpgrades().size > 3

    internal fun computeWaveMutators(waveNum: Int): List<WaveMutator> {
        if (waveNum < 6) return emptyList()
        val all = WaveMutator.entries
        val primaryIdx = ((waveNum - 6) + runMutatorSeed).mod(all.size)
        if (waveNum < 16) {
            return listOf(all[primaryIdx])
        }
        val secondaryOffset = 1 + (((waveNum - 16) / all.size) + runMutatorSeed).mod(all.size - 1)
        val secondaryIdx = (primaryIdx + secondaryOffset).mod(all.size)
        return listOf(all[primaryIdx], all[secondaryIdx])
    }

    private fun hasMutator(mutator: WaveMutator): Boolean = mutator in activeWaveMutators

    @VisibleForTesting
    internal fun setShieldForTest(value: Float) {
        shield = value.coerceIn(0f, maxShield)
        emitHudNow()
    }

    @VisibleForTesting
    internal fun setUpgradeStackForTest(
        id: UpgradeId,
        stacks: Int,
    ) {
        if (stacks <= 0) {
            upgradeStacks.remove(id)
        } else {
            upgradeStacks[id] = stacks
        }
        activeUpgradesSnapshot = upgradeStacks.toMap()
        emitHudNow()
    }

    @VisibleForTesting
    internal fun setSlowMoTimerForTest(seconds: Float) {
        slowMoTimer = seconds
    }

    @VisibleForTesting
    internal fun getSlowMoTimerForTest(): Float = slowMoTimer

    @VisibleForTesting
    internal fun setSiloRecoilForTest(value: Float) {
        siloRecoil = value
    }

    @VisibleForTesting
    internal fun setOrbitalLaserStateForTest(
        active: Boolean,
        remainingSeconds: Float,
        currentLaserCharge: Float = 0f,
    ) {
        orbitalLaserActive = active
        orbitalLaserRemaining = remainingSeconds
        laserCharge = currentLaserCharge
        emitHudNow()
    }

    @VisibleForTesting
    internal fun getLaserChargeForTest(): Float = laserCharge

    @VisibleForTesting
    internal fun getOrbitalLaserRemainingForTest(): Float = orbitalLaserRemaining

    @VisibleForTesting
    internal fun setMeteorStormActiveForTest(active: Boolean) {
        meteorStormActive = active
        emitHudNow()
    }

    @VisibleForTesting
    internal fun startWaveForTest(waveNum: Int) {
        clearDynamicEntities()
        wave = waveNum
        phase = GamePhase.PLAYING
        beginWave(waveNum)
        emitHudNow()
    }

    @VisibleForTesting
    internal fun pendingSpawnCountForTest(): Int = pendingSpawns.size

    @VisibleForTesting
    internal fun pendingEliteCountForTest(): Int = pendingSpawns.count { it.eliteTrait != null }

    @VisibleForTesting
    internal fun currentPlayerMissileDamageForTest(): Float = computePlayerMissileDamage()

    @VisibleForTesting
    internal fun currentTurretDamageForTest(): Float = computeAutoTurretDamage()

    @VisibleForTesting
    internal fun currentChargeMultiplierForTest(): Float = computeSuperweaponChargeMultiplier()

    @VisibleForTesting
    internal fun currentShieldRegenRateForTest(): Float = computeShieldRegenRate()

    private fun applyActivateSuperweapon(type: SuperweaponType) {
        if (phase != GamePhase.PLAYING) return
        when (type) {
            SuperweaponType.EMP_PULSE -> {
                if (empCharge < type.chargeRequired) {
                    emitSuperweaponChargingFeedback(type, empCharge)
                    return
                }
                empCharge = 0f
                chargingNotice = null
                chargingNoticeTimer = 0f
                triggerEmpPulse()
            }

            SuperweaponType.ORBITAL_LASER -> {
                if (orbitalLaserActive) return
                if (laserCharge < type.chargeRequired) {
                    emitSuperweaponChargingFeedback(type, laserCharge)
                    return
                }
                laserCharge = 0f
                chargingNotice = null
                chargingNoticeTimer = 0f
                clearBufferedFire()
                orbitalLaserActive = true
                orbitalLaserAutoSweep = false
                orbitalLaserRemaining = 4.8f
                val startX = if (reticleActive) reticleX else 0f
                val startZ = if (reticleActive) reticleZ else -12f
                orbitalLaserX = clampPlayableX(startX)
                orbitalLaserZ = clampPlayableZ(startZ)
                orbitalLaserTargetX = orbitalLaserX
                orbitalLaserTargetZ = orbitalLaserZ
                showCallout("ORBITAL BEAM ENGAGED")
                soundEngine.startOrbitalLaserLoop(ORBITAL_LASER_VOLUME)
                soundEngine.triggerHaptic(HapticEvent.ORBITAL_TICK)
            }

            SuperweaponType.ATOM_STRIKE -> {
                if (nukeCharge < type.chargeRequired) {
                    emitSuperweaponChargingFeedback(type, nukeCharge)
                    return
                }
                nukeCharge = 0f
                chargingNotice = null
                chargingNoticeTimer = 0f
                launchAtomNuke()
            }
        }
        if (onboardingStep == OnboardingStep.SUPERWEAPON) {
            completeOnboarding()
            return
        }
        emitHudNow()
    }

    private fun emitSuperweaponChargingFeedback(
        type: SuperweaponType,
        currentCharge: Float,
    ) {
        val percent = ((currentCharge / type.chargeRequired) * 100f).toInt().coerceIn(0, 99)
        chargingNotice = SuperweaponChargingNotice(type = type, percent = percent)
        chargingNoticeTimer = CHARGING_NOTICE_DURATION_SEC
        soundEngine.play(SoundEffect.UI_CLICK, 0.35f, 0.02f)
        soundEngine.triggerHaptic(HapticEvent.TAP_FIRE)
        emitHudNow()
    }

    private fun clearBufferedFire() {
        hasBufferedFire = false
        bufferedFireTimer = 0f
    }

    private fun applySetReticleFocusActive(active: Boolean) {
        reticleActive = active
        if (active) {
            reticleX = clampPlayableX(reticleX)
            reticleZ = clampPlayableZ(reticleZ)
            reticleY = TerrainHeightfield.getHeight(reticleX, reticleZ)
            syncLockedTarget()
        }
        emitHudNow()
    }

    private fun applyMoveReticle(
        dx: Float,
        dz: Float,
    ) {
        if (phase != GamePhase.PLAYING) return
        reticleActive = true
        lockedTargetId = null
        lockedTargetLabel = null
        lockedTargetIndex = -1
        reticleX = clampPlayableX(reticleX + dx)
        reticleZ = clampPlayableZ(reticleZ + dz)
        reticleY = TerrainHeightfield.getHeight(reticleX, reticleZ)
        if (orbitalLaserActive) {
            orbitalLaserAutoSweep = false
            orbitalLaserTargetX = reticleX
            orbitalLaserTargetZ = reticleZ
        }
        emitHudNow()
    }

    private fun applyCycleReticleTarget(
        direction: Int,
        wrap: Boolean,
    ) {
        if (phase != GamePhase.PLAYING) return
        val targets = collectLockableTargets()
        availableTargetCount = targets.size
        if (targets.isEmpty()) {
            lockedTargetId = null
            lockedTargetLabel = null
            lockedTargetIndex = -1
            emitHudNow()
            return
        }

        val currentIdx = lockedTargetId?.let { id -> targets.indexOfFirst { it.id == id } } ?: -1
        val nextIdx =
            if (direction >= 0) {
                if (currentIdx < 0) {
                    0
                } else if (currentIdx + 1 < targets.size) {
                    currentIdx + 1
                } else if (wrap) {
                    0
                } else {
                    // Reached end of target list without wrap (e.g. Tab); clear lock so focus can exit cleanly
                    lockedTargetId = null
                    lockedTargetLabel = null
                    lockedTargetIndex = -1
                    emitHudNow()
                    return
                }
            } else {
                if (currentIdx < 0) {
                    if (wrap) targets.lastIndex else return
                } else if (currentIdx - 1 >= 0) {
                    currentIdx - 1
                } else if (wrap) {
                    targets.lastIndex
                } else {
                    lockedTargetId = null
                    lockedTargetLabel = null
                    lockedTargetIndex = -1
                    emitHudNow()
                    return
                }
            }

        val chosen = targets[nextIdx]
        reticleActive = true
        lockedTargetId = chosen.id
        lockedTargetLabel = chosen.label
        lockedTargetIndex = nextIdx
        reticleX = clampPlayableX(chosen.x)
        reticleZ = clampPlayableZ(chosen.z)
        reticleY = TerrainHeightfield.getHeight(reticleX, reticleZ)
        if (orbitalLaserActive && !orbitalLaserAutoSweep) {
            orbitalLaserTargetX = reticleX
            orbitalLaserTargetZ = reticleZ
        }
        emitHudNow()
    }

    private fun applyFireAtReticle() {
        if (phase != GamePhase.PLAYING) return
        reticleActive = true
        syncLockedTarget()
        if (orbitalLaserActive) {
            orbitalLaserAutoSweep = false
            orbitalLaserTargetX = reticleX
            orbitalLaserTargetZ = reticleZ
        } else {
            tryFirePlayerSalvo(reticleX, reticleY, reticleZ)
        }
        emitHudNow()
    }

    private fun applyRedirectOrbitalBeamToReticle() {
        if (phase != GamePhase.PLAYING || !orbitalLaserActive) return
        reticleActive = true
        syncLockedTarget()
        orbitalLaserAutoSweep = false
        orbitalLaserTargetX = reticleX
        orbitalLaserTargetZ = reticleZ
        emitHudNow()
    }

    private fun applyToggleOrbitalLaserAutoSweep() {
        if (phase != GamePhase.PLAYING || !orbitalLaserActive) return
        orbitalLaserAutoSweep = !orbitalLaserAutoSweep
        emitHudNow()
    }

    private fun clampPlayableX(x: Float): Float = x.coerceIn(TerrainHeightfield.PLAYABLE_MIN_X, TerrainHeightfield.PLAYABLE_MAX_X)

    private fun clampPlayableZ(z: Float): Float = z.coerceIn(TerrainHeightfield.PLAYABLE_MIN_Z, TerrainHeightfield.PLAYABLE_MAX_Z)

    private fun collectLockableTargets(): List<LockableTarget> {
        val list = ArrayList<LockableTarget>(enemies.size + fuelDepots.size)
        for (e in enemies) {
            list.add(LockableTarget(e.id, e.archetype.label, e.x, e.y, e.z))
        }
        for (depot in fuelDepots) {
            list.add(LockableTarget(depot.id, "Volatile Fuel Depot", depot.x, depot.y, depot.z))
        }
        list.sortWith(compareByDescending<LockableTarget> { it.z }.thenBy { it.x }.thenBy { it.id })
        return list
    }

    private fun syncLockedTarget() {
        val targets = collectLockableTargets()
        availableTargetCount = targets.size
        val lockId = lockedTargetId ?: return
        val idx = targets.indexOfFirst { it.id == lockId }
        if (idx >= 0) {
            val target = targets[idx]
            lockedTargetIndex = idx
            lockedTargetLabel = target.label
            reticleX = clampPlayableX(target.x)
            reticleZ = clampPlayableZ(target.z)
            reticleY = TerrainHeightfield.getHeight(reticleX, reticleZ)
        } else {
            lockedTargetId = null
            lockedTargetLabel = null
            lockedTargetIndex = -1
        }
    }

    private fun applyBattlefieldRayDown(
        ox: Float,
        oy: Float,
        oz: Float,
        dx: Float,
        dy: Float,
        dz: Float,
    ) {
        if (phase != GamePhase.PLAYING) return
        pointerActive = true
        hasPointerRay = true
        pointerRayOx = ox
        pointerRayOy = oy
        pointerRayOz = oz
        pointerRayDx = dx
        pointerRayDy = dy
        pointerRayDz = dz

        if (orbitalLaserActive) {
            TerrainHeightfield.raycast(ox, oy, oz, dx, dy, dz, scratchTerrainHit)
            pointerLockedAerial = false
            pointerTargetX = scratchTerrainHit[0]
            pointerTargetY = scratchTerrainHit[1]
            pointerTargetZ = scratchTerrainHit[2]
            pointerDownX = pointerTargetX
            pointerDownZ = pointerTargetZ
            pointerDraggedDuringTouch = false
            onboardingDragSalvosFired = 0
            // Single-tap waypoint movement: smoothly glide beam to tapped location without requiring drag
            orbitalLaserAutoSweep = false
            orbitalLaserTargetX = clampPlayableX(scratchTerrainHit[0])
            orbitalLaserTargetZ = clampPlayableZ(scratchTerrainHit[2])
            emitHudNow()
        } else {
            val isAerial = resolveRayTarget(ox, oy, oz, dx, dy, dz, currentWarheadKind(), scratchRayTarget)
            pointerLockedAerial = isAerial
            pointerTargetX = scratchRayTarget[0]
            pointerTargetY = scratchRayTarget[1]
            pointerTargetZ = scratchRayTarget[2]
            pointerDownX = pointerTargetX
            pointerDownZ = pointerTargetZ
            pointerDraggedDuringTouch = false
            onboardingDragSalvosFired = 0
            tryFirePlayerSalvo(
                tx = scratchRayTarget[0],
                ty = scratchRayTarget[1],
                tz = scratchRayTarget[2],
                skipLegacyAssist = true,
                isAerialLock = isAerial,
                allowBuffer = true,
            )
        }
    }

    private fun applyBattlefieldRayMove(
        ox: Float,
        oy: Float,
        oz: Float,
        dx: Float,
        dy: Float,
        dz: Float,
    ) {
        if (phase != GamePhase.PLAYING) return
        pointerActive = true
        hasPointerRay = true
        pointerRayOx = ox
        pointerRayOy = oy
        pointerRayOz = oz
        pointerRayDx = dx
        pointerRayDy = dy
        pointerRayDz = dz

        if (orbitalLaserActive) {
            TerrainHeightfield.raycast(ox, oy, oz, dx, dy, dz, scratchTerrainHit)
            pointerLockedAerial = false
            pointerTargetX = scratchTerrainHit[0]
            pointerTargetY = scratchTerrainHit[1]
            pointerTargetZ = scratchTerrainHit[2]
            // Preserve responsive touch-drag orbital beam sweeping
            orbitalLaserAutoSweep = false
            orbitalLaserTargetX = clampPlayableX(scratchTerrainHit[0])
            orbitalLaserTargetZ = clampPlayableZ(scratchTerrainHit[2])
            orbitalLaserX = orbitalLaserTargetX
            orbitalLaserZ = orbitalLaserTargetZ
        } else {
            val isAerial = resolveRayTarget(ox, oy, oz, dx, dy, dz, currentWarheadKind(), scratchRayTarget)
            pointerLockedAerial = isAerial
            pointerTargetX = scratchRayTarget[0]
            pointerTargetY = scratchRayTarget[1]
            pointerTargetZ = scratchRayTarget[2]
        }
        if (distXZ(pointerDownX, pointerDownZ, pointerTargetX, pointerTargetZ) > 0.5f) {
            pointerDraggedDuringTouch = true
        }
    }

    private fun applyBattlefieldSecondaryTapRay(
        ox: Float,
        oy: Float,
        oz: Float,
        dx: Float,
        dy: Float,
        dz: Float,
    ) {
        if (phase != GamePhase.PLAYING || orbitalLaserActive) return
        val isAerial = resolveRayTarget(ox, oy, oz, dx, dy, dz, currentWarheadKind(), scratchRayTarget)
        tryFirePlayerSalvo(
            tx = scratchRayTarget[0],
            ty = scratchRayTarget[1],
            tz = scratchRayTarget[2],
            skipLegacyAssist = true,
            isAerialLock = isAerial,
            allowBuffer = true,
        )
    }

    private fun applyBattlefieldTouchDown(
        worldX: Float,
        worldY: Float,
        worldZ: Float,
    ) {
        if (phase != GamePhase.PLAYING) return
        pointerActive = true
        hasPointerRay = false
        pointerLockedAerial = false
        pointerTargetX = worldX
        pointerTargetY = worldY
        pointerTargetZ = worldZ
        pointerDownX = worldX
        pointerDownZ = worldZ
        pointerDraggedDuringTouch = false
        onboardingDragSalvosFired = 0
        if (orbitalLaserActive) {
            // Single-tap waypoint movement: smoothly glide beam to tapped location without requiring drag
            orbitalLaserAutoSweep = false
            orbitalLaserTargetX = clampPlayableX(worldX)
            orbitalLaserTargetZ = clampPlayableZ(worldZ)
            emitHudNow()
        } else {
            tryFirePlayerSalvo(worldX, worldY, worldZ, allowBuffer = true)
        }
    }

    private fun applyBattlefieldTouchMove(
        worldX: Float,
        worldY: Float,
        worldZ: Float,
    ) {
        if (phase != GamePhase.PLAYING) return
        pointerActive = true
        hasPointerRay = false
        pointerLockedAerial = false
        pointerTargetX = worldX
        pointerTargetY = worldY
        pointerTargetZ = worldZ
        if (distXZ(pointerDownX, pointerDownZ, worldX, worldZ) > 0.5f) {
            pointerDraggedDuringTouch = true
        }
        if (orbitalLaserActive) {
            // Preserve responsive touch-drag orbital beam sweeping
            orbitalLaserAutoSweep = false
            orbitalLaserTargetX = clampPlayableX(worldX)
            orbitalLaserTargetZ = clampPlayableZ(worldZ)
            orbitalLaserX = orbitalLaserTargetX
            orbitalLaserZ = orbitalLaserTargetZ
        }
    }

    private fun applyBattlefieldTouchUp() {
        pointerActive = false
        pointerDraggedDuringTouch = false
        onboardingDragSalvosFired = 0
        hasPointerRay = false
        pointerLockedAerial = false
    }

    fun step(rawDt: Float) {
        val clamped = rawDt.coerceIn(0.001f, 0.05f)

        if (phase == GamePhase.PAUSED || phase == GamePhase.UPGRADE_DRAFT) {
            val prevFlash = nukeFlashAlpha
            nukeFlashAlpha =
                if (reducedMotionEnabled) {
                    0f
                } else {
                    (nukeFlashAlpha - clamped * 1.65f).coerceAtLeast(0f)
                }
            if (nukeFlashAlpha != prevFlash) {
                emitHudNow()
            }
            updateShieldRipples(clamped)
            return
        }

        val timeScale =
            if (slowMoTimer > 0f) {
                slowMoTimer = (slowMoTimer - clamped).coerceAtLeast(0f)
                0.30f
            } else {
                1.0f
            }
        val dt = clamped * timeScale

        worldTime += dt
        flashClockSec += clamped
        updateAtmosphere(clamped)
        weatherParticles.update(dt, worldTime, weatherPhase, selectedMap, atmosphere.dustIntensity)

        if (reducedMotionEnabled) {
            cameraShake = 0f
            nukeFlashAlpha = 0f
        } else {
            cameraShake = (cameraShake - clamped * 2.1f).coerceAtLeast(0f)
            nukeFlashAlpha = (nukeFlashAlpha - clamped * 1.65f).coerceAtLeast(0f)
        }
        siloRecoil = (siloRecoil - clamped * 4.5f).coerceAtLeast(0f)

        if (phase == GamePhase.TITLE) {
            stepTitleAttract(dt)
            updateVfx(dt)
            return
        }

        if (phase == GamePhase.GAME_OVER) {
            updateVfx(dt)
            return
        }

        // === ACTIVE GAMEPLAY ===
        if (waveBannerTimer > 0f) {
            waveBannerTimer -= clamped
            if (waveBannerTimer <= 0f) waveBannerText = null
        }
        if (calloutTimer > 0f) {
            calloutTimer -= clamped
            if (calloutTimer <= 0f) calloutBanner = null
        }
        if (chargingNoticeTimer > 0f) {
            chargingNoticeTimer -= clamped
            if (chargingNoticeTimer <= 0f) chargingNotice = null
        }
        if (comboTimer > 0f) {
            comboTimer -= clamped
            if (comboTimer <= 0f) {
                combo = 0
                nextOverdriveCombo = OVERDRIVE_COMBO_STEP
            }
        }
        if (overdriveTimer > 0f) {
            overdriveTimer = (overdriveTimer - clamped).coerceAtLeast(0f)
            if (overdriveTimer == 0f) {
                nextOverdriveCombo = combo + OVERDRIVE_COMBO_STEP
            }
        }

        // Shield regeneration (boosted on Emerald Wasteland, Aegis Cruiser perk, Hangar Aegis Capacitor & Aegis Surge; suppressed by Ion Squall)
        if (shieldRegenDelay > 0f) {
            shieldRegenDelay -= dt
        } else if (shield < maxShield) {
            val regenRate = computeShieldRegenRate()
            shield = (shield + regenRate * dt).coerceAtMost(maxShield)
        }

        // Fire cooldown, buffered tap firing & continuous drag salvo
        if (fireCooldown > 0f) {
            fireCooldown = (fireCooldown - dt).coerceAtLeast(0f)
        }
        if (hasBufferedFire && !orbitalLaserActive && fireCooldown <= 0f) {
            val btx = bufferedFireX
            val bty = bufferedFireY
            val btz = bufferedFireZ
            val bSkip = bufferedFireSkipLegacyAssist
            val bAerial = bufferedFireIsAerialLock
            clearBufferedFire()
            tryFirePlayerSalvo(
                tx = btx,
                ty = bty,
                tz = btz,
                skipLegacyAssist = bSkip,
                isAerialLock = bAerial,
                allowBuffer = false,
            )
        } else if (hasBufferedFire) {
            bufferedFireTimer -= dt
            if (bufferedFireTimer <= 0f) {
                clearBufferedFire()
            }
        }
        if (pointerActive && !orbitalLaserActive && fireCooldown <= 0f) {
            if (hasPointerRay) {
                val isAerial =
                    resolveRayTarget(
                        pointerRayOx,
                        pointerRayOy,
                        pointerRayOz,
                        pointerRayDx,
                        pointerRayDy,
                        pointerRayDz,
                        currentWarheadKind(),
                        scratchRayTarget,
                    )
                pointerLockedAerial = isAerial
                pointerTargetX = scratchRayTarget[0]
                pointerTargetY = scratchRayTarget[1]
                pointerTargetZ = scratchRayTarget[2]
                tryFirePlayerSalvo(
                    tx = scratchRayTarget[0],
                    ty = scratchRayTarget[1],
                    tz = scratchRayTarget[2],
                    skipLegacyAssist = true,
                    isAerialLock = isAerial,
                )
            } else {
                tryFirePlayerSalvo(pointerTargetX, pointerTargetY, pointerTargetZ)
            }
            if (onboardingStep == OnboardingStep.DRAG_FIRE) {
                onboardingDragSalvosFired += 1
                if (onboardingDragSalvosFired >= 2 || (onboardingDragSalvosFired >= 1 && pointerDraggedDuringTouch)) {
                    advanceOnboardingTo(OnboardingStep.CRYO_SHATTER)
                }
            }
        }

        if (orbitalLaserActive) stepOrbitalLaser(dt)

        stepSpawner(dt)
        stepSupplyPods(dt)
        for (depot in fuelDepots) depot.pulsePhase += dt * 4.2f
        if (onboardingStep == OnboardingStep.FUEL_DEPOT && fuelDepots.isEmpty()) {
            ensureOnboardingFuelDepot()
        }
        stepMeteors(dt)
        stepAutoTurrets(dt)
        stepMissiles(dt)
        stepEnemies(dt)
        processVolatileBlasts()
        stepEnemyShots(dt)
        syncLockedTarget()
        updateVfx(dt)

        if (pendingSpawns.isEmpty() && enemies.isEmpty() && phase == GamePhase.PLAYING) {
            if (onboardingStep != null) {
                replenishOnboardingTargets()
            } else {
                openUpgradeDraft()
            }
        }

        hudEmitAccumulator += clamped
        if (hudEmitAccumulator >= 0.05f) {
            hudEmitAccumulator = 0f
            emitHudNow()
        }
    }

    private fun stepTitleAttract(dt: Float) {
        leftTurretYaw = sin(worldTime * 0.55f) * 0.7f
        rightTurretYaw = cos(worldTime * 0.48f) * 0.7f
        attractDemoTimer -= dt
        if (attractDemoTimer <= 0f) {
            attractDemoTimer = Random.nextFloat() * 2.1f + 1.8f
            val tx = Random.nextFloat() * 22f - 11f
            val tz = Random.nextFloat() * -24f - 6f
            val ty = TerrainHeightfield.getHeight(tx, tz)
            missiles.add(
                MissileProjectile(
                    id = nextEntityId++,
                    kind = WarheadKind.STANDARD,
                    startX = TerrainHeightfield.SILO_X,
                    startY = 3.6f,
                    startZ = TerrainHeightfield.SILO_Z,
                    targetX = tx,
                    targetY = ty,
                    targetZ = tz,
                    apexHeight = 14.5f,
                    duration = 0.98f,
                    damage = 0f,
                    blastRadius = 4.2f,
                ),
            )
            siloRecoil = 0.75f
        }
        stepMissilesCore(dt, checkMeteorIntercept = false) { m ->
            spawnExplosionVfx(m.targetX, m.targetY, m.targetZ, 3.8f, 1.0f, 0.58f, 0.16f)
            addCrater(m.targetX, m.targetZ, 3.0f)
        }
    }

    private fun beginWave(waveNum: Int) {
        pendingSpawns.clear()
        pendingVolatileBlasts.clear()
        enemyShots.clear()
        meteors.clear()
        meteorStormActive = false
        spawnWaveFuelDepots()

        activeWaveMutators = computeWaveMutators(waveNum)

        val cycleIdx = ((waveNum - 1) / 2) % WeatherPhase.entries.size
        val nextWeather = WeatherPhase.entries[cycleIdx]
        applyWeatherTarget(nextWeather, instant = false)

        val isBossWave = waveNum % 5 == 0
        val opModifier = activeDailyOperation?.modifier
        val countBase = 8 + waveNum * 3
        val rawUnits = (countBase * difficulty.spawnRateMultiplier * (opModifier?.spawnRateMult ?: 1.0f)).toInt()
        val totalUnits = rawUnits.coerceAtMost(MAX_WAVE_SPAWN_CAP)
        val excessBudget = (rawUnits - MAX_WAVE_SPAWN_CAP).coerceAtLeast(0)
        val aerialBias = opModifier?.aerialSpawnBias ?: 0f

        val heavyBombardment = hasMutator(WaveMutator.HEAVY_BOMBARDMENT)
        val mortarThreshold = if (heavyBombardment) 0.28f else 0.16f
        val viperThreshold = if (heavyBombardment) 0.44f else 0.36f
        val ironcladThreshold = if (heavyBombardment) 0.64f else 0.58f

        val baseEliteRate =
            if (waveNum >= 6) {
                (0.12f + (waveNum - 6) * 0.025f).coerceAtMost(0.45f)
            } else {
                0f
            }
        val targetElites =
            if (waveNum >= 6 || excessBudget > 0) {
                ((totalUnits * baseEliteRate).toInt() + excessBudget).coerceAtMost(totalUnits)
            } else {
                0
            }
        val eliteIndices =
            if (targetElites > 0) {
                (0 until totalUnits).shuffled(runRandom).take(targetElites).toSet()
            } else {
                emptySet()
            }
        val traits = EliteTrait.entries

        for (i in 0 until totalUnits) {
            val r = runRandom.nextFloat()
            val archetype =
                when {
                    onboardingStep != null && waveNum == 1 && i < 3 -> EnemyArchetype.ARACHNID
                    onboardingStep != null && waveNum == 1 && i == 3 -> EnemyArchetype.IRONCLAD
                    waveNum >= 3 && r < mortarThreshold -> EnemyArchetype.MORTAR
                    waveNum >= 2 && r < (viperThreshold + aerialBias) -> EnemyArchetype.VIPER
                    r < ironcladThreshold -> EnemyArchetype.IRONCLAD
                    else -> EnemyArchetype.ARACHNID
                }
            val trait = if (i in eliteIndices) traits[runRandom.nextInt(traits.size)] else null
            pendingSpawns.addLast(SpawnEntry(archetype, trait))
        }
        if (isBossWave) {
            pendingSpawns.addLast(SpawnEntry(EnemyArchetype.COLOSSUS, null))
            if (waveNum >= 10 || excessBudget > 0) {
                val escortArchetypes = listOf(EnemyArchetype.IRONCLAD, EnemyArchetype.VIPER)
                for (escort in escortArchetypes) {
                    pendingSpawns.addLast(SpawnEntry(escort, traits[runRandom.nextInt(traits.size)]))
                }
            }
            waveBannerText = "WAVE $waveNum • COLOSSUS DREADNOUGHT"
            soundEngine.play(SoundEffect.BOSS_ALARM, 0.95f, 0.02f)
            soundEngine.triggerHaptic(HapticEvent.SHIELD_HIT)
        } else if (activeWaveMutators.isNotEmpty()) {
            val mutatorBanner = activeWaveMutators.joinToString(" + ") { it.badgeLabel }
            waveBannerText = "WAVE $waveNum • $mutatorBanner"
        } else {
            val opPrefix = activeDailyOperation?.let { "${it.codeName} • " } ?: ""
            waveBannerText = "${opPrefix}WAVE $waveNum • ${nextWeather.displayName}"
        }
        waveBannerTimer = 2.8f
        spawnTimer = 0.45f
        supplyPodTimer = 8.0f / selectedMap.supplyPodRateMultiplier.coerceAtLeast(0.1f)

        if (waveNum >= 3 || (difficulty == DifficultyMode.OVERDRIVE && waveNum >= 2) ||
            (opModifier?.earlyMeteorStorms == true && waveNum >= 2)
        ) {
            val lateFactor = ((waveNum - 5).coerceAtLeast(0) * 0.04f).coerceAtMost(0.45f)
            val mutatorFactor = if (heavyBombardment) 0.65f else 1.0f
            meteorStormTimer = ((runRandom.nextFloat() * 4.5f + 5.5f) * (1f - lateFactor) * mutatorFactor).coerceAtLeast(2.4f)
        } else {
            meteorStormTimer = 999f
        }
    }

    private fun spawnWaveFuelDepots() {
        fuelDepots.clear()
        val depotCount = (3 + selectedMap.extraFuelDepots).coerceAtMost(5)
        val spots =
            listOf(
                Pair(-7.5f, -6.5f),
                Pair(7.2f, -10.5f),
                Pair(-2.5f, -19.5f),
                Pair(9.0f, -24.0f),
                Pair(-9.5f, -25.0f),
            ).shuffled(runRandom).take(depotCount)
        for ((bx, bz) in spots) {
            val x = bx + (runRandom.nextFloat() - 0.5f) * 3.0f
            val z = bz + (runRandom.nextFloat() - 0.5f) * 3.0f
            fuelDepots.add(
                FuelDepot(
                    id = nextEntityId++,
                    x = x,
                    y = TerrainHeightfield.getHeight(x, z),
                    z = z,
                    pulsePhase = runRandom.nextFloat() * 6.28f,
                ),
            )
        }
    }

    private fun stepSpawner(dt: Float) {
        if (pendingSpawns.isEmpty()) return
        if (enemies.size >= MAX_CONCURRENT_ENEMIES) return
        spawnTimer -= dt
        if (spawnTimer <= 0f) {
            val entry = pendingSpawns.removeFirst()
            spawnEnemy(entry.archetype, entry.eliteTrait)
            val baseInterval = (1.45f - wave * 0.055f).coerceAtLeast(0.42f)
            val opSpawnMult = activeDailyOperation?.modifier?.spawnRateMult ?: 1.0f
            val surgeMult = if (hasMutator(WaveMutator.SWARM_SURGE)) 0.75f else 1.0f
            val onboardingPaceMult = if (onboardingStep != null) 1.65f else 1.0f
            spawnTimer =
                (((baseInterval * surgeMult) / (difficulty.spawnRateMultiplier * opSpawnMult)) * onboardingPaceMult).coerceAtLeast(0.32f)
        }
    }

    private fun spawnEnemy(
        archetype: EnemyArchetype,
        eliteTrait: EliteTrait? = null,
    ) {
        val x =
            if (archetype.isBoss) {
                runRandom.nextFloat() * 8f - 4f
            } else {
                runRandom.nextFloat() * 32f - 16f
            }
        val z = if (archetype.isAerial) -44f else runRandom.nextFloat() * -8f - 33f
        val groundY = TerrainHeightfield.getHeight(x, z)
        val y = if (archetype.isAerial) groundY + 6.5f + runRandom.nextFloat() * 2.2f else groundY
        val waveScale = 1f + (wave - 1) * 0.16f
        val opArmorMult = activeDailyOperation?.modifier?.armorHpMult ?: 1.0f
        val armorMutatorMult = if (hasMutator(WaveMutator.ARMORED_PLATING)) 1.25f else 1.0f
        val eliteHpMult = eliteTrait?.hpMult ?: 1.0f
        val hp = archetype.baseHp * waveScale * difficulty.enemyHpMultiplier * opArmorMult * armorMutatorMult * eliteHpMult
        enemies.add(
            EnemyUnit(
                id = nextEntityId++,
                archetype = archetype,
                x = x,
                y = y,
                z = z,
                groundY = groundY,
                hp = hp,
                maxHp = hp,
                animPhase = runRandom.nextFloat() * 6.28f,
                attackCooldown = (runRandom.nextFloat() * 1.1f + 0.9f) / waveAttackCadenceMultiplier(wave),
                strafeSign = if (runRandom.nextBoolean()) 1f else -1f,
                eliteTrait = eliteTrait,
            ),
        )
    }

    private fun currentWarheadKind(): WarheadKind =
        when (warheadMode) {
            WarheadMode.THERMOBARIC -> WarheadKind.STANDARD
            WarheadMode.CRYO_SHATTER -> WarheadKind.CRYO
            WarheadMode.RAIL_LANCE -> WarheadKind.RAIL
        }

    /**
     * Resolves a normalized 3D touch ray against candidate entities (`meteors`, aerial `enemies`,
     * `supplyPods`, `fuelDepots`) using a forgiving touch cone and selecting the candidate with
     * the smallest angular distance from the ray. Computes lead-intercept coordinates for moving
     * meteors and aerial Vipers. Falls back to [TerrainHeightfield.raycast] if no entity is hit.
     *
     * Must be called while holding [lock]. Writes `[x, y, z]` into [outPos] and returns `true`
     * when locked onto an aerial target (meteor, aerial enemy, or airborne supply pod).
     */
    internal fun resolveRayTarget(
        ox: Float,
        oy: Float,
        oz: Float,
        dx: Float,
        dy: Float,
        dz: Float,
        kind: WarheadKind,
        outPos: FloatArray,
    ): Boolean {
        var bestAngle = Float.MAX_VALUE
        var bestPerp = Float.MAX_VALUE
        var bestType = 0 // 0=none, 1=meteor, 2=aerialEnemy, 3=supplyPod, 4=fuelDepot
        var bestMeteor: MeteorStrike? = null
        var bestEnemy: EnemyUnit? = null
        var bestPod: SupplyPod? = null
        var bestDepot: FuelDepot? = null

        val metrics = scratchRayMetrics

        for (i in 0 until meteors.size) {
            val met = meteors[i]
            if (RayPickingMath.rayPointMetrics(ox, oy, oz, dx, dy, dz, met.x, met.y, met.z, metrics)) {
                val t = metrics[0]
                val perp = metrics[1]
                val angle = metrics[2]
                val coneRadius = 2.6f + t * 0.035f
                if (perp <= coneRadius && (angle < bestAngle || (angle == bestAngle && perp < bestPerp))) {
                    bestAngle = angle
                    bestPerp = perp
                    bestType = 1
                    bestMeteor = met
                }
            }
        }

        for (i in 0 until enemies.size) {
            val e = enemies[i]
            if (!e.archetype.isAerial) continue
            if (RayPickingMath.rayPointMetrics(ox, oy, oz, dx, dy, dz, e.x, e.y, e.z, metrics)) {
                val t = metrics[0]
                val perp = metrics[1]
                val angle = metrics[2]
                val baseRadius = maxOf(e.archetype.hitRadius + 1.15f, 2.5f)
                val coneRadius = baseRadius + t * 0.032f
                if (perp <= coneRadius && (angle < bestAngle || (angle == bestAngle && perp < bestPerp))) {
                    bestAngle = angle
                    bestPerp = perp
                    bestType = 2
                    bestEnemy = e
                }
            }
        }

        for (i in 0 until supplyPods.size) {
            val pod = supplyPods[i]
            if (RayPickingMath.rayPointMetrics(ox, oy, oz, dx, dy, dz, pod.x, pod.y + 0.8f, pod.z, metrics)) {
                val t = metrics[0]
                val perp = metrics[1]
                val angle = metrics[2]
                val coneRadius = 2.2f + t * 0.025f
                if (perp <= coneRadius && (angle < bestAngle || (angle == bestAngle && perp < bestPerp))) {
                    bestAngle = angle
                    bestPerp = perp
                    bestType = 3
                    bestPod = pod
                }
            }
        }

        for (i in 0 until fuelDepots.size) {
            val depot = fuelDepots[i]
            if (RayPickingMath.rayPointMetrics(ox, oy, oz, dx, dy, dz, depot.x, depot.y + 0.8f, depot.z, metrics)) {
                val t = metrics[0]
                val perp = metrics[1]
                val angle = metrics[2]
                val coneRadius = 2.0f + t * 0.025f
                if (perp <= coneRadius && (angle < bestAngle || (angle == bestAngle && perp < bestPerp))) {
                    bestAngle = angle
                    bestPerp = perp
                    bestType = 4
                    bestDepot = depot
                }
            }
        }

        val launchZ = TerrainHeightfield.SILO_Z - 0.4f
        when (bestType) {
            1 -> {
                val met = bestMeteor!!
                RayPickingMath.predictMeteorIntercept(met, TerrainHeightfield.SILO_X, launchZ, kind, outPos)
                return true
            }

            2 -> {
                val e = bestEnemy!!
                RayPickingMath.predictAerialEnemyIntercept(
                    enemy = e,
                    worldTime = worldTime,
                    difficultySpeedMultiplier = difficulty.enemySpeedMultiplier,
                    siloX = TerrainHeightfield.SILO_X,
                    siloZ = launchZ,
                    kind = kind,
                    outPos = outPos,
                )
                return true
            }

            3 -> {
                val pod = bestPod!!
                val flightDur =
                    RayPickingMath.computeMissileDuration(
                        TerrainHeightfield.SILO_X,
                        launchZ,
                        pod.x,
                        pod.z,
                        kind,
                    )
                val predY = if (pod.landed) pod.y else (pod.y - 7.5f * flightDur).coerceAtLeast(pod.groundY)
                outPos[0] = pod.x
                outPos[1] = predY
                outPos[2] = pod.z
                return !pod.landed && predY > pod.groundY + 0.5f
            }

            4 -> {
                val depot = bestDepot!!
                outPos[0] = depot.x
                outPos[1] = depot.y
                outPos[2] = depot.z
                return false
            }

            else -> {
                TerrainHeightfield.raycast(ox, oy, oz, dx, dy, dz, outPos)
                return false
            }
        }
    }

    private fun computeFireCooldown(): Float {
        val overdriveMult = if (overdriveTimer > 0f) OVERDRIVE_FIRE_RATE_MULT else 1.0f
        val fireRateBonus =
            (1f + stacks(UpgradeId.RAPID_AUTOLOADER) * 0.22f) *
                overdriveMult *
                selectedMap.fireRateMultiplier *
                selectedShip.fireRateMultiplier *
                (1f + hangarUpgrades.fireRateBonus())
        return (0.44f * warheadMode.cooldownMult / fireRateBonus).coerceAtLeast(0.11f)
    }

    private fun tryFirePlayerSalvo(
        tx: Float,
        ty: Float,
        tz: Float,
        skipLegacyAssist: Boolean = false,
        isAerialLock: Boolean = false,
        allowBuffer: Boolean = false,
    ) {
        if (fireCooldown > 0f) {
            if (allowBuffer && fireCooldown <= FIRE_INPUT_BUFFER_SEC) {
                hasBufferedFire = true
                bufferedFireTimer = FIRE_INPUT_BUFFER_SEC
                bufferedFireX = tx
                bufferedFireY = ty
                bufferedFireZ = tz
                bufferedFireSkipLegacyAssist = skipLegacyAssist
                bufferedFireIsAerialLock = isAerialLock
                bufferedInputSeq += 1
                emitHudNow()
            }
            return
        }
        clearBufferedFire()
        salvosFiredInRun += 1
        fireCooldown = computeFireCooldown()

        var aimX = tx
        var aimY = ty
        var aimZ = tz
        var aerialReticle = isAerialLock
        if (!skipLegacyAssist) {
            // Legacy 2D target assist fallback when invoked from world-coordinate API
            var lockedSpecial = false
            for (depot in fuelDepots) {
                if (distXZ(depot.x, depot.z, tx, tz) < 3.0f) {
                    aimX = depot.x
                    aimY = depot.y
                    aimZ = depot.z
                    lockedSpecial = true
                    break
                }
            }
            if (!lockedSpecial) {
                for (pod in supplyPods) {
                    if (distXZ(pod.x, pod.z, tx, tz) < 3.4f) {
                        aimX = pod.x
                        aimY = pod.y
                        aimZ = pod.z
                        lockedSpecial = true
                        break
                    }
                }
            }
            if (!lockedSpecial) {
                for (e in enemies) {
                    if (e.archetype.isAerial && distXZ(e.x, e.z, tx, tz) < 3.8f) {
                        aimX = e.x
                        aimY = e.y
                        aimZ = e.z
                        aerialReticle = true
                        break
                    }
                }
            }
        }

        val baseDamage = computePlayerMissileDamage()
        val blastRadius = currentPreviewRadius
        val salvoCount = 1 + selectedShip.startingBonusSalvo + stacks(UpgradeId.TWIN_SALVO)

        val kind = currentWarheadKind()

        launchSingleMissile(aimX, aimY, aimZ, baseDamage, blastRadius, kind, 0f)
        val (rr, rg, rb) = warheadColor(kind)
        val reticleY = if (aerialReticle) aimY else TerrainHeightfield.getHeight(aimX, aimZ) + 0.08f
        reticles.add(TargetReticle(aimX, reticleY, aimZ, rr, rg, rb, blastRadius))

        if (salvoCount > 1) {
            val nearby =
                enemies
                    .sortedBy { distXZ(it.x, it.z, aimX, aimZ) }
                    .take(salvoCount - 1)
            for (i in 1 until salvoCount) {
                val extraTarget = nearby.getOrNull(i - 1)
                val ox = extraTarget?.x ?: (aimX + cos(i * 2.1f) * 3.8f)
                val oz = extraTarget?.z ?: (aimZ + sin(i * 2.1f) * 3.8f)
                val oy = extraTarget?.y ?: TerrainHeightfield.getHeight(ox, oz)
                launchSingleMissile(ox, oy, oz, baseDamage * 0.82f, blastRadius * 0.9f, kind, (i - 0.5f) * 0.9f)
            }
        }

        siloRecoil = 1f
        soundEngine.play(if (kind == WarheadKind.RAIL) SoundEffect.TURRET else SoundEffect.LAUNCH, 0.78f, 0.1f)
        soundEngine.triggerHaptic(HapticEvent.TAP_FIRE)
    }

    private fun warheadColor(kind: WarheadKind): Triple<Float, Float, Float> =
        when (kind) {
            WarheadKind.CRYO -> Triple(0.24f, 0.92f, 1.0f)
            WarheadKind.RAIL -> Triple(0.88f, 0.36f, 1.0f)
            WarheadKind.NUKE -> Triple(1.0f, 0.85f, 0.28f)
            else -> Triple(1.0f, 0.68f, 0.16f)
        }

    private fun launchSingleMissile(
        tx: Float,
        ty: Float,
        tz: Float,
        damage: Float,
        blastRadius: Float,
        kind: WarheadKind,
        launchOffsetX: Float,
    ) {
        val sx = TerrainHeightfield.SILO_X + launchOffsetX
        val sy = 3.4f
        val sz = TerrainHeightfield.SILO_Z - 0.4f
        val duration = RayPickingMath.computeMissileDuration(sx, sz, tx, tz, kind)
        val apex = RayPickingMath.computeMissileApex(sx, sz, tx, tz, kind)

        missiles.add(
            MissileProjectile(
                id = nextEntityId++,
                kind = kind,
                startX = sx,
                startY = sy,
                startZ = sz,
                targetX = tx,
                targetY = ty,
                targetZ = tz,
                apexHeight = apex,
                duration = duration,
                damage = damage,
                blastRadius = blastRadius,
            ),
        )
    }

    private fun launchAtomNuke() {
        val tx = 0f
        val tz = -13f
        val ty = TerrainHeightfield.getHeight(tx, tz)
        missiles.add(
            MissileProjectile(
                id = nextEntityId++,
                kind = WarheadKind.NUKE,
                startX = TerrainHeightfield.SILO_X,
                startY = 3.8f,
                startZ = TerrainHeightfield.SILO_Z,
                targetX = tx,
                targetY = ty,
                targetZ = tz,
                apexHeight = 29f,
                duration = 1.35f,
                damage = 640f,
                blastRadius = 40f,
            ),
        )
        siloRecoil = 1.5f
        showCallout("ATOM STRIKE LAUNCHED!")
        soundEngine.play(SoundEffect.LAUNCH, 1.0f, 0.03f)
        soundEngine.triggerHaptic(HapticEvent.EMP_PULSE)
    }

    private fun triggerEmpPulse() {
        shockwaves.add(
            ShockwaveRing(
                x = TerrainHeightfield.SILO_X,
                y = 1.4f,
                z = TerrainHeightfield.SILO_Z,
                maxRadius = 48f,
                duration = 1.15f,
                r = 0.18f,
                g = 0.92f,
                b = 1.0f,
            ),
        )
        shield = (shield + maxShield * 0.35f).coerceAtMost(maxShield)
        val it = enemies.iterator()
        while (it.hasNext()) {
            val e = it.next()
            e.stunTimer = if (e.archetype.isBoss) 3.4f else 5.8f
            e.freezeTimer = maxOf(e.freezeTimer, 3.5f)
            e.hitFlash = 1f
            val empDmg = if (e.archetype.isBoss) e.maxHp * 0.14f else e.maxHp * 0.42f
            e.hp -= empDmg
            spawnFloatingText("EMP -${empDmg.toInt()}", e.x, e.y + 2.2f, e.z, 0xFF2CE6FF)
            if (e.hp <= 0f) {
                handleEnemyKilled(e)
                it.remove()
            }
        }
        enemyShots.clear()
        triggerCameraShake(0.8f)
        showCallout("EMP SHOCKWAVE DISCHARGED")
        soundEngine.play(SoundEffect.EMP, 0.95f, 0.04f)
        soundEngine.triggerHaptic(HapticEvent.EMP_PULSE)
    }

    private fun stepOrbitalLaser(dt: Float) {
        orbitalLaserRemaining -= dt
        orbitalDamageTick -= dt

        if (orbitalLaserAutoSweep) {
            val lockedEnemy = lockedTargetId?.let { id -> enemies.firstOrNull { it.id == id } }
            val nearestEnemy = lockedEnemy ?: enemies.minByOrNull { distXZ(it.x, it.z, orbitalLaserX, orbitalLaserZ) }
            if (nearestEnemy != null) {
                orbitalLaserTargetX = clampPlayableX(nearestEnemy.x)
                orbitalLaserTargetZ = clampPlayableZ(nearestEnemy.z)
            } else {
                val nearestDepot = fuelDepots.minByOrNull { distXZ(it.x, it.z, orbitalLaserX, orbitalLaserZ) }
                if (nearestDepot != null) {
                    orbitalLaserTargetX = clampPlayableX(nearestDepot.x)
                    orbitalLaserTargetZ = clampPlayableZ(nearestDepot.z)
                } else {
                    orbitalLaserTargetX = clampPlayableX(sin(worldTime * 1.4f) * 12f)
                    orbitalLaserTargetZ = clampPlayableZ(-14f + cos(worldTime * 0.9f) * 8f)
                }
            }
        }

        // Smoothly interpolate beam position toward active waypoint or auto-sweep target
        val dx = orbitalLaserTargetX - orbitalLaserX
        val dz = orbitalLaserTargetZ - orbitalLaserZ
        val dist = sqrt(dx * dx + dz * dz)
        val maxStep = 22f * dt
        if (dist > 0.001f) {
            if (dist <= maxStep) {
                orbitalLaserX = orbitalLaserTargetX
                orbitalLaserZ = orbitalLaserTargetZ
            } else {
                val ratio = maxStep / dist
                orbitalLaserX = clampPlayableX(orbitalLaserX + dx * ratio)
                orbitalLaserZ = clampPlayableZ(orbitalLaserZ + dz * ratio)
            }
        }

        val groundY = TerrainHeightfield.getHeight(orbitalLaserX, orbitalLaserZ)

        repeat(2) {
            if (particles.size < 250) {
                particles.add(
                    DebrisParticle(
                        x = orbitalLaserX + (Random.nextFloat() - 0.5f) * 1.4f,
                        y = groundY + 0.3f,
                        z = orbitalLaserZ + (Random.nextFloat() - 0.5f) * 1.4f,
                        vx = (Random.nextFloat() - 0.5f) * 9f,
                        vy = Random.nextFloat() * 7f + 3f,
                        vz = (Random.nextFloat() - 0.5f) * 9f,
                        size = 0.28f,
                        r = 0.45f,
                        g = 0.92f,
                        b = 1.0f,
                        lifetime = 0.42f,
                    ),
                )
            }
        }

        if (orbitalDamageTick <= 0f) {
            orbitalDamageTick = 0.13f
            triggerCameraShake(0.28f)
            addCrater(orbitalLaserX, orbitalLaserZ, 2.5f)
            soundEngine.triggerHaptic(HapticEvent.ORBITAL_TICK)

            val beamRadius = 5.6f
            val beamDmg = 36f * (1f + stacks(UpgradeId.WARHEAD_PAYLOAD) * 0.18f + stacks(UpgradeId.OVERCLOCK_WARHEAD_YIELD) * 0.10f)
            applySplashImpact(orbitalLaserX, groundY, orbitalLaserZ, beamRadius, beamDmg, WarheadKind.STANDARD)
        }

        if (orbitalLaserRemaining <= 0f) {
            orbitalLaserActive = false
            orbitalLaserRemaining = 0f
            orbitalLaserAutoSweep = false
            soundEngine.stopOrbitalLaserLoop()
        }
    }

    private fun stepMissiles(dt: Float) {
        val clusterToAdd = mutableListOf<MissileProjectile>()
        stepMissilesCore(dt, checkMeteorIntercept = true) { m ->
            detonateMissile(m, clusterToAdd)
        }
        missiles.addAll(clusterToAdd)
    }

    private inline fun stepMissilesCore(
        dt: Float,
        checkMeteorIntercept: Boolean,
        onArrived: (MissileProjectile) -> Unit,
    ) {
        val it = missiles.iterator()
        while (it.hasNext()) {
            val m = it.next()
            m.elapsed += dt
            val t = (m.elapsed / m.duration).coerceIn(0f, 1f)
            updateMissileParabola(m, t)
            spawnTrailParticle(m)

            if (checkMeteorIntercept && tryInterceptMeteor(m)) {
                it.remove()
                continue
            }

            if (t >= 1f) {
                onArrived(m)
                it.remove()
            }
        }
    }

    private fun tryInterceptMeteor(m: MissileProjectile): Boolean {
        val metIt = meteors.iterator()
        while (metIt.hasNext()) {
            val met = metIt.next()
            if (dist3D(m.x, m.y, m.z, met.x, met.y, met.z) < 3.8f) {
                spawnExplosionVfx(met.x, met.y, met.z, 4.4f, 1.0f, 0.62f, 0.20f)
                addScore(140)
                gainSuperweaponCharge(15f)
                spawnFloatingText("METEOR SNIPED +140", met.x, met.y + 1.5f, met.z, 0xFFFFD166, isLarge = true)
                showCallout("METEOR INTERCEPTED!")
                soundEngine.play(SoundEffect.EXPLOSION, 0.85f, 0.12f)
                soundEngine.triggerHaptic(HapticEvent.EXPLOSION)
                metIt.remove()
                return true
            }
        }
        return false
    }

    private fun updateMissileParabola(
        m: MissileProjectile,
        t: Float,
    ) {
        val prevX = m.x
        val prevY = m.y
        val prevZ = m.z
        val nx = m.startX + (m.targetX - m.startX) * t
        val nz = m.startZ + (m.targetZ - m.startZ) * t
        val baseLineY = m.startY + (m.targetY - m.startY) * t
        val arc = 4f * m.apexHeight * t * (1f - t)
        val ny = baseLineY + arc
        m.x = nx
        m.y = ny
        m.z = nz
        val dx = nx - prevX
        val dy = ny - prevY
        val dz = nz - prevZ
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.0001f)
        m.dirX = dx / len
        m.dirY = dy / len
        m.dirZ = dz / len
    }

    private fun spawnTrailParticle(m: MissileProjectile) {
        if (particles.size > 230) return
        val (r, g, b) = warheadColor(m.kind)
        val isNuke = m.kind == WarheadKind.NUKE
        particles.add(
            DebrisParticle(
                x = m.x + (Random.nextFloat() - 0.5f) * 0.22f,
                y = m.y + (Random.nextFloat() - 0.5f) * 0.22f,
                z = m.z + (Random.nextFloat() - 0.5f) * 0.22f,
                vx = (Random.nextFloat() - 0.5f) * 1.1f,
                vy = Random.nextFloat() * 0.8f,
                vz = (Random.nextFloat() - 0.5f) * 1.1f,
                size = if (isNuke) 0.55f else 0.28f,
                r = r,
                g = g,
                b = b,
                lifetime = if (isNuke) 0.65f else 0.30f,
                affectedByGravity = false,
            ),
        )
    }

    private fun detonateMissile(
        m: MissileProjectile,
        clusterOut: MutableList<MissileProjectile>,
    ) {
        if (m.kind == WarheadKind.NUKE) {
            triggerFlash(0.94f)
            triggerCameraShake(1.9f)
            slowMoTimer = 0.65f
            explosions.add(ExplosionVfx(m.targetX, m.targetY, m.targetZ, 19f, 2.3f, 1.0f, 0.72f, 0.25f, isNuke = true))
            shockwaves.add(ShockwaveRing(m.targetX, m.targetY + 0.5f, m.targetZ, 46f, 1.6f, 1.0f, 0.68f, 0.22f))
            addCrater(m.targetX, m.targetZ, 12.0f)
            spawnExplosionDebris(m.targetX, m.targetY, m.targetZ, 34, 16f)
            applySplashImpact(
                m.targetX,
                m.targetY,
                m.targetZ,
                m.blastRadius,
                m.damage,
                WarheadKind.NUKE,
                podRadius = 28f,
                depotRadius = 30f,
            )
            meteors.clear()
            spawnFloatingText("ATOM STRIKE!", m.targetX, m.targetY + 6f, m.targetZ, 0xFFFFD166, isLarge = true)
            soundEngine.play(SoundEffect.NUKE, 1.0f, 0.03f)
            soundEngine.triggerHaptic(HapticEvent.ATOM_NUKE)
            return
        }

        val isCluster = m.kind == WarheadKind.CLUSTER_CHILD
        val (er, eg, eb) = warheadColor(m.kind)
        spawnExplosionVfx(m.targetX, m.targetY, m.targetZ, m.blastRadius * 0.85f, er, eg, eb)
        if (m.kind != WarheadKind.CRYO) {
            addCrater(m.targetX, m.targetZ, m.blastRadius * 0.72f)
        }
        triggerCameraShake(if (isCluster) 0.25f else 0.50f)
        applySplashImpact(
            m.targetX,
            m.targetY,
            m.targetZ,
            m.blastRadius,
            m.damage,
            m.kind,
            podRadius = m.blastRadius * 1.15f,
            depotRadius = m.blastRadius * 1.12f,
        )
        soundEngine.play(if (m.kind == WarheadKind.CRYO) SoundEffect.EMP else SoundEffect.EXPLOSION, if (isCluster) 0.55f else 0.85f, 0.14f)
        if (!isCluster) soundEngine.triggerHaptic(HapticEvent.EXPLOSION)

        val clusterStacks = stacks(UpgradeId.CLUSTER_MUNITIONS)
        if (m.kind != WarheadKind.CLUSTER_CHILD && clusterStacks > 0) {
            val count = 2 + clusterStacks
            for (i in 0 until count) {
                val ang = (i.toFloat() / count) * 6.283f + runRandom.nextFloat() * 0.5f
                val dist = 3.2f + runRandom.nextFloat() * 2.4f
                val cx = (m.targetX + cos(ang) * dist).coerceIn(TerrainHeightfield.PLAYABLE_MIN_X, TerrainHeightfield.PLAYABLE_MAX_X)
                val cz = (m.targetZ + sin(ang) * dist).coerceIn(TerrainHeightfield.PLAYABLE_MIN_Z, TerrainHeightfield.PLAYABLE_MAX_Z)
                val cy = TerrainHeightfield.getHeight(cx, cz)
                clusterOut.add(
                    MissileProjectile(
                        id = nextEntityId++,
                        kind = WarheadKind.CLUSTER_CHILD,
                        startX = m.targetX,
                        startY = m.targetY + 0.8f,
                        startZ = m.targetZ,
                        targetX = cx,
                        targetY = cy,
                        targetZ = cz,
                        apexHeight = 4.2f,
                        duration = 0.40f,
                        damage = m.damage * 0.48f,
                        blastRadius = m.blastRadius * 0.65f,
                    ),
                )
            }
        }
    }

    private fun applySplashImpact(
        cx: Float,
        cy: Float,
        cz: Float,
        enemyRadius: Float,
        maxDamage: Float,
        kind: WarheadKind,
        podRadius: Float = enemyRadius,
        depotRadius: Float = enemyRadius,
    ) {
        damageEnemiesInRadius(cx, cy, cz, enemyRadius, maxDamage, kind)
        checkSupplyPodsInRadius(cx, cz, podRadius)
        checkFuelDepotsInRadius(cx, cz, depotRadius)
    }

    private fun damageEnemiesInRadius(
        cx: Float,
        cy: Float,
        cz: Float,
        radius: Float,
        maxDamage: Float,
        kind: WarheadKind,
    ) {
        val it = enemies.iterator()
        while (it.hasNext()) {
            val e = it.next()
            val d =
                if (e.archetype.isAerial) {
                    minOf(dist3D(cx, cy, cz, e.x, e.y, e.z), distXZ(cx, cz, e.x, e.z) * 1.15f)
                } else {
                    distXZ(cx, cz, e.x, e.z)
                }
            val effectiveR = radius + e.archetype.hitRadius
            if (d <= effectiveR) {
                val falloff = (1f - (d / effectiveR) * 0.50f).coerceIn(0.40f, 1f)
                var finalDmg = maxDamage * falloff
                var isShatterCrit = false
                if (kind == WarheadKind.CRYO) {
                    val baseFreeze = if (e.archetype.isBoss) 3.2f else 5.2f
                    e.freezeTimer = baseFreeze * selectedMap.cryoBonusMultiplier
                } else if (e.freezeTimer > 0f) {
                    finalDmg *= 1.55f
                    isShatterCrit = true
                    e.freezeTimer = 0f
                    shockwaves.add(ShockwaveRing(e.x, e.y + 0.8f, e.z, 3.8f, 0.35f, 0.32f, 0.96f, 1.0f))
                    if (onboardingStep == OnboardingStep.CRYO_SHATTER) {
                        advanceOnboardingTo(OnboardingStep.FUEL_DEPOT)
                    }
                }

                val isRailCrit = kind == WarheadKind.RAIL && d < radius * 0.7f
                if (isRailCrit) {
                    finalDmg *= RAIL_CRIT_MULT
                }
                if (hasMutator(WaveMutator.ARMORED_PLATING) && kind != WarheadKind.RAIL && !isShatterCrit && kind != WarheadKind.NUKE) {
                    finalDmg *= 0.80f
                }
                if (e.eliteTrait == EliteTrait.SHIELDED && e.hp > e.maxHp * 0.5f && kind != WarheadKind.RAIL && kind != WarheadKind.NUKE) {
                    finalDmg *= 0.75f
                }
                e.hp -= finalDmg
                e.hitFlash = 1f

                if (isShatterCrit) {
                    spawnFloatingText("SHATTER ${finalDmg.toInt()}!", e.x, e.y + 2.4f, e.z, 0xFF2CE6FF, isLarge = true)
                } else if (isRailCrit) {
                    spawnFloatingText("CRIT ${finalDmg.toInt()}!", e.x, e.y + 2.4f, e.z, 0xFFFFD166, isLarge = true)
                } else if (e.archetype.isBoss || finalDmg >= 45f) {
                    spawnFloatingText("-${finalDmg.toInt()}", e.x, e.y + 2.1f, e.z, 0xFFFF9E2C)
                }

                if (e.hp <= 0f) {
                    handleEnemyKilled(e)
                    it.remove()
                }
            }
        }
    }

    private fun addCombo(
        amount: Int,
        extendOverdriveSeconds: Float = 0f,
    ): Boolean {
        combo += amount
        if (combo > peakCombo) peakCombo = combo
        comboTimer = 4.0f

        if (overdriveTimer <= 0f && combo >= nextOverdriveCombo) {
            overdriveTimer = overdriveDuration
            showCallout(OVERDRIVE_CALLOUT)
            spawnFloatingText("OVERDRIVE!", TerrainHeightfield.SILO_X, 5.2f, TerrainHeightfield.SILO_Z - 4f, 0xFFFFD166, isLarge = true)
            soundEngine.play(SoundEffect.UPGRADE_CHIME, 1.0f, 0.02f)
            soundEngine.triggerHaptic(HapticEvent.EMP_PULSE)
            return true
        } else if (overdriveTimer > 0f && extendOverdriveSeconds > 0f) {
            overdriveTimer = (overdriveTimer + extendOverdriveSeconds).coerceAtMost(overdriveDuration)
        }
        return false
    }

    private fun handleEnemyKilled(e: EnemyUnit) {
        kills += 1
        addCombo(1, extendOverdriveSeconds = 0.35f)

        val overdriveScoreMult = if (overdriveTimer > 0f) 2.0f else 1.0f
        val comboMult = 1f + (combo.coerceAtMost(20) - 1) * 0.1f
        val eliteScoreMult = e.eliteTrait?.scoreMult ?: 1.0f
        val gained =
            (
                e.archetype.scoreValue * eliteScoreMult * difficulty.scoreMultiplier * selectedMap.scoreMultiplier * comboMult *
                    overdriveScoreMult
            ).toInt()
        score += gained

        val chargeBase =
            when {
                e.archetype.isBoss -> 70f
                e.isElite -> 18f
                else -> 10f
            }
        gainSuperweaponCharge(chargeBase * if (overdriveTimer > 0f) 1.5f else 1f)

        spawnExplosionVfx(
            e.x,
            e.y + 0.6f,
            e.z,
            if (e.archetype.isBoss) {
                8.5f
            } else if (e.isElite) {
                3.4f
            } else {
                2.4f
            },
            1.0f,
            0.48f,
            0.14f,
        )
        spawnFloatingText("+$gained", e.x, e.y + 1.9f, e.z, if (overdriveTimer > 0f || e.isElite) 0xFFFFD166 else 0xFFF3F6FA)

        if (e.eliteTrait == EliteTrait.VOLATILE) {
            pendingVolatileBlasts.addLast(floatArrayOf(e.x, e.y, e.z))
        }

        if (e.archetype.isBoss) {
            bossesDefeated += 1
            triggerCameraShake(1.65f)
            slowMoTimer = 0.65f
            showCallout("COLOSSUS OBLITERATED! +$gained")
            spawnFloatingText("BOSS SLAIN!", e.x, e.y + 4.5f, e.z, 0xFFFFD166, isLarge = true)
            soundEngine.play(SoundEffect.NUKE, 0.9f, 0.08f)
            soundEngine.triggerHaptic(HapticEvent.ATOM_NUKE)
        }
    }

    private fun checkFuelDepotsInRadius(
        cx: Float,
        cz: Float,
        radius: Float,
    ) {
        val triggered = mutableListOf<FuelDepot>()
        val it = fuelDepots.iterator()
        while (it.hasNext()) {
            val d = it.next()
            if (distXZ(cx, cz, d.x, d.z) <= radius + 1.5f) {
                triggered.add(d)
                it.remove()
            }
        }
        if (triggered.isNotEmpty() && onboardingStep == OnboardingStep.FUEL_DEPOT) {
            advanceOnboardingTo(OnboardingStep.SUPERWEAPON)
        }
        for (depot in triggered) {
            spawnExplosionVfx(depot.x, depot.y + 0.6f, depot.z, 7.6f, 1.0f, 0.36f, 0.08f)
            shockwaves.add(ShockwaveRing(depot.x, depot.y + 0.3f, depot.z, 13.5f, 0.72f, 1.0f, 0.55f, 0.14f))
            addCrater(depot.x, depot.z, 6.0f)
            triggerCameraShake(0.85f)
            val triggeredOverdrive = addCombo(3)
            addScore(250)
            gainSuperweaponCharge(18f)
            spawnFloatingText("CHAIN INFERNO! +250", depot.x, depot.y + 2.8f, depot.z, 0xFFFF5722, isLarge = true)
            if (!triggeredOverdrive && calloutBanner != OVERDRIVE_CALLOUT) {
                showCallout("FUEL DEPOT DETONATED!")
            }
            soundEngine.play(SoundEffect.EXPLOSION, 1.0f, 0.06f)
            soundEngine.triggerHaptic(HapticEvent.EMP_PULSE)
            damageEnemiesInRadius(depot.x, depot.y, depot.z, 10.5f, 135f, WarheadKind.STANDARD)
            // Chain reaction into any nearby fuel depots or supply pods!
            checkFuelDepotsInRadius(depot.x, depot.z, 9.5f)
            checkSupplyPodsInRadius(depot.x, depot.z, 9.5f)
        }
    }

    private fun processVolatileBlasts() {
        var safety = 0
        while (pendingVolatileBlasts.isNotEmpty() && safety < 16) {
            safety++
            val pos = pendingVolatileBlasts.removeFirst()
            val bx = pos[0]
            val by = pos[1]
            val bz = pos[2]
            shockwaves.add(ShockwaveRing(bx, by + 0.5f, bz, 8.2f, 0.55f, 1.0f, 0.36f, 0.14f))
            spawnExplosionVfx(bx, by + 0.5f, bz, 4.4f, 1.0f, 0.42f, 0.14f)
            spawnFloatingText("VOLATILE BURST!", bx, by + 2.6f, bz, 0xFFFF5722, isLarge = true)
            damageEnemiesInRadius(bx, by, bz, 7.2f, 75f * waveDamageMultiplier(wave), WarheadKind.STANDARD)
        }
    }

    private fun computePlayerMissileDamage(): Float =
        46f *
            (1f + stacks(UpgradeId.WARHEAD_PAYLOAD) * 0.30f + stacks(UpgradeId.OVERCLOCK_WARHEAD_YIELD) * 0.10f) *
            warheadMode.damageMult *
            selectedMap.damageMultiplier *
            selectedShip.warheadDamageMultiplier *
            (1f + hangarUpgrades.warheadBonus())

    private fun computeAutoTurretDamage(): Float =
        14f *
            (1f + stacks(UpgradeId.CIWS_RAILGUNS) * 0.45f + stacks(UpgradeId.OVERCLOCK_TURRET_OVERDRIVE) * 0.25f) *
            selectedMap.turretDpsMultiplier *
            selectedShip.turretDpsMultiplier *
            (1f + hangarUpgrades.turretBonus())

    private fun computeSuperweaponChargeMultiplier(): Float =
        (1f + stacks(UpgradeId.SUPERWEAPON_REACTOR) * 0.35f + stacks(UpgradeId.OVERCLOCK_FUSION_CATALYST) * 0.20f) *
            selectedMap.chargeMultiplier *
            selectedShip.chargeMultiplier *
            (1f + hangarUpgrades.reactorBonus())

    private fun computeShieldRegenRate(): Float {
        val mapRegen = if (selectedMap == BattleMap.EMERALD_WASTELAND) 1.35f else 1.0f
        val ocRegenMult = 1f + stacks(UpgradeId.OVERCLOCK_AEGIS_SURGE) * 0.15f
        val ionSquallMult = if (hasMutator(WaveMutator.ION_SQUALL)) 0.60f else 1.0f
        return (6.0f + stacks(UpgradeId.AEGIS_CAPACITOR) * 4.0f) *
            ocRegenMult *
            mapRegen *
            ionSquallMult *
            selectedShip.shieldRegenMultiplier *
            (1f + hangarUpgrades.shieldBonus())
    }

    private fun stepAutoTurrets(dt: Float) {
        val turretStacks = stacks(UpgradeId.CIWS_RAILGUNS)
        val overdriveMult = if (overdriveTimer > 0f) 1.5f else 1.0f
        val interval = (0.55f / ((1f + turretStacks * 0.28f) * overdriveMult)).coerceAtLeast(0.15f)
        val turretDmg = computeAutoTurretDamage() * (if (onboardingStep != null) 0.25f else 1.0f)

        turretCooldownLeft = stepSingleTurret(dt, turretCooldownLeft, -3.1f, interval, turretDmg) { leftTurretYaw = it }
        turretCooldownRight = stepSingleTurret(dt, turretCooldownRight, 3.1f, interval, turretDmg) { rightTurretYaw = it }
    }

    private inline fun stepSingleTurret(
        dt: Float,
        currentCooldown: Float,
        turretX: Float,
        interval: Float,
        turretDmg: Float,
        setYaw: (Float) -> Unit,
    ): Float {
        val nextCooldown = currentCooldown - dt
        if (nextCooldown <= 0f) {
            val target = findTurretTarget(turretX, TerrainHeightfield.SILO_Z)
            if (target != null) {
                setYaw(atan2(target.x - turretX, target.z - TerrainHeightfield.SILO_Z))
                fireTurretShot(turretX, 2.35f, TerrainHeightfield.SILO_Z, target, turretDmg)
                return interval
            }
        }
        return nextCooldown
    }

    private fun findTurretTarget(
        tx: Float,
        tz: Float,
    ): EnemyUnit? {
        var best: EnemyUnit? = null
        var bestDist = 30f
        for (e in enemies) {
            val d = distXZ(tx, tz, e.x, e.z)
            val priorityBias = if (e.archetype.isAerial) d * 0.75f else d
            if (priorityBias < bestDist) {
                bestDist = priorityBias
                best = e
            }
        }
        return best
    }

    private fun fireTurretShot(
        sx: Float,
        sy: Float,
        sz: Float,
        target: EnemyUnit,
        dmg: Float,
    ) {
        val finalDmg = if (target.freezeTimer > 0f) dmg * 1.4f else dmg
        tracers.add(
            BeamTracer(
                x1 = sx,
                y1 = sy,
                z1 = sz,
                x2 = target.x,
                y2 = target.y + 0.9f,
                z2 = target.z,
                r = if (overdriveTimer > 0f) 1.0f else selectedSkin.shieldR,
                g = if (overdriveTimer > 0f) 0.85f else selectedSkin.shieldG,
                b = if (overdriveTimer > 0f) 0.25f else selectedSkin.shieldB,
                width = 0.14f,
                duration = 0.14f,
            ),
        )
        target.hp -= finalDmg
        target.hitFlash = 0.65f
        soundEngine.play(SoundEffect.TURRET, 0.26f, 0.18f)
        if (target.hp <= 0f) {
            handleEnemyKilled(target)
            enemies.remove(target)
        }
    }

    private fun stepEnemies(dt: Float) {
        val it = enemies.iterator()
        while (it.hasNext()) {
            val e = it.next()
            e.hitFlash = (e.hitFlash - dt * 4.5f).coerceAtLeast(0f)
            if (e.freezeTimer > 0f) e.freezeTimer = (e.freezeTimer - dt).coerceAtLeast(0f)
            if (e.stunTimer > 0f) {
                e.stunTimer -= dt
                continue
            }

            val slowMult = if (e.freezeTimer > 0f) 0.35f else 1.0f
            e.animPhase += dt * slowMult * (if (e.archetype == EnemyArchetype.ARACHNID) 11f else 5.2f)
            val dx = TerrainHeightfield.SILO_X - e.x
            val dz = TerrainHeightfield.SILO_Z - e.z
            val dist = sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f)
            e.yaw = atan2(dx, dz)

            val onboardingSpeedMult = if (onboardingStep != null) 0.62f else 1.0f
            val aerialOpMult =
                if (e.archetype.isAerial) {
                    activeDailyOperation?.modifier?.aerialSpeedMult ?: 1.0f
                } else {
                    1.0f
                }
            val speedScale =
                waveSpeedMultiplier(wave) *
                    (if (hasMutator(WaveMutator.SWARM_SURGE)) 1.15f else 1.0f) *
                    (e.eliteTrait?.speedMult ?: 1.0f)
            val speed = e.archetype.speed * difficulty.enemySpeedMultiplier * aerialOpMult * speedScale * slowMult * onboardingSpeedMult
            if (e.archetype.isAerial) {
                val strafe = sin(worldTime * 1.8f + e.id) * 4.5f * e.strafeSign
                val dirX = dx / dist
                val dirZ = dz / dist
                val moveZ = if (dist > e.archetype.attackRange) speed else 0.8f
                e.x =
                    (e.x + (dirX * moveZ + strafe * 0.4f) * dt).coerceIn(
                        TerrainHeightfield.PLAYABLE_MIN_X,
                        TerrainHeightfield.PLAYABLE_MAX_X,
                    )
                e.z += dirZ * moveZ * dt
                val gY = TerrainHeightfield.getHeight(e.x, e.z)
                e.groundY = gY
                e.y = gY + 5.8f + sin(worldTime * 3.1f + e.id) * 0.8f

                if (particles.size < 220 && Random.nextFloat() < 0.6f) {
                    particles.add(
                        DebrisParticle(
                            x = e.x,
                            y = e.y,
                            z = e.z - 0.8f,
                            vx = 0f,
                            vy = 0f,
                            vz = -1.5f,
                            size = 0.26f,
                            r = 0.90f,
                            g = 0.22f,
                            b = 0.98f,
                            lifetime = 0.32f,
                            affectedByGravity = false,
                        ),
                    )
                }
            } else if (dist > e.archetype.attackRange) {
                e.x = (e.x + (dx / dist) * speed * dt).coerceIn(TerrainHeightfield.PLAYABLE_MIN_X, TerrainHeightfield.PLAYABLE_MAX_X)
                e.z += (dz / dist) * speed * dt
                val gY = TerrainHeightfield.getHeight(e.x, e.z)
                e.groundY = gY
                e.y = gY
            } else {
                val gY = TerrainHeightfield.getHeight(e.x, e.z)
                e.groundY = gY
                e.y = gY
            }

            if (dist <= e.archetype.attackRange + 1.2f) {
                e.attackCooldown -= dt * slowMult
                if (e.archetype.isBoss && e.attackCooldown in 0.01f..0.75f) {
                    e.telegraphTimer = 0.75f - e.attackCooldown
                } else {
                    e.telegraphTimer = 0f
                }
                if (e.attackCooldown <= 0f) {
                    val baseCd =
                        when (e.archetype) {
                            EnemyArchetype.ARACHNID -> 1.35f
                            EnemyArchetype.VIPER -> 1.5f
                            EnemyArchetype.IRONCLAD -> 1.9f
                            EnemyArchetype.MORTAR -> 2.7f
                            EnemyArchetype.COLOSSUS -> 1.95f
                        }
                    val cadenceMult = waveAttackCadenceMultiplier(wave) * (e.eliteTrait?.cadenceMult ?: 1.0f)
                    e.attackCooldown = (baseCd / cadenceMult).coerceAtLeast(0.55f)
                    fireEnemyAttack(e)
                }
            }
        }
    }

    private fun fireEnemyAttack(e: EnemyUnit) {
        val sx = e.x
        val sy = e.y + if (e.archetype.isBoss) 3.4f else 1.2f
        val sz = e.z
        val tx = TerrainHeightfield.SILO_X + (runRandom.nextFloat() - 0.5f) * 2.4f
        val ty = 1.6f + runRandom.nextFloat() * 1.4f
        val tz = TerrainHeightfield.SILO_Z + (runRandom.nextFloat() - 0.5f) * 2.4f

        val scaledDamage = e.archetype.damagePerHit * waveDamageMultiplier(wave)
        if (e.archetype == EnemyArchetype.COLOSSUS || e.archetype == EnemyArchetype.VIPER) {
            tracers.add(
                BeamTracer(
                    x1 = sx,
                    y1 = sy,
                    z1 = sz,
                    x2 = tx,
                    y2 = ty,
                    z2 = tz,
                    r = 1.0f,
                    g = 0.22f,
                    b = 0.30f,
                    width = if (e.archetype.isBoss) 0.42f else 0.16f,
                    duration = 0.28f,
                ),
            )
            damageSilo(scaledDamage, sx, sy, sz, DefeatSource.fromArchetype(e.archetype))
        } else {
            enemyShots.add(
                EnemyShot(
                    x = sx,
                    y = sy,
                    z = sz,
                    startX = sx,
                    startY = sy,
                    startZ = sz,
                    targetX = tx,
                    targetY = ty,
                    targetZ = tz,
                    duration = if (e.archetype == EnemyArchetype.MORTAR) 1.35f else 0.55f,
                    damage = scaledDamage,
                    isLaserBolt = e.archetype != EnemyArchetype.MORTAR,
                    source = DefeatSource.fromArchetype(e.archetype),
                ),
            )
        }
    }

    private fun stepEnemyShots(dt: Float) {
        val it = enemyShots.iterator()
        while (it.hasNext()) {
            val s = it.next()
            s.elapsed += dt
            val t = (s.elapsed / s.duration).coerceIn(0f, 1f)
            s.x = s.startX + (s.targetX - s.startX) * t
            s.z = s.startZ + (s.targetZ - s.startZ) * t
            val arc = if (s.isLaserBolt) 0.8f else 7.5f
            s.y = s.startY + (s.targetY - s.startY) * t + 4f * arc * t * (1f - t)
            if (t >= 1f) {
                damageSilo(s.damage, s.startX, s.startY, s.startZ, s.source)
                it.remove()
            }
        }
    }

    private fun damageSilo(
        amount: Float,
        fromX: Float,
        fromY: Float,
        fromZ: Float,
        source: DefeatSource,
    ) {
        if (phase != GamePhase.PLAYING) return
        shieldRegenDelay = if (hasMutator(WaveMutator.ION_SQUALL)) 4.0f else 3.0f

        val dx = fromX - TerrainHeightfield.SILO_X
        val dy = (fromY - 1.5f).coerceAtLeast(0.4f)
        val dz = fromZ - TerrainHeightfield.SILO_Z
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.01f)
        shieldRipples.add(ShieldRipple(dx / len, dy / len, dz / len))

        if (shield > 0f) {
            val absorbed = minOf(shield, amount)
            shield -= absorbed
            val overflow = amount - absorbed
            if (overflow > 0f) hull -= overflow
            soundEngine.play(SoundEffect.SHIELD_HIT, 0.62f, 0.14f)
        } else {
            hull -= amount
            soundEngine.play(SoundEffect.EXPLOSION, 0.72f, 0.1f)
            triggerCameraShake(0.65f)
        }
        soundEngine.triggerHaptic(HapticEvent.SHIELD_HIT)

        if (onboardingStep != null) {
            val minHull = maxHull * 0.5f
            if (hull < minHull) hull = minHull
        }

        if (hull <= 0f) {
            hull = 0f
            defeatSource = source
            triggerGameOver()
        }
    }

    private fun stepSupplyPods(dt: Float) {
        supplyPodTimer -= dt
        if (supplyPodTimer <= 0f && supplyPods.size < 2) {
            supplyPodTimer = (runRandom.nextFloat() * 7f + 10f) / selectedMap.supplyPodRateMultiplier.coerceAtLeast(0.1f)
            val x = runRandom.nextFloat() * 24f - 12f
            val z = runRandom.nextFloat() * -24f - 3f
            val gy = TerrainHeightfield.getHeight(x, z)
            supplyPods.add(SupplyPod(id = nextEntityId++, x = x, y = gy + 22f, z = z, groundY = gy))
            showCallout("SUPPLY POD INBOUND — BLAST FOR CHAIN EMP")
        }

        val it = supplyPods.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.pulsePhase += dt * 4.5f
            if (!p.landed) {
                p.y -= dt * 7.5f
                if (p.y <= p.groundY) {
                    p.y = p.groundY
                    p.landed = true
                }
            } else {
                p.lifetime -= dt
                if (p.lifetime <= 0f) it.remove()
            }
        }
    }

    private fun checkSupplyPodsInRadius(
        cx: Float,
        cz: Float,
        radius: Float,
    ) {
        val it = supplyPods.iterator()
        while (it.hasNext()) {
            val pod = it.next()
            if (distXZ(cx, cz, pod.x, pod.z) <= radius + 1.5f) {
                val bonusMult = 1f + stacks(UpgradeId.POD_OVERCHARGE) * 0.50f
                val blastR = 10.0f * bonusMult
                val blastDmg = 105f * bonusMult
                shockwaves.add(ShockwaveRing(pod.x, pod.y + 0.5f, pod.z, blastR * 1.45f, 0.78f, 0.25f, 1.0f, 0.78f))
                spawnExplosionVfx(pod.x, pod.y + 0.5f, pod.z, 5.5f, 0.35f, 1.0f, 0.82f)
                damageEnemiesInRadius(pod.x, pod.y, pod.z, blastR, blastDmg, WarheadKind.CRYO)
                shield = (shield + 32f).coerceAtMost(maxShield)
                gainSuperweaponCharge(30f * bonusMult)
                addScore(180)
                spawnFloatingText("SUPPLY BLAST +SHIELD!", pod.x, pod.y + 2.8f, pod.z, 0xFF2AF5A8, isLarge = true)
                showCallout("SUPPLY POD DETONATED! +SHIELD & CHARGE")
                soundEngine.play(SoundEffect.SUPPLY_POD, 0.95f, 0.06f)
                soundEngine.triggerHaptic(HapticEvent.EMP_PULSE)
                it.remove()
            }
        }
    }

    private fun stepMeteors(dt: Float) {
        val lateMeteorScale = ((wave - 5).coerceAtLeast(0) * 0.035f).coerceAtMost(0.45f)
        val bombardmentBoost = if (hasMutator(WaveMutator.HEAVY_BOMBARDMENT)) 0.72f else 1.0f
        if (!meteorStormActive) {
            meteorStormTimer -= dt
            if (meteorStormTimer <= 0f && enemies.isNotEmpty()) {
                meteorStormActive = true
                meteorStormTimer = (9.5f + ((wave - 5).coerceAtLeast(0) * 0.25f).coerceAtMost(4.0f)) *
                    (if (hasMutator(WaveMutator.HEAVY_BOMBARDMENT)) 1.15f else 1.0f)
                meteorDropTimer = 0.4f
                showCallout("METEOR STORM DETECTED")
                soundEngine.play(SoundEffect.BOSS_ALARM, 0.65f, 0.25f)
            }
        } else {
            meteorStormTimer -= dt
            meteorDropTimer -= dt
            if (meteorDropTimer <= 0f) {
                val baseDrop = runRandom.nextFloat() * 0.9f + 0.95f
                meteorDropTimer = (baseDrop * (1f - lateMeteorScale * 0.85f) * bombardmentBoost).coerceAtLeast(0.45f)
                val tx = runRandom.nextFloat() * 26f - 13f
                val tz = runRandom.nextFloat() * -32f + 10f
                val ty = TerrainHeightfield.getHeight(tx, tz)
                meteors.add(
                    MeteorStrike(
                        id = nextEntityId++,
                        targetX = tx,
                        targetY = ty,
                        targetZ = tz,
                        startX = tx - 14f,
                        startY = ty + 34f,
                        startZ = tz - 16f,
                        duration = 2.35f,
                    ),
                )
            }
            if (meteorStormTimer <= 0f) {
                meteorStormActive = false
                val baseCooldown = runRandom.nextFloat() * 11f + 13f
                meteorStormTimer = (baseCooldown * (1f - lateMeteorScale) * bombardmentBoost).coerceAtLeast(5.5f)
            }
        }

        val it = meteors.iterator()
        while (it.hasNext()) {
            val met = it.next()
            met.elapsed += dt
            val t = (met.elapsed / met.duration).coerceIn(0f, 1f)
            val eased = t * t
            met.x = met.startX + (met.targetX - met.startX) * eased
            met.y = met.startY + (met.targetY - met.startY) * eased
            met.z = met.startZ + (met.targetZ - met.startZ) * eased

            if (particles.size < 230) {
                particles.add(
                    DebrisParticle(
                        x = met.x,
                        y = met.y,
                        z = met.z,
                        vx = (Random.nextFloat() - 0.5f) * 2f,
                        vy = Random.nextFloat() * 2f,
                        vz = (Random.nextFloat() - 0.5f) * 2f,
                        size = 0.45f,
                        r = 1.0f,
                        g = 0.42f,
                        b = 0.12f,
                        lifetime = 0.35f,
                        affectedByGravity = false,
                    ),
                )
            }

            if (t >= 1f) {
                spawnExplosionVfx(met.targetX, met.targetY, met.targetZ, 6.4f, 1.0f, 0.36f, 0.12f)
                addCrater(met.targetX, met.targetZ, 4.6f)
                triggerCameraShake(0.72f)
                applySplashImpact(
                    met.targetX,
                    met.targetY,
                    met.targetZ,
                    6.8f,
                    95f,
                    WarheadKind.STANDARD,
                    podRadius = 6.2f,
                    depotRadius = 6.5f,
                )
                if (distXZ(met.targetX, met.targetZ, TerrainHeightfield.SILO_X, TerrainHeightfield.SILO_Z) < 7.8f) {
                    damageSilo(22f, met.targetX, met.targetY + 2f, met.targetZ, DefeatSource.METEOR_STRIKE)
                }
                soundEngine.play(SoundEffect.EXPLOSION, 0.9f, 0.1f)
                soundEngine.triggerHaptic(HapticEvent.EXPLOSION)
                it.remove()
            }
        }
    }

    @VisibleForTesting
    internal fun openUpgradeDraft() {
        val standard = eligibleStandardUpgrades().shuffled(runRandom)
        currentUpgradeChoices =
            if (standard.size >= 3) {
                standard.take(3)
            } else {
                standard + OverclockCatalog.all.shuffled(runRandom).take(3 - standard.size)
            }
        draftRerollsRemaining = 1
        phase = GamePhase.UPGRADE_DRAFT
        pointerActive = false
        clearBufferedFire()
        if (orbitalLaserActive && orbitalLaserRemaining > 0f) {
            val refundFraction = (orbitalLaserRemaining / 4.8f).coerceIn(0f, 1f)
            val refund = refundFraction * SuperweaponType.ORBITAL_LASER.chargeRequired
            laserCharge = (laserCharge + refund).coerceAtMost(SuperweaponType.ORBITAL_LASER.chargeRequired)
        }
        orbitalLaserActive = false
        orbitalLaserRemaining = 0f
        soundEngine.stopOrbitalLaserLoop()
        enemyShots.clear()
        meteors.clear()
        meteorStormActive = false
        soundEngine.play(SoundEffect.UPGRADE_CHIME, 0.75f, 0.05f)
        emitHudNow()
        captureCheckpointLocked()?.let { listener?.onCheckpointReady(it) }
    }

    @VisibleForTesting
    internal fun triggerGameOverForTest() {
        triggerGameOver()
    }

    private fun triggerGameOver() {
        phase = GamePhase.GAME_OVER
        pointerActive = false
        orbitalLaserActive = false
        orbitalLaserRemaining = 0f
        soundEngine.stopOrbitalLaserLoop()
        overdriveTimer = 0f
        triggerCameraShake(1.8f)
        triggerFlash(0.7f)
        spawnExplosionVfx(TerrainHeightfield.SILO_X, 2.2f, TerrainHeightfield.SILO_Z, 11f, 1.0f, 0.42f, 0.12f)
        soundEngine.play(SoundEffect.NUKE, 0.95f, 0.05f)
        soundEngine.triggerHaptic(HapticEvent.ATOM_NUKE)
        emitHudNow()
        if (!runRecorded) {
            runRecorded = true
            listener?.onRunEnded(activeRunId, score, wave, kills, bossesDefeated, difficulty, selectedSkin, selectedMap)
        }
    }

    private fun spawnExplosionVfx(
        x: Float,
        y: Float,
        z: Float,
        radius: Float,
        r: Float,
        g: Float,
        b: Float,
    ) {
        explosions.add(ExplosionVfx(x, y, z, radius, 0.74f, r, g, b))
        shockwaves.add(ShockwaveRing(x, y + 0.2f, z, radius * 1.95f, 0.54f, r, g, b))
        spawnExplosionDebris(x, y, z, 16, radius * 2.3f)
    }

    private fun spawnExplosionDebris(
        x: Float,
        y: Float,
        z: Float,
        count: Int,
        speed: Float,
    ) {
        repeat(count) {
            if (particles.size >= 250) return
            val ang = Random.nextFloat() * 6.283f
            val spd = (0.35f + Random.nextFloat() * 0.85f) * speed
            val hot = Random.nextFloat() < 0.62f
            particles.add(
                DebrisParticle(
                    x = x,
                    y = y + 0.35f,
                    z = z,
                    vx = cos(ang) * spd,
                    vy = (0.5f + Random.nextFloat() * 0.9f) * speed * 0.85f,
                    vz = sin(ang) * spd,
                    size = Random.nextFloat() * 0.28f + 0.16f,
                    r = if (hot) 1.0f else 0.14f,
                    g = if (hot) 0.56f else 0.13f,
                    b = if (hot) 0.14f else 0.13f,
                    lifetime = Random.nextFloat() * 0.55f + 0.45f,
                    affectedByGravity = true,
                ),
            )
        }
    }

    private fun spawnFloatingText(
        text: String,
        x: Float,
        y: Float,
        z: Float,
        colorHex: Long,
        isLarge: Boolean = false,
    ) {
        if (floatingTexts.size >= 14) floatingTexts.removeAt(0)
        floatingTexts.add(FloatingTextEvent(nextEntityId++, text, x, y, z, colorHex, isLarge))
    }

    private inline fun <T> advanceAndExpire(
        items: MutableList<T>,
        dt: Float,
        getElapsed: (T) -> Float,
        setElapsed: (T, Float) -> Unit,
        getDuration: (T) -> Float,
    ) {
        val it = items.iterator()
        while (it.hasNext()) {
            val item = it.next()
            val nextElapsed = getElapsed(item) + dt
            setElapsed(item, nextElapsed)
            if (nextElapsed >= getDuration(item)) it.remove()
        }
    }

    private fun updateVfx(dt: Float) {
        advanceAndExpire(explosions, dt, { it.elapsed }, { it, v -> it.elapsed = v }, { it.duration })
        advanceAndExpire(shockwaves, dt, { it.elapsed }, { it, v -> it.elapsed = v }, { it.duration })

        val pIt = particles.iterator()
        while (pIt.hasNext()) {
            val p = pIt.next()
            p.elapsed += dt
            if (p.elapsed >= p.lifetime) {
                pIt.remove()
                continue
            }
            if (p.affectedByGravity) p.vy -= 22f * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt
        }

        advanceAndExpire(tracers, dt, { it.elapsed }, { it, v -> it.elapsed = v }, { it.duration })
        advanceAndExpire(reticles, dt, { it.elapsed }, { it, v -> it.elapsed = v }, { it.duration })
        advanceAndExpire(floatingTexts, dt, { it.elapsed }, { it, v -> it.elapsed = v }, { it.duration })

        for (c in craters) c.heat = (c.heat - dt * 0.14f).coerceAtLeast(0f)
        updateShieldRipples(dt)
    }

    private fun updateShieldRipples(dt: Float) {
        advanceAndExpire(shieldRipples, dt, { it.elapsed }, { it, v -> it.elapsed = v }, { it.duration })
    }

    private fun addCrater(
        x: Float,
        z: Float,
        radius: Float,
    ) {
        if (craters.size >= 14) craters.removeAt(0)
        craters.add(ScorchCrater(x, z, radius, 1.0f))
    }

    private fun gainSuperweaponCharge(amount: Float) {
        val mult = computeSuperweaponChargeMultiplier()
        empCharge = (empCharge + amount * mult).coerceAtMost(SuperweaponType.EMP_PULSE.chargeRequired)
        laserCharge = (laserCharge + amount * mult).coerceAtMost(SuperweaponType.ORBITAL_LASER.chargeRequired)
        nukeCharge = (nukeCharge + amount * mult).coerceAtMost(SuperweaponType.ATOM_STRIKE.chargeRequired)
    }

    private fun addScore(points: Int) {
        val od = if (overdriveTimer > 0f) 2.0f else 1.0f
        val opBonus = 1.0f + (activeDailyOperation?.scoreBonusPercent ?: 0) / 100f
        score += (points * difficulty.scoreMultiplier * selectedMap.scoreMultiplier * opBonus * od).toInt()
    }

    private fun showCallout(text: String) {
        calloutBanner = text
        calloutTimer = 2.4f
    }

    private fun stacks(id: UpgradeId): Int = upgradeStacks[id] ?: 0

    private fun applyWeatherTarget(
        phase: WeatherPhase,
        instant: Boolean,
    ) {
        weatherPhase = phase
        val dst = if (instant) atmosphere else targetAtmosphere
        when (phase) {
            WeatherPhase.CANYON_NOON -> {
                dst.sunDirX = 0.42f
                dst.sunDirY = 0.76f
                dst.sunDirZ = 0.49f
                dst.sunR = 1.0f
                dst.sunG = 0.90f
                dst.sunB = 0.74f
                dst.sunIntensity = 3.5f
                dst.skyZenithR = 0.16f
                dst.skyZenithG = 0.28f
                dst.skyZenithB = 0.46f
                dst.skyHorizonR = 0.92f
                dst.skyHorizonG = 0.62f
                dst.skyHorizonB = 0.38f
                dst.fogR = 0.78f
                dst.fogG = 0.49f
                dst.fogB = 0.30f
                dst.fogDensity = 0.011f
                dst.ambientSkyR = 0.38f
                dst.ambientSkyG = 0.40f
                dst.ambientSkyB = 0.48f
                dst.ambientGroundR = 0.36f
                dst.ambientGroundG = 0.20f
                dst.ambientGroundB = 0.11f
                dst.dustIntensity = 0.28f
            }

            WeatherPhase.CRIMSON_DUSK -> {
                dst.sunDirX = -0.68f
                dst.sunDirY = 0.34f
                dst.sunDirZ = -0.64f
                dst.sunR = 1.0f
                dst.sunG = 0.46f
                dst.sunB = 0.22f
                dst.sunIntensity = 3.2f
                dst.skyZenithR = 0.14f
                dst.skyZenithG = 0.10f
                dst.skyZenithB = 0.24f
                dst.skyHorizonR = 0.96f
                dst.skyHorizonG = 0.38f
                dst.skyHorizonB = 0.20f
                dst.fogR = 0.68f
                dst.fogG = 0.29f
                dst.fogB = 0.18f
                dst.fogDensity = 0.014f
                dst.ambientSkyR = 0.32f
                dst.ambientSkyG = 0.20f
                dst.ambientSkyB = 0.28f
                dst.ambientGroundR = 0.28f
                dst.ambientGroundG = 0.12f
                dst.ambientGroundB = 0.08f
                dst.dustIntensity = 0.45f
            }

            WeatherPhase.SANDSTORM -> {
                dst.sunDirX = 0.32f
                dst.sunDirY = 0.62f
                dst.sunDirZ = 0.71f
                dst.sunR = 0.96f
                dst.sunG = 0.68f
                dst.sunB = 0.38f
                dst.sunIntensity = 2.4f
                dst.skyZenithR = 0.48f
                dst.skyZenithG = 0.32f
                dst.skyZenithB = 0.18f
                dst.skyHorizonR = 0.85f
                dst.skyHorizonG = 0.56f
                dst.skyHorizonB = 0.30f
                dst.fogR = 0.76f
                dst.fogG = 0.48f
                dst.fogB = 0.25f
                dst.fogDensity = 0.021f
                dst.ambientSkyR = 0.48f
                dst.ambientSkyG = 0.34f
                dst.ambientSkyB = 0.20f
                dst.ambientGroundR = 0.38f
                dst.ambientGroundG = 0.22f
                dst.ambientGroundB = 0.11f
                dst.dustIntensity = 1.0f
            }

            WeatherPhase.TACTICAL_NIGHT -> {
                dst.sunDirX = -0.35f
                dst.sunDirY = 0.78f
                dst.sunDirZ = 0.51f
                dst.sunR = 0.48f
                dst.sunG = 0.62f
                dst.sunB = 0.95f
                dst.sunIntensity = 1.55f
                dst.skyZenithR = 0.03f
                dst.skyZenithG = 0.05f
                dst.skyZenithB = 0.11f
                dst.skyHorizonR = 0.10f
                dst.skyHorizonG = 0.16f
                dst.skyHorizonB = 0.28f
                dst.fogR = 0.07f
                dst.fogG = 0.11f
                dst.fogB = 0.20f
                dst.fogDensity = 0.014f
                dst.ambientSkyR = 0.12f
                dst.ambientSkyG = 0.17f
                dst.ambientSkyB = 0.28f
                dst.ambientGroundR = 0.08f
                dst.ambientGroundG = 0.07f
                dst.ambientGroundB = 0.10f
                dst.dustIntensity = 0.22f
            }
        }
        // Blend biome signature sky/fog tint for each of the 5 operational theaters
        val m = selectedMap
        dst.skyZenithR = (dst.skyZenithR * m.skyTintR).coerceIn(0.02f, 1.0f)
        dst.skyZenithG = (dst.skyZenithG * m.skyTintG).coerceIn(0.02f, 1.0f)
        dst.skyZenithB = (dst.skyZenithB * m.skyTintB).coerceIn(0.02f, 1.0f)
        dst.skyHorizonR = (dst.skyHorizonR * m.skyTintR).coerceIn(0.04f, 1.0f)
        dst.skyHorizonG = (dst.skyHorizonG * m.skyTintG).coerceIn(0.04f, 1.0f)
        dst.skyHorizonB = (dst.skyHorizonB * m.skyTintB).coerceIn(0.04f, 1.0f)
        dst.fogR = (dst.fogR * m.fogTintR).coerceIn(0.03f, 0.96f)
        dst.fogG = (dst.fogG * m.fogTintG).coerceIn(0.03f, 0.96f)
        dst.fogB = (dst.fogB * m.fogTintB).coerceIn(0.03f, 0.96f)
        if (instant) applyWeatherTarget(phase, instant = false)
    }

    private fun updateAtmosphere(dt: Float) {
        val k = (dt * 0.65f).coerceIn(0f, 1f)

        fun lerp(
            a: Float,
            b: Float,
        ) = a + (b - a) * k
        atmosphere.sunDirX = lerp(atmosphere.sunDirX, targetAtmosphere.sunDirX)
        atmosphere.sunDirY = lerp(atmosphere.sunDirY, targetAtmosphere.sunDirY)
        atmosphere.sunDirZ = lerp(atmosphere.sunDirZ, targetAtmosphere.sunDirZ)
        atmosphere.sunR = lerp(atmosphere.sunR, targetAtmosphere.sunR)
        atmosphere.sunG = lerp(atmosphere.sunG, targetAtmosphere.sunG)
        atmosphere.sunB = lerp(atmosphere.sunB, targetAtmosphere.sunB)
        atmosphere.sunIntensity = lerp(atmosphere.sunIntensity, targetAtmosphere.sunIntensity)
        atmosphere.skyZenithR = lerp(atmosphere.skyZenithR, targetAtmosphere.skyZenithR)
        atmosphere.skyZenithG = lerp(atmosphere.skyZenithG, targetAtmosphere.skyZenithG)
        atmosphere.skyZenithB = lerp(atmosphere.skyZenithB, targetAtmosphere.skyZenithB)
        atmosphere.skyHorizonR = lerp(atmosphere.skyHorizonR, targetAtmosphere.skyHorizonR)
        atmosphere.skyHorizonG = lerp(atmosphere.skyHorizonG, targetAtmosphere.skyHorizonG)
        atmosphere.skyHorizonB = lerp(atmosphere.skyHorizonB, targetAtmosphere.skyHorizonB)
        atmosphere.fogR = lerp(atmosphere.fogR, targetAtmosphere.fogR)
        atmosphere.fogG = lerp(atmosphere.fogG, targetAtmosphere.fogG)
        atmosphere.fogB = lerp(atmosphere.fogB, targetAtmosphere.fogB)
        atmosphere.fogDensity = lerp(atmosphere.fogDensity, targetAtmosphere.fogDensity)
        atmosphere.ambientSkyR = lerp(atmosphere.ambientSkyR, targetAtmosphere.ambientSkyR)
        atmosphere.ambientSkyG = lerp(atmosphere.ambientSkyG, targetAtmosphere.ambientSkyG)
        atmosphere.ambientSkyB = lerp(atmosphere.ambientSkyB, targetAtmosphere.ambientSkyB)
        atmosphere.ambientGroundR = lerp(atmosphere.ambientGroundR, targetAtmosphere.ambientGroundR)
        atmosphere.ambientGroundG = lerp(atmosphere.ambientGroundG, targetAtmosphere.ambientGroundG)
        atmosphere.ambientGroundB = lerp(atmosphere.ambientGroundB, targetAtmosphere.ambientGroundB)
        atmosphere.dustIntensity = lerp(atmosphere.dustIntensity, targetAtmosphere.dustIntensity)
    }

    private fun clearDynamicEntities() {
        enemies.clear()
        missiles.clear()
        enemyShots.clear()
        supplyPods.clear()
        fuelDepots.clear()
        meteors.clear()
        explosions.clear()
        shockwaves.clear()
        particles.clear()
        tracers.clear()
        craters.clear()
        shieldRipples.clear()
        reticles.clear()
        floatingTexts.clear()
        pendingSpawns.clear()
        pendingVolatileBlasts.clear()
    }

    private fun advanceOnboardingTo(next: OnboardingStep) {
        onboardingStep = next
        soundEngine.play(SoundEffect.UPGRADE_CHIME, 0.65f, 0.04f)
        when (next) {
            OnboardingStep.CRYO_SHATTER -> {
                if (enemies.none { it.archetype == EnemyArchetype.IRONCLAD }) {
                    val x = 2.5f
                    val z = -22f
                    val y = TerrainHeightfield.getHeight(x, z)
                    val hp = EnemyArchetype.IRONCLAD.baseHp * difficulty.enemyHpMultiplier
                    enemies.add(
                        EnemyUnit(
                            id = nextEntityId++,
                            archetype = EnemyArchetype.IRONCLAD,
                            x = x,
                            y = y,
                            z = z,
                            hp = hp,
                            maxHp = hp,
                            attackCooldown = 1.6f,
                        ),
                    )
                }
            }

            OnboardingStep.FUEL_DEPOT -> {
                if (fuelDepots.isEmpty()) {
                    ensureOnboardingFuelDepot()
                }
            }

            OnboardingStep.SUPERWEAPON -> {
                empCharge = SuperweaponType.EMP_PULSE.chargeRequired
            }

            OnboardingStep.DRAG_FIRE -> {
                Unit
            }
        }
        emitHudNow()
    }

    private fun completeOnboarding() {
        onboardingStep = null
        onboardingDragSalvosFired = 0
        pointerDraggedDuringTouch = false
        tutorialCompleted = true
        showCallout("COMBAT TRAINING COMPLETE!")
        soundEngine.play(SoundEffect.UPGRADE_CHIME, 0.85f, 0.03f)
        emitHudNow()
        listener?.onOnboardingCompleted()
    }

    private fun ensureOnboardingFuelDepot() {
        val x = 4.5f
        val z = -13.5f
        fuelDepots.add(
            FuelDepot(
                id = nextEntityId++,
                x = x,
                y = TerrainHeightfield.getHeight(x, z),
                z = z,
                pulsePhase = 0f,
            ),
        )
    }

    private fun replenishOnboardingTargets() {
        val archetype =
            when (onboardingStep) {
                OnboardingStep.CRYO_SHATTER -> EnemyArchetype.IRONCLAD
                else -> EnemyArchetype.ARACHNID
            }
        pendingSpawns.addLast(SpawnEntry(archetype, null))
        pendingSpawns.addLast(SpawnEntry(EnemyArchetype.ARACHNID, null))
        spawnTimer = 0.25f
    }

    private fun buildOnboardingUiState(projector: ((Float, Float, Float, FloatArray) -> Boolean)?): OnboardingUiState? {
        val step = onboardingStep ?: return null
        if (phase != GamePhase.PLAYING && phase != GamePhase.PAUSED) return null
        return when (step) {
            OnboardingStep.DRAG_FIRE -> {
                OnboardingUiState(
                    step = step,
                    promptText = "HOLD & DRAG ACROSS THE BATTLEFIELD TO FIRE HE SALVOS",
                    highlightedWarhead = WarheadMode.THERMOBARIC,
                )
            }

            OnboardingStep.CRYO_SHATTER -> {
                val frozenTarget = enemies.firstOrNull { it.freezeTimer > 0f }
                val callout =
                    if (frozenTarget != null && projector != null && phase == GamePhase.PLAYING) {
                        val yOff = if (frozenTarget.archetype == EnemyArchetype.IRONCLAD) 3.8f else 2.4f
                        if (projector(frozenTarget.x, frozenTarget.y + yOff, frozenTarget.z, scratchProj)) {
                            ProjectedTacticalCallout(
                                label = "FROZEN • FIRE RAIL",
                                screenX = scratchProj[0],
                                screenY = scratchProj[1],
                                isPulsingRing = false,
                                accentHex = 0xFF2CE6FF,
                            )
                        } else {
                            null
                        }
                    } else {
                        null
                    }
                OnboardingUiState(
                    step = step,
                    promptText =
                        if (frozenTarget != null) {
                            "TARGET FROZEN — FIRE RAIL OR HE FOR +55% SHATTER CRIT"
                        } else {
                            "TAP CRYO TO FREEZE, THEN FIRE RAIL FOR +55% SHATTER CRIT"
                        },
                    highlightedWarhead = if (frozenTarget != null) WarheadMode.RAIL_LANCE else WarheadMode.CRYO_SHATTER,
                    worldCallout = callout,
                )
            }

            OnboardingStep.FUEL_DEPOT -> {
                val depot = fuelDepots.firstOrNull()
                val callout =
                    if (depot != null && projector != null && phase == GamePhase.PLAYING) {
                        if (projector(depot.x, depot.y + 1.2f, depot.z, scratchProj)) {
                            ProjectedTacticalCallout(
                                label = "FUEL DEPOT • DETONATE",
                                screenX = scratchProj[0],
                                screenY = scratchProj[1],
                                isPulsingRing = true,
                                accentHex = 0xFFFFB020,
                            )
                        } else {
                            null
                        }
                    } else {
                        null
                    }
                OnboardingUiState(
                    step = step,
                    promptText = "BLAST THE MARKED FUEL DEPOT FOR A CHAIN INFERNO",
                    worldCallout = callout,
                )
            }

            OnboardingStep.SUPERWEAPON -> {
                OnboardingUiState(
                    step = step,
                    promptText = "EMP CHARGED — TAP THE EMP PAD TO UNLEASH SHOCKWAVE",
                    highlightedSuperweapon = SuperweaponType.EMP_PULSE,
                )
            }
        }
    }

    fun emitHudNow() {
        val boss = enemies.firstOrNull { it.archetype.isBoss }
        val maxCd = computeFireCooldown()

        // Project 3D enemy health bars & floating damage popups into [0..1] screen coords
        val projector = screenProjector
        val bars =
            if (projector != null && phase == GamePhase.PLAYING) {
                val out = ArrayList<ProjectedEnemyBar>(12)
                for (e in enemies) {
                    if (e.hp < e.maxHp || e.freezeTimer > 0f || e.archetype.isBoss || e.isElite) {
                        val yOff =
                            if (e.archetype.isBoss) {
                                5.8f
                            } else if (e.archetype == EnemyArchetype.IRONCLAD) {
                                3.1f
                            } else {
                                1.8f
                            }
                        if (projector(e.x, e.y + yOff, e.z, scratchProj)) {
                            out.add(
                                ProjectedEnemyBar(
                                    id = e.id,
                                    screenX = scratchProj[0],
                                    screenY = scratchProj[1],
                                    hpFraction = (e.hp / e.maxHp).coerceIn(0f, 1f),
                                    isFrozen = e.freezeTimer > 0f,
                                    isBoss = e.archetype.isBoss,
                                    isElite = e.isElite,
                                    eliteTrait = e.eliteTrait,
                                ),
                            )
                        }
                        if (out.size >= 16) break
                    }
                }
                out
            } else {
                emptyList()
            }

        val popups =
            if (projector != null && phase == GamePhase.PLAYING) {
                val out = ArrayList<ProjectedFloatingText>(floatingTexts.size)
                for (ft in floatingTexts) {
                    val p = (ft.elapsed / ft.duration).coerceIn(0f, 1f)
                    if (projector(ft.worldX, ft.worldY + p * 3.0f, ft.worldZ, scratchProj)) {
                        out.add(
                            ProjectedFloatingText(
                                id = ft.id,
                                text = ft.text,
                                screenX = scratchProj[0],
                                screenY = scratchProj[1],
                                alpha = (1f - p * p).coerceIn(0f, 1f),
                                colorHex = ft.colorHex,
                                isLarge = ft.isLarge,
                            ),
                        )
                    }
                }
                out
            } else {
                emptyList()
            }

        val snapshot =
            GameHudState(
                phase = phase,
                wave = wave,
                score = score,
                kills = kills,
                bossesDefeated = bossesDefeated,
                combo = combo,
                peakCombo = peakCombo,
                overdriveActive = overdriveTimer > 0f,
                overdriveFraction = (overdriveTimer / overdriveDuration).coerceIn(0f, 1f),
                warheadMode = warheadMode,
                hull = hull,
                maxHull = maxHull,
                shield = shield,
                maxShield = maxShield,
                reloadProgress = (1f - (fireCooldown / maxCd)).coerceIn(0f, 1f),
                empCharge = (empCharge / SuperweaponType.EMP_PULSE.chargeRequired).coerceIn(0f, 1f),
                laserCharge = (laserCharge / SuperweaponType.ORBITAL_LASER.chargeRequired).coerceIn(0f, 1f),
                nukeCharge = (nukeCharge / SuperweaponType.ATOM_STRIKE.chargeRequired).coerceIn(0f, 1f),
                orbitalLaserActive = orbitalLaserActive,
                orbitalLaserAutoSweep = orbitalLaserAutoSweep,
                reticleActive = reticleActive,
                reticleX = reticleX,
                reticleZ = reticleZ,
                lockedTargetLabel = lockedTargetLabel,
                lockedTargetIndex = lockedTargetIndex,
                availableTargetCount = availableTargetCount,
                activeBossName = boss?.archetype?.label,
                activeBossHpFraction = if (boss != null) (boss.hp / boss.maxHp).coerceIn(0f, 1f) else 0f,
                meteorStormActive = meteorStormActive,
                waveEnemiesRemaining = enemies.size + pendingSpawns.size,
                waveBannerText = waveBannerText,
                upgradeChoices = currentUpgradeChoices,
                activeUpgrades = activeUpgradesSnapshot,
                draftRerollsRemaining = draftRerollsRemaining,
                canRerollDraft = canRerollCurrentDraft(),
                canUseRewardedReroll = canUseRewardedDraftReroll(),
                canUseSecondWindRevive = phase == GamePhase.GAME_OVER && !secondWindUsedThisRun,
                debriefAtomCoresEarned = if (phase == GamePhase.GAME_OVER) computeDebriefAtomCores() else 0,
                runId = currentRunId,
                selectedSkin = selectedSkin,
                selectedShip = selectedShip,
                selectedMap = selectedMap,
                activeSeed = activeSeed,
                autoRandomizeDistrict = autoRandomizeDistrict,
                difficulty = difficulty,
                activeDailyOperation = activeDailyOperation,
                isNewHighScore = isNewHighScore,
                newlyUnlockedSkins = newlyUnlockedSkins,
                lastRunAlloyEarned = lastRunAlloyEarned,
                newlyCompletedContractTitles = newlyCompletedContractTitles,
                streakAdvancedToDay = streakAdvancedToDay,
                dailyOpBonusCredits = dailyOpBonusCredits,
                newlyUnlockedBadges = newlyUnlockedBadges,
                defeatSource = defeatSource,
                calloutBanner = calloutBanner,
                chargingNotice = chargingNotice,
                salvosFiredInRun = salvosFiredInRun,
                bufferedFireActive = hasBufferedFire,
                bufferedInputSeq = bufferedInputSeq,
                onboarding = buildOnboardingUiState(projector),
                activeMutators = activeWaveMutators,
                nextWaveMutators = computeWaveMutators(wave + 1),
            )
        val activeListener = listener
        activeListener?.onHudSnapshot(snapshot)
        activeListener?.onProjectedOverlaySnapshot(
            ProjectedOverlayState(
                projectedBars = bars,
                projectedPopups = popups,
            ),
        )
        activeListener?.onNukeFlashAlpha(nukeFlashAlpha)
    }

    private fun distXZ(
        x1: Float,
        z1: Float,
        x2: Float,
        z2: Float,
    ): Float {
        val dx = x1 - x2
        val dz = z1 - z2
        return sqrt(dx * dx + dz * dz)
    }

    private fun dist3D(
        x1: Float,
        y1: Float,
        z1: Float,
        x2: Float,
        y2: Float,
        z2: Float,
    ): Float {
        val dx = x1 - x2
        val dy = y1 - y2
        val dz = z1 - z2
        return sqrt(dx * dx + dy * dy + dz * dz)
    }
}
