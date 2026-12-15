package com.example.ui

import android.app.Activity
import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.ProceduralSoundEngine
import com.example.audio.SoundEffect
import com.example.data.AtomStrikeDatabase
import com.example.data.BattleMap
import com.example.data.CareerProfile
import com.example.data.DailyBountyCatalog
import com.example.data.DailyContractRecord
import com.example.data.DailyOperationRecord
import com.example.data.DailyOpsGenerator
import com.example.data.DefenseShip
import com.example.data.DifficultyMode
import com.example.data.GameRepository
import com.example.data.HangarUpgrade
import com.example.data.HighScoreRecord
import com.example.data.PurchaseResult
import com.example.data.RunCheckpoint
import com.example.data.SiloSkin
import com.example.data.SuperweaponType
import com.example.data.UpgradeDefinition
import com.example.data.WarheadMode
import com.example.data.currentUtcEpochDay
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.game.GameSimulation
import com.example.game.ProjectedOverlayState
import com.example.game.ScreenRouteState
import com.example.game.SimulationListener
import com.example.monetization.CloudMonetizationRepository
import com.example.monetization.MonetizationGateway
import com.example.monetization.MonetizationUiState
import com.example.monetization.RewardOutcome
import com.example.monetization.RewardedPlacement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class ActiveModal {
    NONE,
    MAPS,
    ARMORY,
    SHOP,
    CODEX,
    LEADERBOARD,
    DAILY_OPS,
}

class GameViewModel internal constructor(
    application: Application,
    repositoryProvider: () -> GameRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val bootstrapDelayMs: Long = 140L,
    monetizationGatewayProvider: () -> MonetizationGateway = {
        CloudMonetizationRepository(
            application,
            AtomStrikeDatabase.getInstance(application).monetizationCacheDao(),
        )
    },
) : AndroidViewModel(application),
    SimulationListener {
    constructor(application: Application) : this(
        application = application,
        repositoryProvider = {
            GameRepository(AtomStrikeDatabase.getInstance(application))
        },
    )

    val soundEngine = ProceduralSoundEngine(application)
    val simulation = GameSimulation(soundEngine)

    private val repository: GameRepository by lazy(repositoryProvider)
    private val monetizationGateway: MonetizationGateway by lazy(monetizationGatewayProvider)
    private val writeMutex = Mutex()

    private val _screenRouteState = MutableStateFlow(ScreenRouteState())
    val screenRouteState: StateFlow<ScreenRouteState> = _screenRouteState.asStateFlow()

    private val _hudState = MutableStateFlow(GameHudState())
    val hudState: StateFlow<GameHudState> = _hudState.asStateFlow()

    private val _projectedOverlayState = MutableStateFlow(ProjectedOverlayState())
    val projectedOverlayState: StateFlow<ProjectedOverlayState> = _projectedOverlayState.asStateFlow()

    private val _nukeFlashAlpha = MutableStateFlow(0f)
    val nukeFlashAlpha: StateFlow<Float> = _nukeFlashAlpha.asStateFlow()

    private val _activeModal = MutableStateFlow(ActiveModal.NONE)
    val activeModal: StateFlow<ActiveModal> = _activeModal.asStateFlow()

    private val _careerProfile = MutableStateFlow(CareerProfile())
    val careerProfile: StateFlow<CareerProfile> = _careerProfile.asStateFlow()

    private val _topScores = MutableStateFlow<List<HighScoreRecord>>(emptyList())
    val topScores: StateFlow<List<HighScoreRecord>> = _topScores.asStateFlow()

    private val _monetizationState = MutableStateFlow(MonetizationUiState())
    val monetizationState: StateFlow<MonetizationUiState> = _monetizationState.asStateFlow()

    private val _debriefDoubledRunId = MutableStateFlow<String?>(null)
    val debriefDoubledRunId: StateFlow<String?> = _debriefDoubledRunId.asStateFlow()

    @Volatile
    private var monetizationBootstrapped = false

    private val _savedCheckpoint = MutableStateFlow<RunCheckpoint?>(null)
    val savedCheckpoint: StateFlow<RunCheckpoint?> = _savedCheckpoint.asStateFlow()

    private val _todayEpochDay = MutableStateFlow(DailyOpsGenerator.currentUtcEpochDay())
    val todayEpochDay: StateFlow<Long> = _todayEpochDay.asStateFlow()

    private val _dailyContracts =
        MutableStateFlow<List<DailyContractRecord>>(
            DailyOpsGenerator.generateContracts(_todayEpochDay.value),
        )
    val dailyContracts: StateFlow<List<DailyContractRecord>> = _dailyContracts.asStateFlow()

    private val _dailyOperation =
        MutableStateFlow<DailyOperationRecord?>(
            DailyOpsGenerator.generateOperation(_todayEpochDay.value),
        )
    val dailyOperation: StateFlow<DailyOperationRecord?> = _dailyOperation.asStateFlow()

    private val _leaderboardDifficultyFilter = MutableStateFlow<DifficultyMode?>(null)
    val leaderboardDifficultyFilter: StateFlow<DifficultyMode?> = _leaderboardDifficultyFilter.asStateFlow()

    private val _systemReducedMotion = MutableStateFlow(isSystemReducedMotionEnabled(application))
    val systemReducedMotion: StateFlow<Boolean> = _systemReducedMotion.asStateFlow()

    private val _reducedMotionEnabled = MutableStateFlow(_systemReducedMotion.value)
    val reducedMotionEnabled: StateFlow<Boolean> = _reducedMotionEnabled.asStateFlow()

    private val _graphicsErrorVisible = MutableStateFlow(false)
    val graphicsErrorVisible: StateFlow<Boolean> = _graphicsErrorVisible.asStateFlow()

    init {
        simulation.listener = this
        simulation.setReducedMotion(_reducedMotionEnabled.value)
        // Defer Room DB bootstrap onto IO after Frame 0 commits so startup never stalls SurfaceSyncGroup
        viewModelScope.launch(ioDispatcher) {
            if (bootstrapDelayMs > 0L) {
                delay(bootstrapDelayMs)
            }
            val sync =
                try {
                    repository.ensureDailyStateSynced()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to initialize daily state and career profile", e)
                    return@launch
                }
            _todayEpochDay.value = sync.epochDay
            _careerProfile.value = sync.profile
            _dailyContracts.value = sync.contracts
            _dailyOperation.value = sync.operation
            syncProfileToEngine(sync.profile)
            launch {
                repository.careerProfile
                    .catch { e -> Log.e(TAG, "Failed to observe career profile", e) }
                    .collect { profile ->
                        _careerProfile.value = profile
                        syncProfileToEngine(profile)
                    }
            }
            launch {
                observeLeaderboardScores()
            }
            launch {
                monetizationGateway.uiState
                    .catch { e -> Log.e(TAG, "Failed to observe monetization state", e) }
                    .collect { state ->
                        _monetizationState.value = state
                    }
            }
            launch {
                repository.savedCheckpoint
                    .catch { e -> Log.e(TAG, "Failed to observe saved checkpoint", e) }
                    .collect { checkpoint ->
                        _savedCheckpoint.value = checkpoint
                    }
            }
            launch {
                repository.activeEpochDay
                    .collect { day ->
                        _todayEpochDay.value = day
                    }
            }
            launch {
                repository.dailyContracts
                    .catch { e -> Log.e(TAG, "Failed to observe daily contracts", e) }
                    .collect { contracts ->
                        if (contracts.isNotEmpty()) {
                            _dailyContracts.value = contracts
                        }
                    }
            }
            launch {
                repository.dailyOperation
                    .catch { e -> Log.e(TAG, "Failed to observe daily operation", e) }
                    .collect { op ->
                        if (op != null) {
                            _dailyOperation.value = op
                        }
                    }
            }
        }
    }

    private fun launchPersistence(
        operation: String,
        block: suspend () -> Unit,
    ) {
        viewModelScope.launch(ioDispatcher) {
            try {
                writeMutex.withLock {
                    block()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Persistence operation failed: $operation", e)
            }
        }
    }

    /**
     * Initializes Firebase Auth, App Check, Firestore, Remote Config, Play Billing v7,
     * and AdMob mediation strictly after startup frame commit.
     */
    fun initializeMonetizationPostFrame() {
        if (monetizationBootstrapped) return
        monetizationBootstrapped = true
        viewModelScope.launch(Dispatchers.IO) {
            monetizationGateway.initializePostFirstFrame()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun observeLeaderboardScores() {
        _leaderboardDifficultyFilter
            .flatMapLatest { difficulty -> repository.observeScores(difficulty) }
            .catch { e -> Log.e(TAG, "Failed to observe top scores", e) }
            .collect { scores ->
                _topScores.value = scores
            }
    }

    private fun syncProfileToEngine(profile: CareerProfile) {
        val skin = SiloSkin.entries.firstOrNull { it.name == profile.selectedSkinName } ?: SiloSkin.DESERT_VANGUARD
        val diff = DifficultyMode.entries.firstOrNull { it.name == profile.selectedDifficultyName } ?: DifficultyMode.STANDARD
        val map = BattleMap.fromSavedName(profile.selectedMapName)
        val ship = profile.selectedShip()
        soundEngine.sfxEnabled = profile.sfxEnabled
        soundEngine.sfxVolume = profile.sfxVolume.coerceIn(0f, 1f)
        soundEngine.hapticsEnabled = profile.hapticsEnabled
        simulation.reducedFlashAndShake = profile.reducedFlashAndShake
        simulation.setTutorialCompleted(profile.tutorialCompleted)
        simulation.setHangarUpgrades(profile.hangarUpgradesSnapshot())
        if (simulation.phase == GamePhase.TITLE && simulation.activeDailyOperation == null) {
            simulation.setSkin(skin)
            simulation.setShip(ship)
            simulation.setDifficulty(diff)
            simulation.setMap(map)
        }
        syncMotionPolicy(profile)
    }

    private fun syncMotionPolicy(profile: CareerProfile = _careerProfile.value) {
        val effective = resolveReducedMotion(_systemReducedMotion.value, profile.reducedMotionEnabled)
        _reducedMotionEnabled.value = effective
        simulation.setReducedMotion(effective)
    }

    fun refreshSystemMotionScale(context: Context = getApplication()) {
        val systemEnabled = isSystemReducedMotionEnabled(context)
        _systemReducedMotion.value = systemEnabled
        syncMotionPolicy()
    }

    override fun onHudSnapshot(state: GameHudState) {
        val nextRoute =
            ScreenRouteState(
                phase = state.phase,
                selectedMap = state.selectedMap,
                selectedSkin = state.selectedSkin,
                difficulty = state.difficulty,
            )
        if (_screenRouteState.value != nextRoute) {
            _screenRouteState.value = nextRoute
        }
        _hudState.value = state
    }

    override fun onCheckpointReady(checkpoint: RunCheckpoint) {
        _savedCheckpoint.value = checkpoint
        launchPersistence("saveCheckpoint") {
            repository.saveCheckpoint(checkpoint)
        }
    }

    override fun onProjectedOverlaySnapshot(state: ProjectedOverlayState) {
        _projectedOverlayState.value = state
    }

    override fun onNukeFlashAlpha(alpha: Float) {
        _nukeFlashAlpha.value = alpha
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
    ) {
        _savedCheckpoint.value = null
        val dailyOpEpochDay = simulation.activeDailyOperation?.epochDay
        launchPersistence("recordCompletedRun") {
            repository.clearCheckpoint()
            val result =
                repository.recordCompletedRun(
                    score = score,
                    waveReached = wave,
                    kills = kills,
                    bossesDefeated = bossesDefeated,
                    difficulty = difficulty,
                    skin = skin,
                    map = map,
                    dailyOperationEpochDay = dailyOpEpochDay,
                )
            simulation.markRunSaveResult(
                runId = runId,
                isNewBest = result.isNewHighScore,
                unlocked = result.newlyUnlockedSkins,
                completedContractTitles = result.newlyCompletedContracts.map { it.title },
                streakAdvancedToDay = result.streakAdvancedToDay,
                dailyOpBonusCredits = result.dailyOpBonusCredits,
                unlockedBadges = result.newlyUnlockedBadges,
            )
            if (simulation.phase == GamePhase.GAME_OVER) {
                simulation.markRunSaveResult(
                    runId = runId,
                    isNewBest = result.isNewHighScore,
                    unlocked = result.newlyUnlockedSkins,
                    alloyEarned = result.alloyEarned,
                    completedContractTitles = result.newlyCompletedContracts.map { it.title },
                    streakAdvancedToDay = result.streakAdvancedToDay,
                    dailyOpBonusCredits = result.dailyOpBonusCredits,
                    unlockedBadges = result.newlyUnlockedBadges,
                )
            }
        }
    }

    override fun onOnboardingCompleted() {
        launchPersistence("setTutorialCompleted") {
            repository.setTutorialCompleted(true)
        }
    }

    fun startGame() {
        soundEngine.play(SoundEffect.UI_CLICK, 0.7f, 0.02f)
        _activeModal.value = ActiveModal.NONE
        _savedCheckpoint.value = null
        launchPersistence("clearCheckpoint") {
            repository.clearCheckpoint()
        }
        val profile = _careerProfile.value
        val diff = DifficultyMode.entries.firstOrNull { it.name == profile.selectedDifficultyName } ?: DifficultyMode.STANDARD
        val map = BattleMap.fromSavedName(profile.selectedMapName)
        simulation.setDifficulty(diff)
        simulation.setMap(map)
        simulation.startNewRun()
    }

    fun resumeSavedRun() {
        val checkpoint = _savedCheckpoint.value ?: return
        soundEngine.play(SoundEffect.UI_CLICK, 0.75f, 0.02f)
        _activeModal.value = ActiveModal.NONE
        simulation.restoreCheckpoint(checkpoint)
    }

    fun replayTraining() {
        soundEngine.play(SoundEffect.UI_CLICK, 0.7f, 0.02f)
        _activeModal.value = ActiveModal.NONE
        simulation.startNewRun(forceOnboarding = true)
    }

    fun skipOnboarding() {
        soundEngine.play(SoundEffect.UI_CLICK, 0.55f, 0.02f)
        simulation.skipOnboarding()
    }

    fun restartCurrentRun() {
        val activeOp = simulation.activeDailyOperation
        if (activeOp != null) {
            soundEngine.play(SoundEffect.UI_CLICK, 0.7f, 0.02f)
            _activeModal.value = ActiveModal.NONE
            simulation.startDailyOperation(activeOp)
        } else {
            startGame()
        }
    }

    fun openDailyOps() {
        soundEngine.play(SoundEffect.UI_CLICK, 0.65f, 0.03f)
        _activeModal.value = ActiveModal.DAILY_OPS
        launchPersistence("ensureDailyStateSynced") {
            repository.ensureDailyStateSynced()
        }
    }

    fun claimStreakReward() {
        launchPersistence("claimDailyStreakReward") {
            val claimed = repository.claimDailyStreakReward()
            if (claimed != null) {
                soundEngine.play(SoundEffect.UPGRADE_CHIME, 0.75f, 0.03f)
            }
        }
    }

    fun claimContractReward(contractId: String) {
        launchPersistence("claimContractReward") {
            val claimed = repository.claimContractReward(contractId)
            if (claimed != null) {
                soundEngine.play(SoundEffect.UPGRADE_CHIME, 0.75f, 0.03f)
            }
        }
    }

    fun launchDailyOperation() {
        val op = _dailyOperation.value ?: DailyOpsGenerator.generateOperation(_todayEpochDay.value)
        val config = DailyOpsGenerator.toOperationConfig(op)
        soundEngine.play(SoundEffect.UI_CLICK, 0.75f, 0.02f)
        _activeModal.value = ActiveModal.NONE
        _savedCheckpoint.value = null
        launchPersistence("clearCheckpoint") {
            repository.clearCheckpoint()
        }
        simulation.startDailyOperation(config)
    }

    fun openMaps() {
        soundEngine.play(SoundEffect.UI_CLICK, 0.65f, 0.03f)
        _activeModal.value = ActiveModal.MAPS
    }

    fun openArmory() {
        soundEngine.play(SoundEffect.UI_CLICK, 0.65f, 0.03f)
        if (simulation.phase == GamePhase.GAME_OVER) {
            simulation.returnToTitle()
        }
        _activeModal.value = ActiveModal.ARMORY
    }

    fun openShop() {
        soundEngine.play(SoundEffect.UI_CLICK, 0.65f, 0.03f)
        if (simulation.phase == GamePhase.GAME_OVER) {
            simulation.returnToTitle()
        }
        monetizationGateway.clearStatusMessage()
        _activeModal.value = ActiveModal.SHOP
    }

    fun signInOrSyncCloud(activity: Activity?) {
        soundEngine.play(SoundEffect.UI_CLICK, 0.6f, 0.03f)
        viewModelScope.launch {
            monetizationGateway.signInOrSyncWithGoogle(activity)
        }
    }

    fun purchaseShopProduct(
        activity: Activity?,
        productId: String,
    ) {
        soundEngine.play(SoundEffect.UI_CLICK, 0.65f, 0.03f)
        viewModelScope.launch {
            monetizationGateway.purchaseProduct(activity, productId)
        }
    }

    fun dismissMonetizationStatus() {
        monetizationGateway.clearStatusMessage()
    }

    fun requestRewardedDraftReroll(activity: Activity?) {
        soundEngine.play(SoundEffect.UI_CLICK, 0.65f, 0.03f)
        val runId = _hudState.value.runId
        viewModelScope.launch {
            val outcome =
                monetizationGateway.requestRewardedPlacement(
                    activity = activity,
                    placement = RewardedPlacement.BONUS_DRAFT_REROLL,
                    runId = runId,
                )
            if (outcome is RewardOutcome.Granted) {
                simulation.grantBonusDraftReroll()
            }
        }
    }

    fun requestSecondWindRevive(activity: Activity?) {
        soundEngine.play(SoundEffect.UI_CLICK, 0.65f, 0.03f)
        val runId = _hudState.value.runId
        viewModelScope.launch {
            val outcome =
                monetizationGateway.requestRewardedPlacement(
                    activity = activity,
                    placement = RewardedPlacement.SECOND_WIND_REVIVE,
                    runId = runId,
                )
            if (outcome is RewardOutcome.Granted) {
                simulation.reviveSecondWind()
            }
        }
    }

    fun requestDoubleDebriefCores(activity: Activity?) {
        val hud = _hudState.value
        if (_debriefDoubledRunId.value == hud.runId) return
        soundEngine.play(SoundEffect.UI_CLICK, 0.65f, 0.03f)
        viewModelScope.launch {
            val outcome =
                monetizationGateway.requestRewardedPlacement(
                    activity = activity,
                    placement = RewardedPlacement.DOUBLE_DEBRIEF_CORES,
                    runId = hud.runId,
                    baseDebriefCores = hud.debriefAtomCoresEarned,
                )
            if (outcome is RewardOutcome.Granted) {
                _debriefDoubledRunId.value = hud.runId
                monetizationGateway.syncCloudEntitlements()
            }
        }
    }

    fun openCodex() {
        soundEngine.play(SoundEffect.UI_CLICK, 0.65f, 0.03f)
        _activeModal.value = ActiveModal.CODEX
    }

    fun openLeaderboard() {
        soundEngine.play(SoundEffect.UI_CLICK, 0.65f, 0.03f)
        _activeModal.value = ActiveModal.LEADERBOARD
    }

    fun selectLeaderboardDifficulty(difficulty: DifficultyMode?) {
        if (_leaderboardDifficultyFilter.value == difficulty) return
        soundEngine.play(SoundEffect.UI_CLICK, 0.55f, 0.03f)
        _leaderboardDifficultyFilter.value = difficulty
    }

    fun selectMap(map: BattleMap) {
        simulation.selectMap(map)
        _careerProfile.update { it.copy(selectedMapName = map.name) }
        launchPersistence("selectMap") {
            repository.selectMap(map)
        }
    }

    fun rerollDistrict() {
        simulation.rerollDistrict()
    }

    fun setAutoRandomizeDistrict(enabled: Boolean) {
        soundEngine.play(SoundEffect.UI_CLICK, 0.6f, 0.04f)
        simulation.setAutoRandomizeDistrict(enabled)
    }

    fun closeModal() {
        soundEngine.play(SoundEffect.UI_CLICK, 0.55f, 0.03f)
        _activeModal.value = ActiveModal.NONE
        // Restore persisted skin and ship in case user previewed a locked item
        val profile = careerProfile.value
        val savedSkin = SiloSkin.entries.firstOrNull { it.name == profile.selectedSkinName } ?: SiloSkin.DESERT_VANGUARD
        simulation.setSkin(savedSkin)
        simulation.setShip(profile.selectedShip())
    }

    fun previewSkinLive(skin: SiloSkin) {
        soundEngine.play(SoundEffect.UI_CLICK, 0.55f, 0.04f)
        simulation.setSkin(skin)
    }

    fun equipSkin(skin: SiloSkin) {
        soundEngine.play(SoundEffect.UPGRADE_CHIME, 0.7f, 0.03f)
        simulation.setSkin(skin)
        _careerProfile.update { it.copy(selectedSkinName = skin.name) }
        launchPersistence("selectSkin") {
            repository.selectSkin(skin)
        }
    }

    fun previewShipLive(ship: DefenseShip) {
        soundEngine.play(SoundEffect.UI_CLICK, 0.55f, 0.04f)
        simulation.setShip(ship)
    }

    fun unlockShip(ship: DefenseShip) {
        viewModelScope.launch {
            when (val result = repository.unlockShip(ship)) {
                is PurchaseResult.Success -> {
                    soundEngine.play(SoundEffect.UPGRADE_CHIME, 0.85f, 0.03f)
                    _careerProfile.value = result.profile
                    simulation.setShip(ship)
                }

                else -> {
                    Unit
                }
            }
        }
    }

    fun equipShip(ship: DefenseShip) {
        val current = _careerProfile.value
        if (ship !in current.unlockedShips()) return
        soundEngine.play(SoundEffect.UPGRADE_CHIME, 0.75f, 0.03f)
        simulation.setShip(ship)
        _careerProfile.value = current.copy(selectedShipName = ship.name)
        viewModelScope.launch {
            repository.selectShip(ship)
        }
    }

    fun deployShip(ship: DefenseShip) {
        val current = _careerProfile.value
        if (ship !in current.unlockedShips()) return
        if (current.selectedShip() != ship) {
            simulation.setShip(ship)
            _careerProfile.value = current.copy(selectedShipName = ship.name)
            viewModelScope.launch {
                repository.selectShip(ship)
            }
        }
        startGame()
    }

    fun purchaseHangarUpgrade(upgrade: HangarUpgrade) {
        viewModelScope.launch {
            when (val result = repository.purchaseHangarUpgrade(upgrade)) {
                is PurchaseResult.Success -> {
                    soundEngine.play(SoundEffect.UPGRADE_CHIME, 0.8f, 0.03f)
                    _careerProfile.value = result.profile
                    simulation.setHangarUpgrades(result.profile.hangarUpgradesSnapshot())
                }

                else -> {
                    Unit
                }
            }
        }
    }

    fun selectDifficulty(mode: DifficultyMode) {
        soundEngine.play(SoundEffect.UI_CLICK, 0.6f, 0.04f)
        simulation.setDifficulty(mode)
        _careerProfile.update { it.copy(selectedDifficultyName = mode.name) }
        launchPersistence("selectDifficulty") {
            repository.selectDifficulty(mode)
        }
    }

    fun toggleSfx() {
        var next = false
        _careerProfile.update { current ->
            next = !current.sfxEnabled
            current.copy(sfxEnabled = next)
        }
        soundEngine.sfxEnabled = next
        if (next) soundEngine.play(SoundEffect.UI_CLICK, 0.6f, 0.02f)
        launchPersistence("setSfxEnabled") {
            repository.setSfxEnabled(next)
        }
    }

    fun toggleHaptics() {
        var next = false
        _careerProfile.update { current ->
            next = !current.hapticsEnabled
            current.copy(hapticsEnabled = next)
        }
        soundEngine.hapticsEnabled = next
        launchPersistence("setHapticsEnabled") {
            repository.setHapticsEnabled(next)
        }
    }

    fun previewSfxVolume(volume: Float) {
        val clamped = if (volume.isNaN()) 0f else volume.coerceIn(0f, 1f)
        soundEngine.sfxVolume = clamped
    }

    fun setSfxVolume(volume: Float) {
        val clamped = if (volume.isNaN()) 0f else volume.coerceIn(0f, 1f)
        soundEngine.sfxVolume = clamped
        _careerProfile.update { it.copy(sfxVolume = clamped) }
        launchPersistence("setSfxVolume") {
            repository.setSfxVolume(clamped)
        }
    }

    fun toggleReducedFlashAndShake() {
        var next = false
        _careerProfile.update { current ->
            next = !current.reducedFlashAndShake
            current.copy(reducedFlashAndShake = next)
        }
        simulation.reducedFlashAndShake = next
        soundEngine.play(SoundEffect.UI_CLICK, 0.6f, 0.02f)
        launchPersistence("setReducedFlashAndShake") {
            repository.setReducedFlashAndShake(next)
        }
    }

    fun toggleReducedMotion() {
        var updated = _careerProfile.value
        _careerProfile.update { current ->
            updated = current.copy(reducedMotionEnabled = !current.reducedMotionEnabled)
            updated
        }
        syncMotionPolicy(updated)
        launchPersistence("setReducedMotionEnabled") {
            repository.setReducedMotionEnabled(updated.reducedMotionEnabled)
        }
    }

    fun claimDailyBounty() {
        val today = currentUtcEpochDay()
        var claimed = false
        _careerProfile.update { current ->
            val state = DailyBountyCatalog.resolveState(current, today)
            if (!state.isClaimable) {
                current
            } else {
                claimed = true
                current.copy(
                    dailyBountyEpochDay = today,
                    dailyBountyProgress = state.progress,
                    dailyBountyClaimed = true,
                )
            }
        }
        if (!claimed) return
        soundEngine.play(SoundEffect.UPGRADE_CHIME, 0.7f, 0.03f)
        launchPersistence("claimDailyBounty") {
            repository.claimDailyBounty()
        }
    }

    fun togglePause() {
        if (simulation.phase == GamePhase.PLAYING || simulation.phase == GamePhase.UPGRADE_DRAFT) {
            soundEngine.stopCombatStreams()
        }
        soundEngine.play(SoundEffect.UI_CLICK, 0.55f, 0.02f)
        simulation.togglePause()
    }

    fun pauseIfPlaying() {
        soundEngine.stopCombatStreams()
        simulation.pauseIfPlaying()
        simulation.requestCheckpoint()
    }

    fun onAppBackgrounded() {
        soundEngine.onPause()
    }

    fun onAppForegrounded() {
        soundEngine.onResume()
    }

    fun returnToMenu() {
        simulation.requestCheckpoint()
        soundEngine.stopCombatStreams()
        soundEngine.play(SoundEffect.UI_CLICK, 0.6f, 0.02f)
        _activeModal.value = ActiveModal.NONE
        simulation.returnToTitle()
        val profile = _careerProfile.value
        val diff = DifficultyMode.entries.firstOrNull { it.name == profile.selectedDifficultyName } ?: DifficultyMode.STANDARD
        val map = BattleMap.fromSavedName(profile.selectedMapName)
        simulation.setDifficulty(diff)
        simulation.setMap(map)
    }

    fun openArmoryFromGameOver(previewSkin: SiloSkin? = null) {
        soundEngine.play(SoundEffect.UI_CLICK, 0.65f, 0.03f)
        simulation.returnToTitle()
        if (previewSkin != null) {
            simulation.setSkin(previewSkin)
        }
        _activeModal.value = ActiveModal.ARMORY
    }

    fun pickUpgrade(upgrade: UpgradeDefinition) {
        simulation.selectUpgrade(upgrade)
    }

    fun rerollUpgradeDraft() {
        simulation.rerollUpgradeDraft()
    }

    fun skipUpgradeDraft() {
        simulation.skipUpgradeDraft()
    }

    fun fireSuperweapon(type: SuperweaponType) {
        simulation.activateSuperweapon(type)
    }

    fun selectWarhead(mode: WarheadMode) {
        simulation.selectWarheadMode(mode)
    }

    fun onCoreShaderFailure() {
        _graphicsErrorVisible.value = true
    }

    fun clearGraphicsError() {
        _graphicsErrorVisible.value = false
    }

    fun setReticleFocusActive(active: Boolean) {
        simulation.setReticleFocusActive(active)
    }

    fun moveReticle(
        dx: Float,
        dz: Float,
    ) {
        simulation.moveReticle(dx, dz)
    }

    fun cycleReticleTarget(
        direction: Int,
        wrap: Boolean = true,
    ): Boolean = simulation.cycleReticleTarget(direction, wrap)

    fun fireAtReticle() {
        simulation.fireAtReticle()
    }

    fun redirectOrbitalBeamToReticle(): Boolean = simulation.redirectOrbitalBeamToReticle()

    fun toggleOrbitalLaserAutoSweep() {
        soundEngine.play(SoundEffect.UI_CLICK, 0.6f, 0.04f)
        simulation.toggleOrbitalLaserAutoSweep()
    }

    override fun onCleared() {
        super.onCleared()
        simulation.listener = null
        simulation.screenProjector = null
        simulation.screenRaycaster = null
        simulation.screenRayUnprojector = null
        if (monetizationBootstrapped) {
            monetizationGateway.release()
        }
        soundEngine.release()
    }

    companion object {
        private const val TAG = "GameViewModel"
    }
}
