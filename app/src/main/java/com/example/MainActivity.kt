package com.example

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CareerProfile
import com.example.data.SiloSkin
import com.example.data.SuperweaponType
import com.example.data.UpgradeDefinition
import com.example.data.WarheadMode
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.game.ProjectedOverlayState
import com.example.render.AtomStrikeGlView
import com.example.ui.ActiveModal
import com.example.ui.BattlefieldAssistiveLayer
import com.example.ui.CodexOverlay
import com.example.ui.CombatHud
import com.example.ui.DailyOpsOverlay
import com.example.ui.GameOverOverlay
import com.example.ui.GameViewModel
import com.example.ui.HangarOverlay
import com.example.ui.LeaderboardOverlay
import com.example.ui.LocalReducedMotion
import com.example.ui.MapsOverlay
import com.example.ui.OverwriteCheckpointDialog
import com.example.ui.PauseConfirmAction
import com.example.ui.PauseOverlay
import com.example.ui.ShopOverlay
import com.example.ui.TitleOverlay
import com.example.ui.UpgradeDraftOverlay
import com.example.ui.theme.AtomStrikeTheme
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.ObsidianBackdrop
import com.example.ui.theme.OrdnanceAmber
import com.example.ui.theme.SignalCrimson
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

class MainActivity : ComponentActivity() {
    private val viewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            AtomStrikeTheme {
                AtomStrikeScreen(viewModel = viewModel)
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            // Post system-bar hiding after initial SurfaceSyncGroup frame completes to prevent wmsSync races
            window.decorView.post {
                hideSystemBars()
            }
        } else {
            viewModel.pauseIfPlaying()
        }
    }

    private fun hideSystemBars() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}

@Composable
internal fun AtomStrikeScreen(
    viewModel: GameViewModel,
    mountGlView: Boolean = true,
    onRootCompose: (() -> Unit)? = null,
) {
    onRootCompose?.invoke()

    val route by viewModel.screenRouteState.collectAsStateWithLifecycle()
    val profile by viewModel.careerProfile.collectAsStateWithLifecycle()
    val topScores by viewModel.topScores.collectAsStateWithLifecycle()
    val dailyContracts by viewModel.dailyContracts.collectAsStateWithLifecycle()
    val dailyOperation by viewModel.dailyOperation.collectAsStateWithLifecycle()
    val todayEpochDay by viewModel.todayEpochDay.collectAsStateWithLifecycle()
    val leaderboardDifficulty by viewModel.leaderboardDifficultyFilter.collectAsStateWithLifecycle()
    val activeModal by viewModel.activeModal.collectAsStateWithLifecycle()
    val monetization by viewModel.monetizationState.collectAsStateWithLifecycle()
    val debriefDoubledRunId by viewModel.debriefDoubledRunId.collectAsStateWithLifecycle()
    val savedCheckpoint by viewModel.savedCheckpoint.collectAsStateWithLifecycle()
    var showOverwriteDialog by remember { mutableStateOf(false) }

    val requestNewRun: () -> Unit = {
        if (savedCheckpoint != null) {
            showOverwriteDialog = true
        } else {
            viewModel.startGame()
        }
    }
    val reducedMotion by viewModel.reducedMotionEnabled.collectAsStateWithLifecycle()
    val systemReducedMotion by viewModel.systemReducedMotion.collectAsStateWithLifecycle()
    val graphicsErrorVisible by viewModel.graphicsErrorVisible.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = LocalActivity.current

    SyncPhaseOrientation(phase = route.phase)

    // Defer GLSurfaceView creation until Compose's first two frames have committed so
    // ViewRootImpl's initial SurfaceSyncGroup (wmsSync-VRI) finishes in <30ms without EGL contention.
    var glMounted by remember { mutableStateOf(false) }
    var glView by remember { mutableStateOf<AtomStrikeGlView?>(null) }
    var glMountGeneration by remember { mutableIntStateOf(0) }
    var pauseConfirmAction by remember { mutableStateOf<PauseConfirmAction?>(null) }

    LaunchedEffect(route.phase) {
        if (route.phase != GamePhase.PAUSED) {
            pauseConfirmAction = null
        }
    }

    if (mountGlView) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            withFrameNanos { }
            delay(160L)
            glMounted = true
            // Initialize Firebase Auth, App Check, Firestore, Play Billing v7, and AdMob mediation post-frame
            viewModel.initializeMonetizationPostFrame()
        }
    }

    // Sync Armory live 3D close-up camera mode
    LaunchedEffect(activeModal, glView) {
        glView?.renderer?.armoryShowcaseActive = (activeModal == ActiveModal.ARMORY)
    }

    // Lifecycle binding for GLSurfaceView & auto-pause on background
    DisposableEffect(lifecycleOwner, glView) {
        val currentGlView = glView
        var wasPaused = false
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> {
                        viewModel.refreshSystemMotionScale()
                        viewModel.onAppForegrounded()
                        if (wasPaused) {
                            currentGlView?.onResume()
                            wasPaused = false
                        }
                    }

                    Lifecycle.Event.ON_PAUSE -> {
                        wasPaused = true
                        viewModel.pauseIfPlaying()
                        viewModel.onAppBackgrounded()
                        currentGlView?.queueEvent { viewModel.simulation.drainPendingCommands() }
                        currentGlView?.onPause()
                    }

                    else -> {
                        Unit
                    }
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            currentGlView?.dispose()
        }
    }

    // Track modal and phase transitions to restore focus to the triggering control on dialog close
    var previousModal by remember { mutableStateOf(activeModal) }
    var previousPhase by remember { mutableStateOf(route.phase) }
    var restoreTitleFocusModal by remember { mutableStateOf<ActiveModal?>(null) }
    val combatPauseFocusRequester = remember { FocusRequester() }

    LaunchedEffect(activeModal, route.phase) {
        when {
            route.phase == GamePhase.TITLE &&
                activeModal == ActiveModal.NONE &&
                previousModal != ActiveModal.NONE -> {
                restoreTitleFocusModal = previousModal
            }

            route.phase == GamePhase.TITLE &&
                activeModal == ActiveModal.NONE &&
                previousPhase == GamePhase.GAME_OVER -> {
                restoreTitleFocusModal = ActiveModal.NONE
            }

            route.phase == GamePhase.PLAYING &&
                (previousPhase == GamePhase.PAUSED || previousPhase == GamePhase.UPGRADE_DRAFT) -> {
                withFrameNanos { }
                runCatching { combatPauseFocusRequester.requestFocus() }
            }
        }
        previousModal = activeModal
        previousPhase = route.phase
    }

    // System back button handling: active dialogs intercept Back directly via onDismissRequest
    BackHandler(enabled = route.phase == GamePhase.PLAYING) {
        viewModel.togglePause()
    }

    CompositionLocalProvider(LocalReducedMotion provides reducedMotion) {
        val isReducedMotion = LocalReducedMotion.current
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(ObsidianBackdrop),
        ) {
            // Real-time OpenGL ES 3.0 3D PBR Battlefield Viewport (mounted cleanly post-first-frame)
            if (mountGlView && glMounted) {
                key(glMountGeneration) {
                    AndroidView(
                        factory = { ctx ->
                            AtomStrikeGlView(
                                context = ctx,
                                simulation = viewModel.simulation,
                                onCoreShaderFailure = viewModel::onCoreShaderFailure,
                            ).also { created ->
                                created.renderer.armoryShowcaseActive = (activeModal == ActiveModal.ARMORY)
                                glView = created
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Reusable keyboard, D-pad, Switch Access, and TalkBack command layer over the GL viewport
            if (route.phase == GamePhase.PLAYING) {
                BattlefieldAssistiveLayerHost(
                    hudStateFlow = viewModel.hudState,
                    onFocusChanged = viewModel::setReticleFocusActive,
                    onMoveReticle = viewModel::moveReticle,
                    onCycleTarget = viewModel::cycleReticleTarget,
                    onFireAtReticle = viewModel::fireAtReticle,
                    onRedirectOrbitalBeam = viewModel::redirectOrbitalBeamToReticle,
                    onSelectWarhead = viewModel::selectWarhead,
                    onFireSuperweapon = viewModel::fireSuperweapon,
                    onPause = viewModel::togglePause,
                )
            }

            // Reduced-area radial flash fallback in default mode (WCAG 2.3.1 G176); fully suppressed in reduced motion or reduced flash & shake
            NukeFlashOverlay(
                nukeFlashAlphaFlow = viewModel.nukeFlashAlpha,
                reducedFlashAndShake = profile.reducedFlashAndShake,
            )

            // Compose Tactical UI Layer
            when (route.phase) {
                GamePhase.TITLE -> {
                    when (activeModal) {
                        ActiveModal.NONE -> {
                            TitleOverlay(
                                profile = profile,
                                selectedMap = route.selectedMap,
                                selectedDifficulty = route.difficulty,
                                savedCheckpoint = savedCheckpoint,
                                reducedMotionEnabled = isReducedMotion,
                                dailyContracts = dailyContracts,
                                todayEpochDay = todayEpochDay,
                                onSelectDifficulty = viewModel::selectDifficulty,
                                onPlayNow = requestNewRun,
                                onResumeRun = viewModel::resumeSavedRun,
                                onOpenDailyOps = viewModel::openDailyOps,
                                onOpenMaps = viewModel::openMaps,
                                onOpenArmory = viewModel::openArmory,
                                onOpenShop = viewModel::openShop,
                                onOpenCodex = viewModel::openCodex,
                                onOpenLeaderboard = viewModel::openLeaderboard,
                                onToggleSfx = viewModel::toggleSfx,
                                onToggleHaptics = viewModel::toggleHaptics,
                                onToggleReducedMotion = viewModel::toggleReducedMotion,
                                onClaimDailyBounty = viewModel::claimDailyBounty,
                                restoreFocusModal = restoreTitleFocusModal,
                                onFocusRestored = { restoreTitleFocusModal = null },
                            )
                        }

                        ActiveModal.DAILY_OPS -> {
                            DailyOpsOverlay(
                                profile = profile,
                                todayEpochDay = todayEpochDay,
                                contracts = dailyContracts,
                                operation = dailyOperation,
                                reducedMotionEnabled = isReducedMotion,
                                onClaimStreak = viewModel::claimStreakReward,
                                onClaimContract = viewModel::claimContractReward,
                                onLaunchDailyOp = viewModel::launchDailyOperation,
                                onClose = viewModel::closeModal,
                            )
                        }

                        ActiveModal.SHOP -> {
                            ShopOverlay(
                                state = monetization,
                                profile = profile,
                                onSignInOrSync = { viewModel.signInOrSyncCloud(activity) },
                                onPurchaseProduct = { productId -> viewModel.purchaseShopProduct(activity, productId) },
                                onEquipSkin = viewModel::equipSkin,
                                onDismissStatus = viewModel::dismissMonetizationStatus,
                                onClose = viewModel::closeModal,
                            )
                        }

                        ActiveModal.MAPS -> {
                            val mapsHud by viewModel.hudState.collectAsStateWithLifecycle()
                            MapsOverlay(
                                selectedMap = route.selectedMap,
                                activeSeed = mapsHud.activeSeed,
                                autoRandomize = mapsHud.autoRandomizeDistrict,
                                onSelectMap = viewModel::selectMap,
                                onRerollDistrict = viewModel::rerollDistrict,
                                onToggleAutoRandomize = viewModel::setAutoRandomizeDistrict,
                                onDeployNow = requestNewRun,
                                onClose = viewModel::closeModal,
                            )
                        }

                        ActiveModal.ARMORY -> {
                            val hangarHud by viewModel.hudState.collectAsStateWithLifecycle()
                            HangarOverlay(
                                profile = profile,
                                previewedShip = hangarHud.selectedShip,
                                previewedSkin = route.selectedSkin,
                                onPreviewShip = viewModel::previewShipLive,
                                onUnlockShip = viewModel::unlockShip,
                                onEquipShip = viewModel::equipShip,
                                onDeployShip = viewModel::deployShip,
                                onPurchaseUpgrade = viewModel::purchaseHangarUpgrade,
                                onPreviewSkin = viewModel::previewSkinLive,
                                onEquipSkin = viewModel::equipSkin,
                                onClose = viewModel::closeModal,
                            )
                        }

                        ActiveModal.CODEX -> {
                            CodexOverlay(
                                onClose = viewModel::closeModal,
                                onReplayTraining = viewModel::replayTraining,
                            )
                        }

                        ActiveModal.LEADERBOARD -> {
                            LeaderboardOverlay(
                                scores = topScores,
                                selectedDifficulty = leaderboardDifficulty,
                                onSelectDifficulty = viewModel::selectLeaderboardDifficulty,
                                profile = profile,
                                onClose = viewModel::closeModal,
                            )
                        }
                    }
                }

                GamePhase.PLAYING, GamePhase.PAUSED -> {
                    CombatHudHost(
                        hudStateFlow = viewModel.hudState,
                        projectedOverlayStateFlow = viewModel.projectedOverlayState,
                        sfxEnabled = profile.sfxEnabled,
                        isPaused = route.phase == GamePhase.PAUSED,
                        onPause = viewModel::togglePause,
                        onToggleSfx = viewModel::toggleSfx,
                        onFireSuperweapon = viewModel::fireSuperweapon,
                        onSelectWarhead = viewModel::selectWarhead,
                        pauseButtonFocusRequester = combatPauseFocusRequester,
                        onSkipOnboarding = viewModel::skipOnboarding,
                        onToggleOrbitalAutoSweep = viewModel::toggleOrbitalLaserAutoSweep,
                    )
                    if (route.phase == GamePhase.PAUSED) {
                        val pausedHud by viewModel.hudState.collectAsStateWithLifecycle()
                        PauseOverlay(
                            sfxEnabled = profile.sfxEnabled,
                            sfxVolume = profile.sfxVolume,
                            hapticsEnabled = profile.hapticsEnabled,
                            reducedFlashAndShake = profile.reducedFlashAndShake,
                            reducedMotionEnabled = isReducedMotion,
                            systemReducedMotion = systemReducedMotion,
                            wave = pausedHud.wave,
                            score = pausedHud.score,
                            kills = pausedHud.kills,
                            pendingAction = pauseConfirmAction,
                            onPendingActionChange = { pauseConfirmAction = it },
                            onToggleSfx = viewModel::toggleSfx,
                            onSfxVolumeChange = viewModel::previewSfxVolume,
                            onSfxVolumeChangeFinished = viewModel::setSfxVolume,
                            onToggleHaptics = viewModel::toggleHaptics,
                            onToggleReducedFlashAndShake = viewModel::toggleReducedFlashAndShake,
                            onToggleReducedMotion = viewModel::toggleReducedMotion,
                            onResume = viewModel::togglePause,
                            onRestart = viewModel::restartCurrentRun,
                            onReturnMenu = viewModel::returnToMenu,
                            onReplayTraining = viewModel::replayTraining,
                        )
                    }
                }

                GamePhase.UPGRADE_DRAFT -> {
                    UpgradeDraftHost(
                        hudStateFlow = viewModel.hudState,
                        onPickUpgrade = viewModel::pickUpgrade,
                        onReroll = viewModel::rerollUpgradeDraft,
                        onSkip = viewModel::skipUpgradeDraft,
                        onPause = viewModel::togglePause,
                        removeAdsOwned = monetization.removeAdsOwned,
                        rewardStatusMessage = monetization.statusMessage,
                        isRewardError = monetization.isErrorMessage,
                        onRewardedReroll = { viewModel.requestRewardedDraftReroll(activity) },
                    )
                }

                GamePhase.GAME_OVER -> {
                    GameOverHost(
                        hudStateFlow = viewModel.hudState,
                        profile = profile,
                        onEquipSkin = viewModel::equipSkin,
                        onRestart = viewModel::restartCurrentRun,
                        onOpenArmory = viewModel::openArmoryFromGameOver,
                        onReturnMenu = viewModel::returnToMenu,
                        removeAdsOwned = monetization.removeAdsOwned,
                        debriefDoubledRunId = debriefDoubledRunId,
                        rewardStatusMessage = monetization.statusMessage,
                        isRewardError = monetization.isErrorMessage,
                        onSecondWindRevive = { viewModel.requestSecondWindRevive(activity) },
                        onDoubleDebriefCores = { viewModel.requestDoubleDebriefCores(activity) },
                    )
                }
            }

            if (graphicsErrorVisible) {
                GraphicsRecoveryBanner(
                    onRetry = {
                        viewModel.clearGraphicsError()
                        glView = null
                        glMountGeneration += 1
                    },
                    modifier =
                        Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }

            val checkpointToOverwrite = savedCheckpoint
            if (showOverwriteDialog && checkpointToOverwrite != null) {
                OverwriteCheckpointDialog(
                    checkpoint = checkpointToOverwrite,
                    onConfirm = {
                        showOverwriteDialog = false
                        viewModel.startGame()
                    },
                    onDismiss = { showOverwriteDialog = false },
                )
            }
        }
    }
}

@Composable
internal fun GraphicsRecoveryBanner(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .testTag("graphics_recovery_banner"),
        shape = RoundedCornerShape(12.dp),
        color = CarbonElevated,
        border = BorderStroke(1.dp, SignalCrimson),
        tonalElevation = 6.dp,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Display issue detected",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = HudTextPrimary,
                )
                Text(
                    text = "3D graphics couldn't load properly. Tap Retry to reload the battlefield.",
                    style = MaterialTheme.typography.bodySmall,
                    color = HudTextSecondary,
                )
            }
            Button(
                onClick = onRetry,
                modifier = Modifier.testTag("graphics_recovery_retry_button"),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = OrdnanceAmber,
                        contentColor = ObsidianBackdrop,
                    ),
            ) {
                Text(
                    text = "Retry",
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
internal fun NukeFlashOverlay(
    nukeFlashAlphaFlow: StateFlow<Float>,
    reducedFlashAndShake: Boolean = false,
) {
    val isReducedMotion = LocalReducedMotion.current
    if (isReducedMotion || reducedFlashAndShake) return
    val nukeFlashAlpha by nukeFlashAlphaFlow.collectAsStateWithLifecycle()
    if (nukeFlashAlpha > 0.01f) {
        val cappedAlpha = (nukeFlashAlpha * 0.45f).coerceIn(0f, 0.45f)
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .testTag("nuke_flash_overlay")
                    .background(
                        Brush.radialGradient(
                            0.0f to Color(1f, 0.94f, 0.78f, cappedAlpha),
                            0.38f to Color(1f, 0.94f, 0.78f, cappedAlpha * 0.35f),
                            0.72f to Color.Transparent,
                        ),
                    ),
        )
    }
}

@Composable
private fun BattlefieldAssistiveLayerHost(
    hudStateFlow: StateFlow<GameHudState>,
    onFocusChanged: (Boolean) -> Unit,
    onMoveReticle: (dx: Float, dz: Float) -> Unit,
    onCycleTarget: (direction: Int, wrap: Boolean) -> Boolean,
    onFireAtReticle: () -> Unit,
    onRedirectOrbitalBeam: () -> Boolean,
    onSelectWarhead: (WarheadMode) -> Unit,
    onFireSuperweapon: (SuperweaponType) -> Unit,
    onPause: () -> Unit,
) {
    val hud by hudStateFlow.collectAsStateWithLifecycle()
    BattlefieldAssistiveLayer(
        hud = hud,
        onFocusChanged = onFocusChanged,
        onMoveReticle = onMoveReticle,
        onCycleTarget = onCycleTarget,
        onFireAtReticle = onFireAtReticle,
        onRedirectOrbitalBeam = onRedirectOrbitalBeam,
        onSelectWarhead = onSelectWarhead,
        onFireSuperweapon = onFireSuperweapon,
        onPause = onPause,
    )
}

@Composable
private fun CombatHudHost(
    hudStateFlow: StateFlow<GameHudState>,
    projectedOverlayStateFlow: StateFlow<ProjectedOverlayState>,
    sfxEnabled: Boolean,
    isPaused: Boolean,
    onPause: () -> Unit,
    onToggleSfx: () -> Unit,
    onFireSuperweapon: (SuperweaponType) -> Unit,
    onSelectWarhead: (WarheadMode) -> Unit,
    pauseButtonFocusRequester: FocusRequester? = null,
    onSkipOnboarding: () -> Unit = {},
    onToggleOrbitalAutoSweep: () -> Unit,
) {
    val hud by hudStateFlow.collectAsStateWithLifecycle()
    CombatHud(
        hud = hud,
        sfxEnabled = sfxEnabled,
        onPause = onPause,
        onToggleSfx = onToggleSfx,
        onFireSuperweapon = onFireSuperweapon,
        onSelectWarhead = onSelectWarhead,
        pauseButtonFocusRequester = pauseButtonFocusRequester,
        onSkipOnboarding = onSkipOnboarding,
        onToggleOrbitalAutoSweep = onToggleOrbitalAutoSweep,
        isPaused = isPaused,
        projectedOverlayStateFlow = projectedOverlayStateFlow,
    )
}

@Composable
private fun UpgradeDraftHost(
    hudStateFlow: StateFlow<GameHudState>,
    onPickUpgrade: (UpgradeDefinition) -> Unit,
    onReroll: () -> Unit,
    onSkip: () -> Unit,
    onPause: () -> Unit,
    removeAdsOwned: Boolean = false,
    rewardStatusMessage: String? = null,
    isRewardError: Boolean = false,
    onRewardedReroll: (() -> Unit)? = null,
) {
    val hud by hudStateFlow.collectAsStateWithLifecycle()
    UpgradeDraftOverlay(
        hud = hud,
        onPickUpgrade = onPickUpgrade,
        onReroll = onReroll,
        onSkip = onSkip,
        onPause = onPause,
        removeAdsOwned = removeAdsOwned,
        rewardStatusMessage = rewardStatusMessage,
        isRewardError = isRewardError,
        onRewardedReroll = onRewardedReroll,
    )
}

@Composable
private fun GameOverHost(
    hudStateFlow: StateFlow<GameHudState>,
    profile: CareerProfile,
    onEquipSkin: (SiloSkin) -> Unit,
    onRestart: () -> Unit,
    onOpenArmory: (SiloSkin?) -> Unit,
    onReturnMenu: () -> Unit,
    removeAdsOwned: Boolean = false,
    debriefDoubledRunId: String? = null,
    rewardStatusMessage: String? = null,
    isRewardError: Boolean = false,
    onSecondWindRevive: (() -> Unit)? = null,
    onDoubleDebriefCores: (() -> Unit)? = null,
) {
    val hud by hudStateFlow.collectAsStateWithLifecycle()
    GameOverOverlay(
        hud = hud,
        profile = profile,
        onEquipSkin = onEquipSkin,
        onRestart = onRestart,
        onOpenArmory = onOpenArmory,
        onReturnMenu = onReturnMenu,
        removeAdsOwned = removeAdsOwned,
        debriefCoresDoubled = debriefDoubledRunId == hud.runId && hud.runId.isNotEmpty(),
        rewardStatusMessage = rewardStatusMessage,
        isRewardError = isRewardError,
        onSecondWindRevive = onSecondWindRevive,
        onDoubleDebriefCores = onDoubleDebriefCores,
    )
}

internal fun orientationForPhase(phase: GamePhase): Int =
    when (phase) {
        GamePhase.PLAYING -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE

        GamePhase.TITLE,
        GamePhase.PAUSED,
        GamePhase.UPGRADE_DRAFT,
        GamePhase.GAME_OVER,
        -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

internal tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

@Composable
internal fun SyncPhaseOrientation(phase: GamePhase) {
    val context = LocalContext.current
    LaunchedEffect(phase) {
        val activity = context.findActivity() ?: return@LaunchedEffect
        val targetOrientation = orientationForPhase(phase)
        if (activity.requestedOrientation != targetOrientation) {
            activity.requestedOrientation = targetOrientation
        }
    }
}
