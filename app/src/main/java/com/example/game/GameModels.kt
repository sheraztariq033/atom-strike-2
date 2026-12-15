package com.example.game

import com.example.data.BattleMap
import com.example.data.DailyOperationConfig
import com.example.data.DefenseShip
import com.example.data.DifficultyMode
import com.example.data.EliteTrait
import com.example.data.EnemyArchetype
import com.example.data.MilestoneBadge
import com.example.data.SiloSkin
import com.example.data.SuperweaponType
import com.example.data.UpgradeDefinition
import com.example.data.UpgradeId
import com.example.data.WarheadMode
import com.example.data.WaveMutator

enum class GamePhase {
    TITLE,
    PLAYING,
    PAUSED,
    UPGRADE_DRAFT,
    GAME_OVER,
}

enum class DefeatSource(
    val displayName: String,
    val tacticalTip: String,
    val archetype: EnemyArchetype?,
) {
    ARACHNID(
        displayName = EnemyArchetype.ARACHNID.label,
        tacticalTip = EnemyArchetype.ARACHNID.tacticalTip,
        archetype = EnemyArchetype.ARACHNID,
    ),
    IRONCLAD(
        displayName = EnemyArchetype.IRONCLAD.label,
        tacticalTip = EnemyArchetype.IRONCLAD.tacticalTip,
        archetype = EnemyArchetype.IRONCLAD,
    ),
    VIPER(
        displayName = EnemyArchetype.VIPER.label,
        tacticalTip = EnemyArchetype.VIPER.tacticalTip,
        archetype = EnemyArchetype.VIPER,
    ),
    MORTAR(
        displayName = EnemyArchetype.MORTAR.label,
        tacticalTip = EnemyArchetype.MORTAR.tacticalTip,
        archetype = EnemyArchetype.MORTAR,
    ),
    COLOSSUS(
        displayName = EnemyArchetype.COLOSSUS.label,
        tacticalTip = EnemyArchetype.COLOSSUS.tacticalTip,
        archetype = EnemyArchetype.COLOSSUS,
    ),
    METEOR_STRIKE(
        displayName = "Meteor Strike",
        tacticalTip = "Intercept falling meteors mid-air with Rail-Lance or Thermobaric HE before they impact near the silo.",
        archetype = null,
    ),
    ;

    companion object {
        fun fromArchetype(archetype: EnemyArchetype): DefeatSource =
            when (archetype) {
                EnemyArchetype.ARACHNID -> ARACHNID
                EnemyArchetype.IRONCLAD -> IRONCLAD
                EnemyArchetype.VIPER -> VIPER
                EnemyArchetype.MORTAR -> MORTAR
                EnemyArchetype.COLOSSUS -> COLOSSUS
            }
    }
}

data class ProjectedEnemyBar(
    val id: Int,
    val screenX: Float,
    val screenY: Float,
    val hpFraction: Float,
    val isFrozen: Boolean,
    val isBoss: Boolean,
    val isElite: Boolean = false,
    val eliteTrait: EliteTrait? = null,
)

data class FloatingTextEvent(
    val id: Int,
    val text: String,
    val worldX: Float,
    val worldY: Float,
    val worldZ: Float,
    val colorHex: Long,
    val isLarge: Boolean = false,
    var elapsed: Float = 0f,
    val duration: Float = 1.05f,
)

data class ProjectedFloatingText(
    val id: Int,
    val text: String,
    val screenX: Float,
    val screenY: Float,
    val alpha: Float,
    val colorHex: Long,
    val isLarge: Boolean,
)

data class ScreenRouteState(
    val phase: GamePhase = GamePhase.TITLE,
    val selectedMap: BattleMap = BattleMap.TOKYO,
    val selectedSkin: SiloSkin = SiloSkin.DESERT_VANGUARD,
    val difficulty: DifficultyMode = DifficultyMode.STANDARD,
)

data class ProjectedOverlayState(
    val projectedBars: List<ProjectedEnemyBar> = emptyList(),
    val projectedPopups: List<ProjectedFloatingText> = emptyList(),
)

enum class OnboardingStep(
    val stepNumber: Int,
    val totalSteps: Int = 4,
) {
    DRAG_FIRE(1),
    CRYO_SHATTER(2),
    FUEL_DEPOT(3),
    SUPERWEAPON(4),
}

data class ProjectedTacticalCallout(
    val label: String,
    val screenX: Float,
    val screenY: Float,
    val isPulsingRing: Boolean = false,
    val accentHex: Long = 0xFF2CE6FF,
)

data class OnboardingUiState(
    val step: OnboardingStep,
    val promptText: String,
    val highlightedWarhead: WarheadMode? = null,
    val highlightedSuperweapon: SuperweaponType? = null,
    val worldCallout: ProjectedTacticalCallout? = null,
)

data class SuperweaponChargingNotice(
    val type: SuperweaponType,
    val percent: Int,
)

data class GameHudState(
    val phase: GamePhase = GamePhase.TITLE,
    val wave: Int = 1,
    val score: Int = 0,
    val kills: Int = 0,
    val bossesDefeated: Int = 0,
    val combo: Int = 0,
    val peakCombo: Int = 0,
    val overdriveActive: Boolean = false,
    val overdriveFraction: Float = 0f,
    val warheadMode: WarheadMode = WarheadMode.THERMOBARIC,
    val hull: Float = 100f,
    val maxHull: Float = 100f,
    val shield: Float = 100f,
    val maxShield: Float = 100f,
    val reloadProgress: Float = 1f,
    val empCharge: Float = 0f,
    val laserCharge: Float = 0f,
    val nukeCharge: Float = 0f,
    val orbitalLaserActive: Boolean = false,
    val orbitalLaserAutoSweep: Boolean = false,
    val reticleActive: Boolean = false,
    val reticleX: Float = 0f,
    val reticleZ: Float = -12f,
    val lockedTargetLabel: String? = null,
    val lockedTargetIndex: Int = -1,
    val availableTargetCount: Int = 0,
    val activeBossName: String? = null,
    val activeBossHpFraction: Float = 0f,
    val meteorStormActive: Boolean = false,
    val waveEnemiesRemaining: Int = 0,
    val waveBannerText: String? = null,
    val upgradeChoices: List<UpgradeDefinition> = emptyList(),
    val activeUpgrades: Map<UpgradeId, Int> = emptyMap(),
    val draftRerollsRemaining: Int = 0,
    val canRerollDraft: Boolean = false,
    val canUseRewardedReroll: Boolean = false,
    val canUseSecondWindRevive: Boolean = false,
    val debriefAtomCoresEarned: Int = 0,
    val runId: String = "",
    val selectedSkin: SiloSkin = SiloSkin.DESERT_VANGUARD,
    val selectedShip: DefenseShip = DefenseShip.VANGUARD_SILO,
    val selectedMap: BattleMap = BattleMap.NEW_YORK,
    val activeSeed: Long = TerrainHeightfield.DEFAULT_SEED,
    val autoRandomizeDistrict: Boolean = true,
    val difficulty: DifficultyMode = DifficultyMode.STANDARD,
    val activeDailyOperation: DailyOperationConfig? = null,
    val isNewHighScore: Boolean = false,
    val newlyUnlockedSkins: List<SiloSkin> = emptyList(),
    val lastRunAlloyEarned: Int = 0,
    val newlyCompletedContractTitles: List<String> = emptyList(),
    val streakAdvancedToDay: Int? = null,
    val dailyOpBonusCredits: Int = 0,
    val newlyUnlockedBadges: List<MilestoneBadge> = emptyList(),
    val defeatSource: DefeatSource? = null,
    val calloutBanner: String? = null,
    val chargingNotice: SuperweaponChargingNotice? = null,
    val salvosFiredInRun: Int = 0,
    val bufferedFireActive: Boolean = false,
    val bufferedInputSeq: Int = 0,
    val onboarding: OnboardingUiState? = null,
    val activeMutators: List<WaveMutator> = emptyList(),
    val nextWaveMutators: List<WaveMutator> = emptyList(),
)

class EnemyUnit(
    val id: Int,
    val archetype: EnemyArchetype,
    var x: Float,
    var y: Float,
    var z: Float,
    var groundY: Float = y,
    var yaw: Float = 0f,
    var hp: Float,
    val maxHp: Float,
    var animPhase: Float = 0f,
    var attackCooldown: Float = 1.0f,
    var stunTimer: Float = 0f,
    var freezeTimer: Float = 0f,
    var hitFlash: Float = 0f,
    var strafeSign: Float = 1f,
    var telegraphTimer: Float = 0f,
    val eliteTrait: EliteTrait? = null,
) {
    val isElite: Boolean
        get() = eliteTrait != null
}

enum class WarheadKind {
    STANDARD,
    CRYO,
    RAIL,
    CLUSTER_CHILD,
    NUKE,
}

class MissileProjectile(
    val id: Int,
    val kind: WarheadKind,
    val startX: Float,
    val startY: Float,
    val startZ: Float,
    val targetX: Float,
    val targetY: Float,
    val targetZ: Float,
    val apexHeight: Float,
    val duration: Float,
    val damage: Float,
    val blastRadius: Float,
    var elapsed: Float = 0f,
    var x: Float = startX,
    var y: Float = startY,
    var z: Float = startZ,
    var dirX: Float = 0f,
    var dirY: Float = 1f,
    var dirZ: Float = 0f,
)

class EnemyShot(
    var x: Float,
    var y: Float,
    var z: Float,
    val targetX: Float,
    val targetY: Float,
    val targetZ: Float,
    val startX: Float,
    val startY: Float,
    val startZ: Float,
    val duration: Float,
    val damage: Float,
    val isLaserBolt: Boolean,
    val source: DefeatSource = DefeatSource.ARACHNID,
    var elapsed: Float = 0f,
)

class SupplyPod(
    val id: Int,
    var x: Float,
    var y: Float,
    var z: Float,
    val groundY: Float,
    var landed: Boolean = false,
    var lifetime: Float = 20f,
    var pulsePhase: Float = 0f,
)

class FuelDepot(
    val id: Int,
    val x: Float,
    val y: Float,
    val z: Float,
    var pulsePhase: Float = 0f,
)

enum class PropKind {
    BOULDER,
    RADAR_TOWER,
    SKYSCRAPER,
    BRIDGE_ARCH,
    STREET_PYLON,
    INDUSTRIAL_STACK,
    CRYSTAL_SPIRE,
    LAVA_VENT,
    ANCIENT_RUIN,
    EMPIRE_SPIRE,
    TOKYO_TOWER,
    BIG_BEN_TOWER,
    EIFFEL_TOWER,
}

class CanyonProp(
    val x: Float,
    val y: Float,
    val z: Float,
    val scaleX: Float,
    val scaleY: Float,
    val scaleZ: Float,
    val yawDeg: Float,
    val kind: PropKind,
    val accentVariant: Int = 0,
)

class MeteorStrike(
    val id: Int,
    val targetX: Float,
    val targetY: Float,
    val targetZ: Float,
    val startX: Float,
    val startY: Float,
    val startZ: Float,
    val duration: Float,
    var elapsed: Float = 0f,
    var x: Float = startX,
    var y: Float = startY,
    var z: Float = startZ,
)

class ExplosionVfx(
    val x: Float,
    val y: Float,
    val z: Float,
    val maxRadius: Float,
    val duration: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    val isNuke: Boolean = false,
    var elapsed: Float = 0f,
)

class ShockwaveRing(
    val x: Float,
    val y: Float,
    val z: Float,
    val maxRadius: Float,
    val duration: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    var elapsed: Float = 0f,
)

class DebrisParticle(
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    var size: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    val lifetime: Float,
    var elapsed: Float = 0f,
    val affectedByGravity: Boolean = true,
)

class BeamTracer(
    val x1: Float,
    val y1: Float,
    val z1: Float,
    val x2: Float,
    val y2: Float,
    val z2: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    val width: Float,
    val duration: Float,
    var elapsed: Float = 0f,
)

class ScorchCrater(
    val x: Float,
    val z: Float,
    val radius: Float,
    var heat: Float = 1f,
)

class ShieldRipple(
    val dirX: Float,
    val dirY: Float,
    val dirZ: Float,
    var elapsed: Float = 0f,
    val duration: Float = 0.65f,
)

class TargetReticle(
    var x: Float,
    var y: Float,
    var z: Float,
    val r: Float = 1.0f,
    val g: Float = 0.72f,
    val b: Float = 0.18f,
    val radius: Float = 3.2f,
    var elapsed: Float = 0f,
    val duration: Float = 0.55f,
)

class AtmosphereParams(
    var sunDirX: Float = 0.45f,
    var sunDirY: Float = 0.72f,
    var sunDirZ: Float = 0.52f,
    var sunR: Float = 1.0f,
    var sunG: Float = 0.88f,
    var sunB: Float = 0.72f,
    var sunIntensity: Float = 3.2f,
    var skyZenithR: Float = 0.22f,
    var skyZenithG: Float = 0.34f,
    var skyZenithB: Float = 0.54f,
    var skyHorizonR: Float = 0.88f,
    var skyHorizonG: Float = 0.58f,
    var skyHorizonB: Float = 0.36f,
    var fogR: Float = 0.76f,
    var fogG: Float = 0.46f,
    var fogB: Float = 0.28f,
    var fogDensity: Float = 0.014f,
    var ambientSkyR: Float = 0.36f,
    var ambientSkyG: Float = 0.38f,
    var ambientSkyB: Float = 0.46f,
    var ambientGroundR: Float = 0.34f,
    var ambientGroundG: Float = 0.18f,
    var ambientGroundB: Float = 0.10f,
    var dustIntensity: Float = 0.35f,
)
