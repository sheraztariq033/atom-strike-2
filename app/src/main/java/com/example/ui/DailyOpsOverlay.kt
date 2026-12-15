package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BattleMap
import com.example.data.CareerProfile
import com.example.data.DailyContractRecord
import com.example.data.DailyOperationRecord
import com.example.data.DailyOpsGenerator
import com.example.data.DifficultyMode
import com.example.data.StreakDayState
import com.example.data.StreakDayStatus
import com.example.ui.theme.AegisCyan
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonGlass
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.HudTextMuted
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.ObsidianBackdrop
import com.example.ui.theme.OrdnanceAmber
import com.example.ui.theme.PrototypeGold
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.SupplyEmerald
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale

@Composable
fun DailyOpsOverlay(
    profile: CareerProfile,
    todayEpochDay: Long,
    contracts: List<DailyContractRecord>,
    operation: DailyOperationRecord?,
    reducedMotionEnabled: Boolean = LocalReducedMotion.current,
    countdownOverride: String? = null,
    onClaimStreak: () -> Unit,
    onClaimContract: (String) -> Unit,
    onLaunchDailyOp: () -> Unit,
    onClose: () -> Unit,
) {
    val fmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val streakDays =
        remember(profile, todayEpochDay) {
            DailyOpsGenerator.computeStreakDayStates(profile, todayEpochDay)
        }
    val completedContractsCount = remember(contracts) { contracts.count { it.isCompleted } }
    val resolvedOperation =
        operation ?: remember(todayEpochDay) {
            DailyOpsGenerator.generateOperation(todayEpochDay)
        }
    val opMap =
        remember(resolvedOperation.mapName) {
            BattleMap.fromSavedName(resolvedOperation.mapName)
        }
    val opDifficulty =
        remember(resolvedOperation.difficultyName) {
            DifficultyMode.entries.firstOrNull { it.name == resolvedOperation.difficultyName }
                ?: DifficultyMode.HARDCORE
        }

    var remainingMillis by remember { mutableLongStateOf(DailyOpsGenerator.millisUntilNextUtcMidnight()) }
    if (countdownOverride == null) {
        LaunchedEffect(todayEpochDay, reducedMotionEnabled) {
            while (true) {
                remainingMillis = DailyOpsGenerator.millisUntilNextUtcMidnight()
                delay(if (reducedMotionEnabled) 15_000L else 1_000L)
            }
        }
    }
    val resetCountdownText = countdownOverride ?: DailyOpsGenerator.formatCountdown(remainingMillis)

    val readyDay = streakDays.firstOrNull { it.status == StreakDayStatus.READY_TO_CLAIM }
    val completedStreakCount = streakDays.count { it.status == StreakDayStatus.COMPLETED }
    val streakStatusText =
        if (readyDay != null) {
            "STREAK ACTIVE • DAY ${readyDay.dayNumber} READY"
        } else {
            "STREAK CLAIMED • DAY ${completedStreakCount.coerceAtLeast(1)} COMPLETE"
        }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(ObsidianBackdrop.copy(alpha = 0.84f))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .testTag("daily_ops_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier =
                Modifier
                    .widthIn(max = 1120.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(0.98f),
            color = CarbonSurface.copy(alpha = 0.96f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, CarbonBorder),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // ==================== HEADER BAR ====================
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(ObsidianBackdrop.copy(alpha = 0.65f))
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .width(4.dp)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(OrdnanceAmber),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.daily_ops),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = HudTextPrimary,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                                Box(
                                    modifier =
                                        Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(CarbonElevated)
                                            .border(1.dp, CarbonBorder, RoundedCornerShape(5.dp))
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = "ATOM STRIKE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AegisCyan,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "OFFLINE COMMAND SCHEDULE • RESETS IN",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HudTextSecondary,
                                )
                                Text(
                                    text = resetCountdownText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OrdnanceAmber,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("daily_ops_reset_timer"),
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            color = ObsidianBackdrop.copy(alpha = 0.88f),
                            shape = RoundedCornerShape(24.dp),
                            border = BorderStroke(1.dp, CarbonBorder),
                        ) {
                            Row(
                                modifier =
                                    Modifier
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                        .testTag("daily_ops_credits_pill"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Toll,
                                    contentDescription = null,
                                    tint = OrdnanceAmber,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "COMMAND CREDITS:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HudTextSecondary,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = fmt.format(profile.commandCredits),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = PrototypeGold,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }

                        Surface(
                            color = CarbonElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, CarbonBorder),
                        ) {
                            IconButton(
                                onClick = onClose,
                                modifier =
                                    Modifier
                                        .size(48.dp)
                                        .testTag("daily_ops_close_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.daily_ops_close),
                                    tint = HudTextPrimary,
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(CarbonBorder),
                )

                // ==================== SCROLLABLE MODAL BODY ====================
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // ==================== 7-DAY LOGIN STREAK STRIP ====================
                    Surface(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .testTag("daily_ops_streak_strip"),
                        color = ObsidianBackdrop.copy(alpha = 0.56f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CarbonBorder),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CalendarMonth,
                                        contentDescription = null,
                                        tint = OrdnanceAmber,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "7-DAY LOGIN STREAK",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = HudTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Text(
                                    text = streakStatusText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SupplyEmerald,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("daily_ops_streak_status"),
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                streakDays.forEach { dayState ->
                                    StreakDayCard(
                                        state = dayState,
                                        onClaim = onClaimStreak,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }

                    // ==================== TWO-COLUMN BODY (60% / 40%) ====================
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        // LEFT COLUMN: DAILY CONTRACTS
                        Column(
                            modifier =
                                Modifier
                                    .weight(1.38f)
                                    .testTag("daily_ops_contracts_section"),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "DAILY CONTRACTS",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = HudTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "($completedContractsCount/${contracts.size.coerceAtLeast(3)} COMPLETE)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = SupplyEmerald,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Text(
                                    text = "AUTO-TRACKED IN COMBAT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HudTextMuted,
                                )
                            }

                            contracts.forEach { contract ->
                                DailyContractCard(
                                    contract = contract,
                                    onClaim = { onClaimContract(contract.id) },
                                )
                            }
                        }

                        // RIGHT COLUMN: SEEDED DAILY OPERATION
                        Surface(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .testTag("daily_ops_operation_card"),
                            color = ObsidianBackdrop.copy(alpha = 0.62f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CarbonBorder),
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "SEEDED DAILY OPERATION",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AegisCyan,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text =
                                            if (resolvedOperation.bestScore > 0) {
                                                "BEST: ${fmt.format(resolvedOperation.bestScore)}"
                                            } else {
                                                "BONUS +${resolvedOperation.rewardCredits} CR"
                                            },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (resolvedOperation.bestScore > 0) PrototypeGold else OrdnanceAmber,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }

                                // Atmospheric City/Map Banner Thumbnail
                                Box(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .height(62.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(1.dp, CarbonBorder, RoundedCornerShape(8.dp)),
                                ) {
                                    AsyncHeroArtImage(
                                        resId = opMap.bannerRes,
                                        contentDescription = "${opMap.displayName} daily operation banner",
                                        modifier = Modifier.fillMaxSize(),
                                        maxDimensionPx = 480,
                                    )
                                    Box(
                                        modifier =
                                            Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        0.0f to Color.Transparent,
                                                        0.55f to ObsidianBackdrop.copy(alpha = 0.45f),
                                                        1.0f to ObsidianBackdrop.copy(alpha = 0.92f),
                                                    ),
                                                ),
                                    )
                                    if (resolvedOperation.isCompleted) {
                                        Box(
                                            modifier =
                                                Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(6.dp)
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(SupplyEmerald.copy(alpha = 0.22f))
                                                    .border(1.dp, SupplyEmerald, RoundedCornerShape(5.dp))
                                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                text = "COMPLETED",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SupplyEmerald,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                    Text(
                                        text = resolvedOperation.codeName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = HudTextPrimary,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier =
                                            Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                    )
                                }

                                // Fixed Loadout Tags
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OperationTagChip(
                                        text = opMap.displayName.uppercase(Locale.US),
                                        textColor = AegisCyan,
                                        bgColor = CarbonElevated,
                                        borderColor = CarbonBorder,
                                    )
                                    val diffColor = if (opDifficulty == DifficultyMode.STANDARD) OrdnanceAmber else SignalCrimson
                                    OperationTagChip(
                                        text = opDifficulty.displayName,
                                        textColor = diffColor,
                                        bgColor = diffColor.copy(alpha = 0.16f),
                                        borderColor = diffColor.copy(alpha = 0.55f),
                                    )
                                    OperationTagChip(
                                        text = "SEED #${resolvedOperation.seedDisplayCode}",
                                        textColor = HudTextSecondary,
                                        bgColor = CarbonElevated,
                                        borderColor = CarbonBorder,
                                    )
                                }

                                // Tactical Modifier Line
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = CarbonGlass,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, CarbonBorder.copy(alpha = 0.8f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Bolt,
                                            contentDescription = null,
                                            tint = AegisCyan,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = "${resolvedOperation.modifierLabel} • ",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = HudTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "+${resolvedOperation.scoreBonusPercent}% Score Bonus",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SupplyEmerald,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                        )
                                    }
                                }

                                // Full-Width Solid Amber Launch CTA (48dp min touch target)
                                Button(
                                    onClick = onLaunchDailyOp,
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("daily_ops_launch_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    colors =
                                        ButtonDefaults.buttonColors(
                                            containerColor = OrdnanceAmber,
                                            contentColor = ObsidianBackdrop,
                                        ),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.daily_ops_launch),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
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

@Composable
private fun StreakDayCard(
    state: StreakDayState,
    onClaim: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isReady = state.status == StreakDayStatus.READY_TO_CLAIM
    val isCompleted = state.status == StreakDayStatus.COMPLETED
    val borderColor =
        when {
            isReady -> OrdnanceAmber
            isCompleted -> SupplyEmerald.copy(alpha = 0.55f)
            state.isMilestoneDay -> PrototypeGold.copy(alpha = 0.45f)
            else -> CarbonBorder.copy(alpha = 0.7f)
        }
    val bgColor =
        when {
            isReady -> OrdnanceAmber.copy(alpha = 0.14f)
            isCompleted -> CarbonSurface.copy(alpha = 0.9f)
            else -> ObsidianBackdrop.copy(alpha = 0.65f)
        }

    Surface(
        modifier =
            modifier
                .heightIn(min = 66.dp)
                .testTag("streak_day_${state.dayNumber}"),
        color = bgColor,
        shape = RoundedCornerShape(9.dp),
        border = BorderStroke(if (isReady) 1.5.dp else 1.dp, borderColor),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 5.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = if (isReady) "TODAY • +${state.rewardCredits} CR" else "DAY ${state.dayNumber}",
                style = MaterialTheme.typography.labelSmall,
                color =
                    when {
                        isReady -> PrototypeGold
                        state.isMilestoneDay -> PrototypeGold
                        else -> HudTextSecondary
                    },
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (isReady) {
                Button(
                    onClick = onClaim,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("daily_ops_claim_streak_button"),
                    shape = RoundedCornerShape(7.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = OrdnanceAmber,
                            contentColor = ObsidianBackdrop,
                        ),
                ) {
                    Text(
                        text = stringResource(R.string.daily_ops_claim),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                    )
                }
            } else if (isCompleted) {
                Box(
                    modifier =
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(SupplyEmerald.copy(alpha = 0.16f))
                            .border(1.dp, SupplyEmerald, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = SupplyEmerald,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = if (state.isMilestoneDay) "SILO +${state.rewardCredits} CR" else "+${state.rewardCredits} CR",
                    style = MaterialTheme.typography.labelSmall,
                    color = SupplyEmerald,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            } else {
                if (state.isMilestoneDay) {
                    Box(
                        modifier =
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(OrdnanceAmber.copy(alpha = 0.18f))
                                .border(1.dp, PrototypeGold.copy(alpha = 0.7f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RocketLaunch,
                            contentDescription = null,
                            tint = PrototypeGold,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Text(
                        text = "SILO +${state.rewardCredits} CR",
                        style = MaterialTheme.typography.labelSmall,
                        color = PrototypeGold,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = HudTextMuted,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "+${state.rewardCredits} CR",
                        style = MaterialTheme.typography.labelSmall,
                        color = HudTextMuted,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun DailyContractCard(
    contract: DailyContractRecord,
    onClaim: () -> Unit,
) {
    val progressFraction =
        (contract.progress.toFloat() / contract.targetValue.coerceAtLeast(1).toFloat())
            .coerceIn(0f, 1f)
    val accentColor = if (contract.isCompleted) SupplyEmerald else AegisCyan

    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag("daily_contract_card_${contract.slotIndex}"),
        color = ObsidianBackdrop.copy(alpha = 0.62f),
        shape = RoundedCornerShape(10.dp),
        border =
            BorderStroke(
                width = 1.dp,
                color = if (contract.isClaimable) SupplyEmerald.copy(alpha = 0.7f) else CarbonBorder,
            ),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = contract.title,
                        style = MaterialTheme.typography.labelLarge,
                        color = HudTextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${contract.progress} / ${contract.targetValue}",
                        style = MaterialTheme.typography.labelMedium,
                        color = accentColor,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(ObsidianBackdrop)
                            .border(1.dp, CarbonBorder.copy(alpha = 0.55f), RoundedCornerShape(4.dp)),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth(progressFraction)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(accentColor),
                    )
                }
            }

            when {
                contract.isClaimable -> {
                    Button(
                        onClick = onClaim,
                        modifier =
                            Modifier
                                .heightIn(min = 48.dp)
                                .testTag("daily_ops_claim_contract_${contract.slotIndex}"),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = SupplyEmerald,
                                contentColor = ObsidianBackdrop,
                            ),
                    ) {
                        Text(
                            text = "CLAIM +${contract.rewardCredits} CR",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                        )
                    }
                }

                contract.isClaimed -> {
                    Box(
                        modifier =
                            Modifier
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(SupplyEmerald.copy(alpha = 0.14f))
                                .border(1.dp, SupplyEmerald.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.daily_ops_claimed),
                            style = MaterialTheme.typography.labelMedium,
                            color = SupplyEmerald,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                else -> {
                    Box(
                        modifier =
                            Modifier
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(CarbonElevated)
                                .border(1.dp, CarbonBorder, RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "+${contract.rewardCredits} CR",
                            style = MaterialTheme.typography.labelMedium,
                            color = PrototypeGold,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OperationTagChip(
    text: String,
    textColor: Color,
    bgColor: Color,
    borderColor: Color,
) {
    Box(
        modifier =
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(bgColor)
                .border(1.dp, borderColor, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
