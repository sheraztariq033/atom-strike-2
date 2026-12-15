package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Upgrade
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BattleMap
import com.example.data.CareerMilestoneCategory
import com.example.data.CareerMilestoneLadder
import com.example.data.CareerMilestoneSummary
import com.example.data.CareerProfile
import com.example.data.DefenseShip
import com.example.data.DifficultyMode
import com.example.data.HangarUpgrade
import com.example.data.HighScoreRecord
import com.example.data.MilestoneBadge
import com.example.data.OverclockCatalog
import com.example.data.SiloSkin
import com.example.data.UpgradeCatalog
import com.example.data.UpgradeDefinition
import com.example.data.UpgradeId
import com.example.data.UpgradeRarity
import com.example.game.DefeatSource
import com.example.game.GameHudState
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
import com.example.ui.theme.OverclockViolet
import com.example.ui.theme.OverclockVioletContainer
import com.example.ui.theme.PrototypeGold
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.SupplyEmerald
import com.example.ui.theme.WarheadOrange
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

private val ConfirmCrimsonContainer = Color(0xFFBB0112)

enum class PauseConfirmAction {
    REDEPLOY,
    EXIT_MENU,
}

/**
 * Terminates pointer hit-testing on full-screen dimmed modal backdrops and consumes
 * unconsumed down/up pointer transitions so stray taps never leak through to
 * underlying CombatHud controls or AtomStrikeGlView.
 */
internal fun Modifier.consumeModalBackdropPointers(): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                event.changes.forEach { change ->
                    if (!change.isConsumed && (change.changedToDown() || change.changedToUp())) {
                        change.consume()
                    }
                }
            }
        }
    }

// =========================================================================
// 1. 3-CARD ROGUELITE UPGRADE DRAFT MODAL
// =========================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UpgradeDraftOverlay(
    hud: GameHudState,
    onPickUpgrade: (UpgradeDefinition) -> Unit,
    onReroll: () -> Unit,
    onSkip: () -> Unit,
    onPause: (() -> Unit)? = null,
    removeAdsOwned: Boolean = false,
    rewardStatusMessage: String? = null,
    isRewardError: Boolean = false,
    onRewardedReroll: (() -> Unit)? = null,
) {
    val isPortrait = isPortraitLayout()
    val expandedFontScale = isExpandedFontScale()
    val stackVertically = isPortrait || expandedFontScale
    val lowHull = hud.hull / hud.maxHull.coerceAtLeast(1f) < 0.35f
    val shieldBarColor = if (hud.overdriveActive) PrototypeGold else AegisCyan
    val hullBarColor = if (lowHull) SignalCrimson else OrdnanceAmber
    val isPureOverclockDraft = hud.upgradeChoices.isNotEmpty() && hud.upgradeChoices.all { it.isOverclock }
    val installedModules =
        remember(hud.activeUpgrades) {
            (UpgradeCatalog.all + OverclockCatalog.all).mapNotNull { def ->
                val stacks = hud.activeUpgrades[def.id] ?: 0
                if (stacks > 0) def to stacks else null
            }
        }

    TacticalModalDialog(
        paneTitle = stringResource(R.string.modal_pane_upgrade_draft),
        onDismissRequest = { onPause?.invoke() },
        style = TacticalModalStyle.CENTERED,
        dismissOnBackPress = onPause != null,
        dismissOnClickOutside = false,
        scrimColor = ObsidianBackdrop.copy(alpha = 0.80f),
        testTag = "upgrade_draft_modal",
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val compactHeight = !stackVertically && maxHeight < 400.dp

            ScalableScrollableModal(
                modifier = Modifier.consumeModalBackdropPointers(),
                scrimAlpha = 0f,
                maxWidth = 880.dp,
                horizontalPadding = if (isPortrait) 16.dp else 20.dp,
                verticalPadding =
                    when {
                        isPortrait -> 12.dp
                        compactHeight -> 4.dp
                        else -> 8.dp
                    },
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier =
                            Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 56.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        OverlayHeading(
                            text =
                                stringResource(
                                    R.string.wave_cleared_draft_header,
                                    hud.wave,
                                    stringResource(
                                        if (isPureOverclockDraft) R.string.overclock_draft_title else R.string.upgrade_draft_title,
                                    ),
                                ),
                            style = if (compactHeight) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                            color = if (isPureOverclockDraft) PrototypeGold else OrdnanceAmber,
                            textAlign = TextAlign.Center,
                        )
                        if (!compactHeight) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text =
                                    if (isPureOverclockDraft) {
                                        stringResource(R.string.overclock_draft_subtitle)
                                    } else {
                                        stringResource(R.string.upgrade_draft_subtitle)
                                    },
                                style = MaterialTheme.typography.bodyMedium,
                                color = HudTextSecondary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier.align(Alignment.CenterEnd),
                        color = CarbonSurface.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CarbonBorder),
                    ) {
                        IconButton(
                            onClick = { onPause?.invoke() },
                            modifier =
                                Modifier
                                    .size(48.dp)
                                    .testTag("draft_pause_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Pause,
                                contentDescription = stringResource(R.string.pause_title),
                                tint = HudTextPrimary,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(if (compactHeight) 4.dp else 6.dp))

                // Integrated Tactical Telemetry Strip
                Surface(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .testTag("draft_telemetry_strip"),
                    color = CarbonSurface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CarbonBorder),
                ) {
                    val statusBars: @Composable (Modifier) -> Unit = { barsModifier ->
                        Column(
                            modifier = barsModifier,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            TacticalStatusBar(
                                label = stringResource(R.string.shield_label),
                                value = hud.shield,
                                maxValue = hud.maxShield,
                                barColor = shieldBarColor,
                                valueColor = shieldBarColor,
                                trackColor = ObsidianBackdrop,
                            )
                            TacticalStatusBar(
                                label = stringResource(R.string.hull_label),
                                value = hud.hull,
                                maxValue = hud.maxHull,
                                barColor = hullBarColor,
                                valueColor = if (lowHull) SignalCrimson else HudTextPrimary,
                                trackColor = ObsidianBackdrop,
                            )
                        }
                    }
                    val modulesSection: @Composable (Modifier) -> Unit = { modsModifier ->
                        Column(
                            modifier = modsModifier,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.installed_modules_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = HudTextMuted,
                            )
                            if (installedModules.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.no_modules_installed),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HudTextMuted.copy(alpha = 0.85f),
                                    modifier = Modifier.testTag("draft_no_modules_label"),
                                )
                            } else {
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    installedModules.forEach { (def, stacks) ->
                                        val accent = upgradeRarityColor(def.rarity)
                                        Surface(
                                            modifier = Modifier.testTag("installed_module_${def.id.name.lowercase()}"),
                                            color = CarbonElevated,
                                            shape = RoundedCornerShape(6.dp),
                                            border =
                                                BorderStroke(
                                                    1.dp,
                                                    if (def.isOverclock) PrototypeGold.copy(alpha = 0.65f) else CarbonBorder,
                                                ),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Icon(
                                                    imageVector = upgradeIcon(def.id),
                                                    contentDescription = null,
                                                    tint = accent,
                                                    modifier = Modifier.size(13.dp),
                                                )
                                                Text(
                                                    text =
                                                        if (def.isOverclock) {
                                                            "${stringResource(upgradeShortLabelRes(def.id))} +$stacks"
                                                        } else {
                                                            "${stringResource(upgradeShortLabelRes(def.id))} x$stacks"
                                                        },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (def.isOverclock) OverclockViolet else HudTextPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    val nextWaveMutatorsSection: @Composable (Modifier) -> Unit = { mutatorsModifier ->
                        Column(
                            modifier = mutatorsModifier.testTag("draft_next_mutators_section"),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.next_wave_mutators_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = SignalCrimson,
                            )
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                hud.nextWaveMutators.forEach { mutator ->
                                    Surface(
                                        modifier = Modifier.testTag("draft_next_mutator_${mutator.name.lowercase()}"),
                                        color = SignalCrimson.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, SignalCrimson.copy(alpha = 0.55f)),
                                    ) {
                                        Text(
                                            text = mutator.badgeLabel,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SignalCrimson,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (stackVertically) {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            statusBars(Modifier.fillMaxWidth())
                            HorizontalDivider(color = CarbonBorder.copy(alpha = 0.7f))
                            modulesSection(Modifier.fillMaxWidth())
                            if (hud.nextWaveMutators.isNotEmpty()) {
                                HorizontalDivider(color = CarbonBorder.copy(alpha = 0.7f))
                                nextWaveMutatorsSection(Modifier.fillMaxWidth())
                            }
                        }
                    } else {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .padding(horizontal = 12.dp, vertical = if (compactHeight) 4.dp else 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            statusBars(Modifier.weight(1f))
                            Box(
                                modifier =
                                    Modifier
                                        .width(1.dp)
                                        .fillMaxHeight()
                                        .background(CarbonBorder),
                            )
                            modulesSection(Modifier.weight(1f))
                            if (hud.nextWaveMutators.isNotEmpty()) {
                                Box(
                                    modifier =
                                        Modifier
                                            .width(1.dp)
                                            .fillMaxHeight()
                                            .background(CarbonBorder),
                                )
                                nextWaveMutatorsSection(Modifier.weight(1f))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (compactHeight) 5.dp else 8.dp))

                if (stackVertically) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        hud.upgradeChoices.forEachIndexed { idx, def ->
                            UpgradeDraftCard(
                                def = def,
                                currentStack = hud.activeUpgrades[def.id] ?: 0,
                                index = idx,
                                onPickUpgrade = { onPickUpgrade(def) },
                                compactHeight = false,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        hud.upgradeChoices.forEachIndexed { idx, def ->
                            UpgradeDraftCard(
                                def = def,
                                currentStack = hud.activeUpgrades[def.id] ?: 0,
                                index = idx,
                                onPickUpgrade = { onPickUpgrade(def) },
                                compactHeight = compactHeight,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (compactHeight) 5.dp else 10.dp))

                // Bottom Action Bar (Reroll + Skip)
                val rerollButton: @Composable (Modifier) -> Unit = { btnModifier ->
                    ScalableOutlinedActionButton(
                        text = stringResource(R.string.draft_reroll_format, hud.draftRerollsRemaining),
                        onClick = onReroll,
                        enabled = hud.canRerollDraft,
                        modifier = btnModifier.testTag("draft_reroll_button"),
                        icon = Icons.Filled.Refresh,
                        iconSize = 18.dp,
                        shape = RoundedCornerShape(10.dp),
                        border =
                            BorderStroke(
                                width = 1.5.dp,
                                color = if (hud.canRerollDraft) OrdnanceAmber else CarbonBorder.copy(alpha = 0.6f),
                            ),
                        colors =
                            ButtonDefaults.outlinedButtonColors(
                                containerColor = CarbonElevated,
                                contentColor = OrdnanceAmber,
                                disabledContainerColor = CarbonSurface.copy(alpha = 0.7f),
                                disabledContentColor = HudTextMuted,
                            ),
                        textStyle = MaterialTheme.typography.labelLarge,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
                val skipButton: @Composable (Modifier) -> Unit = { btnModifier ->
                    ScalableOutlinedActionButton(
                        text = stringResource(R.string.draft_skip_label),
                        onClick = onSkip,
                        modifier = btnModifier.testTag("draft_skip_button"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CarbonBorder),
                        colors =
                            ButtonDefaults.outlinedButtonColors(
                                containerColor = CarbonSurface.copy(alpha = 0.92f),
                                contentColor = HudTextSecondary,
                            ),
                        textStyle = MaterialTheme.typography.labelLarge,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    )
                }

                val rewardedRerollButton: (@Composable (Modifier) -> Unit)? =
                    if (hud.canUseRewardedReroll && onRewardedReroll != null) {
                        { btnModifier ->
                            ScalablePrimaryButton(
                                text =
                                    if (removeAdsOwned) {
                                        stringResource(R.string.draft_instant_reroll)
                                    } else {
                                        stringResource(R.string.draft_rewarded_reroll)
                                    },
                                onClick = onRewardedReroll,
                                modifier = btnModifier.testTag("draft_rewarded_reroll_button"),
                                icon = Icons.Filled.PlayCircle,
                                iconSize = 18.dp,
                                shape = RoundedCornerShape(10.dp),
                                colors =
                                    ButtonDefaults.buttonColors(
                                        containerColor = AegisCyan,
                                        contentColor = ObsidianBackdrop,
                                    ),
                                textStyle = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    } else {
                        null
                    }

                if (isPortrait) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rerollButton(Modifier.fillMaxWidth())
                        rewardedRerollButton?.invoke(Modifier.fillMaxWidth())
                        skipButton(Modifier.fillMaxWidth())
                    }
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rerollButton(Modifier)
                        rewardedRerollButton?.invoke(Modifier)
                        skipButton(Modifier)
                    }
                }
                if (!rewardStatusMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        modifier = Modifier.testTag("draft_reward_status_banner"),
                        color = (if (isRewardError) SignalCrimson else SupplyEmerald).copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (isRewardError) SignalCrimson else SupplyEmerald),
                    ) {
                        Text(
                            text = rewardStatusMessage,
                            style = MaterialTheme.typography.labelMedium,
                            color = HudTextPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpgradeDraftCard(
    def: UpgradeDefinition,
    currentStack: Int,
    index: Int,
    onPickUpgrade: () -> Unit,
    compactHeight: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val rarityColor = upgradeRarityColor(def.rarity)
    val isOverclock = def.isOverclock
    val cardBorderColor =
        if (isOverclock) {
            PrototypeGold.copy(alpha = 0.90f)
        } else {
            rarityColor.copy(alpha = 0.85f)
        }
    TacticalActionCard(
        onClick = onPickUpgrade,
        onClickLabel = stringResource(R.string.a11y_action_install_upgrade, def.title),
        modifier = modifier.testTag("upgrade_card_$index"),
        containerColor = CarbonSurface.copy(alpha = 0.96f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.5.dp, cardBorderColor),
    ) {
        Column(
            modifier =
                Modifier.padding(
                    horizontal = 11.dp,
                    vertical = if (compactHeight) 6.dp else 9.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(if (compactHeight) 3.dp else 5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScalableHudBadge(
                    text = def.rarity.label,
                    textColor = if (isOverclock) OverclockViolet else rarityColor,
                    backgroundColor =
                        if (isOverclock) {
                            OverclockVioletContainer.copy(alpha = 0.45f)
                        } else {
                            rarityColor.copy(alpha = 0.18f)
                        },
                    borderColor = if (isOverclock) PrototypeGold.copy(alpha = 0.65f) else null,
                    shape = RoundedCornerShape(if (isOverclock) 10.dp else 6.dp),
                    horizontalPadding = 7.dp,
                    verticalPadding = 2.dp,
                    fontWeight = FontWeight.Bold,
                )
                Icon(
                    imageVector = upgradeIcon(def.id),
                    contentDescription = null,
                    tint = if (isOverclock) PrototypeGold else rarityColor,
                    modifier = Modifier.size(if (compactHeight) 18.dp else 20.dp),
                )
            }

            Text(
                text = def.title,
                style = MaterialTheme.typography.titleMedium,
                color = HudTextPrimary,
                maxLines = if (compactHeight) 1 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = def.description,
                style = MaterialTheme.typography.bodyMedium,
                color = HudTextSecondary,
                minLines = if (compactHeight) 1 else 2,
                maxLines = if (compactHeight) 2 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis,
            )

            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isOverclock) AegisCyan.copy(alpha = 0.12f) else CarbonElevated)
                        .then(
                            if (isOverclock) {
                                Modifier.border(
                                    width = 0.75.dp,
                                    color = AegisCyan.copy(alpha = 0.40f),
                                    shape = RoundedCornerShape(8.dp),
                                )
                            } else {
                                Modifier
                            },
                        ).padding(horizontal = 8.dp, vertical = if (compactHeight) 3.dp else 4.dp),
            ) {
                Text(
                    text = def.statDelta,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isOverclock) AegisCyan else SupplyEmerald,
                    fontWeight = FontWeight.Bold,
                    maxLines = if (compactHeight) 1 else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            FlowRow(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .testTag("upgrade_card_footer_$index"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text =
                        if (isOverclock) {
                            stringResource(R.string.upgrade_overclock_tier_format, currentStack + 1)
                        } else {
                            stringResource(R.string.upgrade_tier_format, currentStack + 1, def.maxStacks)
                        },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isOverclock) HudTextSecondary else HudTextMuted,
                )
                Text(
                    text = stringResource(R.string.upgrade_install_action),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isOverclock) PrototypeGold else rarityColor,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

private fun upgradeRarityColor(rarity: UpgradeRarity): Color =
    when (rarity) {
        UpgradeRarity.COMMON -> AegisCyan
        UpgradeRarity.RARE -> OrdnanceAmber
        UpgradeRarity.EPIC -> PrototypeGold
        UpgradeRarity.OVERCLOCK -> OverclockViolet
    }

@StringRes
private fun upgradeShortLabelRes(id: UpgradeId): Int =
    when (id) {
        UpgradeId.TWIN_SALVO -> R.string.upgrade_short_salvo
        UpgradeId.THERMOBARIC_BLAST -> R.string.upgrade_short_blast
        UpgradeId.WARHEAD_PAYLOAD -> R.string.upgrade_short_payload
        UpgradeId.RAPID_AUTOLOADER -> R.string.upgrade_short_reload
        UpgradeId.CLUSTER_MUNITIONS -> R.string.upgrade_short_cluster
        UpgradeId.CIWS_RAILGUNS -> R.string.upgrade_short_ciws
        UpgradeId.AEGIS_CAPACITOR -> R.string.upgrade_short_aegis
        UpgradeId.REPAIR_NANOBOTS -> R.string.upgrade_short_repair
        UpgradeId.POD_OVERCHARGE -> R.string.upgrade_short_pods
        UpgradeId.SUPERWEAPON_REACTOR -> R.string.upgrade_short_reactor
        UpgradeId.OVERCLOCK_WARHEAD_YIELD -> R.string.upgrade_short_oc_yield
        UpgradeId.OVERCLOCK_AEGIS_SURGE -> R.string.upgrade_short_oc_aegis
        UpgradeId.OVERCLOCK_FUSION_CATALYST -> R.string.upgrade_short_oc_fusion
        UpgradeId.OVERCLOCK_TURRET_OVERDRIVE -> R.string.upgrade_short_oc_ciws
    }

private fun upgradeIcon(id: UpgradeId): ImageVector =
    when (id) {
        UpgradeId.TWIN_SALVO, UpgradeId.RAPID_AUTOLOADER, UpgradeId.OVERCLOCK_WARHEAD_YIELD -> Icons.Filled.RocketLaunch

        UpgradeId.CLUSTER_MUNITIONS, UpgradeId.THERMOBARIC_BLAST, UpgradeId.WARHEAD_PAYLOAD -> Icons.Filled.LocalFireDepartment

        UpgradeId.CIWS_RAILGUNS,
        UpgradeId.SUPERWEAPON_REACTOR,
        UpgradeId.OVERCLOCK_FUSION_CATALYST,
        UpgradeId.OVERCLOCK_TURRET_OVERDRIVE,
        -> Icons.Filled.Bolt

        UpgradeId.AEGIS_CAPACITOR, UpgradeId.OVERCLOCK_AEGIS_SURGE -> Icons.Filled.Shield

        UpgradeId.REPAIR_NANOBOTS -> Icons.Filled.Build

        UpgradeId.POD_OVERCHARGE -> Icons.Filled.AutoAwesome
    }

// =========================================================================
// 2. HANGAR DRAWER (LEFT-DOCKED SO RIGHT SHOWS LIVE 3D SHIP PREVIEW)
// =========================================================================
enum class HangarTab {
    SHIPS,
    UPGRADES,
}

@Composable
fun HangarOverlay(
    profile: CareerProfile,
    previewedShip: DefenseShip,
    previewedSkin: SiloSkin,
    initialTab: HangarTab = HangarTab.SHIPS,
    onPreviewShip: (DefenseShip) -> Unit,
    onUnlockShip: (DefenseShip) -> Unit,
    onEquipShip: (DefenseShip) -> Unit,
    onDeployShip: (DefenseShip) -> Unit,
    onPurchaseUpgrade: (HangarUpgrade) -> Unit,
    onPreviewSkin: (SiloSkin) -> Unit,
    onEquipSkin: (SiloSkin) -> Unit,
    onClose: () -> Unit,
) {
    val isPortrait = isPortraitLayout()
    val fmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    val unlockedShips = remember(profile.unlockedShipNames) { profile.unlockedShips() }
    val equippedShip = remember(profile.selectedShipName, profile.unlockedShipNames) { profile.selectedShip() }
    val upgradeRanks =
        remember(
            profile.hullUpgradeRank,
            profile.shieldUpgradeRank,
            profile.fireRateUpgradeRank,
            profile.turretUpgradeRank,
            profile.warheadUpgradeRank,
            profile.reactorUpgradeRank,
        ) { profile.hangarUpgradesSnapshot() }
    val previewedSkinUnlocked =
        previewedSkin.isUnlocked(
            profile.highestWave,
            profile.totalBossesDefeated,
            profile.totalKills,
        )

    TacticalModalDialog(
        paneTitle = stringResource(R.string.modal_pane_armory),
        onDismissRequest = onClose,
        style = TacticalModalStyle.SIDE_DRAWER,
        dismissOnBackPress = true,
        dismissOnClickOutside = true,
        testTag = "armory_modal",
    ) {
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            val drawerWidth =
                if (isPortrait) {
                    maxWidth
                } else {
                    (maxWidth * 0.48f)
                        .coerceIn(340.dp, 420.dp)
                        .coerceAtMost(maxWidth)
                }
            Surface(
                modifier =
                    Modifier
                        .fillMaxHeight()
                        .width(drawerWidth)
                        .padding(10.dp)
                        .testTag("hangar_drawer"),
                color = CarbonSurface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, AegisCyan.copy(alpha = 0.72f)),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    // 1. Header Row: HANGAR title + Alloy balance pill + 48dp Close button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.armory_title),
                                style = MaterialTheme.typography.headlineMedium,
                                color = AegisCyan,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.semantics { heading() },
                            )
                            Text(
                                text = stringResource(R.string.armory_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = HudTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                modifier = Modifier.testTag("hangar_alloy_balance"),
                                color = OrdnanceAmber.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, OrdnanceAmber.copy(alpha = 0.55f)),
                            ) {
                                Text(
                                    text = "${fmt.format(profile.alloyBalance)} ALLOY",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = OrdnanceAmber,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    maxLines = 1,
                                )
                            }
                            IconButton(
                                onClick = onClose,
                                modifier =
                                    Modifier
                                        .size(48.dp)
                                        .testTag("hangar_close_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.close),
                                    tint = HudTextPrimary,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    val unlockedBadgesCount =
                        remember(profile.unlockedBadges) {
                            MilestoneBadge.parseSet(profile.unlockedBadges).size
                        }
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .testTag("armory_credits_bar"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "CREDITS: ${fmt.format(profile.commandCredits)} CR",
                            style = MaterialTheme.typography.labelSmall,
                            color = SupplyEmerald,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "BADGES $unlockedBadgesCount/${MilestoneBadge.entries.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = PrototypeGold,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // 2. Two-Tab Segmented Bar (SHIPS / UPGRADES) with 48dp touch targets
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HangarTabButton(
                            label = stringResource(R.string.hangar_tab_ships),
                            icon = Icons.Filled.RocketLaunch,
                            selected = activeTab == HangarTab.SHIPS,
                            tag = "hangar_tab_ships",
                            onClick = { activeTab = HangarTab.SHIPS },
                        )
                        HangarTabButton(
                            label = stringResource(R.string.hangar_tab_upgrades),
                            icon = Icons.Filled.Upgrade,
                            selected = activeTab == HangarTab.UPGRADES,
                            tag = "hangar_tab_upgrades",
                            onClick = { activeTab = HangarTab.UPGRADES },
                        )
                    }
                    HorizontalDivider(color = CarbonBorder.copy(alpha = 0.65f))

                    // 3. Scrollable Tab Content
                    Column(
                        modifier =
                            Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        when (activeTab) {
                            HangarTab.SHIPS -> {
                                DefenseShip.entries.forEach { ship ->
                                    val isUnlocked = ship in unlockedShips
                                    val isEquipped = ship == equippedShip
                                    val isSelected = ship == previewedShip
                                    HangarShipCard(
                                        ship = ship,
                                        equippedShip = equippedShip,
                                        upgradeRanks = upgradeRanks,
                                        alloyBalance = profile.alloyBalance,
                                        isUnlocked = isUnlocked,
                                        isEquipped = isEquipped,
                                        isSelected = isSelected,
                                        fmt = fmt,
                                        onSelect = { onPreviewShip(ship) },
                                        onUnlock = { onUnlockShip(ship) },
                                        onEquip = { onEquipShip(ship) },
                                        onDeploy = { onDeployShip(ship) },
                                    )
                                }
                            }

                            HangarTab.UPGRADES -> {
                                HangarUpgrade.entries.forEach { upgrade ->
                                    val rank = profile.upgradeRank(upgrade)
                                    HangarUpgradeNodeCard(
                                        upgrade = upgrade,
                                        currentRank = rank,
                                        alloyBalance = profile.alloyBalance,
                                        fmt = fmt,
                                        onPurchase = { onPurchaseUpgrade(upgrade) },
                                    )
                                }
                            }
                        }
                    }

                    // 4. Bottom Row: Paint Finish Swatches (Cosmetic-only, independent of ship stats)
                    HorizontalDivider(color = CarbonBorder.copy(alpha = 0.65f))
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.paint_finish_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = HudTextSecondary,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SiloSkin.entries.forEach { skin ->
                                val unlocked =
                                    skin.isUnlocked(
                                        profile.highestWave,
                                        profile.totalBossesDefeated,
                                        profile.totalKills,
                                    )
                                val isActive = previewedSkin == skin
                                val swatchColor = Color(skin.armorR, skin.armorG, skin.armorB)
                                val ringColor = if (isActive) AegisCyan else CarbonBorder
                                Box(
                                    modifier =
                                        Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                if (unlocked) onEquipSkin(skin) else onPreviewSkin(skin)
                                            }.testTag("paint_swatch_${skin.name.lowercase()}")
                                            .semantics {
                                                contentDescription = "${skin.displayName} paint finish"
                                                stateDescription =
                                                    when {
                                                        !unlocked -> "Locked"
                                                        profile.selectedSkinName == skin.name -> "Equipped"
                                                        else -> "Unlocked"
                                                    }
                                            },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier =
                                            Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(swatchColor)
                                                .border(
                                                    width = if (isActive) 2.5.dp else 1.5.dp,
                                                    color = ringColor,
                                                    shape = CircleShape,
                                                ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (!unlocked) {
                                            Icon(
                                                imageVector = Icons.Filled.Lock,
                                                contentDescription = null,
                                                tint = HudTextPrimary,
                                                modifier = Modifier.size(13.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (!previewedSkinUnlocked) {
                        Text(
                            text = "${previewedSkin.displayName} · ${previewedSkin.unlockRuleText}",
                            style = MaterialTheme.typography.labelSmall,
                            color = OrdnanceAmber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("paint_locked_hint"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ArmoryOverlay(
    profile: CareerProfile,
    previewedSkin: SiloSkin,
    onPreviewSkin: (SiloSkin) -> Unit,
    onEquipSkin: (SiloSkin) -> Unit,
    onClose: () -> Unit,
    cloudOwnedSkins: Set<String> = emptySet(),
) {
    val isPortrait = isPortraitLayout()
    TacticalModalDialog(
        paneTitle = stringResource(R.string.modal_pane_armory),
        onDismissRequest = onClose,
        style = TacticalModalStyle.SIDE_DRAWER,
        dismissOnBackPress = true,
        dismissOnClickOutside = true,
        testTag = "armory_modal",
    ) {
        AdaptiveModalSheet(
            borderColor = AegisCyan.copy(alpha = 0.55f),
            isPortrait = isPortrait,
            outerPadding = 14.dp,
            contentPadding = 16.dp,
            landscapeWidthFraction = 0.50f,
            landscapeMaxWidth = 420.dp,
            surfaceColor = CarbonSurface.copy(alpha = 0.94f),
        ) {
            AdaptiveOverlayHeader(
                title = stringResource(R.string.armory_title),
                subtitle = stringResource(R.string.armory_subtitle),
                titleColor = AegisCyan,
                closeTag = "armory_close_button",
                onClose = onClose,
                isPortrait = isPortrait,
            )

            Spacer(modifier = Modifier.height(6.dp))

            val fmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
            val unlockedBadgesCount =
                remember(profile.unlockedBadges) {
                    MilestoneBadge.parseSet(profile.unlockedBadges).size
                }
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .testTag("armory_credits_bar"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "CREDITS: ${fmt.format(profile.commandCredits)} CR",
                    style = MaterialTheme.typography.labelSmall,
                    color = SupplyEmerald,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "BADGES $unlockedBadgesCount/${MilestoneBadge.entries.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = PrototypeGold,
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SiloSkin.entries.forEach { skin ->
                    val unlocked =
                        skin.name in cloudOwnedSkins ||
                            skin.isUnlocked(profile.highestWave, profile.totalBossesDefeated, profile.totalKills)
                    val equipped = profile.selectedSkinName == skin.name
                    val selected = previewedSkin == skin
                    val accent = Color(skin.shieldR, skin.shieldG, skin.shieldB)

                    TacticalSelectableItem(
                        selected = selected,
                        onClick = { onPreviewSkin(skin) },
                        role = Role.RadioButton,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .testTag("skin_item_${skin.name.lowercase()}"),
                        containerColor = if (selected) CarbonElevated else CarbonGlass,
                        shape = RoundedCornerShape(10.dp),
                        border =
                            BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) accent else CarbonBorder,
                            ),
                    ) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(skin.armorR, skin.armorG, skin.armorB))
                                        .border(1.5.dp, accent, RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!unlocked) {
                                    Icon(
                                        Icons.Filled.Lock,
                                        contentDescription = stringResource(R.string.locked),
                                        tint = HudTextPrimary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                } else if (equipped) {
                                    Icon(
                                        Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = skin.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = HudTextPrimary,
                                )
                                Text(
                                    text = if (unlocked) skin.description else skin.unlockRuleText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (unlocked) HudTextSecondary else OrdnanceAmber,
                                )
                                if (!unlocked) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    val prog =
                                        skin.unlockProgressFraction(
                                            profile.highestWave,
                                            profile.totalBossesDefeated,
                                            profile.totalKills,
                                        )
                                    val progressLabel =
                                        skin.unlockProgressLabel(
                                            profile.highestWave,
                                            profile.totalBossesDefeated,
                                            profile.totalKills,
                                        )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        TacticalProgressMeter(
                                            current = prog.coerceIn(0f, 1f),
                                            max = 1f,
                                            barColor = OrdnanceAmber,
                                            label = stringResource(R.string.a11y_unlock_progress, skin.displayName),
                                            stateText = progressLabel,
                                            barHeight = 4.dp,
                                            cornerRadius = 2.dp,
                                            modifier =
                                                Modifier
                                                    .weight(1f)
                                                    .testTag("skin_unlock_progress_${skin.name.lowercase()}"),
                                        )
                                        Text(
                                            text = progressLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = HudTextMuted,
                                        )
                                    }
                                }
                            }

                            if (unlocked) {
                                ScalablePrimaryButton(
                                    text = if (equipped) stringResource(R.string.equipped) else stringResource(R.string.equip),
                                    onClick = { onEquipSkin(skin) },
                                    enabled = !equipped,
                                    modifier =
                                        Modifier
                                            .widthIn(min = MinTouchTargetDp)
                                            .testTag("equip_skin_${skin.name.lowercase()}"),
                                    colors =
                                        ButtonDefaults.buttonColors(
                                            containerColor = accent,
                                            contentColor = ObsidianBackdrop,
                                            disabledContainerColor = CarbonSurface,
                                            disabledContentColor = SupplyEmerald,
                                        ),
                                    textStyle = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HangarTabButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val contentColor = if (selected) AegisCyan else HudTextSecondary
    Column(
        modifier =
            Modifier
                .heightIn(min = 48.dp)
                .clickable(onClick = onClick)
                .testTag(tag),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(17.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
        }
        Box(
            modifier =
                Modifier
                    .width(72.dp)
                    .height(2.dp)
                    .background(if (selected) AegisCyan else Color.Transparent),
        )
    }
}

@Composable
private fun HangarShipCard(
    ship: DefenseShip,
    equippedShip: DefenseShip,
    upgradeRanks: com.example.data.HangarUpgradeRanks,
    alloyBalance: Int,
    isUnlocked: Boolean,
    isEquipped: Boolean,
    isSelected: Boolean,
    fmt: NumberFormat,
    onSelect: () -> Unit,
    onUnlock: () -> Unit,
    onEquip: () -> Unit,
    onDeploy: () -> Unit,
) {
    val borderColor = if (isSelected) AegisCyan else CarbonBorder.copy(alpha = 0.7f)
    val bgColor = if (isSelected) CarbonElevated.copy(alpha = 0.96f) else CarbonGlass.copy(alpha = 0.82f)
    val shipIcon =
        when {
            !isUnlocked -> Icons.Filled.Lock
            ship == DefenseShip.VANGUARD_SILO -> Icons.Filled.Shield
            else -> Icons.Filled.RocketLaunch
        }

    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onSelect)
                .testTag("ship_card_${ship.name.lowercase()}"),
        color = bgColor,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
    ) {
        if (!isSelected) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(CarbonSurface)
                                .border(1.dp, CarbonBorder, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = shipIcon,
                            contentDescription = null,
                            tint = if (isUnlocked) HudTextSecondary else OrdnanceAmber,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ship.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = HudTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = ship.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = HudTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                when {
                    isEquipped -> {
                        Surface(
                            color = SupplyEmerald.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, SupplyEmerald.copy(alpha = 0.55f)),
                        ) {
                            Text(
                                text = stringResource(R.string.equipped),
                                style = MaterialTheme.typography.labelSmall,
                                color = SupplyEmerald,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }

                    isUnlocked -> {
                        Surface(
                            color = AegisCyan.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, AegisCyan.copy(alpha = 0.45f)),
                        ) {
                            Text(
                                text = "UNLOCKED",
                                style = MaterialTheme.typography.labelSmall,
                                color = AegisCyan,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }

                    else -> {
                        Text(
                            text = "${fmt.format(ship.alloyCost)} ALLOY",
                            style = MaterialTheme.typography.labelMedium,
                            color = OrdnanceAmber,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        } else {
            // Expanded Detail Card with 4 Stat Comparison Bars + Primary CTA
            val hullMult = 1f + upgradeRanks.hullBonus()
            val shieldMult = 1f + upgradeRanks.shieldBonus()
            val fireRateMult = 1f + upgradeRanks.fireRateBonus()
            val turretMult = 1f + upgradeRanks.turretBonus()

            val shipHull = (100f * ship.hullMultiplier * hullMult).toInt()
            val baseHull = (100f * equippedShip.hullMultiplier * hullMult).toInt()

            val shipShield = (100f * ship.shieldMultiplier * shieldMult).toInt()
            val baseShield = (100f * equippedShip.shieldMultiplier * shieldMult).toInt()

            val shipFireRate = (1f / 0.44f) * ship.fireRateMultiplier * fireRateMult
            val baseFireRate = (1f / 0.44f) * equippedShip.fireRateMultiplier * fireRateMult

            val shipTurretDps = (2f * (14f / 0.55f) * ship.turretDpsMultiplier * turretMult).toInt()
            val baseTurretDps = (2f * (14f / 0.55f) * equippedShip.turretDpsMultiplier * turretMult).toInt()

            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(AegisCyan.copy(alpha = 0.14f))
                                    .border(1.dp, AegisCyan, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (ship == DefenseShip.VANGUARD_SILO) Icons.Filled.Shield else Icons.Filled.RocketLaunch,
                                contentDescription = null,
                                tint = AegisCyan,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ship.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = HudTextPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = ship.signaturePerkSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = AegisCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (isEquipped) {
                        Surface(
                            color = SupplyEmerald.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, SupplyEmerald.copy(alpha = 0.55f)),
                        ) {
                            Text(
                                text = stringResource(R.string.equipped),
                                style = MaterialTheme.typography.labelSmall,
                                color = SupplyEmerald,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                // 4 Compact Horizontal Stat Comparison Bars
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShipStatComparisonBar(
                        label = "Hull",
                        valueLabel = fmt.format(shipHull),
                        deltaLabel = formatIntDelta(shipHull - baseHull),
                        baseFraction = (baseHull / 260f).coerceIn(0f, 1f),
                        targetFraction = (shipHull / 260f).coerceIn(0f, 1f),
                        isPositive = shipHull >= baseHull,
                    )
                    ShipStatComparisonBar(
                        label = "Shield",
                        valueLabel = fmt.format(shipShield),
                        deltaLabel = formatIntDelta(shipShield - baseShield),
                        baseFraction = (baseShield / 245f).coerceIn(0f, 1f),
                        targetFraction = (shipShield / 245f).coerceIn(0f, 1f),
                        isPositive = shipShield >= baseShield,
                    )
                    ShipStatComparisonBar(
                        label = "Fire Rate",
                        valueLabel = String.format(Locale.US, "%.1f/s", shipFireRate),
                        deltaLabel = formatPercentDelta(shipFireRate, baseFireRate),
                        baseFraction = (baseFireRate / 3.8f).coerceIn(0f, 1f),
                        targetFraction = (shipFireRate / 3.8f).coerceIn(0f, 1f),
                        isPositive = shipFireRate >= baseFireRate,
                    )
                    ShipStatComparisonBar(
                        label = "Turret DPS",
                        valueLabel = fmt.format(shipTurretDps),
                        deltaLabel = formatIntDelta(shipTurretDps - baseTurretDps),
                        baseFraction = (baseTurretDps / 130f).coerceIn(0f, 1f),
                        targetFraction = (shipTurretDps / 130f).coerceIn(0f, 1f),
                        isPositive = shipTurretDps >= baseTurretDps,
                    )
                }

                // Full-width 48dp Primary Action CTA
                when {
                    !isUnlocked -> {
                        val canAfford = alloyBalance >= ship.alloyCost
                        Button(
                            onClick = onUnlock,
                            enabled = canAfford,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("ship_unlock_${ship.name.lowercase()}"),
                            shape = RoundedCornerShape(8.dp),
                            colors =
                                ButtonDefaults.buttonColors(
                                    containerColor = OrdnanceAmber,
                                    contentColor = ObsidianBackdrop,
                                    disabledContainerColor = CarbonSurface,
                                    disabledContentColor = HudTextMuted,
                                ),
                        ) {
                            Text(
                                text = "UNLOCK · ${fmt.format(ship.alloyCost)} ALLOY",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }

                    !isEquipped -> {
                        Button(
                            onClick = onEquip,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("ship_equip_${ship.name.lowercase()}"),
                            shape = RoundedCornerShape(8.dp),
                            colors =
                                ButtonDefaults.buttonColors(
                                    containerColor = AegisCyan,
                                    contentColor = ObsidianBackdrop,
                                ),
                        ) {
                            Text(
                                text = stringResource(R.string.equip_ship),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }

                    else -> {
                        Button(
                            onClick = onDeploy,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("ship_deploy_${ship.name.lowercase()}"),
                            shape = RoundedCornerShape(8.dp),
                            colors =
                                ButtonDefaults.buttonColors(
                                    containerColor = SupplyEmerald,
                                    contentColor = ObsidianBackdrop,
                                ),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.deploy_ship),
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

@Composable
private fun ShipStatComparisonBar(
    label: String,
    valueLabel: String,
    deltaLabel: String?,
    baseFraction: Float,
    targetFraction: Float,
    isPositive: Boolean,
) {
    val sharedFraction = minOf(baseFraction, targetFraction).coerceIn(0f, 1f)
    val deltaFraction = kotlin.math.abs(targetFraction - baseFraction).coerceIn(0f, 1f - sharedFraction)
    val deltaColor = if (isPositive) SupplyEmerald else SignalCrimson

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = HudTextSecondary,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = valueLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = HudTextPrimary,
                    fontWeight = FontWeight.Bold,
                )
                if (deltaLabel != null) {
                    Text(
                        text = deltaLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = deltaColor,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(CarbonBorder.copy(alpha = 0.55f)),
        ) {
            if (sharedFraction > 0.001f) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(sharedFraction)
                            .background(AegisCyan),
                )
            }
            if (deltaFraction > 0.001f) {
                val remaining = (1f - sharedFraction).coerceAtLeast(0.001f)
                Box(
                    modifier =
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((deltaFraction / remaining).coerceIn(0f, 1f))
                            .background(deltaColor),
                )
            }
        }
    }
}

private fun formatIntDelta(delta: Int): String? =
    when {
        delta > 0 -> "+$delta"
        delta < 0 -> "$delta"
        else -> null
    }

private fun formatPercentDelta(
    target: Float,
    base: Float,
): String? {
    if (base <= 0.0001f) return null
    val pct = kotlin.math.round(((target - base) / base) * 100f).toInt()
    return when {
        pct > 0 -> "+$pct%"
        pct < 0 -> "$pct%"
        else -> null
    }
}

@Composable
private fun HangarUpgradeNodeCard(
    upgrade: HangarUpgrade,
    currentRank: Int,
    alloyBalance: Int,
    fmt: NumberFormat,
    onPurchase: () -> Unit,
) {
    val nextCost = upgrade.costForNextRank(currentRank)
    val isMaxed = nextCost == null
    val canAfford = nextCost != null && alloyBalance >= nextCost
    val nodeIcon =
        when (upgrade) {
            HangarUpgrade.REINFORCED_HULL -> Icons.Filled.Build
            HangarUpgrade.AEGIS_CAPACITOR -> Icons.Filled.Shield
            HangarUpgrade.AUTOLOADER_SERVOS -> Icons.Filled.RocketLaunch
            HangarUpgrade.TURRET_SERVOS -> Icons.Filled.Bolt
            HangarUpgrade.WARHEAD_ALLOY -> Icons.Filled.LocalFireDepartment
            HangarUpgrade.REACTOR_CORE -> Icons.Filled.AutoAwesome
        }

    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag("upgrade_node_${upgrade.name.lowercase()}"),
        color = CarbonGlass.copy(alpha = 0.86f),
        shape = RoundedCornerShape(10.dp),
        border =
            BorderStroke(
                width = 1.dp,
                color = if (isMaxed) SupplyEmerald.copy(alpha = 0.55f) else CarbonBorder.copy(alpha = 0.75f),
            ),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 11.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(CarbonElevated)
                        .border(1.dp, if (isMaxed) SupplyEmerald else AegisCyan.copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = nodeIcon,
                    contentDescription = null,
                    tint = if (isMaxed) SupplyEmerald else AegisCyan,
                    modifier = Modifier.size(18.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = upgrade.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = HudTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = upgrade.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = HudTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    repeat(upgrade.maxRank) { pip ->
                        Box(
                            modifier =
                                Modifier
                                    .width(14.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        if (pip < currentRank) SupplyEmerald else CarbonBorder.copy(alpha = 0.65f),
                                    ),
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "$currentRank/${upgrade.maxRank}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isMaxed) SupplyEmerald else HudTextMuted,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            OutlinedButton(
                onClick = onPurchase,
                enabled = canAfford,
                modifier =
                    Modifier
                        .heightIn(min = 48.dp)
                        .testTag("buy_upgrade_${upgrade.name.lowercase()}"),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                border =
                    BorderStroke(
                        width = 1.dp,
                        color =
                            when {
                                isMaxed -> SupplyEmerald.copy(alpha = 0.6f)
                                canAfford -> AegisCyan
                                else -> CarbonBorder
                            },
                    ),
                colors =
                    ButtonDefaults.outlinedButtonColors(
                        containerColor =
                            when {
                                isMaxed -> SupplyEmerald.copy(alpha = 0.14f)
                                canAfford -> AegisCyan.copy(alpha = 0.14f)
                                else -> CarbonSurface.copy(alpha = 0.7f)
                            },
                        contentColor = if (isMaxed) SupplyEmerald else AegisCyan,
                        disabledContainerColor = if (isMaxed) SupplyEmerald.copy(alpha = 0.14f) else CarbonSurface.copy(alpha = 0.6f),
                        disabledContentColor = if (isMaxed) SupplyEmerald else HudTextMuted,
                    ),
            ) {
                Text(
                    text = if (isMaxed) stringResource(R.string.maxed_label) else "${fmt.format(nextCost)} ALLOY",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
    }
}

internal fun resolveBattleMap(mapName: String): BattleMap? = BattleMap.fromSavedNameOrNull(mapName)

private enum class LeaderboardTab {
    TOP_SCORES,
    MILESTONES,
}

// =========================================================================
// 3. LOCAL LEADERBOARD & CAREER MILESTONES MODAL
// =========================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LeaderboardOverlay(
    scores: List<HighScoreRecord>,
    selectedDifficulty: DifficultyMode? = null,
    onSelectDifficulty: (DifficultyMode?) -> Unit = {},
    profile: CareerProfile = CareerProfile(),
    onClose: () -> Unit,
) {
    var activeTab by remember { mutableStateOf(LeaderboardTab.TOP_SCORES) }
    val milestoneSummary =
        remember(profile) {
            CareerMilestoneLadder.evaluate(profile)
        }
    val fmt = rememberIntegerFormatter()
    val isPortrait = isPortraitLayout()
    val expandedFontScale = isExpandedFontScale()
    val scrollableDifficultyTabs = isPortrait || expandedFontScale

    TacticalModalDialog(
        paneTitle = stringResource(R.string.modal_pane_leaderboard),
        onDismissRequest = onClose,
        style = TacticalModalStyle.CENTERED,
        dismissOnBackPress = true,
        dismissOnClickOutside = true,
        scrimColor = ObsidianBackdrop.copy(alpha = 0.78f),
        testTag = "leaderboard_modal",
    ) {
        AdaptiveModalSheet(
            modifier = Modifier.consumeModalBackdropPointers(),
            borderColor = OrdnanceAmber.copy(alpha = 0.70f),
            isPortrait = isPortrait,
            scrimColor = Color.Transparent,
            contentAlignment = Alignment.Center,
            outerPadding = if (isPortrait) 8.dp else 12.dp,
            contentPadding = if (isPortrait) 12.dp else 16.dp,
            landscapeWidthFraction = 1f,
            landscapeMaxWidth = 720.dp,
            heightFraction = 0.98f,
            surfaceColor = CarbonSurface.copy(alpha = 0.96f),
        ) {
            AdaptiveOverlayHeader(
                title = stringResource(R.string.local_leaderboard_title),
                leadingIcon = Icons.Filled.EmojiEvents,
                leadingIconTint = OrdnanceAmber,
                closeTag = "leaderboard_close_button",
                onClose = onClose,
                isPortrait = isPortrait,
            )

            // Primary mode tabs: Top Scores vs Career Milestones (48dp touch targets)
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .selectableGroup()
                        .padding(top = 4.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TacticalTabPill(
                    label = stringResource(R.string.leaderboard_tab_scores),
                    selected = activeTab == LeaderboardTab.TOP_SCORES,
                    accentColor = OrdnanceAmber,
                    modifier =
                        Modifier
                            .weight(1f)
                            .testTag("leaderboard_tab_scores"),
                    onClick = { activeTab = LeaderboardTab.TOP_SCORES },
                )
                val milestonesTitle = stringResource(R.string.leaderboard_tab_milestones)
                TacticalTabPill(
                    label = "$milestonesTitle (${milestoneSummary.unlockedCount}/${milestoneSummary.totalCount})",
                    selected = activeTab == LeaderboardTab.MILESTONES,
                    accentColor = AegisCyan,
                    modifier =
                        Modifier
                            .weight(1f)
                            .testTag("leaderboard_tab_milestones"),
                    onClick = { activeTab = LeaderboardTab.MILESTONES },
                )
            }

            if (activeTab == LeaderboardTab.MILESTONES) {
                CareerMilestonesPanel(
                    summary = milestoneSummary,
                    modifier = Modifier.weight(1f),
                )
            } else {
                // Single-row difficulty filter tabs (full-width segmented bar in landscape 1.0x, scrollable in portrait / expanded font scale)
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .then(if (scrollableDifficultyTabs) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                            .selectableGroup()
                            .padding(vertical = 4.dp)
                            .testTag("leaderboard_difficulty_filters"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val tabWeightModifier = if (scrollableDifficultyTabs) Modifier else Modifier.weight(1f)
                    TacticalTabPill(
                        label = stringResource(R.string.filter_all),
                        selected = selectedDifficulty == null,
                        modifier = tabWeightModifier.testTag("leaderboard_filter_all"),
                        onClick = { onSelectDifficulty(null) },
                    )
                    DifficultyMode.entries.forEach { mode ->
                        TacticalTabPill(
                            label = mode.displayName.uppercase(Locale.getDefault()),
                            selected = selectedDifficulty == mode,
                            modifier = tabWeightModifier.testTag("leaderboard_filter_${mode.name.lowercase(Locale.ROOT)}"),
                            onClick = { onSelectDifficulty(mode) },
                        )
                    }
                }

                if (scores.isEmpty()) {
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Filled.EmojiEvents,
                                contentDescription = null,
                                tint = HudTextMuted,
                                modifier = Modifier.size(40.dp),
                            )
                            Text(
                                text =
                                    if (selectedDifficulty != null) {
                                        stringResource(
                                            R.string.no_scores_filtered_title,
                                            selectedDifficulty.displayName.uppercase(Locale.getDefault()),
                                        )
                                    } else {
                                        stringResource(R.string.no_scores_title)
                                    },
                                style = MaterialTheme.typography.titleMedium,
                                color = HudTextPrimary,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text =
                                    if (selectedDifficulty != null) {
                                        stringResource(
                                            R.string.no_scores_filtered_subtitle,
                                            selectedDifficulty.displayName,
                                        )
                                    } else {
                                        stringResource(R.string.no_scores_subtitle)
                                    },
                                style = MaterialTheme.typography.bodyMedium,
                                color = HudTextSecondary,
                                textAlign = TextAlign.Center,
                            )
                            if (selectedDifficulty != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                ScalableOutlinedActionButton(
                                    text = stringResource(R.string.clear_filter),
                                    onClick = { onSelectDifficulty(null) },
                                    modifier = Modifier.testTag("leaderboard_clear_filter_button"),
                                    border = BorderStroke(1.dp, OrdnanceAmber),
                                    colors =
                                        ButtonDefaults.outlinedButtonColors(
                                            containerColor = OrdnanceAmber.copy(alpha = 0.14f),
                                            contentColor = OrdnanceAmber,
                                        ),
                                    textStyle = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(scores, key = { _, item -> item.id }) { index, record ->
                            val rankColor =
                                when (index) {
                                    0 -> PrototypeGold
                                    1 -> AegisCyan
                                    2 -> OrdnanceAmber
                                    else -> HudTextMuted
                                }
                            val battleMap = resolveBattleMap(record.mapName)
                            val killsText =
                                pluralStringResource(
                                    R.plurals.kills_count,
                                    record.kills,
                                    fmt.format(record.kills),
                                )
                            val bossesText =
                                pluralStringResource(
                                    R.plurals.bosses_count,
                                    record.bossesDefeated,
                                    fmt.format(record.bossesDefeated),
                                )
                            val summaryText =
                                stringResource(
                                    R.string.leaderboard_record_summary,
                                    record.waveReached,
                                    killsText,
                                    bossesText,
                                )
                            val badgesRow: @Composable () -> Unit = {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (battleMap != null) {
                                        val mapAccent = Color(battleMap.accentHex)
                                        ScalableHudBadge(
                                            text = battleMap.displayName.uppercase(Locale.getDefault()),
                                            textColor = mapAccent,
                                            backgroundColor = mapAccent.copy(alpha = 0.12f),
                                            borderColor = mapAccent.copy(alpha = 0.50f),
                                            horizontalPadding = 8.dp,
                                            verticalPadding = 4.dp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    ScalableHudBadge(
                                        text = record.difficultyName.uppercase(Locale.getDefault()),
                                        textColor = OrdnanceAmber,
                                        backgroundColor = OrdnanceAmber.copy(alpha = 0.12f),
                                        borderColor = OrdnanceAmber.copy(alpha = 0.45f),
                                        horizontalPadding = 8.dp,
                                        verticalPadding = 4.dp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }

                            if (isPortrait) {
                                Column(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(CarbonElevated.copy(alpha = 0.90f))
                                            .border(1.dp, CarbonBorder, RoundedCornerShape(12.dp))
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = "#${index + 1}",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = rankColor,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.widthIn(min = 26.dp),
                                            )
                                            Text(
                                                text = fmt.format(record.score),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = HudTextPrimary,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                        badgesRow()
                                    }
                                    Text(
                                        text = summaryText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HudTextSecondary,
                                    )
                                }
                            } else {
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(CarbonElevated.copy(alpha = 0.90f))
                                            .border(1.dp, CarbonBorder, RoundedCornerShape(12.dp))
                                            .padding(horizontal = 14.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    ) {
                                        Text(
                                            text = "#${index + 1}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = rankColor,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.widthIn(min = 36.dp),
                                        )
                                        Column {
                                            Text(
                                                text = fmt.format(record.score),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = HudTextPrimary,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Text(
                                                text = summaryText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = HudTextSecondary,
                                            )
                                        }
                                    }
                                    badgesRow()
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
private fun CareerMilestonesPanel(
    summary: CareerMilestoneSummary,
    modifier: Modifier = Modifier,
) {
    val fmt = rememberIntegerFormatter()
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .testTag("leaderboard_milestones_panel"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            color = CarbonElevated.copy(alpha = 0.85f),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, AegisCyan.copy(alpha = 0.4f)),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "CAREER MILESTONE LADDER",
                    style = MaterialTheme.typography.labelLarge,
                    color = HudTextPrimary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text =
                        stringResource(
                            R.string.milestones_unlocked_format,
                            summary.unlockedCount,
                            summary.totalCount,
                        ),
                    style = MaterialTheme.typography.labelLarge,
                    color = AegisCyan,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.testTag("milestones_summary_count"),
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(summary.categories, key = { it.id }) { category ->
                CareerMilestoneCategoryCard(category = category, fmt = fmt)
            }
        }
    }
}

@Composable
private fun CareerMilestoneCategoryCard(
    category: CareerMilestoneCategory,
    fmt: NumberFormat,
) {
    val highestTier = category.highestUnlockedTier
    val accent = highestTier?.let { Color(it.accentHex.toInt()) } ?: AegisCyan
    val nextTier = category.nextTier

    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag("milestone_category_${category.id}"),
        color = CarbonElevated.copy(alpha = 0.88f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (highestTier != null) accent.copy(alpha = 0.55f) else CarbonBorder),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = category.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = HudTextPrimary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text =
                        if (nextTier != null) {
                            "${fmt.format(category.currentValue)} / ${fmt.format(nextTier.target)} ${category.unitLabel}"
                        } else {
                            "${fmt.format(category.currentValue)} ${category.unitLabel} • ${stringResource(R.string.milestones_max_tier)}"
                        },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (nextTier == null) SupplyEmerald else accent,
                    fontWeight = FontWeight.Bold,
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
                            .fillMaxWidth(category.progressToNextFraction)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (nextTier == null) SupplyEmerald else accent),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                category.tiers.forEach { tierStatus ->
                    val tierColor = Color(tierStatus.tier.accentHex.toInt())
                    Row(
                        modifier =
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(
                                    if (tierStatus.unlocked) {
                                        tierColor.copy(alpha = 0.16f)
                                    } else {
                                        CarbonSurface.copy(alpha = 0.85f)
                                    },
                                ).border(
                                    1.dp,
                                    if (tierStatus.unlocked) tierColor.copy(alpha = 0.7f) else CarbonBorder,
                                    RoundedCornerShape(7.dp),
                                ).padding(horizontal = 6.dp, vertical = 5.dp)
                                .testTag("milestone_${category.id}_${tierStatus.tier.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (tierStatus.unlocked) Icons.Filled.CheckCircle else Icons.Filled.Lock,
                            contentDescription = null,
                            tint = if (tierStatus.unlocked) tierColor else HudTextMuted,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = tierStatus.tier.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (tierStatus.unlocked) tierColor else HudTextMuted,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = fmt.format(tierStatus.target),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (tierStatus.unlocked) HudTextPrimary else HudTextMuted,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 4. PAUSE OVERLAY
// =========================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PauseOverlay(
    sfxEnabled: Boolean,
    sfxVolume: Float = 1.0f,
    hapticsEnabled: Boolean,
    reducedFlashAndShake: Boolean = false,
    reducedMotionEnabled: Boolean = LocalReducedMotion.current,
    systemReducedMotion: Boolean = false,
    wave: Int = 1,
    score: Int = 0,
    kills: Int = 0,
    pendingAction: PauseConfirmAction? = null,
    onPendingActionChange: ((PauseConfirmAction?) -> Unit)? = null,
    onToggleSfx: () -> Unit,
    onSfxVolumeChange: (Float) -> Unit = {},
    onSfxVolumeChangeFinished: (Float) -> Unit = {},
    onToggleHaptics: () -> Unit,
    onToggleReducedFlashAndShake: () -> Unit = {},
    onToggleReducedMotion: () -> Unit = {},
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onReturnMenu: () -> Unit,
    onReplayTraining: () -> Unit = {},
) {
    val expandedFontScale = isExpandedFontScale()
    var sliderVolume by remember(sfxVolume) { mutableFloatStateOf(sfxVolume.coerceIn(0f, 1f)) }
    var localPendingAction by remember { mutableStateOf<PauseConfirmAction?>(null) }
    val activePendingAction = if (onPendingActionChange != null) pendingAction else localPendingAction
    val setPendingAction: (PauseConfirmAction?) -> Unit = { action ->
        if (onPendingActionChange != null) {
            onPendingActionChange(action)
        } else {
            localPendingAction = action
        }
    }

    if (onPendingActionChange == null) {
        BackHandler(enabled = localPendingAction != null) {
            localPendingAction = null
        }
    }

    var confirmSubmitted by remember(activePendingAction) { mutableStateOf(false) }
    val fmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    val switchColors =
        SwitchDefaults.colors(
            checkedThumbColor = HudTextPrimary,
            checkedTrackColor = AegisCyan,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = HudTextSecondary,
            uncheckedTrackColor = CarbonElevated,
            uncheckedBorderColor = CarbonBorder,
            disabledCheckedThumbColor = HudTextPrimary,
            disabledCheckedTrackColor = AegisCyan.copy(alpha = 0.7f),
            disabledCheckedBorderColor = Color.Transparent,
        )
    val sfxLabel = stringResource(R.string.sfx_label)
    val hapticsLabel = stringResource(R.string.haptics_label)
    val reducedFlashShakeLabel = stringResource(R.string.reduced_flash_shake_label)
    val reducedMotionLabel = stringResource(R.string.reduced_motion_label)

    val headerScrollState = rememberScrollState()
    val pauseHeaderAndSettings: @Composable (Modifier) -> Unit = { sectionModifier ->
        Column(
            modifier = sectionModifier,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OverlayHeading(
                text = stringResource(R.string.pause_title),
                style = MaterialTheme.typography.headlineMedium,
                color = OrdnanceAmber,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )

            Column(modifier = Modifier.fillMaxWidth()) {
                TacticalSwitchRow(
                    label = sfxLabel,
                    checked = sfxEnabled,
                    onCheckedChange = onToggleSfx,
                    colors = switchColors,
                    testTag = "pause_sfx_switch",
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = MinTouchTargetDp)
                            .padding(vertical = 4.dp),
                )

                HorizontalDivider(color = CarbonBorder.copy(alpha = 0.6f))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.sfx_volume_label),
                            style = MaterialTheme.typography.bodyLarge,
                            color = HudTextPrimary,
                        )
                        Text(
                            text = "${(sliderVolume * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = OrdnanceAmber,
                            modifier = Modifier.testTag("pause_sfx_volume_percent"),
                        )
                    }
                    Slider(
                        value = sliderVolume,
                        onValueChange = { next ->
                            val clamped = next.coerceIn(0f, 1f)
                            sliderVolume = clamped
                            onSfxVolumeChange(clamped)
                        },
                        onValueChangeFinished = {
                            onSfxVolumeChangeFinished(sliderVolume)
                        },
                        valueRange = 0f..1f,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .testTag("pause_sfx_volume_slider"),
                        colors =
                            SliderDefaults.colors(
                                thumbColor = OrdnanceAmber,
                                activeTrackColor = OrdnanceAmber,
                                inactiveTrackColor = CarbonBorder,
                            ),
                    )
                }

                HorizontalDivider(color = CarbonBorder.copy(alpha = 0.6f))

                TacticalSwitchRow(
                    label = hapticsLabel,
                    checked = hapticsEnabled,
                    onCheckedChange = onToggleHaptics,
                    colors = switchColors,
                    testTag = "pause_haptics_switch",
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = MinTouchTargetDp)
                            .padding(vertical = 4.dp),
                )

                HorizontalDivider(color = CarbonBorder.copy(alpha = 0.6f))

                TacticalSwitchRow(
                    label = reducedFlashShakeLabel,
                    checked = reducedFlashAndShake,
                    onCheckedChange = onToggleReducedFlashAndShake,
                    colors = switchColors,
                    testTag = "pause_reduced_flash_switch",
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = MinTouchTargetDp)
                            .padding(vertical = 4.dp),
                )

                HorizontalDivider(color = CarbonBorder.copy(alpha = 0.6f))

                TacticalSwitchRow(
                    label = reducedMotionLabel,
                    subtitle =
                        stringResource(
                            if (systemReducedMotion) {
                                R.string.reduced_motion_system_active
                            } else {
                                R.string.reduced_motion_subtitle
                            },
                        ),
                    checked = reducedMotionEnabled,
                    enabled = !systemReducedMotion,
                    onCheckedChange = onToggleReducedMotion,
                    colors = switchColors,
                    testTag = "pause_reduced_motion_switch",
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = MinTouchTargetDp)
                            .padding(top = 6.dp, bottom = 2.dp),
                )
            }
        }
    }

    val pauseActions: @Composable () -> Unit = {
        ScalablePrimaryButton(
            text = stringResource(R.string.resume),
            onClick = onResume,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .testTag("resume_button"),
            icon = Icons.Filled.PlayArrow,
            shape = RoundedCornerShape(12.dp),
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = OrdnanceAmber,
                    contentColor = ObsidianBackdrop,
                ),
            textStyle = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )

        if (expandedFontScale) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ScalableOutlinedActionButton(
                    text = stringResource(R.string.restart),
                    onClick = { setPendingAction(PauseConfirmAction.REDEPLOY) },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .testTag("pause_restart_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CarbonBorder),
                    textStyle = MaterialTheme.typography.labelMedium,
                    textColor = HudTextPrimary,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                )
                ScalableOutlinedActionButton(
                    text = stringResource(R.string.return_command),
                    onClick = { setPendingAction(PauseConfirmAction.EXIT_MENU) },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .testTag("pause_menu_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CarbonBorder),
                    textStyle = MaterialTheme.typography.labelMedium,
                    textColor = HudTextPrimary,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ScalableOutlinedActionButton(
                    text = stringResource(R.string.restart),
                    onClick = { setPendingAction(PauseConfirmAction.REDEPLOY) },
                    modifier =
                        Modifier
                            .weight(1f)
                            .testTag("pause_restart_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CarbonBorder),
                    textStyle = MaterialTheme.typography.labelMedium,
                    textColor = HudTextPrimary,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                )
                ScalableOutlinedActionButton(
                    text = stringResource(R.string.return_command),
                    onClick = { setPendingAction(PauseConfirmAction.EXIT_MENU) },
                    modifier =
                        Modifier
                            .weight(1f)
                            .testTag("pause_menu_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CarbonBorder),
                    textStyle = MaterialTheme.typography.labelMedium,
                    textColor = HudTextPrimary,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                )
            }
        }
    }

    val pauseConfirmCard: @Composable (PauseConfirmAction) -> Unit = { confirmAction ->
        val headingRes =
            when (confirmAction) {
                PauseConfirmAction.REDEPLOY -> R.string.pause_confirm_redeploy_title
                PauseConfirmAction.EXIT_MENU -> R.string.pause_confirm_menu_title
            }
        val subtitleRes =
            when (confirmAction) {
                PauseConfirmAction.REDEPLOY -> R.string.pause_confirm_redeploy_subtitle
                PauseConfirmAction.EXIT_MENU -> R.string.pause_confirm_menu_subtitle
            }
        val confirmLabelRes =
            when (confirmAction) {
                PauseConfirmAction.REDEPLOY -> R.string.pause_confirm_redeploy_action
                PauseConfirmAction.EXIT_MENU -> R.string.pause_confirm_menu_action
            }

        Column(
            modifier =
                Modifier
                    .padding(20.dp)
                    .testTag("pause_confirm_card"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OverlayHeading(
                    text = stringResource(headingRes),
                    style = MaterialTheme.typography.headlineMedium,
                    color = OrdnanceAmber,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(subtitleRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = HudTextSecondary,
                )
            }

            // Recessed 3-column run summary strip
            Surface(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .testTag("pause_confirm_stats"),
                color = ObsidianBackdrop,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, CarbonBorder.copy(alpha = 0.7f)),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PauseConfirmStatColumn(
                        label = stringResource(R.string.pause_confirm_wave_label),
                        value = "$wave",
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier =
                            Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(CarbonBorder.copy(alpha = 0.55f)),
                    )
                    PauseConfirmStatColumn(
                        label = stringResource(R.string.pause_confirm_score_label),
                        value = fmt.format(score),
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier =
                            Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(CarbonBorder.copy(alpha = 0.55f)),
                    )
                    PauseConfirmStatColumn(
                        label = stringResource(R.string.pause_confirm_kills_label),
                        value = fmt.format(kills),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Emerald career-save notice strip
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianBackdrop.copy(alpha = 0.65f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = SupplyEmerald,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.pause_confirm_save_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = SupplyEmerald,
                )
            }

            val onConfirmAction: () -> Unit = {
                if (!confirmSubmitted) {
                    confirmSubmitted = true
                    setPendingAction(null)
                    when (confirmAction) {
                        PauseConfirmAction.REDEPLOY -> onRestart()
                        PauseConfirmAction.EXIT_MENU -> onReturnMenu()
                    }
                }
            }

            // Equal-width CANCEL + CONFIRM action row (stacks vertically at expanded font scales)
            if (expandedFontScale) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ScalablePrimaryButton(
                        text = stringResource(confirmLabelRes),
                        onClick = onConfirmAction,
                        enabled = !confirmSubmitted,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .testTag("pause_confirm_action_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = ConfirmCrimsonContainer,
                                contentColor = HudTextPrimary,
                            ),
                        textStyle = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    )
                    ScalableOutlinedActionButton(
                        text = stringResource(R.string.cancel),
                        onClick = { setPendingAction(null) },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .testTag("pause_confirm_cancel_button"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CarbonBorder),
                        textStyle = MaterialTheme.typography.labelMedium,
                        textColor = HudTextPrimary,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ScalableOutlinedActionButton(
                        text = stringResource(R.string.cancel),
                        onClick = { setPendingAction(null) },
                        modifier =
                            Modifier
                                .weight(1f)
                                .testTag("pause_confirm_cancel_button"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CarbonBorder),
                        textStyle = MaterialTheme.typography.labelMedium,
                        textColor = HudTextPrimary,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    )
                    ScalablePrimaryButton(
                        text = stringResource(confirmLabelRes),
                        onClick = onConfirmAction,
                        enabled = !confirmSubmitted,
                        modifier =
                            Modifier
                                .weight(1f)
                                .testTag("pause_confirm_action_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = ConfirmCrimsonContainer,
                                contentColor = HudTextPrimary,
                            ),
                        textStyle = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }

    TacticalModalDialog(
        paneTitle = stringResource(R.string.modal_pane_pause),
        onDismissRequest = {
            if (activePendingAction != null) {
                setPendingAction(null)
            } else {
                onResume()
            }
        },
        style = TacticalModalStyle.CENTERED,
        dismissOnBackPress = true,
        dismissOnClickOutside = true,
        scrimColor = ObsidianBackdrop.copy(alpha = 0.76f),
        testTag = "pause_modal",
    ) {
        val currentConfirm = activePendingAction
        if (currentConfirm != null) {
            ScalableScrollableModal(
                modifier = Modifier.consumeModalBackdropPointers(),
                scrimAlpha = 0f,
                maxWidth = 420.dp,
                horizontalPadding = 16.dp,
                verticalPadding = 6.dp,
            ) {
                Surface(
                    modifier =
                        Modifier
                            .widthIn(max = 420.dp)
                            .fillMaxWidth(0.92f)
                            .testTag("pause_confirm_panel"),
                    color = CarbonSurface.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CarbonBorder),
                ) {
                    pauseConfirmCard(currentConfirm)
                }
            }
        } else if (expandedFontScale) {
            ScalableScrollableModal(
                modifier = Modifier.consumeModalBackdropPointers(),
                scrimAlpha = 0f,
                maxWidth = 420.dp,
                horizontalPadding = 16.dp,
                verticalPadding = 6.dp,
            ) {
                Surface(
                    modifier =
                        Modifier
                            .widthIn(max = 420.dp)
                            .fillMaxWidth(0.92f),
                    color = CarbonSurface.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CarbonBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        pauseHeaderAndSettings(Modifier.fillMaxWidth())
                        OutlinedButton(
                            onClick = onReplayTraining,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("pause_replay_training_button"),
                            border = BorderStroke(1.dp, AegisCyan.copy(alpha = 0.75f)),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                tint = AegisCyan,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.replay_training),
                                style = MaterialTheme.typography.labelLarge,
                                color = AegisCyan,
                            )
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            pauseActions()
                        }
                    }
                }
            }
        } else {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .consumeModalBackdropPointers()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier =
                        Modifier
                            .widthIn(max = 420.dp)
                            .fillMaxWidth(0.92f),
                    color = CarbonSurface.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CarbonBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .verticalScroll(headerScrollState),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            pauseHeaderAndSettings(Modifier.fillMaxWidth())
                            OutlinedButton(
                                onClick = onReplayTraining,
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("pause_replay_training_button"),
                                border = BorderStroke(1.dp, AegisCyan.copy(alpha = 0.75f)),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    tint = AegisCyan,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.replay_training),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AegisCyan,
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            pauseActions()
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OverwriteCheckpointDialog(
    checkpoint: com.example.data.RunCheckpoint,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val fmt = NumberFormat.getIntegerInstance(Locale.US)
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(ObsidianBackdrop.copy(alpha = 0.78f))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(20.dp)
                .testTag("overwrite_checkpoint_dialog"),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier =
                Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth(),
            color = CarbonSurface.copy(alpha = 0.98f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.5.dp, OrdnanceAmber.copy(alpha = 0.8f)),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.overwrite_checkpoint_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = OrdnanceAmber,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    text =
                        stringResource(
                            R.string.overwrite_checkpoint_body,
                            checkpoint.wave,
                            checkpoint.map.displayName,
                            fmt.format(checkpoint.score),
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = HudTextSecondary,
                    textAlign = TextAlign.Center,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ScalableOutlinedActionButton(
                        text = stringResource(R.string.cancel),
                        onClick = onDismiss,
                        modifier =
                            Modifier
                                .weight(1f)
                                .testTag("cancel_new_run_button"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CarbonBorder),
                        textStyle = MaterialTheme.typography.labelLarge,
                        textColor = HudTextPrimary,
                    )
                    ScalablePrimaryButton(
                        text = stringResource(R.string.overwrite_checkpoint_confirm),
                        onClick = onConfirm,
                        modifier =
                            Modifier
                                .weight(1.25f)
                                .testTag("confirm_new_run_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = SignalCrimson,
                                contentColor = HudTextPrimary,
                            ),
                        textStyle = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun PauseConfirmStatColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = HudTextSecondary,
            maxLines = 1,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = HudTextPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// =========================================================================
// 5. MISSION DEBRIEF (GAME OVER) OVERLAY
// =========================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameOverOverlay(
    hud: GameHudState,
    profile: CareerProfile,
    onEquipSkin: (SiloSkin) -> Unit,
    onRestart: () -> Unit,
    onOpenArmory: (SiloSkin?) -> Unit,
    onReturnMenu: () -> Unit,
    removeAdsOwned: Boolean = false,
    debriefCoresDoubled: Boolean = false,
    rewardStatusMessage: String? = null,
    isRewardError: Boolean = false,
    onSecondWindRevive: (() -> Unit)? = null,
    onDoubleDebriefCores: (() -> Unit)? = null,
) {
    val isPortrait = isPortraitLayout()
    val expandedFontScale = isExpandedFontScale()
    val stackVertically = isPortrait || expandedFontScale
    val fmt = rememberIntegerFormatter()
    val installedUpgrades =
        remember(hud.activeUpgrades) {
            (UpgradeCatalog.all + OverclockCatalog.all).mapNotNull { def ->
                val stacks = hud.activeUpgrades[def.id] ?: 0
                if (stacks > 0) def to stacks else null
            }
        }
    val lockedSkins =
        remember(
            profile.highestWave,
            profile.totalBossesDefeated,
            profile.totalKills,
            hud.newlyUnlockedSkins,
        ) {
            SiloSkin.entries.filter { skin ->
                !skin.isUnlocked(profile.highestWave, profile.totalBossesDefeated, profile.totalKills) &&
                    skin !in hud.newlyUnlockedSkins
            }
        }
    val totalScoreMultiplier = hud.selectedMap.scoreMultiplier * hud.difficulty.scoreMultiplier
    val opPrefix = hud.activeDailyOperation?.let { "${it.codeName} · " } ?: ""
    val subtitle =
        opPrefix +
            stringResource(
                R.string.debrief_subtitle_format,
                hud.selectedMap.displayName,
                hud.difficulty.displayName,
                formatScoreMultiplier(totalScoreMultiplier),
            )
    val modalContainer: @Composable (@Composable () -> Unit) -> Unit = { modalContent ->
        if (stackVertically) {
            ScalableScrollableModal(
                modifier = Modifier.consumeModalBackdropPointers(),
                scrimAlpha = 0f,
                maxWidth = 960.dp,
                horizontalPadding = 16.dp,
                verticalPadding = 10.dp,
            ) {
                modalContent()
            }
        } else {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .consumeModalBackdropPointers()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                modalContent()
            }
        }
    }

    TacticalModalDialog(
        paneTitle = stringResource(R.string.modal_pane_game_over),
        onDismissRequest = onReturnMenu,
        style = TacticalModalStyle.CENTERED,
        dismissOnBackPress = true,
        dismissOnClickOutside = true,
        scrimColor = ObsidianBackdrop.copy(alpha = 0.82f),
        testTag = "game_over_modal",
    ) {
        modalContainer {
            Surface(
                modifier =
                    Modifier
                        .widthIn(max = 960.dp)
                        .fillMaxWidth(),
                color = CarbonSurface.copy(alpha = 0.97f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, SignalCrimson.copy(alpha = 0.85f)),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier =
                            if (stackVertically) {
                                Modifier.fillMaxWidth()
                            } else {
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .verticalScroll(rememberScrollState())
                            },
                    ) {
                        // Top Cinematic Map Banner
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .heightIn(min = 56.dp),
                        ) {
                            AsyncHeroArtImage(
                                resId = hud.selectedMap.bannerRes,
                                contentDescription = stringResource(R.string.debrief_artwork_cd, hud.selectedMap.displayName),
                                modifier = Modifier.matchParentSize(),
                            )
                            Box(
                                modifier =
                                    Modifier
                                        .matchParentSize()
                                        .background(
                                            Brush.verticalGradient(
                                                0.0f to ObsidianBackdrop.copy(alpha = 0.25f),
                                                0.65f to CarbonSurface.copy(alpha = 0.78f),
                                                1.0f to CarbonSurface,
                                            ),
                                        ),
                            )
                            Box(
                                modifier =
                                    Modifier
                                        .matchParentSize()
                                        .background(
                                            Brush.horizontalGradient(
                                                0.0f to CarbonSurface.copy(alpha = 0.88f),
                                                0.55f to CarbonSurface.copy(alpha = 0.35f),
                                                1.0f to Color.Transparent,
                                            ),
                                        ),
                            )
                            Column(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomStart)
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    OverlayHeading(
                                        text = stringResource(R.string.mission_failed),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = SignalCrimson,
                                    )
                                    if (hud.isNewHighScore) {
                                        ScalableHudBadge(
                                            text = stringResource(R.string.new_high_score),
                                            textColor = PrototypeGold,
                                            backgroundColor = PrototypeGold.copy(alpha = 0.22f),
                                            borderColor = PrototypeGold,
                                            horizontalPadding = 8.dp,
                                            verticalPadding = 2.dp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    if (hud.lastRunAlloyEarned > 0) {
                                        Box(
                                            modifier =
                                                Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(OrdnanceAmber.copy(alpha = 0.22f))
                                                    .border(1.dp, OrdnanceAmber, RoundedCornerShape(6.dp))
                                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                                    .testTag("debrief_alloy_earned"),
                                        ) {
                                            Text(
                                                text = "+${fmt.format(hud.lastRunAlloyEarned)} ALLOY",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = OrdnanceAmber,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = HudTextSecondary,
                                )
                            }
                        }

                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(CarbonBorder.copy(alpha = 0.75f)),
                        )

                        val leftPane: @Composable (Modifier) -> Unit = { paneModifier ->
                            Column(
                                modifier = paneModifier,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                // 5-Counter Stats Strip
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = CarbonElevated,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, CarbonBorder),
                                ) {
                                    if (expandedFontScale) {
                                        FlowRow(
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 10.dp, horizontal = 10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            DebriefMetric(
                                                label = stringResource(R.string.metric_final_score),
                                                value = fmt.format(hud.score),
                                                color = OrdnanceAmber,
                                            )
                                            DebriefMetric(
                                                label = stringResource(R.string.telemetry_wave),
                                                value = "${hud.wave}",
                                                color = AegisCyan,
                                            )
                                            DebriefMetric(
                                                label = stringResource(R.string.telemetry_kills),
                                                value = "${hud.kills}",
                                                color = HudTextPrimary,
                                            )
                                            DebriefMetric(
                                                label = stringResource(R.string.metric_bosses),
                                                value = "${hud.bossesDefeated}",
                                                color = WarheadOrange,
                                            )
                                            DebriefMetric(
                                                label = stringResource(R.string.metric_peak_combo),
                                                value = "x${hud.peakCombo}",
                                                color = PrototypeGold,
                                            )
                                        }
                                    } else if (isPortrait) {
                                        Column(
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 8.dp, horizontal = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                DebriefMetric(
                                                    label = stringResource(R.string.metric_final_score),
                                                    value = fmt.format(hud.score),
                                                    color = OrdnanceAmber,
                                                    modifier = Modifier.weight(1.3f),
                                                )
                                                DebriefMetricDivider()
                                                DebriefMetric(
                                                    label = stringResource(R.string.telemetry_wave),
                                                    value = "${hud.wave}",
                                                    color = AegisCyan,
                                                    modifier = Modifier.weight(0.85f),
                                                )
                                                DebriefMetricDivider()
                                                DebriefMetric(
                                                    label = stringResource(R.string.telemetry_kills),
                                                    value = "${hud.kills}",
                                                    color = HudTextPrimary,
                                                    modifier = Modifier.weight(0.85f),
                                                )
                                            }
                                            HorizontalDivider(color = CarbonBorder.copy(alpha = 0.6f))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                DebriefMetric(
                                                    label = stringResource(R.string.metric_bosses),
                                                    value = "${hud.bossesDefeated}",
                                                    color = WarheadOrange,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                DebriefMetricDivider()
                                                DebriefMetric(
                                                    label = stringResource(R.string.metric_peak_combo),
                                                    value = "x${hud.peakCombo}",
                                                    color = PrototypeGold,
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                        }
                                    } else {
                                        Row(
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 10.dp, horizontal = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            DebriefMetric(
                                                label = stringResource(R.string.metric_final_score),
                                                value = fmt.format(hud.score),
                                                color = OrdnanceAmber,
                                                modifier = Modifier.weight(1.25f),
                                            )
                                            DebriefMetricDivider()
                                            DebriefMetric(
                                                label = stringResource(R.string.telemetry_wave),
                                                value = "${hud.wave}",
                                                color = AegisCyan,
                                                modifier = Modifier.weight(0.85f),
                                            )
                                            DebriefMetricDivider()
                                            DebriefMetric(
                                                label = stringResource(R.string.telemetry_kills),
                                                value = "${hud.kills}",
                                                color = HudTextPrimary,
                                                modifier = Modifier.weight(0.9f),
                                            )
                                            DebriefMetricDivider()
                                            DebriefMetric(
                                                label = stringResource(R.string.metric_bosses),
                                                value = "${hud.bossesDefeated}",
                                                color = WarheadOrange,
                                                modifier = Modifier.weight(0.9f),
                                            )
                                            DebriefMetricDivider()
                                            DebriefMetric(
                                                label = stringResource(R.string.metric_peak_combo),
                                                value = "x${hud.peakCombo}",
                                                color = PrototypeGold,
                                                modifier = Modifier.weight(1.1f),
                                            )
                                        }
                                    }
                                }

                                // Defeat Cause & Tactical Tip Card
                                DefeatCauseCard(
                                    defeatSource = hud.defeatSource,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        val rightPane: @Composable (Modifier) -> Unit = { paneModifier ->
                            Column(
                                modifier = paneModifier,
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                // Installed Build Section
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = stringResource(R.string.installed_build_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HudTextMuted,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    if (installedUpgrades.isEmpty()) {
                                        Surface(
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .testTag("debrief_empty_upgrades"),
                                            color = CarbonElevated,
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, CarbonBorder),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.no_ordnance_modules_yet),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = HudTextSecondary,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            )
                                        }
                                    } else if (expandedFontScale) {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            installedUpgrades.forEach { (def, stacks) ->
                                                DebriefUpgradeChip(
                                                    definition = def,
                                                    stacks = stacks,
                                                    modifier = Modifier.fillMaxWidth(),
                                                )
                                            }
                                        }
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            installedUpgrades.chunked(2).forEach { pair ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    pair.forEach { (def, stacks) ->
                                                        DebriefUpgradeChip(
                                                            definition = def,
                                                            stacks = stacks,
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                    }
                                                    if (pair.size == 1) {
                                                        Spacer(modifier = Modifier.weight(1f))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Daily Ops Debrief Section (shown when Daily Ops progress/rewards occurred)
                                val hasDailyOpsDebrief =
                                    hud.newlyCompletedContractTitles.isNotEmpty() ||
                                        hud.streakAdvancedToDay != null ||
                                        hud.dailyOpBonusCredits > 0 ||
                                        hud.newlyUnlockedBadges.isNotEmpty()
                                if (hasDailyOpsDebrief) {
                                    Column(
                                        modifier = Modifier.testTag("debrief_daily_ops_section"),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = "DAILY OPS DEBRIEF",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PrototypeGold,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            color = OrdnanceAmber.copy(alpha = 0.10f),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, OrdnanceAmber.copy(alpha = 0.55f)),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                            ) {
                                                if (hud.dailyOpBonusCredits > 0) {
                                                    Text(
                                                        text = "DAILY OP COMPLETE • +${hud.dailyOpBonusCredits} CR AWARDED",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = SupplyEmerald,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
                                                hud.streakAdvancedToDay?.let { day ->
                                                    Text(
                                                        text = "LOGIN STREAK ADVANCED • DAY $day ACTIVE",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = PrototypeGold,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
                                                hud.newlyCompletedContractTitles.forEach { title ->
                                                    Text(
                                                        text = "CONTRACT READY: $title",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = AegisCyan,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
                                                hud.newlyUnlockedBadges.forEach { badge ->
                                                    Text(
                                                        text = "BADGE UNLOCKED: ${badge.title.uppercase(Locale.US)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = SupplyEmerald,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Skin Milestones Section
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = stringResource(R.string.skin_milestones_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HudTextMuted,
                                        fontWeight = FontWeight.Bold,
                                    )

                                    if (hud.newlyUnlockedSkins.isNotEmpty()) {
                                        Surface(
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .clickable(
                                                        role = Role.Button,
                                                        onClickLabel = stringResource(R.string.armory),
                                                        onClick = { onOpenArmory(hud.newlyUnlockedSkins.first()) },
                                                    ).testTag("gameover_unlock_armory_button"),
                                            color = SupplyEmerald.copy(alpha = 0.12f),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, SupplyEmerald.copy(alpha = 0.70f)),
                                        ) {
                                            Column(
                                                modifier =
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 11.dp, vertical = 5.dp),
                                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Text(
                                                        text =
                                                            if (hud.newlyUnlockedSkins.size == 1) {
                                                                stringResource(R.string.skin_unlocked_label)
                                                            } else {
                                                                stringResource(R.string.skins_unlocked_label)
                                                            },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = SupplyEmerald,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                    Box(
                                                        modifier =
                                                            Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(SupplyEmerald.copy(alpha = 0.18f))
                                                                .border(1.dp, SupplyEmerald.copy(alpha = 0.70f), RoundedCornerShape(6.dp))
                                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                                    ) {
                                                        Text(
                                                            text = stringResource(R.string.open_armory_action),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = SupplyEmerald,
                                                            fontWeight = FontWeight.Bold,
                                                        )
                                                    }
                                                }
                                                hud.newlyUnlockedSkins.forEach { skin ->
                                                    val isEquipped = profile.selectedSkinName == skin.name
                                                    Row(
                                                        modifier =
                                                            Modifier
                                                                .fillMaxWidth()
                                                                .statusLiveRegion(LiveRegionMode.Polite)
                                                                .testTag("debrief_unlocked_skin_${skin.name.lowercase()}"),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                    ) {
                                                        Text(
                                                            text = skin.displayName,
                                                            style = MaterialTheme.typography.titleMedium,
                                                            color = HudTextPrimary,
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        val equipLabel =
                                                            if (isEquipped) {
                                                                stringResource(R.string.equipped)
                                                            } else {
                                                                stringResource(R.string.equip_now)
                                                            }
                                                        ScalablePrimaryButton(
                                                            text = equipLabel,
                                                            onClick = { onEquipSkin(skin) },
                                                            enabled = !isEquipped,
                                                            modifier = Modifier.testTag("debrief_equip_skin_${skin.name.lowercase()}"),
                                                            shape = RoundedCornerShape(6.dp),
                                                            colors =
                                                                ButtonDefaults.buttonColors(
                                                                    containerColor = SupplyEmerald,
                                                                    contentColor = ObsidianBackdrop,
                                                                    disabledContainerColor = CarbonSurface,
                                                                    disabledContentColor = SupplyEmerald,
                                                                ),
                                                            textStyle = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    lockedSkins.forEach { skin ->
                                        val progress =
                                            skin.unlockProgressFraction(
                                                profile.highestWave,
                                                profile.totalBossesDefeated,
                                                profile.totalKills,
                                            )
                                        val progressLabel =
                                            skin.unlockProgressLabel(
                                                profile.highestWave,
                                                profile.totalBossesDefeated,
                                                profile.totalKills,
                                            )
                                        Surface(
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .testTag("debrief_locked_skin_${skin.name.lowercase()}"),
                                            color = CarbonElevated,
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, CarbonBorder),
                                        ) {
                                            Column(
                                                modifier =
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 11.dp, vertical = 5.dp),
                                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = skin.displayName,
                                                            style = MaterialTheme.typography.labelLarge,
                                                            color = HudTextPrimary,
                                                        )
                                                        Text(
                                                            text = skin.unlockRuleText,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = HudTextMuted,
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = progressLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = OrdnanceAmber,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
                                                Box(
                                                    modifier =
                                                        Modifier
                                                            .fillMaxWidth()
                                                            .height(5.dp)
                                                            .clip(RoundedCornerShape(3.dp))
                                                            .background(CarbonSurface),
                                                ) {
                                                    Box(
                                                        modifier =
                                                            Modifier
                                                                .fillMaxWidth(progress)
                                                                .height(5.dp)
                                                                .clip(RoundedCornerShape(3.dp))
                                                                .background(OrdnanceAmber),
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (hud.newlyUnlockedSkins.isEmpty() && lockedSkins.isEmpty()) {
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            color = CarbonElevated,
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, SupplyEmerald.copy(alpha = 0.45f)),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.all_skins_unlocked),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = SupplyEmerald,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Split-Pane Debrief Body (stacks vertically in portrait or at expanded font scales)
                        if (stackVertically) {
                            Column(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = if (isPortrait) 14.dp else 16.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                leftPane(Modifier.fillMaxWidth())
                                rightPane(Modifier.fillMaxWidth())
                            }
                        } else {
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                leftPane(Modifier.weight(1f))
                                rightPane(Modifier.weight(1f))
                            }
                        }
                    }

                    // Optional Rewarded Ad / SSV Status Feedback Strip
                    if (!rewardStatusMessage.isNullOrBlank()) {
                        val accent = if (isRewardError) SignalCrimson else SupplyEmerald
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .background(accent.copy(alpha = 0.14f))
                                    .padding(horizontal = 16.dp, vertical = 5.dp)
                                    .testTag("gameover_reward_status_banner"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = rewardStatusMessage,
                                style = MaterialTheme.typography.labelMedium,
                                color = HudTextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Bottom Action Footer
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(CarbonBorder.copy(alpha = 0.8f)),
                    )
                    val secondWindButton: (@Composable (Modifier) -> Unit)? =
                        if (hud.canUseSecondWindRevive && onSecondWindRevive != null) {
                            { btnModifier ->
                                ScalablePrimaryButton(
                                    text = if (removeAdsOwned) "REVIVE (AD-FREE)" else stringResource(R.string.gameover_second_wind),
                                    onClick = onSecondWindRevive,
                                    modifier = btnModifier.testTag("gameover_second_wind_button"),
                                    icon = Icons.Filled.PlayCircle,
                                    iconSize = 16.dp,
                                    shape = RoundedCornerShape(8.dp),
                                    colors =
                                        ButtonDefaults.buttonColors(
                                            containerColor = SupplyEmerald,
                                            contentColor = ObsidianBackdrop,
                                        ),
                                    textStyle = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                )
                            }
                        } else {
                            null
                        }
                    val doubleCoresButton: (@Composable (Modifier) -> Unit)? =
                        if (hud.debriefAtomCoresEarned > 0 && onDoubleDebriefCores != null) {
                            { btnModifier ->
                                ScalableOutlinedActionButton(
                                    text =
                                        if (debriefCoresDoubled) {
                                            stringResource(R.string.gameover_cores_doubled)
                                        } else {
                                            "${stringResource(R.string.gameover_double_cores)} (+${hud.debriefAtomCoresEarned})"
                                        },
                                    onClick = onDoubleDebriefCores,
                                    enabled = !debriefCoresDoubled,
                                    modifier = btnModifier.testTag("gameover_double_cores_button"),
                                    icon = Icons.Filled.Bolt,
                                    iconSize = 16.dp,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, if (debriefCoresDoubled) SupplyEmerald else PrototypeGold),
                                    colors =
                                        ButtonDefaults.outlinedButtonColors(
                                            contentColor = PrototypeGold,
                                            disabledContentColor = SupplyEmerald,
                                        ),
                                    textStyle = MaterialTheme.typography.labelLarge,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        } else {
                            null
                        }

                    if (isPortrait) {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .background(ObsidianBackdrop.copy(alpha = 0.65f))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            secondWindButton?.invoke(Modifier.fillMaxWidth())
                            doubleCoresButton?.invoke(Modifier.fillMaxWidth())
                            ScalablePrimaryButton(
                                text = stringResource(R.string.restart),
                                onClick = onRestart,
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .testTag("gameover_redeploy_button"),
                                icon = Icons.Filled.Refresh,
                                iconSize = 16.dp,
                                shape = RoundedCornerShape(8.dp),
                                colors =
                                    ButtonDefaults.buttonColors(
                                        containerColor = OrdnanceAmber,
                                        contentColor = ObsidianBackdrop,
                                    ),
                                textStyle = MaterialTheme.typography.labelLarge,
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            )
                            if (expandedFontScale) {
                                ScalableOutlinedActionButton(
                                    text = stringResource(R.string.armory),
                                    onClick = { onOpenArmory(hud.newlyUnlockedSkins.firstOrNull()) },
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .testTag("gameover_armory_button"),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, AegisCyan),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AegisCyan),
                                    textStyle = MaterialTheme.typography.labelLarge,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                )
                                ScalableOutlinedActionButton(
                                    text = stringResource(R.string.return_command),
                                    onClick = onReturnMenu,
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .testTag("gameover_menu_button"),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, CarbonBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HudTextSecondary),
                                    textStyle = MaterialTheme.typography.labelLarge,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    ScalableOutlinedActionButton(
                                        text = stringResource(R.string.armory),
                                        onClick = { onOpenArmory(hud.newlyUnlockedSkins.firstOrNull()) },
                                        modifier =
                                            Modifier
                                                .weight(1f)
                                                .testTag("gameover_armory_button"),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, AegisCyan),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AegisCyan),
                                        textStyle = MaterialTheme.typography.labelLarge,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    )
                                    ScalableOutlinedActionButton(
                                        text = stringResource(R.string.return_command),
                                        onClick = onReturnMenu,
                                        modifier =
                                            Modifier
                                                .weight(1f)
                                                .testTag("gameover_menu_button"),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, CarbonBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = HudTextSecondary),
                                        textStyle = MaterialTheme.typography.labelLarge,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    )
                                }
                            }
                        }
                    } else {
                        FlowRow(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .background(ObsidianBackdrop.copy(alpha = 0.65f))
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                secondWindButton?.invoke(Modifier)
                                doubleCoresButton?.invoke(Modifier)
                                ScalablePrimaryButton(
                                    text = stringResource(R.string.restart),
                                    onClick = onRestart,
                                    modifier = Modifier.testTag("gameover_redeploy_button"),
                                    icon = Icons.Filled.Refresh,
                                    iconSize = 16.dp,
                                    shape = RoundedCornerShape(8.dp),
                                    colors =
                                        ButtonDefaults.buttonColors(
                                            containerColor = OrdnanceAmber,
                                            contentColor = ObsidianBackdrop,
                                        ),
                                    textStyle = MaterialTheme.typography.labelLarge,
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                )
                                ScalableOutlinedActionButton(
                                    text = stringResource(R.string.armory),
                                    onClick = { onOpenArmory(hud.newlyUnlockedSkins.firstOrNull()) },
                                    modifier = Modifier.testTag("gameover_armory_button"),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, AegisCyan),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AegisCyan),
                                    textStyle = MaterialTheme.typography.labelLarge,
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                )
                            }
                            ScalableOutlinedActionButton(
                                text = stringResource(R.string.return_command),
                                onClick = onReturnMenu,
                                modifier = Modifier.testTag("gameover_menu_button"),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, CarbonBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = HudTextSecondary),
                                textStyle = MaterialTheme.typography.labelLarge,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DefeatCauseCard(
    defeatSource: DefeatSource?,
    modifier: Modifier = Modifier,
) {
    val sourceTitle =
        (defeatSource?.displayName ?: stringResource(R.string.default_defeat_source))
            .uppercase(Locale.getDefault())
    val tacticalTip =
        defeatSource?.tacticalTip
            ?: stringResource(R.string.default_tactical_tip)

    Surface(
        modifier = modifier.testTag("debrief_defeat_cause_card"),
        color = CarbonElevated,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, CarbonBorder),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
        ) {
            Box(
                modifier =
                    Modifier
                        .width(4.dp)
                        .fillMaxHeight()
                        .background(SignalCrimson),
            )
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.defeated_by_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = SignalCrimson,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(ObsidianBackdrop)
                                .border(1.dp, SignalCrimson.copy(alpha = 0.55f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        val archetype = defeatSource?.archetype
                        if (archetype != null) {
                            AsyncHeroArtImage(
                                resId = archetype.portraitRes,
                                contentDescription = stringResource(R.string.enemy_portrait_cd, archetype.label),
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.LocalFireDepartment,
                                contentDescription = sourceTitle,
                                tint = WarheadOrange,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = sourceTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = HudTextPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = tacticalTip,
                            style = MaterialTheme.typography.bodyMedium,
                            color = HudTextSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DebriefUpgradeChip(
    definition: UpgradeDefinition,
    stacks: Int,
    modifier: Modifier = Modifier,
) {
    val rarityColor = upgradeRarityColor(definition.rarity)
    Surface(
        modifier = modifier.testTag("debrief_upgrade_${definition.id.name.lowercase()}"),
        color = CarbonElevated,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, rarityColor.copy(alpha = 0.55f)),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = upgradeIcon(definition.id),
                    contentDescription = null,
                    tint = rarityColor,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = definition.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = HudTextPrimary,
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            ScalableHudBadge(
                text = "$stacks/${definition.maxStacks}",
                textColor = rarityColor,
                backgroundColor = rarityColor.copy(alpha = 0.16f),
                shape = RoundedCornerShape(4.dp),
                horizontalPadding = 6.dp,
                verticalPadding = 2.dp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun DebriefMetric(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = HudTextMuted,
            textAlign = TextAlign.Center,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = color,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DebriefMetricDivider() {
    Box(
        modifier =
            Modifier
                .width(1.dp)
                .height(28.dp)
                .background(CarbonBorder.copy(alpha = 0.7f)),
    )
}

private fun formatScoreMultiplier(multiplier: Float): String {
    val rounded = kotlin.math.round(multiplier * 100f) / 100f
    return if ((rounded * 10f) % 1f == 0f) {
        String.format(Locale.getDefault(), "%.1f", rounded)
    } else {
        String.format(Locale.getDefault(), "%.2f", rounded)
    }
}
