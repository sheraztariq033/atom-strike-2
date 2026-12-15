package com.example.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MobileOff
import androidx.compose.material.icons.filled.MotionPhotosAuto
import androidx.compose.material.icons.filled.MotionPhotosOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BattleMap
import com.example.data.CareerMilestoneLadder
import com.example.data.CareerProfile
import com.example.data.DailyBountyCatalog
import com.example.data.DailyBountyState
import com.example.data.DailyContractRecord
import com.example.data.DailyOpsGenerator
import com.example.data.DifficultyMode
import com.example.data.RunCheckpoint
import com.example.data.StreakDayStatus
import com.example.data.currentUtcEpochDay
import com.example.ui.theme.AegisCyan
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonGlass
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.HudTextMuted
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.ObsidianBackdrop
import com.example.ui.theme.OrdnanceAmber
import com.example.ui.theme.SupplyEmerald
import java.text.NumberFormat
import java.util.Locale

/**
 * Tactical command deck that adapts cleanly to both landscape and portrait viewports.
 * Keeps the central 3D city skyline, glowing bridges, and nuclear silo unobstructed while
 * anchoring telemetry at the top and city/difficulty/action controls along the bottom command dock.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TitleOverlay(
    profile: CareerProfile,
    selectedMap: BattleMap,
    selectedDifficulty: DifficultyMode,
    savedCheckpoint: RunCheckpoint? = null,
    reducedMotionEnabled: Boolean = LocalReducedMotion.current,
    dailyContracts: List<DailyContractRecord> = emptyList(),
    todayEpochDay: Long = DailyOpsGenerator.currentUtcEpochDay(),
    onSelectDifficulty: (DifficultyMode) -> Unit,
    onPlayNow: () -> Unit,
    onResumeRun: () -> Unit = {},
    onOpenDailyOps: () -> Unit = {},
    onOpenMaps: () -> Unit,
    onOpenArmory: () -> Unit,
    onOpenShop: () -> Unit = {},
    onOpenCodex: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onToggleSfx: () -> Unit,
    onToggleHaptics: () -> Unit,
    onToggleReducedMotion: () -> Unit = {},
    onClaimDailyBounty: () -> Unit = {},
    currentEpochDay: Long = currentUtcEpochDay(),
    restoreFocusModal: ActiveModal? = null,
    onFocusRestored: () -> Unit = {},
) {
    val mapAccent = Color(selectedMap.accentHex.toInt())
    val fmt = rememberIntegerFormatter()
    val streakStates = DailyOpsGenerator.computeStreakDayStates(profile, todayEpochDay)
    val hasClaimableStreak = streakStates.any { it.status == StreakDayStatus.READY_TO_CLAIM }
    val claimableContracts = dailyContracts.count { it.isClaimable }
    val completedContracts = dailyContracts.count { it.isCompleted }
    val contractTotal = dailyContracts.size.coerceAtLeast(3)
    val hasClaimableDailyReward = hasClaimableStreak || claimableContracts > 0
    val displayStreakDay =
        streakStates.firstOrNull { it.status == StreakDayStatus.READY_TO_CLAIM }?.dayNumber
            ?: streakStates.count { it.status == StreakDayStatus.COMPLETED }.coerceAtLeast(1)
    val dailyBounty =
        remember(profile, currentEpochDay) {
            DailyBountyCatalog.resolveState(profile, currentEpochDay)
        }
    val milestoneSummary =
        remember(profile) {
            CareerMilestoneLadder.evaluate(profile)
        }
    val mapsButtonFocus = remember { FocusRequester() }
    val armoryButtonFocus = remember { FocusRequester() }
    val codexButtonFocus = remember { FocusRequester() }
    val leaderboardButtonFocus = remember { FocusRequester() }
    val playNowButtonFocus = remember { FocusRequester() }
    val isPortrait = isPortraitLayout()
    val expandedFontScale = isExpandedFontScale()
    val difficultyLabel = stringResource(R.string.difficulty_label)

    LaunchedEffect(restoreFocusModal) {
        val target =
            when (restoreFocusModal) {
                ActiveModal.MAPS -> mapsButtonFocus
                ActiveModal.ARMORY -> armoryButtonFocus
                ActiveModal.CODEX -> codexButtonFocus
                ActiveModal.LEADERBOARD -> leaderboardButtonFocus
                ActiveModal.DAILY_OPS -> playNowButtonFocus
                ActiveModal.SHOP -> playNowButtonFocus
                ActiveModal.NONE -> playNowButtonFocus
                null -> null
            }
        if (target != null) {
            withFrameNanos { }
            runCatching { target.requestFocus() }
            onFocusRestored()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Subtle top & bottom edge vignettes that preserve an open, unobstructed 3D center viewport
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(if (isPortrait) 144.dp else 104.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            0.0f to ObsidianBackdrop.copy(alpha = 0.88f),
                            0.65f to ObsidianBackdrop.copy(alpha = 0.46f),
                            1.0f to Color.Transparent,
                        ),
                    ),
        )
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(if (isPortrait) 360.dp else 168.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.32f to ObsidianBackdrop.copy(alpha = 0.68f),
                            1.0f to ObsidianBackdrop.copy(alpha = 0.95f),
                        ),
                    ),
        )

        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            val compactDock = !isPortrait && !expandedFontScale && maxWidth < 700.dp
            val verticalPad =
                when {
                    isPortrait -> 12.dp
                    compactDock -> 4.dp
                    else -> 10.dp
                }
            val minContentHeight = (maxHeight - verticalPad * 2).coerceAtLeast(0.dp)
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = verticalPad),
            ) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = minContentHeight),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (isPortrait) {
                        // ==================== TOP HEADER (2-TIER PORTRAIT) ====================
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                BrandTitleLockup(
                                    selectedMap = selectedMap,
                                    mapAccent = mapAccent,
                                )
                                QuickSettingsToggles(
                                    profile = profile,
                                    reducedMotionEnabled = reducedMotionEnabled,
                                    onToggleSfx = onToggleSfx,
                                    onToggleHaptics = onToggleHaptics,
                                    onToggleReducedMotion = onToggleReducedMotion,
                                )
                            }

                            DailyOpsStatusPill(
                                displayStreakDay = displayStreakDay,
                                completedContracts = completedContracts,
                                contractTotal = contractTotal,
                                claimableContracts = claimableContracts,
                                hasClaimableDailyReward = hasClaimableDailyReward,
                                onOpenDailyOps = onOpenDailyOps,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            // Full-width dark glass telemetry bar
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = CarbonGlass.copy(alpha = 0.84f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, CarbonBorder.copy(alpha = 0.75f)),
                            ) {
                                if (expandedFontScale) {
                                    FlowRow(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp, horizontal = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        TelemetryChip(
                                            stringResource(R.string.telemetry_best),
                                            fmt.format(profile.highestScore),
                                            OrdnanceAmber,
                                        )
                                        TelemetryChip(stringResource(R.string.telemetry_wave), "${profile.highestWave}", AegisCyan)
                                        TelemetryChip(
                                            stringResource(R.string.telemetry_kills),
                                            fmt.format(profile.totalKills),
                                            HudTextPrimary,
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp, horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        TelemetryChip(
                                            label = stringResource(R.string.telemetry_best),
                                            value = fmt.format(profile.highestScore),
                                            color = OrdnanceAmber,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Box(
                                            modifier =
                                                Modifier
                                                    .width(1.dp)
                                                    .height(22.dp)
                                                    .background(CarbonBorder.copy(alpha = 0.6f)),
                                        )
                                        TelemetryChip(
                                            label = stringResource(R.string.telemetry_wave),
                                            value = "${profile.highestWave}",
                                            color = AegisCyan,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Box(
                                            modifier =
                                                Modifier
                                                    .width(1.dp)
                                                    .height(22.dp)
                                                    .background(CarbonBorder.copy(alpha = 0.6f)),
                                        )
                                        TelemetryChip(
                                            label = stringResource(R.string.telemetry_kills),
                                            value = fmt.format(profile.totalKills),
                                            color = HudTextPrimary,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }

                            DailyBountyStrip(
                                bountyState = dailyBounty,
                                reducedMotionEnabled = reducedMotionEnabled,
                                onClaim = onClaimDailyBounty,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // ==================== BOTTOM COMMAND DECK (PORTRAIT) ====================
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (savedCheckpoint != null) {
                                SavedRunSummaryPill(
                                    savedCheckpoint = savedCheckpoint,
                                    fmt = fmt,
                                    expandedFontScale = expandedFontScale,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            ActiveCityBannerCard(
                                selectedMap = selectedMap,
                                mapAccent = mapAccent,
                                isPortrait = true,
                                onOpenMaps = onOpenMaps,
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 66.dp)
                                        .focusRequester(mapsButtonFocus),
                            )

                            if (expandedFontScale) {
                                FlowRow(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .selectableGroup()
                                            .semantics { contentDescription = difficultyLabel },
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    DifficultyMode.entries.forEach { mode ->
                                        DifficultyTile(
                                            mode = mode,
                                            active = mode == selectedDifficulty,
                                            onClick = { onSelectDifficulty(mode) },
                                            modifier = Modifier.widthIn(min = 140.dp),
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .selectableGroup()
                                            .semantics { contentDescription = difficultyLabel },
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    DifficultyMode.entries.forEach { mode ->
                                        DifficultyTile(
                                            mode = mode,
                                            active = mode == selectedDifficulty,
                                            onClick = { onSelectDifficulty(mode) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }

                            // Navigation Dock Row (wraps cleanly at expanded font scale)
                            if (expandedFontScale) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    DockActionButton(
                                        label = "OPS",
                                        icon = Icons.Filled.CalendarMonth,
                                        accent = if (hasClaimableDailyReward) OrdnanceAmber else SupplyEmerald,
                                        highlighted = hasClaimableDailyReward,
                                        tag = "daily_ops_button",
                                        onClick = onOpenDailyOps,
                                    )
                                    DockActionButton(
                                        label = stringResource(R.string.armory),
                                        icon = Icons.Filled.Shield,
                                        accent = AegisCyan,
                                        highlighted = false,
                                        tag = "armory_button",
                                        modifier = Modifier.focusRequester(armoryButtonFocus),
                                        onClick = onOpenArmory,
                                    )
                                    DockActionButton(
                                        label = stringResource(R.string.shop),
                                        icon = Icons.Filled.Storefront,
                                        accent = OrdnanceAmber,
                                        highlighted = true,
                                        tag = "shop_button",
                                        onClick = onOpenShop,
                                    )
                                    DockActionButton(
                                        label = stringResource(R.string.intel),
                                        icon = Icons.Filled.MenuBook,
                                        accent = HudTextPrimary,
                                        highlighted = false,
                                        tag = "codex_button",
                                        modifier = Modifier.focusRequester(codexButtonFocus),
                                        onClick = onOpenCodex,
                                    )
                                    DockActionButton(
                                        label = stringResource(R.string.leaderboard),
                                        icon = Icons.Filled.EmojiEvents,
                                        accent = HudTextPrimary,
                                        highlighted = false,
                                        tag = "leaderboard_button",
                                        badgeText = "${milestoneSummary.unlockedCount}/${milestoneSummary.totalCount}",
                                        badgeTag = "scores_milestone_badge",
                                        modifier = Modifier.focusRequester(leaderboardButtonFocus),
                                        onClick = onOpenLeaderboard,
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        DockActionButton(
                                            label = "OPS",
                                            icon = Icons.Filled.CalendarMonth,
                                            accent = if (hasClaimableDailyReward) OrdnanceAmber else SupplyEmerald,
                                            highlighted = hasClaimableDailyReward,
                                            tag = "daily_ops_button",
                                            modifier = Modifier.weight(1f),
                                            onClick = onOpenDailyOps,
                                        )
                                        DockActionButton(
                                            label = stringResource(R.string.armory),
                                            icon = Icons.Filled.Shield,
                                            accent = AegisCyan,
                                            highlighted = false,
                                            tag = "armory_button",
                                            modifier =
                                                Modifier
                                                    .weight(1f)
                                                    .focusRequester(armoryButtonFocus),
                                            onClick = onOpenArmory,
                                        )
                                        DockActionButton(
                                            label = stringResource(R.string.shop),
                                            icon = Icons.Filled.Storefront,
                                            accent = OrdnanceAmber,
                                            highlighted = true,
                                            tag = "shop_button",
                                            modifier = Modifier.weight(1f),
                                            onClick = onOpenShop,
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        DockActionButton(
                                            label = stringResource(R.string.intel),
                                            icon = Icons.Filled.MenuBook,
                                            accent = HudTextPrimary,
                                            highlighted = false,
                                            tag = "codex_button",
                                            modifier =
                                                Modifier
                                                    .weight(1f)
                                                    .focusRequester(codexButtonFocus),
                                            onClick = onOpenCodex,
                                        )
                                        DockActionButton(
                                            label = stringResource(R.string.leaderboard),
                                            icon = Icons.Filled.EmojiEvents,
                                            accent = HudTextPrimary,
                                            highlighted = false,
                                            tag = "leaderboard_button",
                                            badgeText = "${milestoneSummary.unlockedCount}/${milestoneSummary.totalCount}",
                                            badgeTag = "scores_milestone_badge",
                                            modifier =
                                                Modifier
                                                    .weight(1.22f)
                                                    .focusRequester(leaderboardButtonFocus),
                                            onClick = onOpenLeaderboard,
                                        )
                                    }
                                }
                            }

                            // Full-width primary CTA / Split Resume Group
                            if (savedCheckpoint != null) {
                                if (expandedFontScale) {
                                    ScalablePrimaryButton(
                                        text = stringResource(R.string.resume_wave_format, savedCheckpoint.wave),
                                        onClick = onResumeRun,
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 52.dp)
                                                .focusRequester(playNowButtonFocus)
                                                .testTag("resume_run_button"),
                                        icon = Icons.Filled.PlayArrow,
                                        iconSize = 20.dp,
                                        shape = RoundedCornerShape(10.dp),
                                        colors =
                                            ButtonDefaults.buttonColors(
                                                containerColor = OrdnanceAmber,
                                                contentColor = ObsidianBackdrop,
                                            ),
                                        textStyle = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                    )
                                    ScalableOutlinedActionButton(
                                        text = stringResource(R.string.new_run),
                                        onClick = onPlayNow,
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 52.dp)
                                                .testTag("new_run_button"),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, CarbonBorder),
                                        colors =
                                            ButtonDefaults.outlinedButtonColors(
                                                containerColor = CarbonGlass.copy(alpha = 0.88f),
                                                contentColor = HudTextPrimary,
                                            ),
                                        textStyle = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                    )
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        ScalablePrimaryButton(
                                            text = stringResource(R.string.resume_wave_format, savedCheckpoint.wave),
                                            onClick = onResumeRun,
                                            modifier =
                                                Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 52.dp)
                                                    .focusRequester(playNowButtonFocus)
                                                    .testTag("resume_run_button"),
                                            icon = Icons.Filled.PlayArrow,
                                            iconSize = 20.dp,
                                            shape = RoundedCornerShape(10.dp),
                                            colors =
                                                ButtonDefaults.buttonColors(
                                                    containerColor = OrdnanceAmber,
                                                    contentColor = ObsidianBackdrop,
                                                ),
                                            textStyle = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                        )
                                        ScalableOutlinedActionButton(
                                            text = stringResource(R.string.new_run),
                                            onClick = onPlayNow,
                                            modifier =
                                                Modifier
                                                    .heightIn(min = 52.dp)
                                                    .testTag("new_run_button"),
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, CarbonBorder),
                                            colors =
                                                ButtonDefaults.outlinedButtonColors(
                                                    containerColor = CarbonGlass.copy(alpha = 0.88f),
                                                    contentColor = HudTextPrimary,
                                                ),
                                            textStyle = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                        )
                                    }
                                }
                            } else {
                                ScalablePrimaryButton(
                                    text = stringResource(R.string.play_now),
                                    onClick = onPlayNow,
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .focusRequester(playNowButtonFocus)
                                            .testTag("play_now_button"),
                                    icon = Icons.Filled.PlayArrow,
                                    iconSize = 22.dp,
                                    shape = RoundedCornerShape(10.dp),
                                    colors =
                                        ButtonDefaults.buttonColors(
                                            containerColor = OrdnanceAmber,
                                            contentColor = ObsidianBackdrop,
                                        ),
                                    textStyle = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                                )
                            }
                        }
                    } else {
                        // ==================== TOP BAR (LANDSCAPE) ====================
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(if (compactDock) 4.dp else 6.dp),
                        ) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(if (compactDock) 4.dp else 8.dp),
                            ) {
                                BrandTitleLockup(
                                    selectedMap = selectedMap,
                                    mapAccent = mapAccent,
                                )

                                // Compact inline career telemetry pill
                                Surface(
                                    color = CarbonGlass.copy(alpha = 0.84f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, CarbonBorder.copy(alpha = 0.75f)),
                                ) {
                                    FlowRow(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        TelemetryChip(
                                            stringResource(R.string.telemetry_best),
                                            fmt.format(profile.highestScore),
                                            OrdnanceAmber,
                                        )
                                        Box(
                                            modifier =
                                                Modifier
                                                    .width(1.dp)
                                                    .height(20.dp)
                                                    .background(CarbonBorder.copy(alpha = 0.6f)),
                                        )
                                        TelemetryChip(stringResource(R.string.telemetry_wave), "${profile.highestWave}", AegisCyan)
                                        Box(
                                            modifier =
                                                Modifier
                                                    .width(1.dp)
                                                    .height(20.dp)
                                                    .background(CarbonBorder.copy(alpha = 0.6f)),
                                        )
                                        TelemetryChip(
                                            stringResource(R.string.telemetry_kills),
                                            fmt.format(profile.totalKills),
                                            HudTextPrimary,
                                        )
                                    }
                                }

                                QuickSettingsToggles(
                                    profile = profile,
                                    reducedMotionEnabled = reducedMotionEnabled,
                                    onToggleSfx = onToggleSfx,
                                    onToggleHaptics = onToggleHaptics,
                                    onToggleReducedMotion = onToggleReducedMotion,
                                )
                            }

                            // Compact inline Daily Bounty & Daily Ops status pills (upper row, keeping center 3D skyline clear)
                            if (compactDock) {
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    DailyBountyStrip(
                                        bountyState = dailyBounty,
                                        reducedMotionEnabled = reducedMotionEnabled,
                                        onClaim = onClaimDailyBounty,
                                    )
                                    DailyOpsStatusPill(
                                        displayStreakDay = displayStreakDay,
                                        completedContracts = completedContracts,
                                        contractTotal = contractTotal,
                                        claimableContracts = claimableContracts,
                                        hasClaimableDailyReward = hasClaimableDailyReward,
                                        onOpenDailyOps = onOpenDailyOps,
                                    )
                                }
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    DailyBountyStrip(
                                        bountyState = dailyBounty,
                                        reducedMotionEnabled = reducedMotionEnabled,
                                        onClaim = onClaimDailyBounty,
                                    )
                                    DailyOpsStatusPill(
                                        displayStreakDay = displayStreakDay,
                                        completedContracts = completedContracts,
                                        contractTotal = contractTotal,
                                        claimableContracts = claimableContracts,
                                        hasClaimableDailyReward = hasClaimableDailyReward,
                                        onOpenDailyOps = onOpenDailyOps,
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(if (compactDock) 0.dp else 12.dp))

                        // ==================== BOTTOM COMMAND DECK (LANDSCAPE) ====================
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(if (compactDock) 6.dp else 8.dp),
                        ) {
                            if (savedCheckpoint != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    SavedRunSummaryPill(
                                        savedCheckpoint = savedCheckpoint,
                                        fmt = fmt,
                                        expandedFontScale = expandedFontScale,
                                    )
                                }
                            }

                            // Row 1: Active City Card + Difficulty Selector
                            if (expandedFontScale) {
                                ActiveCityBannerCard(
                                    selectedMap = selectedMap,
                                    mapAccent = mapAccent,
                                    isPortrait = false,
                                    onOpenMaps = onOpenMaps,
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .focusRequester(mapsButtonFocus),
                                )
                                FlowRow(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .selectableGroup()
                                            .semantics { contentDescription = difficultyLabel },
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    DifficultyMode.entries.forEach { mode ->
                                        DifficultyTile(
                                            mode = mode,
                                            active = mode == selectedDifficulty,
                                            onClick = { onSelectDifficulty(mode) },
                                            modifier = Modifier.widthIn(min = 140.dp),
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ActiveCityBannerCard(
                                        selectedMap = selectedMap,
                                        mapAccent = mapAccent,
                                        isPortrait = false,
                                        onOpenMaps = onOpenMaps,
                                        modifier =
                                            Modifier
                                                .weight(1.22f)
                                                .focusRequester(mapsButtonFocus),
                                    )
                                    Row(
                                        modifier =
                                            Modifier
                                                .weight(1f)
                                                .selectableGroup()
                                                .semantics { contentDescription = difficultyLabel },
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        DifficultyMode.entries.forEach { mode ->
                                            DifficultyTile(
                                                mode = mode,
                                                active = mode == selectedDifficulty,
                                                onClick = { onSelectDifficulty(mode) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                }
                            }

                            // Row 2: Dock Navigation Buttons + Prominent PLAY NOW CTA
                            if (expandedFontScale) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    DockActionButton(
                                        label = "OPS",
                                        icon = Icons.Filled.CalendarMonth,
                                        accent = if (hasClaimableDailyReward) OrdnanceAmber else SupplyEmerald,
                                        highlighted = hasClaimableDailyReward,
                                        tag = "daily_ops_button",
                                        onClick = onOpenDailyOps,
                                    )
                                    DockActionButton(
                                        label = stringResource(R.string.armory),
                                        icon = Icons.Filled.Shield,
                                        accent = AegisCyan,
                                        highlighted = false,
                                        tag = "armory_button",
                                        modifier = Modifier.focusRequester(armoryButtonFocus),
                                        onClick = onOpenArmory,
                                    )
                                    DockActionButton(
                                        label = stringResource(R.string.shop),
                                        icon = Icons.Filled.Storefront,
                                        accent = OrdnanceAmber,
                                        highlighted = true,
                                        tag = "shop_button",
                                        onClick = onOpenShop,
                                    )
                                    DockActionButton(
                                        label = stringResource(R.string.intel),
                                        icon = Icons.Filled.MenuBook,
                                        accent = HudTextPrimary,
                                        highlighted = false,
                                        tag = "codex_button",
                                        modifier = Modifier.focusRequester(codexButtonFocus),
                                        onClick = onOpenCodex,
                                    )
                                    DockActionButton(
                                        label = stringResource(R.string.leaderboard),
                                        icon = Icons.Filled.EmojiEvents,
                                        accent = HudTextPrimary,
                                        highlighted = false,
                                        tag = "leaderboard_button",
                                        badgeText = "${milestoneSummary.unlockedCount}/${milestoneSummary.totalCount}",
                                        badgeTag = "scores_milestone_badge",
                                        modifier = Modifier.focusRequester(leaderboardButtonFocus),
                                        onClick = onOpenLeaderboard,
                                    )
                                }
                                if (savedCheckpoint != null) {
                                    ScalablePrimaryButton(
                                        text = stringResource(R.string.resume_wave_format, savedCheckpoint.wave),
                                        onClick = onResumeRun,
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .focusRequester(playNowButtonFocus)
                                                .testTag("resume_run_button"),
                                        icon = Icons.Filled.PlayArrow,
                                        iconSize = 20.dp,
                                        shape = RoundedCornerShape(10.dp),
                                        colors =
                                            ButtonDefaults.buttonColors(
                                                containerColor = OrdnanceAmber,
                                                contentColor = ObsidianBackdrop,
                                            ),
                                        textStyle = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                    )
                                    ScalableOutlinedActionButton(
                                        text = stringResource(R.string.new_run),
                                        onClick = onPlayNow,
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .testTag("new_run_button"),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, CarbonBorder),
                                        colors =
                                            ButtonDefaults.outlinedButtonColors(
                                                containerColor = CarbonGlass.copy(alpha = 0.88f),
                                                contentColor = HudTextPrimary,
                                            ),
                                        textStyle = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                    )
                                } else {
                                    ScalablePrimaryButton(
                                        text = stringResource(R.string.play_now),
                                        onClick = onPlayNow,
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .focusRequester(playNowButtonFocus)
                                                .testTag("play_now_button"),
                                        icon = Icons.Filled.PlayArrow,
                                        iconSize = 22.dp,
                                        shape = RoundedCornerShape(10.dp),
                                        colors =
                                            ButtonDefaults.buttonColors(
                                                containerColor = OrdnanceAmber,
                                                contentColor = ObsidianBackdrop,
                                            ),
                                        textStyle = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(if (compactDock) 6.dp else 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        modifier = Modifier.weight(if (savedCheckpoint != null) 1.22f else 1f),
                                        horizontalArrangement = Arrangement.spacedBy(if (compactDock) 6.dp else 8.dp),
                                    ) {
                                        DockActionButton(
                                            label = "OPS",
                                            icon = Icons.Filled.CalendarMonth,
                                            accent = if (hasClaimableDailyReward) OrdnanceAmber else SupplyEmerald,
                                            highlighted = hasClaimableDailyReward,
                                            compact = compactDock,
                                            tag = "daily_ops_button",
                                            modifier = Modifier.weight(0.95f),
                                            onClick = onOpenDailyOps,
                                        )
                                        DockActionButton(
                                            label = stringResource(R.string.armory),
                                            icon = Icons.Filled.Shield,
                                            accent = AegisCyan,
                                            highlighted = false,
                                            compact = compactDock,
                                            tag = "armory_button",
                                            modifier =
                                                Modifier
                                                    .weight(0.95f)
                                                    .focusRequester(armoryButtonFocus),
                                            onClick = onOpenArmory,
                                        )
                                        DockActionButton(
                                            label = stringResource(R.string.shop),
                                            icon = Icons.Filled.Storefront,
                                            accent = OrdnanceAmber,
                                            highlighted = true,
                                            compact = compactDock,
                                            tag = "shop_button",
                                            modifier = Modifier.weight(0.92f),
                                            onClick = onOpenShop,
                                        )
                                        DockActionButton(
                                            label = "INTEL",
                                            icon = Icons.Filled.MenuBook,
                                            accent = HudTextPrimary,
                                            highlighted = false,
                                            compact = compactDock,
                                            tag = "codex_button",
                                            modifier =
                                                Modifier
                                                    .weight(0.88f)
                                                    .focusRequester(codexButtonFocus),
                                            onClick = onOpenCodex,
                                        )
                                        DockActionButton(
                                            label = "SCORES",
                                            icon = Icons.Filled.EmojiEvents,
                                            accent = HudTextPrimary,
                                            highlighted = false,
                                            compact = compactDock,
                                            tag = "leaderboard_button",
                                            badgeText = "${milestoneSummary.unlockedCount}/${milestoneSummary.totalCount}",
                                            badgeTag = "scores_milestone_badge",
                                            modifier =
                                                Modifier
                                                    .weight(1.22f)
                                                    .focusRequester(leaderboardButtonFocus),
                                            onClick = onOpenLeaderboard,
                                        )
                                    }

                                    if (savedCheckpoint != null) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            horizontalArrangement = Arrangement.spacedBy(if (compactDock) 6.dp else 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            ScalablePrimaryButton(
                                                text = stringResource(R.string.resume_wave_format, savedCheckpoint.wave),
                                                onClick = onResumeRun,
                                                modifier =
                                                    Modifier
                                                        .weight(1f)
                                                        .focusRequester(playNowButtonFocus)
                                                        .testTag("resume_run_button"),
                                                icon = Icons.Filled.PlayArrow,
                                                iconSize = 20.dp,
                                                shape = RoundedCornerShape(10.dp),
                                                colors =
                                                    ButtonDefaults.buttonColors(
                                                        containerColor = OrdnanceAmber,
                                                        contentColor = ObsidianBackdrop,
                                                    ),
                                                textStyle = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                contentPadding =
                                                    PaddingValues(
                                                        horizontal = if (compactDock) 10.dp else 12.dp,
                                                        vertical = 10.dp,
                                                    ),
                                            )
                                            ScalableOutlinedActionButton(
                                                text = stringResource(R.string.new_run),
                                                onClick = onPlayNow,
                                                modifier =
                                                    Modifier
                                                        .testTag("new_run_button"),
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, CarbonBorder),
                                                colors =
                                                    ButtonDefaults.outlinedButtonColors(
                                                        containerColor = CarbonGlass.copy(alpha = 0.88f),
                                                        contentColor = HudTextPrimary,
                                                    ),
                                                textStyle = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                contentPadding =
                                                    PaddingValues(
                                                        horizontal = if (compactDock) 10.dp else 14.dp,
                                                        vertical = 10.dp,
                                                    ),
                                            )
                                        }
                                    } else {
                                        ScalablePrimaryButton(
                                            text = stringResource(R.string.play_now),
                                            onClick = onPlayNow,
                                            modifier =
                                                Modifier
                                                    .widthIn(min = 148.dp, max = 220.dp)
                                                    .focusRequester(playNowButtonFocus)
                                                    .testTag("play_now_button"),
                                            icon = Icons.Filled.PlayArrow,
                                            iconSize = 22.dp,
                                            shape = RoundedCornerShape(10.dp),
                                            colors =
                                                ButtonDefaults.buttonColors(
                                                    containerColor = OrdnanceAmber,
                                                    contentColor = ObsidianBackdrop,
                                                ),
                                            textStyle = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            contentPadding =
                                                PaddingValues(
                                                    horizontal = if (compactDock) 12.dp else 20.dp,
                                                    vertical = 10.dp,
                                                ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveCityBannerCard(
    selectedMap: BattleMap,
    mapAccent: Color,
    isPortrait: Boolean,
    onOpenMaps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TacticalActionCard(
        onClick = onOpenMaps,
        onClickLabel = stringResource(R.string.a11y_action_change_battle_map),
        modifier =
            modifier
                .heightIn(min = 58.dp)
                .testTag("title_map_banner"),
        containerColor = CarbonGlass.copy(alpha = 0.88f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.5.dp, mapAccent.copy(alpha = 0.78f)),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isPortrait) 10.dp else 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .width(if (isPortrait) 64.dp else 84.dp)
                        .height(46.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .border(1.dp, mapAccent.copy(alpha = 0.6f), RoundedCornerShape(7.dp)),
            ) {
                AsyncHeroArtImage(
                    resId = selectedMap.bannerRes,
                    contentDescription = stringResource(R.string.theater_preview_cd, selectedMap.displayName),
                    modifier = Modifier.fillMaxSize(),
                    maxDimensionPx = 360,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ScalableHudBadge(
                        text =
                            stringResource(
                                if (selectedMap.isCity) R.string.zone_badge_city else R.string.zone_badge_wild,
                            ),
                        textColor = mapAccent,
                        backgroundColor = mapAccent.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(4.dp),
                        horizontalPadding = 5.dp,
                        verticalPadding = 1.dp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = selectedMap.displayName.uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.labelLarge,
                        color = HudTextPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = selectedMap.tacticalBonusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = HudTextSecondary,
                )
            }

            ScalableHudBadge(
                text = stringResource(R.string.change_action),
                textColor = mapAccent,
                backgroundColor = mapAccent.copy(alpha = 0.16f),
                borderColor = mapAccent.copy(alpha = 0.65f),
                shape = RoundedCornerShape(6.dp),
                horizontalPadding = 8.dp,
                verticalPadding = 5.dp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun SavedRunSummaryPill(
    savedCheckpoint: RunCheckpoint,
    fmt: NumberFormat,
    expandedFontScale: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier =
            modifier
                .semantics(mergeDescendants = true) {}
                .testTag("saved_run_pill"),
        color = CarbonGlass.copy(alpha = 0.88f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, SupplyEmerald.copy(alpha = 0.55f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(SupplyEmerald),
            )
            Text(
                text = "SAVED RUN • ${savedCheckpoint.map.displayName.uppercase()} • WAVE ${savedCheckpoint.wave} • ${fmt.format(
                    savedCheckpoint.score,
                )} PTS • ${savedCheckpoint.difficulty.displayName}",
                style = MaterialTheme.typography.labelSmall,
                color = SupplyEmerald,
                fontWeight = FontWeight.Bold,
                maxLines = if (expandedFontScale) Int.MAX_VALUE else 1,
                overflow = if (expandedFontScale) TextOverflow.Clip else TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DifficultyTile(
    mode: DifficultyMode,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TacticalSelectableItem(
        selected = active,
        onClick = onClick,
        role = Role.RadioButton,
        modifier =
            modifier
                .heightIn(min = 58.dp)
                .testTag("difficulty_${mode.name.lowercase()}"),
        containerColor =
            if (active) {
                OrdnanceAmber.copy(alpha = 0.22f)
            } else {
                CarbonSurface.copy(alpha = 0.86f)
            },
        border =
            BorderStroke(
                width = if (active) 1.5.dp else 1.dp,
                color = if (active) OrdnanceAmber else CarbonBorder,
            ),
        shape = RoundedCornerShape(10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = mode.displayName,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) OrdnanceAmber else HudTextPrimary,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.score_multiplier_format, mode.scoreMultiplier.toString()),
                style = MaterialTheme.typography.labelSmall,
                color = if (active) HudTextPrimary else HudTextMuted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun BrandTitleLockup(
    selectedMap: BattleMap,
    mapAccent: Color,
    modifier: Modifier = Modifier,
) {
    val locale = Locale.getDefault()
    Row(
        modifier = modifier.height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(mapAccent),
        )
        Column {
            OverlayHeading(
                text = stringResource(R.string.app_name).uppercase(locale),
                style = MaterialTheme.typography.headlineMedium,
                color = HudTextPrimary,
                fontWeight = FontWeight.ExtraBold,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = if (selectedMap.isCity) Icons.Filled.LocationCity else Icons.Filled.Public,
                    contentDescription = null,
                    tint = mapAccent,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = "${selectedMap.sectorCode} • ${selectedMap.displayName.uppercase(locale)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = mapAccent,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickSettingsToggles(
    profile: CareerProfile,
    reducedMotionEnabled: Boolean,
    onToggleSfx: () -> Unit,
    onToggleHaptics: () -> Unit,
    onToggleReducedMotion: () -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TacticalToggleButton(
            label = stringResource(R.string.sfx_short),
            accessibilityLabel = stringResource(R.string.sfx_label),
            checked = profile.sfxEnabled,
            checkedIcon = Icons.AutoMirrored.Filled.VolumeUp,
            uncheckedIcon = Icons.AutoMirrored.Filled.VolumeOff,
            activeColor = OrdnanceAmber,
            modifier = Modifier.testTag("title_sfx_toggle"),
            onToggle = onToggleSfx,
        )
        TacticalToggleButton(
            label = stringResource(R.string.haptics_short),
            accessibilityLabel = stringResource(R.string.haptics_label),
            checked = profile.hapticsEnabled,
            checkedIcon = Icons.Filled.Vibration,
            uncheckedIcon = Icons.Filled.MobileOff,
            activeColor = AegisCyan,
            modifier = Modifier.testTag("title_haptics_toggle"),
            onToggle = onToggleHaptics,
        )
        TacticalToggleIconButton(
            checked = reducedMotionEnabled,
            onCheckedChange = onToggleReducedMotion,
            label = stringResource(R.string.reduced_motion_label),
            icon =
                if (reducedMotionEnabled) {
                    Icons.Filled.MotionPhotosOff
                } else {
                    Icons.Filled.MotionPhotosAuto
                },
            iconTint = if (reducedMotionEnabled) AegisCyan else HudTextMuted,
            borderColor = if (reducedMotionEnabled) AegisCyan else CarbonBorder,
            testTag = "title_reduced_motion_toggle",
        )
    }
}

@Composable
private fun DailyBountyStrip(
    bountyState: DailyBountyState,
    reducedMotionEnabled: Boolean,
    onClaim: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fmt = rememberIntegerFormatter()
    val borderAlpha =
        if (!reducedMotionEnabled && bountyState.isClaimable) {
            val transition = rememberInfiniteTransition(label = "daily_bounty_pulse")
            val animatedAlpha by transition.animateFloat(
                initialValue = 0.55f,
                targetValue = 0.95f,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(durationMillis = 1100),
                        repeatMode = RepeatMode.Reverse,
                    ),
                label = "daily_bounty_border_alpha",
            )
            animatedAlpha
        } else if (bountyState.isClaimable) {
            0.85f
        } else if (bountyState.isClaimed) {
            0.55f
        } else {
            0.75f
        }

    val borderColor =
        when {
            bountyState.isClaimable || bountyState.isClaimed -> SupplyEmerald.copy(alpha = borderAlpha)
            else -> CarbonBorder.copy(alpha = borderAlpha)
        }
    val progressColor = if (bountyState.isCompleted) SupplyEmerald else AegisCyan

    Surface(
        modifier =
            modifier
                .widthIn(max = 468.dp)
                .testTag("daily_bounty_strip"),
        color = CarbonGlass.copy(alpha = 0.84f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(if (bountyState.isClaimable) 1.5.dp else 1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Flame streak pill
            val streakActive = bountyState.displayedStreakDays > 0
            Row(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            if (streakActive) {
                                SupplyEmerald.copy(alpha = 0.14f)
                            } else {
                                CarbonSurface.copy(alpha = 0.85f)
                            },
                        ).border(
                            1.dp,
                            if (streakActive) SupplyEmerald.copy(alpha = 0.45f) else CarbonBorder,
                            RoundedCornerShape(7.dp),
                        ).padding(horizontal = 7.dp, vertical = 4.dp)
                        .testTag("daily_bounty_streak"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.LocalFireDepartment,
                    contentDescription = null,
                    tint = if (streakActive) SupplyEmerald else HudTextMuted,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text =
                        stringResource(
                            R.string.daily_bounty_streak_format,
                            bountyState.displayedStreakDays,
                        ),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (streakActive) SupplyEmerald else HudTextSecondary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }

            // Objective + progress bar
            Column(
                modifier =
                    Modifier
                        .weight(1f, fill = false)
                        .widthIn(max = 236.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${stringResource(R.string.daily_bounty_prefix)} ${bountyState.definition.title}",
                        style = MaterialTheme.typography.labelSmall,
                        color = HudTextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier =
                            Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                    )
                    Text(
                        text = "${fmt.format(bountyState.progress)} / ${fmt.format(bountyState.definition.target)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = progressColor,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.testTag("daily_bounty_progress_text"),
                    )
                }
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(ObsidianBackdrop),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth(bountyState.progressFraction)
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(progressColor),
                    )
                }
            }

            // One-tap claim button (48dp minimum touch target) or claimed badge
            if (bountyState.isClaimable) {
                ScalablePrimaryButton(
                    text = stringResource(R.string.daily_bounty_claim),
                    onClick = onClaim,
                    modifier =
                        Modifier
                            .widthIn(min = 68.dp)
                            .testTag("daily_bounty_claim_button"),
                    shape = RoundedCornerShape(8.dp),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = SupplyEmerald,
                            contentColor = ObsidianBackdrop,
                        ),
                    textStyle = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                )
            } else if (bountyState.isClaimed) {
                Row(
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(SupplyEmerald.copy(alpha = 0.16f))
                            .border(1.dp, SupplyEmerald.copy(alpha = 0.45f), RoundedCornerShape(7.dp))
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                            .testTag("daily_bounty_claimed_badge"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = SupplyEmerald,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = stringResource(R.string.daily_bounty_claimed),
                        style = MaterialTheme.typography.labelSmall,
                        color = SupplyEmerald,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun DockActionButton(
    label: String,
    icon: ImageVector,
    accent: Color,
    highlighted: Boolean,
    tag: String,
    badgeText: String? = null,
    badgeTag: String? = null,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val border =
        BorderStroke(
            width = if (highlighted) 1.5.dp else 1.dp,
            color = if (highlighted) accent.copy(alpha = 0.85f) else CarbonBorder,
        )
    val colors =
        ButtonDefaults.outlinedButtonColors(
            containerColor = if (highlighted) accent.copy(alpha = 0.14f) else CarbonGlass.copy(alpha = 0.86f),
            contentColor = accent,
        )
    if (compact) {
        OutlinedButton(
            onClick = onClick,
            modifier =
                modifier
                    .heightIn(min = MinTouchTargetDp)
                    .testTag(tag),
            shape = RoundedCornerShape(10.dp),
            border = border,
            colors = colors,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
                    if (badgeText != null) {
                        ScalableHudBadge(
                            text = badgeText,
                            textColor = AegisCyan,
                            backgroundColor = AegisCyan.copy(alpha = 0.16f),
                            borderColor = AegisCyan.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(5.dp),
                            horizontalPadding = 4.dp,
                            verticalPadding = 0.dp,
                            fontWeight = FontWeight.Bold,
                            modifier = if (badgeTag != null) Modifier.testTag(badgeTag) else Modifier,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    } else if (badgeText == null) {
        ScalableOutlinedActionButton(
            text = label,
            onClick = onClick,
            modifier = modifier.testTag(tag),
            icon = icon,
            iconSize = 17.dp,
            shape = RoundedCornerShape(10.dp),
            border = border,
            colors = colors,
            textStyle = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        )
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier =
                modifier
                    .heightIn(min = MinTouchTargetDp)
                    .testTag(tag),
            shape = RoundedCornerShape(10.dp),
            border = border,
            colors = colors,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.width(5.dp))
            ScalableHudBadge(
                text = badgeText,
                textColor = AegisCyan,
                backgroundColor = AegisCyan.copy(alpha = 0.16f),
                borderColor = AegisCyan.copy(alpha = 0.45f),
                shape = RoundedCornerShape(5.dp),
                horizontalPadding = 5.dp,
                verticalPadding = 1.dp,
                fontWeight = FontWeight.Bold,
                modifier = if (badgeTag != null) Modifier.testTag(badgeTag) else Modifier,
            )
        }
    }
}

@Composable
private fun TelemetryChip(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = HudTextMuted,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            fontWeight = FontWeight.Bold,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DailyOpsStatusPill(
    displayStreakDay: Int,
    completedContracts: Int,
    contractTotal: Int,
    claimableContracts: Int,
    hasClaimableDailyReward: Boolean,
    onOpenDailyOps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier =
            modifier
                .heightIn(min = MinTouchTargetDp)
                .clickable(onClick = onOpenDailyOps)
                .testTag("title_daily_ops_pill"),
        color =
            if (hasClaimableDailyReward) {
                OrdnanceAmber.copy(alpha = 0.18f)
            } else {
                CarbonGlass.copy(alpha = 0.86f)
            },
        shape = RoundedCornerShape(10.dp),
        border =
            BorderStroke(
                width = if (hasClaimableDailyReward) 1.5.dp else 1.dp,
                color = if (hasClaimableDailyReward) OrdnanceAmber else CarbonBorder,
            ),
    ) {
        FlowRow(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.LocalFireDepartment,
                contentDescription = null,
                tint = if (hasClaimableDailyReward) OrdnanceAmber else SupplyEmerald,
                modifier = Modifier.size(16.dp),
            )
            TelemetryChip(
                label = "STREAK",
                value = "D$displayStreakDay",
                color = if (hasClaimableDailyReward) OrdnanceAmber else SupplyEmerald,
            )
            Box(
                modifier =
                    Modifier
                        .width(1.dp)
                        .height(20.dp)
                        .background(CarbonBorder.copy(alpha = 0.6f)),
            )
            TelemetryChip(
                label = "OPS",
                value = "$completedContracts/$contractTotal",
                color = if (claimableContracts > 0) SupplyEmerald else AegisCyan,
            )
        }
    }
}
