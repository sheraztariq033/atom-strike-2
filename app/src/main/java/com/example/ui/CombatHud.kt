package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.SuperweaponType
import com.example.data.WarheadMode
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.game.OnboardingUiState
import com.example.game.ProjectedOverlayState
import com.example.game.ProjectedTacticalCallout
import com.example.ui.theme.AegisCyan
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonGlass
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.HudTextMuted
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.OrdnanceAmber
import com.example.ui.theme.OverclockViolet
import com.example.ui.theme.PrototypeGold
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.SupplyEmerald
import com.example.ui.theme.WarheadOrange
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

private val RailViolet = Color(0xFFB388FF)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CombatHud(
    hud: GameHudState,
    sfxEnabled: Boolean,
    onPause: () -> Unit,
    onToggleSfx: () -> Unit,
    onFireSuperweapon: (SuperweaponType) -> Unit,
    onSelectWarhead: (WarheadMode) -> Unit,
    pauseButtonFocusRequester: FocusRequester? = null,
    onSkipOnboarding: () -> Unit = {},
    onToggleOrbitalAutoSweep: () -> Unit = {},
    isPaused: Boolean = hud.phase == GamePhase.PAUSED,
    projectedOverlayStateFlow: StateFlow<ProjectedOverlayState>? = null,
) {
    val fmt = rememberIntegerFormatter()
    val reducedMotion = LocalReducedMotion.current
    val freezePulses = reducedMotion || isPaused || hud.phase == GamePhase.PAUSED

    Box(modifier = Modifier.fillMaxSize()) {
        // =========================================================================
        // LAYER 1: 3D-to-2D WORLD-PROJECTED HEALTH BARS & FLOATING DAMAGE POPUPS
        // =========================================================================
        if (projectedOverlayStateFlow != null) {
            ProjectedBattlefieldOverlay(
                projectedOverlayStateFlow = projectedOverlayStateFlow,
                freezePulses = freezePulses,
            )
        }
        val worldCallout = hud.onboarding?.worldCallout
        if (worldCallout != null) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                WorldTacticalCalloutOverlay(
                    callout = worldCallout,
                    viewW = constraints.maxWidth.toFloat(),
                    viewH = constraints.maxHeight.toFloat(),
                    freezePulses = freezePulses,
                )
            }
        }

        // =========================================================================
        // LAYER 2: GOLDEN OVERDRIVE FEVER SCREEN-EDGE PULSE FRAME
        // =========================================================================
        if (hud.overdriveActive) {
            OverdriveScreenBorder(animatePulse = !freezePulses)
        }

        // =========================================================================
        // LAYER 3: TACTICAL INSTRUMENTATION HUD (SAFE-DRAWING INSET)
        // =========================================================================
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            val expandedFontScale = isExpandedFontScale()
            val vitalsWidth = (maxWidth * 0.32f).coerceIn(164.dp, 214.dp)
            val ultraNarrowTopBar = maxWidth < 420.dp

            val vitalsPanel: @Composable (Modifier) -> Unit = { panelModifier ->
                // === TOP-LEFT: Silo Hull, Geodesic Shield, Wave & Weather ===
                Surface(
                    modifier = panelModifier.testTag("hud_vitals_panel"),
                    color = CarbonGlass,
                    shape = RoundedCornerShape(10.dp),
                    border =
                        BorderStroke(
                            width = 1.dp,
                            color = if (hud.overdriveActive) PrototypeGold.copy(alpha = 0.85f) else CarbonBorder.copy(alpha = 0.8f),
                        ),
                ) {
                    Column(
                        modifier =
                            Modifier
                                .then(
                                    if (expandedFontScale) {
                                        Modifier
                                            .width(IntrinsicSize.Max)
                                            .widthIn(min = 164.dp, max = 340.dp)
                                    } else if (ultraNarrowTopBar) {
                                        Modifier.fillMaxWidth()
                                    } else {
                                        Modifier
                                            .width(vitalsWidth)
                                            .widthIn(min = 164.dp, max = 214.dp)
                                    },
                                ).padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.wave_format, hud.wave),
                                style = MaterialTheme.typography.titleMedium,
                                color = OrdnanceAmber,
                                fontWeight = FontWeight.Bold,
                                maxLines = if (expandedFontScale) Int.MAX_VALUE else 1,
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = "${hud.selectedMap.sectorCode} • ${hud.waveEnemiesRemaining} LEFT",
                                style = MaterialTheme.typography.labelSmall,
                                color = HudTextSecondary,
                                maxLines = if (expandedFontScale) Int.MAX_VALUE else 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        TacticalStatusBar(
                            label = stringResource(R.string.shield_label),
                            value = hud.shield,
                            maxValue = hud.maxShield,
                            barColor = if (hud.overdriveActive) PrototypeGold else AegisCyan,
                            modifier = Modifier.testTag("hud_shield_meter"),
                        )
                        TacticalStatusBar(
                            label = stringResource(R.string.hull_label),
                            value = hud.hull,
                            maxValue = hud.maxHull,
                            barColor = if (hud.hull / hud.maxHull.coerceAtLeast(1f) < 0.35f) SignalCrimson else OrdnanceAmber,
                            modifier = Modifier.testTag("hud_hull_meter"),
                        )
                    }
                }
            }

            val centerColumn: @Composable (Modifier) -> Unit = { centerModifier ->
                // === TOP-CENTER: Score, Combo / Overdrive Fever Bar, Boss Health & Alerts ===
                Box(
                    modifier = centerModifier,
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = if (expandedFontScale) 420.dp else 296.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Surface(
                            color = CarbonGlass,
                            shape = RoundedCornerShape(10.dp),
                            border =
                                BorderStroke(
                                    width = if (hud.overdriveActive) 1.5.dp else 1.dp,
                                    color = if (hud.overdriveActive) PrototypeGold else CarbonBorder.copy(alpha = 0.8f),
                                ),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = fmt.format(hud.score),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = if (hud.overdriveActive) PrototypeGold else HudTextPrimary,
                                    )
                                    if (hud.overdriveActive) {
                                        OverdriveBadge(animatePulse = !freezePulses)
                                    } else if (hud.combo >= 2) {
                                        ScalableHudBadge(
                                            text = stringResource(R.string.combo_format, hud.combo),
                                            textColor = OrdnanceAmber,
                                            backgroundColor = WarheadOrange.copy(alpha = 0.25f),
                                            borderColor = OrdnanceAmber,
                                            horizontalPadding = 6.dp,
                                            verticalPadding = 2.dp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }

                                // Combo-to-Overdrive progress bar or active Overdrive drain meter
                                if (hud.overdriveActive || hud.combo >= 2) {
                                    val meterFrac =
                                        if (hud.overdriveActive) {
                                            hud.overdriveFraction
                                        } else {
                                            (hud.combo / 8f).coerceIn(0f, 1f)
                                        }
                                    TacticalProgressMeter(
                                        current = meterFrac,
                                        max = 1f,
                                        barColor = if (hud.overdriveActive) PrototypeGold else WarheadOrange,
                                        label =
                                            stringResource(
                                                if (hud.overdriveActive) {
                                                    R.string.a11y_overdrive_energy
                                                } else {
                                                    R.string.a11y_overdrive_charge
                                                },
                                            ),
                                        stateText = stringResource(R.string.a11y_percent_format, (meterFrac * 100).roundToInt()),
                                        barHeight = 4.dp,
                                        cornerRadius = 2.dp,
                                        modifier =
                                            Modifier
                                                .width(146.dp)
                                                .testTag("hud_overdrive_meter"),
                                    )
                                }
                            }
                        }

                        // Compact Active Wave Mutator Badges (Wave 6+)
                        if (hud.activeMutators.isNotEmpty()) {
                            Row(
                                modifier = Modifier.testTag("hud_active_mutators_row"),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                hud.activeMutators.forEach { mutator ->
                                    val badgeAccent = Color(mutator.accentHex.toInt())
                                    Surface(
                                        modifier = Modifier.testTag("hud_mutator_${mutator.name.lowercase()}"),
                                        color = CarbonGlass,
                                        shape = RoundedCornerShape(6.dp),
                                        border =
                                            BorderStroke(
                                                width = 1.dp,
                                                color = badgeAccent.copy(alpha = if (freezePulses) 0.85f else 0.78f),
                                            ),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Box(
                                                modifier =
                                                    Modifier
                                                        .size(6.dp)
                                                        .clip(CircleShape)
                                                        .background(badgeAccent),
                                            )
                                            Text(
                                                text = mutator.badgeLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = badgeAccent,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Colossus Boss Health Bar with Dreadnought Boss Dossier Portrait
                        AnimatedVisibility(
                            visible = hud.activeBossName != null,
                            enter = if (reducedMotion) EnterTransition.None else fadeIn(),
                            exit = if (reducedMotion) ExitTransition.None else fadeOut(),
                        ) {
                            Surface(
                                modifier = Modifier.testTag("hud_boss_bar"),
                                color = CarbonGlass,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, SignalCrimson),
                            ) {
                                Row(
                                    modifier =
                                        Modifier
                                            .then(
                                                if (expandedFontScale) {
                                                    Modifier
                                                        .width(IntrinsicSize.Max)
                                                        .widthIn(min = 240.dp, max = 420.dp)
                                                } else {
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .widthIn(max = 296.dp)
                                                },
                                            ).padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    AsyncHeroArtImage(
                                        resId = R.drawable.img_unit_colossus_1796907683988,
                                        contentDescription = "Colossus Dreadnought boss portrait",
                                        modifier =
                                            Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .border(1.dp, SignalCrimson, RoundedCornerShape(6.dp)),
                                        maxDimensionPx = 160,
                                    )
                                    val bossName = (hud.activeBossName ?: "COLOSSUS").uppercase()
                                    TacticalProgressMeter(
                                        current = hud.activeBossHpFraction.coerceIn(0f, 1f),
                                        max = 1f,
                                        barColor = SignalCrimson,
                                        label = bossName,
                                        barHeight = 7.dp,
                                        cornerRadius = 4.dp,
                                        headerSpacing = 4.dp,
                                        modifier =
                                            Modifier
                                                .weight(1f)
                                                .testTag("hud_boss_hp_meter"),
                                        header = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = bossName,
                                                    modifier =
                                                        Modifier
                                                            .weight(1f)
                                                            .statusLiveRegion(LiveRegionMode.Assertive),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SignalCrimson,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = if (expandedFontScale) Int.MAX_VALUE else 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "${(hud.activeBossHpFraction * 100).toInt()}%",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = HudTextPrimary,
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        // Interactive Wave 1 Guided Onboarding Banner
                        val activeOnboarding = hud.onboarding
                        AnimatedVisibility(
                            visible = activeOnboarding != null,
                            enter = if (reducedMotion) EnterTransition.None else fadeIn(),
                            exit = if (reducedMotion) ExitTransition.None else fadeOut(),
                        ) {
                            if (activeOnboarding != null) {
                                OnboardingPromptBanner(
                                    onboarding = activeOnboarding,
                                    onSkip = onSkipOnboarding,
                                )
                            }
                        }

                        // Meteor Storm Alert / Wave 1 Aim Hint / Wave Banner
                        val showWave1AimHint =
                            hud.phase == GamePhase.PLAYING &&
                                hud.wave == 1 &&
                                hud.salvosFiredInRun < 2 &&
                                activeOnboarding == null
                        val primaryAlertText =
                            when {
                                hud.orbitalLaserActive -> stringResource(R.string.orbital_laser_hint)
                                hud.meteorStormActive -> stringResource(R.string.meteor_warning)
                                activeOnboarding != null -> null
                                showWave1AimHint -> stringResource(R.string.wave1_aim_hint)
                                hud.waveBannerText != null -> hud.waveBannerText
                                else -> null
                            }
                        val primaryAlertColor =
                            when {
                                hud.orbitalLaserActive -> AegisCyan
                                hud.meteorStormActive -> SignalCrimson
                                showWave1AimHint -> OrdnanceAmber
                                hud.waveBannerText != null -> OrdnanceAmber
                                else -> SupplyEmerald
                            }

                        val alertLiveRegionMode =
                            if (hud.meteorStormActive || hud.orbitalLaserActive) {
                                LiveRegionMode.Assertive
                            } else {
                                LiveRegionMode.Polite
                            }
                        val lastAlertState =
                            remember {
                                object {
                                    var text: String = ""
                                    var mode: LiveRegionMode = LiveRegionMode.Polite
                                }
                            }
                        if (primaryAlertText != null) {
                            lastAlertState.text = primaryAlertText
                            lastAlertState.mode = alertLiveRegionMode
                        }
                        val displayedAlertText = primaryAlertText ?: lastAlertState.text
                        val displayedAlertMode = if (primaryAlertText != null) alertLiveRegionMode else lastAlertState.mode

                        AnimatedVisibility(
                            visible = primaryAlertText != null,
                            enter = if (reducedMotion) EnterTransition.None else fadeIn(),
                            exit = if (reducedMotion) ExitTransition.None else fadeOut(),
                        ) {
                            Surface(
                                modifier =
                                    Modifier
                                        .statusLiveRegion(displayedAlertMode)
                                        .testTag("combat_alert_banner"),
                                color = CarbonGlass,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, primaryAlertColor.copy(alpha = 0.85f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (hud.meteorStormActive) {
                                        Icon(
                                            Icons.Filled.Warning,
                                            contentDescription = null,
                                            tint = SignalCrimson,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                    Text(
                                        text = displayedAlertText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = primaryAlertColor,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }

                        // Secondary Callout / Superweapon Charging Toast
                        val secondaryCalloutText =
                            when {
                                hud.chargingNotice != null -> {
                                    stringResource(
                                        R.string.superweapon_charging_callout,
                                        hud.chargingNotice.type.shortCode,
                                        hud.chargingNotice.percent,
                                    )
                                }

                                hud.calloutBanner != null -> {
                                    hud.calloutBanner
                                }

                                else -> {
                                    null
                                }
                            }
                        val secondaryCalloutColor =
                            when {
                                hud.chargingNotice != null -> SupplyEmerald
                                hud.overdriveActive -> PrototypeGold
                                else -> SupplyEmerald
                            }
                        val lastCalloutState =
                            remember {
                                object {
                                    var text: String = ""
                                }
                            }
                        if (secondaryCalloutText != null) {
                            lastCalloutState.text = secondaryCalloutText
                        }
                        val displayedCalloutText = secondaryCalloutText ?: lastCalloutState.text

                        AnimatedVisibility(
                            visible = secondaryCalloutText != null,
                            enter = if (reducedMotion) EnterTransition.None else fadeIn(),
                            exit = if (reducedMotion) ExitTransition.None else fadeOut(),
                        ) {
                            Surface(
                                modifier =
                                    Modifier
                                        .statusLiveRegion(LiveRegionMode.Polite)
                                        .testTag("hud_callout_toast"),
                                color = CarbonGlass,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, secondaryCalloutColor.copy(alpha = 0.7f)),
                            ) {
                                Text(
                                    text = displayedCalloutText,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = secondaryCalloutColor,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        // Single-tap non-drag Orbital Beam Auto-Sweep toggle chip
                        AnimatedVisibility(
                            visible = hud.orbitalLaserActive,
                            enter = if (reducedMotion) EnterTransition.None else fadeIn(),
                            exit = if (reducedMotion) ExitTransition.None else fadeOut(),
                        ) {
                            val autoSweepOn = hud.orbitalLaserAutoSweep
                            val sweepAccent = if (autoSweepOn) SupplyEmerald else AegisCyan
                            Surface(
                                modifier =
                                    Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .semantics { selected = autoSweepOn }
                                        .clickable(role = Role.Switch, onClick = onToggleOrbitalAutoSweep)
                                        .testTag("orbital_auto_sweep_toggle"),
                                color = if (autoSweepOn) SupplyEmerald.copy(alpha = 0.24f) else CarbonGlass,
                                shape = RoundedCornerShape(8.dp),
                                border =
                                    BorderStroke(
                                        width = if (autoSweepOn) 1.5.dp else 1.dp,
                                        color = sweepAccent,
                                    ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.GpsFixed,
                                        contentDescription = null,
                                        tint = sweepAccent,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text =
                                            stringResource(
                                                if (autoSweepOn) R.string.orbital_auto_sweep_on else R.string.orbital_auto_sweep_off,
                                            ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HudTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val topRightControls: @Composable () -> Unit = {
                // === TOP-RIGHT: Audio Toggle & Pause ===
                Row(
                    modifier = Modifier.testTag("hud_top_right_controls"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TacticalToggleIconButton(
                        checked = sfxEnabled,
                        onCheckedChange = onToggleSfx,
                        label = stringResource(R.string.sfx_label),
                        icon = if (sfxEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        iconTint = if (sfxEnabled) OrdnanceAmber else HudTextMuted,
                        testTag = "hud_sfx_toggle",
                    )
                    GlassIconButton(
                        icon = Icons.Filled.Pause,
                        contentDescription = stringResource(R.string.pause_title),
                        tint = HudTextPrimary,
                        onClick = onPause,
                        testTag = "pause_button",
                        focusRequester = pauseButtonFocusRequester,
                    )
                }
            }

            if (ultraNarrowTopBar) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        vitalsPanel(Modifier.weight(1f))
                        topRightControls()
                    }
                    centerColumn(Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    vitalsPanel(Modifier)
                    centerColumn(Modifier.weight(1f))
                    topRightControls()
                }
            }

            // === BOTTOM BAR: 3-WARHEAD SELECTOR DOCK (LEFT) + 3 SUPERWEAPON PADS (RIGHT) ===
            val activeAccent =
                when (hud.warheadMode) {
                    WarheadMode.THERMOBARIC -> OrdnanceAmber
                    WarheadMode.CRYO_SHATTER -> AegisCyan
                    WarheadMode.RAIL_LANCE -> RailViolet
                }
            val activeRoleText = warheadRoleText(hud.warheadMode)

            var lastObservedWarhead by remember { mutableStateOf(hud.warheadMode) }
            var showWarheadSwitchPill by remember { mutableStateOf(false) }
            LaunchedEffect(hud.warheadMode, hud.wave) {
                if (hud.wave != 1) {
                    lastObservedWarhead = hud.warheadMode
                    showWarheadSwitchPill = false
                    return@LaunchedEffect
                }
                if (hud.warheadMode != lastObservedWarhead) {
                    lastObservedWarhead = hud.warheadMode
                    showWarheadSwitchPill = true
                    delay(2500L)
                    showWarheadSwitchPill = false
                }
            }

            var reloadPulseActive by remember { mutableStateOf(false) }
            LaunchedEffect(hud.bufferedInputSeq) {
                if (hud.bufferedInputSeq > 0) {
                    reloadPulseActive = true
                    delay(200L)
                    reloadPulseActive = false
                }
            }
            val highlightReloadStrip = reloadPulseActive || hud.bufferedFireActive
            Row(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(
                    modifier =
                        Modifier
                            .weight(1f, fill = false)
                            .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AnimatedVisibility(
                        visible = showWarheadSwitchPill,
                        enter = if (reducedMotion) EnterTransition.None else fadeIn(),
                        exit = if (reducedMotion) ExitTransition.None else fadeOut(),
                    ) {
                        Surface(
                            modifier = Modifier.testTag("warhead_switch_pill"),
                            color = CarbonGlass,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.85f)),
                        ) {
                            Text(
                                text = activeRoleText,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = activeAccent,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    Surface(
                        color = CarbonGlass,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CarbonBorder.copy(alpha = 0.85f)),
                    ) {
                        Column(
                            modifier =
                                Modifier
                                    .then(if (expandedFontScale) Modifier else Modifier.width(IntrinsicSize.Max))
                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val warheadButtons: @Composable () -> Unit = {
                                WarheadModeButton(
                                    mode = WarheadMode.THERMOBARIC,
                                    selected = hud.warheadMode == WarheadMode.THERMOBARIC,
                                    highlighted = hud.onboarding?.highlightedWarhead == WarheadMode.THERMOBARIC,
                                    freezePulses = freezePulses,
                                    accent = OrdnanceAmber,
                                    icon = Icons.Filled.LocalFireDepartment,
                                    onClick = { onSelectWarhead(WarheadMode.THERMOBARIC) },
                                )
                                WarheadModeButton(
                                    mode = WarheadMode.CRYO_SHATTER,
                                    selected = hud.warheadMode == WarheadMode.CRYO_SHATTER,
                                    highlighted = hud.onboarding?.highlightedWarhead == WarheadMode.CRYO_SHATTER,
                                    freezePulses = freezePulses,
                                    accent = AegisCyan,
                                    icon = Icons.Filled.AcUnit,
                                    onClick = { onSelectWarhead(WarheadMode.CRYO_SHATTER) },
                                )
                                WarheadModeButton(
                                    mode = WarheadMode.RAIL_LANCE,
                                    selected = hud.warheadMode == WarheadMode.RAIL_LANCE,
                                    highlighted = hud.onboarding?.highlightedWarhead == WarheadMode.RAIL_LANCE,
                                    freezePulses = freezePulses,
                                    accent = RailViolet,
                                    icon = Icons.Filled.GpsFixed,
                                    onClick = { onSelectWarhead(WarheadMode.RAIL_LANCE) },
                                )
                            }
                            if (expandedFontScale) {
                                FlowRow(
                                    modifier = Modifier.selectableGroup(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    warheadButtons()
                                }
                            } else {
                                Row(
                                    modifier = Modifier.selectableGroup(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.Bottom,
                                ) {
                                    warheadButtons()
                                }
                            }

                            // Integrated Role Readout + Silo Tube Reload Strip
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .widthIn(min = 236.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = activeRoleText,
                                    modifier = Modifier.testTag("warhead_role_text"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HudTextPrimary.copy(alpha = 0.92f),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = if (expandedFontScale) 2 else 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val clampedReload = hud.reloadProgress.coerceIn(0f, 1f)
                                TacticalProgressMeter(
                                    current = clampedReload,
                                    max = 1f,
                                    barColor =
                                        if (hud.reloadProgress >= 0.98f || highlightReloadStrip) {
                                            activeAccent
                                        } else {
                                            activeAccent.copy(alpha = 0.6f)
                                        },
                                    label = stringResource(R.string.a11y_reload_progress),
                                    stateText =
                                        stringResource(
                                            R.string.a11y_percent_format,
                                            (clampedReload * 100).roundToInt(),
                                        ),
                                    barHeight = if (highlightReloadStrip && !freezePulses) 6.dp else 5.dp,
                                    cornerRadius = 3.dp,
                                    trackColor = if (highlightReloadStrip) activeAccent.copy(alpha = 0.28f) else CarbonSurface,
                                    border = if (highlightReloadStrip) BorderStroke(1.dp, activeAccent) else null,
                                    modifier =
                                        Modifier
                                            .weight(1f)
                                            .widthIn(min = 48.dp)
                                            .testTag("hud_reload_meter"),
                                )
                            }
                        }
                    }
                }

                // === BOTTOM-RIGHT: 3 Tactical Superweapon Charge Pads ===
                Row(
                    horizontalArrangement = Arrangement.spacedBy(if (expandedFontScale) 6.dp else 10.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    SuperweaponPad(
                        type = SuperweaponType.EMP_PULSE,
                        charge = hud.empCharge,
                        icon = Icons.Filled.Bolt,
                        accentColor = AegisCyan,
                        isActive = false,
                        highlighted = hud.onboarding?.highlightedSuperweapon == SuperweaponType.EMP_PULSE,
                        freezePulses = freezePulses,
                        onActivate = { onFireSuperweapon(SuperweaponType.EMP_PULSE) },
                    )
                    SuperweaponPad(
                        type = SuperweaponType.ORBITAL_LASER,
                        charge = hud.laserCharge,
                        icon = Icons.Filled.Flare,
                        accentColor = SupplyEmerald,
                        isActive = hud.orbitalLaserActive,
                        highlighted = hud.onboarding?.highlightedSuperweapon == SuperweaponType.ORBITAL_LASER,
                        freezePulses = freezePulses,
                        onActivate = { onFireSuperweapon(SuperweaponType.ORBITAL_LASER) },
                    )
                    SuperweaponPad(
                        type = SuperweaponType.ATOM_STRIKE,
                        charge = hud.nukeCharge,
                        icon = Icons.Filled.Whatshot,
                        accentColor = WarheadOrange,
                        isActive = false,
                        highlighted = hud.onboarding?.highlightedSuperweapon == SuperweaponType.ATOM_STRIKE,
                        freezePulses = freezePulses,
                        onActivate = { onFireSuperweapon(SuperweaponType.ATOM_STRIKE) },
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingPromptBanner(
    onboarding: OnboardingUiState,
    onSkip: () -> Unit,
) {
    Surface(
        modifier =
            Modifier
                .widthIn(max = 460.dp)
                .testTag("onboarding_banner"),
        color = CarbonGlass,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.25.dp, AegisCyan),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text =
                    stringResource(
                        R.string.onboarding_step_format,
                        onboarding.step.stepNumber,
                        onboarding.step.totalSteps,
                    ),
                style = MaterialTheme.typography.labelSmall,
                color = AegisCyan,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                modifier = Modifier.testTag("onboarding_step_label"),
            )
            Text(
                text = onboarding.promptText,
                style = MaterialTheme.typography.labelSmall,
                color = HudTextPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                modifier =
                    Modifier
                        .weight(1f, fill = false)
                        .testTag("onboarding_prompt_text"),
            )
            Box(
                modifier =
                    Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clickable(onClick = onSkip)
                        .testTag("onboarding_skip_button"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(CarbonElevated.copy(alpha = 0.9f))
                            .border(1.dp, CarbonBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.onboarding_skip),
                        style = MaterialTheme.typography.labelSmall,
                        color = HudTextPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun WorldTacticalCalloutOverlay(
    callout: ProjectedTacticalCallout,
    viewW: Float,
    viewH: Float,
    freezePulses: Boolean = false,
) {
    val density = LocalDensity.current
    val accent = Color(callout.accentHex.toInt())
    val pulse =
        if (freezePulses) {
            1.0f
        } else {
            val pulseTransition = rememberInfiniteTransition(label = "world_callout_pulse")
            val animated by pulseTransition.animateFloat(
                initialValue = 0.45f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
                label = "callout_pulse",
            )
            animated
        }

    val halfW = with(density) { 80.dp.toPx() }
    val halfH = with(density) { (if (callout.isPulsingRing) 48.dp else 30.dp).toPx() }
    val xPx =
        (callout.screenX * viewW - halfW)
            .roundToInt()
            .coerceIn(0, (viewW - halfW * 2f).roundToInt().coerceAtLeast(0))
    val yPx =
        (callout.screenY * viewH - halfH)
            .roundToInt()
            .coerceIn(0, (viewH - halfH * 2f).roundToInt().coerceAtLeast(0))

    Column(
        modifier =
            Modifier
                .offset { IntOffset(xPx, yPx) }
                .width(160.dp)
                .testTag("onboarding_world_callout"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            color = CarbonGlass,
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.75f + 0.25f * pulse)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = pulse)),
                )
                Text(
                    text = callout.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                )
            }
        }
        if (callout.isPulsingRing) {
            Spacer(modifier = Modifier.height(4.dp))
            Canvas(modifier = Modifier.size(56.dp)) {
                val outerR = (size.minDimension * 0.36f) + (size.minDimension * 0.12f * pulse)
                drawCircle(
                    color = accent.copy(alpha = 0.35f + 0.55f * pulse),
                    radius = outerR,
                    style = Stroke(width = 2.5.dp.toPx()),
                )
                drawCircle(
                    color = accent.copy(alpha = 0.85f),
                    radius = size.minDimension * 0.16f,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
        } else {
            Box(
                modifier =
                    Modifier
                        .width(1.dp)
                        .height(12.dp)
                        .background(accent.copy(alpha = 0.75f)),
            )
            Box(
                modifier =
                    Modifier
                        .size(10.dp)
                        .border(1.dp, accent.copy(alpha = 0.85f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(accent),
                )
            }
        }
    }
}

@Composable
private fun WarheadModeButton(
    mode: WarheadMode,
    selected: Boolean,
    highlighted: Boolean = false,
    freezePulses: Boolean = false,
    accent: Color,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val pulse =
        if (freezePulses || !highlighted) {
            1.0f
        } else {
            val highlightTransition = rememberInfiniteTransition(label = "warhead_highlight_${mode.name}")
            val animated by highlightTransition.animateFloat(
                initialValue = 0.45f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
                label = "warhead_pulse",
            )
            animated
        }
    val borderColor =
        when {
            highlighted -> AegisCyan.copy(alpha = if (freezePulses) 1.0f else 0.55f + 0.45f * pulse)
            selected -> accent
            else -> CarbonBorder
        }
    val borderWidth =
        when {
            highlighted -> 2.dp
            selected -> 1.5.dp
            else -> 1.dp
        }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (highlighted) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowUp,
                contentDescription = null,
                tint = AegisCyan.copy(alpha = pulse),
                modifier =
                    Modifier
                        .size(14.dp)
                        .offset(y = if (freezePulses) 0.dp else (-2 * pulse).dp),
            )
        }
        TacticalSelectableItem(
            selected = selected,
            onClick = onClick,
            role = Role.RadioButton,
            modifier =
                Modifier
                    .defaultMinSize(minWidth = 74.dp, minHeight = MinTouchTargetDp)
                    .testTag("warhead_${mode.name.lowercase()}"),
            containerColor =
                when {
                    selected -> accent.copy(alpha = 0.24f)
                    highlighted -> AegisCyan.copy(alpha = 0.16f * pulse)
                    else -> CarbonElevated.copy(alpha = 0.85f)
                },
            border =
                BorderStroke(
                    width = borderWidth,
                    color = borderColor,
                ),
            shape = RoundedCornerShape(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = mode.label,
                    tint = if (selected || highlighted) accent else HudTextMuted,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = mode.shortName,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected || highlighted) HudTextPrimary else HudTextMuted,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
internal fun TacticalStatusBar(
    label: String,
    value: Float,
    maxValue: Float,
    barColor: Color,
    modifier: Modifier = Modifier,
    valueColor: Color = HudTextPrimary,
    trackColor: Color = CarbonSurface,
) {
    TacticalProgressMeter(
        current = value,
        max = maxValue,
        barColor = barColor,
        barHeight = 6.dp,
        cornerRadius = 3.dp,
        trackColor = trackColor,
        headerSpacing = 2.dp,
        modifier = modifier,
        header = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = HudTextMuted,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "${value.toInt()}/${maxValue.toInt()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = valueColor,
                )
            }
        },
    )
}

@Composable
internal fun ProjectedBattlefieldOverlay(
    projectedOverlayStateFlow: StateFlow<ProjectedOverlayState>,
    freezePulses: Boolean = false,
) {
    val overlayState by projectedOverlayStateFlow.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val hasElite = overlayState.projectedBars.any { it.isElite && !it.isBoss }
    val elitePulseState =
        if (hasElite && !freezePulses) {
            val transition = rememberInfiniteTransition(label = "elite_bar_pulse")
            transition.animateFloat(
                initialValue = 0.45f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(tween(460), RepeatMode.Reverse),
                label = "elite_border_pulse",
            )
        } else {
            null
        }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .onSizeChanged { containerSize = it },
    ) {
        // Batched world-projected compact enemy health bars in a single Canvas node
        Canvas(
            modifier =
                Modifier
                    .fillMaxSize()
                    .testTag("projected_enemy_bars_canvas"),
        ) {
            val viewW = size.width
            val viewH = size.height
            if (viewW <= 0f || viewH <= 0f) return@Canvas

            val cornerRadiusPx = 3.dp.toPx()
            val cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
            val normalBorderWidthPx = 0.75.dp.toPx()
            val eliteBorderWidthPx = 1.25.dp.toPx()
            val normalBorderStroke = Stroke(width = normalBorderWidthPx)
            val eliteBorderStroke = Stroke(width = eliteBorderWidthPx)
            val bossW = 62.dp.toPx()
            val bossH = 6.dp.toPx()
            val eliteW = 46.dp.toPx()
            val eliteH = 5.dp.toPx()
            val normalW = 36.dp.toPx()
            val normalH = 4.dp.toPx()
            val eliteStripeW = 3.dp.toPx()
            val barBgColor = Color(0xC80A0D12)
            val eliteBgColor = Color(0xE0140E1E)
            val defaultBorderColor = Color(0x88FFFFFF)

            for (bar in overlayState.projectedBars) {
                val isEliteBar = bar.isElite && !bar.isBoss
                val barW =
                    when {
                        bar.isBoss -> bossW
                        bar.isElite -> eliteW
                        else -> normalW
                    }
                val barH =
                    when {
                        bar.isBoss -> bossH
                        bar.isElite -> eliteH
                        else -> normalH
                    }
                val left = (bar.screenX * viewW - barW * 0.5f).roundToInt().toFloat()
                val top = (bar.screenY * viewH - barH * 0.5f).roundToInt().toFloat()
                val barSize = Size(barW, barH)

                val fillColor =
                    when {
                        bar.isFrozen -> AegisCyan
                        bar.isBoss -> SignalCrimson
                        bar.isElite && bar.hpFraction < 0.35f -> SignalCrimson
                        bar.isElite -> PrototypeGold
                        bar.hpFraction < 0.35f -> SignalCrimson
                        else -> OrdnanceAmber
                    }

                // Rounded background track
                drawRoundRect(
                    color = if (isEliteBar) eliteBgColor else barBgColor,
                    topLeft = Offset(left, top),
                    size = barSize,
                    cornerRadius = cornerRadius,
                )

                // Clipped HP fill bar
                val hpFrac = bar.hpFraction.coerceIn(0f, 1f)
                if (hpFrac > 0f) {
                    clipRect(
                        left = left,
                        top = top,
                        right = left + barW * hpFrac,
                        bottom = top + barH,
                    ) {
                        drawRoundRect(
                            color = fillColor,
                            topLeft = Offset(left, top),
                            size = barSize,
                            cornerRadius = cornerRadius,
                        )
                    }
                }

                // Elite left accent stripe
                if (isEliteBar) {
                    clipRect(
                        left = left,
                        top = top,
                        right = left + eliteStripeW,
                        bottom = top + barH,
                    ) {
                        drawRoundRect(
                            color = OverclockViolet,
                            topLeft = Offset(left, top),
                            size = barSize,
                            cornerRadius = cornerRadius,
                        )
                    }
                }

                // Border stroke
                val borderWidthPx = if (isEliteBar) eliteBorderWidthPx else normalBorderWidthPx
                val halfBorderPx = borderWidthPx * 0.5f
                val borderStroke = if (isEliteBar) eliteBorderStroke else normalBorderStroke
                val borderColor =
                    when {
                        bar.isFrozen -> {
                            AegisCyan
                        }

                        isEliteBar -> {
                            PrototypeGold.copy(
                                alpha = if (freezePulses) 0.95f else (0.72f + 0.25f * (elitePulseState?.value ?: 1.0f)),
                            )
                        }

                        else -> {
                            defaultBorderColor
                        }
                    }
                drawRoundRect(
                    color = borderColor,
                    topLeft = Offset(left + halfBorderPx, top + halfBorderPx),
                    size =
                        Size(
                            (barW - borderWidthPx).coerceAtLeast(0f),
                            (barH - borderWidthPx).coerceAtLeast(0f),
                        ),
                    cornerRadius = cornerRadius,
                    style = borderStroke,
                )
            }
        }

        // Semantics anchors for elite enemy bars & world-projected floating damage popups
        if (containerSize.width > 0 && containerSize.height > 0) {
            val viewW = containerSize.width.toFloat()
            val viewH = containerSize.height.toFloat()
            for (bar in overlayState.projectedBars) {
                if (bar.isElite && !bar.isBoss) {
                    key("elite_${bar.id}") {
                        val halfWpx = with(density) { (46.dp / 2).toPx() }
                        val halfHpx = with(density) { (5.dp / 2).toPx() }
                        val xPx = (bar.screenX * viewW - halfWpx).roundToInt()
                        val yPx = (bar.screenY * viewH - halfHpx).roundToInt()
                        Box(
                            modifier =
                                Modifier
                                    .offset { IntOffset(xPx, yPx) }
                                    .width(46.dp)
                                    .height(5.dp)
                                    .testTag("elite_enemy_bar_${bar.id}"),
                        )
                    }
                }
            }
            for (pop in overlayState.projectedPopups) {
                key(pop.id) {
                    val estHalfW = with(density) { (if (pop.isLarge) 64.dp else 28.dp).toPx() }
                    val xPx = (pop.screenX * viewW - estHalfW).roundToInt()
                    val yPx = (pop.screenY * viewH).roundToInt()
                    val baseColor = Color(pop.colorHex.toInt())

                    Text(
                        text = pop.text,
                        modifier =
                            Modifier
                                .offset { IntOffset(xPx, yPx) }
                                .graphicsLayer { alpha = pop.alpha.coerceIn(0f, 1f) },
                        style =
                            MaterialTheme.typography.titleMedium.copy(
                                fontSize = if (pop.isLarge) 16.sp else 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = if (pop.isLarge) 0.9.sp else 0.3.sp,
                                shadow =
                                    Shadow(
                                        color = Color(0xEE05070B),
                                        offset = Offset(1.5f, 2f),
                                        blurRadius = 4f,
                                    ),
                            ),
                        color = baseColor,
                    )
                }
            }
        }
    }
}

@Composable
internal fun OverdriveScreenBorder(animatePulse: Boolean) {
    val pulseState =
        if (animatePulse) {
            val transition = rememberInfiniteTransition(label = "overdrive_border_pulse")
            transition.animateFloat(
                initialValue = 0.45f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(tween(460), RepeatMode.Reverse),
                label = "fever_border_pulse",
            )
        } else {
            null
        }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val pulse = pulseState?.value ?: 1.0f
                    val strokePx = 3.dp.toPx()
                    val halfStroke = strokePx * 0.5f
                    drawRect(
                        brush =
                            Brush.linearGradient(
                                colors =
                                    listOf(
                                        PrototypeGold.copy(alpha = 0.85f * pulse),
                                        WarheadOrange.copy(alpha = 0.75f * pulse),
                                        PrototypeGold.copy(alpha = 0.85f * pulse),
                                    ),
                                start = Offset.Zero,
                                end = Offset(size.width, size.height),
                            ),
                        topLeft = Offset(halfStroke, halfStroke),
                        size =
                            Size(
                                (size.width - strokePx).coerceAtLeast(0f),
                                (size.height - strokePx).coerceAtLeast(0f),
                            ),
                        style = Stroke(width = strokePx),
                    )
                },
    )
}

@Composable
internal fun OverdriveBadge(animatePulse: Boolean) {
    val pulseState =
        if (animatePulse) {
            val transition = rememberInfiniteTransition(label = "overdrive_badge_pulse")
            transition.animateFloat(
                initialValue = 0.45f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(tween(460), RepeatMode.Reverse),
                label = "fever_badge_pulse",
            )
        } else {
            null
        }

    Box(
        modifier =
            Modifier
                .statusLiveRegion(LiveRegionMode.Polite)
                .clip(RoundedCornerShape(6.dp))
                .drawBehind {
                    val pulse = pulseState?.value ?: 1.0f
                    drawRect(color = PrototypeGold.copy(alpha = 0.25f * pulse + 0.12f))
                }.border(1.dp, PrototypeGold, RoundedCornerShape(6.dp))
                .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = "OVERDRIVE 2X",
            style = MaterialTheme.typography.labelSmall,
            color = PrototypeGold,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

@Composable
private fun warheadRoleText(mode: WarheadMode): String =
    when (mode) {
        WarheadMode.THERMOBARIC -> stringResource(R.string.warhead_role_thermobaric)
        WarheadMode.CRYO_SHATTER -> stringResource(R.string.warhead_role_cryo)
        WarheadMode.RAIL_LANCE -> stringResource(R.string.warhead_role_rail)
    }

@Composable
internal fun SuperweaponPad(
    type: SuperweaponType,
    charge: Float,
    icon: ImageVector,
    accentColor: Color,
    isActive: Boolean,
    highlighted: Boolean = false,
    freezePulses: Boolean,
    onActivate: () -> Unit,
) {
    val clampedCharge = if (isActive) 1f else charge.coerceIn(0f, 1f)
    val isReady = charge >= 0.999f || isActive
    val stateText =
        when {
            isActive -> stringResource(R.string.a11y_superweapon_active)
            isReady -> stringResource(R.string.a11y_superweapon_ready)
            else -> stringResource(R.string.a11y_superweapon_charging_format, (clampedCharge * 100).roundToInt())
        }
    val activateLabel = stringResource(R.string.a11y_action_activate_superweapon, type.label)
    val chargePercent = (charge * 100f).toInt().coerceIn(0, 99)
    val statusLabel =
        when {
            isActive -> stringResource(R.string.superweapon_live)
            isReady -> stringResource(R.string.superweapon_ready)
            else -> stringResource(R.string.superweapon_percent_format, chargePercent)
        }
    val density = LocalDensity.current
    val fontScale = density.fontScale
    val minDiameter = (66f + (fontScale - 1f).coerceAtLeast(0f) * 18f).dp
    val padShape = RoundedCornerShape(percent = 50)
    var deniedTapSeq by remember { mutableIntStateOf(0) }
    val shakeOffsetPx = remember { Animatable(0f) }

    LaunchedEffect(deniedTapSeq, freezePulses) {
        if (deniedTapSeq > 0 && !freezePulses) {
            val amp = with(density) { 5.dp.toPx() }
            shakeOffsetPx.snapTo(0f)
            shakeOffsetPx.animateTo(
                targetValue = 0f,
                animationSpec =
                    keyframes {
                        durationMillis = 240
                        -amp at 40
                        amp at 90
                        -amp * 0.6f at 140
                        amp * 0.4f at 190
                        0f at 240
                    },
            )
        } else {
            shakeOffsetPx.snapTo(0f)
        }
    }
    val pulseAlphaState =
        if ((isReady || highlighted) && !freezePulses) {
            val infinite = rememberInfiniteTransition(label = "ready_pulse_${type.name}")
            infinite.animateFloat(
                initialValue = 0.45f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
                label = "pulse_alpha",
            )
        } else {
            null
        }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (highlighted) {
            val indicatorAlpha = pulseAlphaState?.value ?: 1.0f
            Icon(
                imageVector = Icons.Filled.KeyboardArrowUp,
                contentDescription = null,
                tint = AegisCyan.copy(alpha = indicatorAlpha),
                modifier =
                    Modifier
                        .size(16.dp)
                        .offset(y = if (freezePulses) 0.dp else (-2 * indicatorAlpha).dp),
            )
        }
        Box(
            modifier =
                Modifier
                    .graphicsLayer { translationX = shakeOffsetPx.value }
                    .defaultMinSize(minWidth = minDiameter, minHeight = minDiameter)
                    .clip(padShape)
                    .drawBehind {
                        val bgColor =
                            if (isReady) {
                                val alpha =
                                    if (freezePulses) {
                                        0.28f
                                    } else {
                                        0.24f * (pulseAlphaState?.value ?: 1.0f)
                                    }
                                accentColor.copy(alpha = alpha)
                            } else {
                                CarbonGlass
                            }
                        drawRect(color = bgColor)
                    }.then(
                        when {
                            highlighted -> {
                                Modifier.border(
                                    2.5.dp,
                                    AegisCyan.copy(alpha = if (freezePulses) 1.0f else 0.55f + 0.45f * (pulseAlphaState?.value ?: 1.0f)),
                                    padShape,
                                )
                            }

                            isReady && freezePulses -> {
                                Modifier.border(2.dp, accentColor, padShape)
                            }

                            else -> {
                                Modifier
                            }
                        },
                    ).semantics(mergeDescendants = true) {
                        contentDescription = type.label
                        stateDescription = stateText
                        progressBarRangeInfo = ProgressBarRangeInfo(clampedCharge, 0f..1f)
                    }.clickable(
                        role = Role.Button,
                        onClickLabel = activateLabel,
                        onClick = {
                            if (!isReady) {
                                deniedTapSeq += 1
                            }
                            onActivate()
                        },
                    ).testTag("superweapon_${type.name.lowercase()}"),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.matchParentSize().padding(3.dp)) {
                drawArc(
                    color = CarbonBorder.copy(alpha = 0.6f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(
                    color = if (isReady) accentColor else accentColor.copy(alpha = 0.72f),
                    startAngle = -90f,
                    sweepAngle = 360f * clampedCharge,
                    useCenter = false,
                    style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isReady) accentColor else accentColor.copy(alpha = 0.8f),
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = type.shortCode,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 10.sp),
                    color = if (isReady) HudTextPrimary else HudTextSecondary,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 10.sp),
                    color = if (isReady) accentColor else accentColor.copy(alpha = 0.9f),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
