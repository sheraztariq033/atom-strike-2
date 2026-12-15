package com.example.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BattleMap
import com.example.data.EnemyArchetype
import com.example.game.TerrainHeightfield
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
import com.example.ui.theme.WarheadOrange
import java.util.Locale

// =========================================================================
// 1. CITIES & COMBAT ZONES (4 REAL-WORLD 3D CITIES + 4 WILDS — LIVE PREVIEW)
// =========================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MapsOverlay(
    selectedMap: BattleMap,
    activeSeed: Long = TerrainHeightfield.DEFAULT_SEED,
    autoRandomize: Boolean = true,
    onSelectMap: (BattleMap) -> Unit,
    onRerollDistrict: () -> Unit = {},
    onToggleAutoRandomize: (Boolean) -> Unit = {},
    onDeployNow: () -> Unit,
    onClose: () -> Unit,
) {
    // 0 = ALL (8), 1 = CITIES (4), 2 = WILDS (4)
    var filterTab by remember { mutableStateOf(0) }
    val expandedFontScale = isExpandedFontScale()
    val cityCount = remember { BattleMap.entries.count { it.isCity } }
    val wildCount = remember { BattleMap.entries.count { !it.isCity } }
    val visibleMaps =
        remember(filterTab) {
            when (filterTab) {
                1 -> BattleMap.entries.filter { it.isCity }
                2 -> BattleMap.entries.filter { !it.isCity }
                else -> BattleMap.entries
            }
        }
    val selectedAccent = Color(selectedMap.accentHex.toInt())
    val formattedSeed =
        remember(selectedMap, activeSeed) {
            TerrainHeightfield.formatDistrictSeed(selectedMap, activeSeed)
        }

    val isPortrait = isPortraitLayout()

    TacticalModalDialog(
        paneTitle = stringResource(R.string.modal_pane_maps),
        onDismissRequest = onClose,
        style = TacticalModalStyle.SIDE_DRAWER,
        dismissOnBackPress = true,
        dismissOnClickOutside = true,
        testTag = "maps_modal",
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (!isPortrait) {
                // Subtle live 3D preview badge anchored in top-right corner of the unobstructed 3D viewport
                Row(
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(14.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(CarbonSurface.copy(alpha = 0.78f))
                            .border(1.dp, CarbonBorder.copy(alpha = 0.75f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(selectedAccent),
                    )
                    Text(
                        text = "LIVE 3D PREVIEW · ${selectedMap.sectorCode}",
                        style = MaterialTheme.typography.labelSmall,
                        color = HudTextPrimary,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }

            AdaptiveModalSheet(
                borderColor = selectedAccent.copy(alpha = 0.65f),
                isPortrait = isPortrait,
                outerPadding = if (isPortrait) 12.dp else 8.dp,
                contentPadding = if (isPortrait) 12.dp else 10.dp,
                landscapeWidthFraction = 0.56f,
                landscapeMaxWidth = 465.dp,
                surfaceColor = CarbonSurface.copy(alpha = 0.94f),
            ) {
                AdaptiveOverlayHeader(
                    title = stringResource(R.string.maps_title),
                    subtitle =
                        if (isPortrait) {
                            stringResource(R.string.maps_subtitle_portrait_format, cityCount, wildCount)
                        } else {
                            stringResource(R.string.maps_subtitle_format, cityCount, wildCount)
                        },
                    leadingIcon = if (selectedMap.isCity) Icons.Filled.LocationCity else Icons.Filled.Public,
                    leadingIconTint = selectedAccent,
                    closeTag = "maps_close_button",
                    onClose = onClose,
                    isPortrait = isPortrait,
                )

                // Category filter tabs: keep pinned at 1.0x, scroll inside LazyColumn at expanded font scale
                // so the bottom Deploy CTA is never compressed on landscape viewports.
                if (!expandedFontScale) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TacticalTabPill(
                            label = stringResource(R.string.maps_filter_all_format, BattleMap.entries.size),
                            selected = filterTab == 0,
                            accentColor = OrdnanceAmber,
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .testTag("maps_filter_all"),
                            onClick = { filterTab = 0 },
                        )
                        TacticalTabPill(
                            label = stringResource(R.string.maps_filter_cities_format, cityCount),
                            selected = filterTab == 1,
                            accentColor = AegisCyan,
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .testTag("maps_filter_cities"),
                            onClick = { filterTab = 1 },
                        )
                        TacticalTabPill(
                            label = stringResource(R.string.maps_filter_wilds_format, wildCount),
                            selected = filterTab == 2,
                            accentColor = SupplyEmerald,
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .testTag("maps_filter_wilds"),
                            onClick = { filterTab = 2 },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                LazyColumn(
                    modifier =
                        Modifier
                            .weight(1f)
                            .selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    if (expandedFontScale) {
                        item(key = "maps_filter_tabs_expanded") {
                            FlowRow(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .selectableGroup(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                TacticalTabPill(
                                    label = stringResource(R.string.maps_filter_all_format, BattleMap.entries.size),
                                    selected = filterTab == 0,
                                    accentColor = OrdnanceAmber,
                                    modifier = Modifier.testTag("maps_filter_all"),
                                    onClick = { filterTab = 0 },
                                )
                                TacticalTabPill(
                                    label = stringResource(R.string.maps_filter_cities_format, cityCount),
                                    selected = filterTab == 1,
                                    accentColor = AegisCyan,
                                    modifier = Modifier.testTag("maps_filter_cities"),
                                    onClick = { filterTab = 1 },
                                )
                                TacticalTabPill(
                                    label = stringResource(R.string.maps_filter_wilds_format, wildCount),
                                    selected = filterTab == 2,
                                    accentColor = SupplyEmerald,
                                    modifier = Modifier.testTag("maps_filter_wilds"),
                                    onClick = { filterTab = 2 },
                                )
                            }
                        }
                    }
                    items(visibleMaps, key = { it.name }) { map ->
                        val active = map == selectedMap
                        val accent = Color(map.accentHex.toInt())
                        TacticalSelectableItem(
                            selected = active,
                            onClick = { onSelectMap(map) },
                            role = Role.RadioButton,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .testTag("map_card_${map.name.lowercase()}"),
                            containerColor = if (active) CarbonElevated else CarbonGlass,
                            shape = RoundedCornerShape(12.dp),
                            border =
                                BorderStroke(
                                    width = if (active) 2.dp else 1.dp,
                                    color = if (active) accent else CarbonBorder,
                                ),
                        ) {
                            Column {
                                Box(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .height(IntrinsicSize.Min)
                                            .heightIn(min = 58.dp),
                                ) {
                                    AsyncHeroArtImage(
                                        resId = map.bannerRes,
                                        contentDescription = stringResource(R.string.map_preview_cd, map.displayName),
                                        modifier = Modifier.matchParentSize(),
                                        maxDimensionPx = 640,
                                    )
                                    Box(
                                        modifier =
                                            Modifier
                                                .matchParentSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        0.0f to ObsidianBackdrop.copy(alpha = 0.20f),
                                                        0.55f to ObsidianBackdrop.copy(alpha = 0.56f),
                                                        1.0f to CarbonSurface.copy(alpha = 0.96f),
                                                    ),
                                                ),
                                    )
                                    Column(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 58.dp)
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            ScalableHudBadge(
                                                text =
                                                    stringResource(
                                                        if (map.isCity) R.string.zone_badge_city else R.string.zone_badge_wild,
                                                    ),
                                                textColor = if (map.isCity) ObsidianBackdrop else accent,
                                                backgroundColor =
                                                    if (map.isCity) {
                                                        accent.copy(
                                                            alpha = 0.9f,
                                                        )
                                                    } else {
                                                        ObsidianBackdrop.copy(alpha = 0.82f)
                                                    },
                                                borderColor = accent.copy(alpha = 0.8f),
                                                shape = RoundedCornerShape(5.dp),
                                                horizontalPadding = 6.dp,
                                                verticalPadding = 2.dp,
                                                fontWeight = FontWeight.ExtraBold,
                                            )
                                            ScalableHudBadge(
                                                text = map.landmarkLabel,
                                                textColor = if (map.isCity) HudTextPrimary else accent,
                                                backgroundColor = ObsidianBackdrop.copy(alpha = 0.80f),
                                                borderColor = CarbonBorder.copy(alpha = 0.85f),
                                                modifier = Modifier.testTag("map_landmark_${map.name.lowercase()}"),
                                                shape = RoundedCornerShape(5.dp),
                                                horizontalPadding = 6.dp,
                                                verticalPadding = 2.dp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            if (active) {
                                                ScalableHudBadge(
                                                    text = stringResource(R.string.selected_badge),
                                                    textColor = ObsidianBackdrop,
                                                    backgroundColor = accent,
                                                    shape = RoundedCornerShape(6.dp),
                                                    horizontalPadding = 7.dp,
                                                    verticalPadding = 3.dp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    leadingIcon = Icons.Filled.CheckCircle,
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = map.displayName.uppercase(Locale.getDefault()),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = HudTextPrimary,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = map.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = HudTextSecondary,
                                        maxLines = if (expandedFontScale) Int.MAX_VALUE else 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    TacticalBadge(
                                        text = map.tacticalBonusLabel,
                                        accent = accent,
                                        modifier = Modifier.fillMaxWidth(),
                                        fillAlpha = 0.14f,
                                        borderAlpha = 0.45f,
                                        cornerRadius = 6.dp,
                                        horizontalPadding = 8.dp,
                                        verticalPadding = 4.dp,
                                        maxLines = if (expandedFontScale) Int.MAX_VALUE else 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    if (selectedMap.isCity && expandedFontScale) {
                        item(key = "maps_district_seed_expanded") {
                            DistrictSeedControlStrip(
                                formattedSeed = formattedSeed,
                                selectedAccent = selectedAccent,
                                autoRandomize = autoRandomize,
                                onRerollDistrict = onRerollDistrict,
                                onToggleAutoRandomize = onToggleAutoRandomize,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Pinned District Seed & Auto-Randomize Control Strip for real-world cities at standard font scale;
                // at expanded font scale, it scrolls inside the LazyColumn above so filter chips and Deploy CTA stay unobstructed.
                if (selectedMap.isCity && !expandedFontScale) {
                    DistrictSeedControlStrip(
                        formattedSeed = formattedSeed,
                        selectedAccent = selectedAccent,
                        autoRandomize = autoRandomize,
                        onRerollDistrict = onRerollDistrict,
                        onToggleAutoRandomize = onToggleAutoRandomize,
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                }

                ScalablePrimaryButton(
                    text =
                        stringResource(
                            R.string.deploy_to_format,
                            selectedMap.shortName.uppercase(Locale.getDefault()),
                        ),
                    onClick = onDeployNow,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .testTag("maps_deploy_button"),
                    icon = Icons.Filled.PlayArrow,
                    iconSize = 20.dp,
                    shape = RoundedCornerShape(10.dp),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = selectedAccent,
                            contentColor = ObsidianBackdrop,
                        ),
                    textStyle = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DistrictSeedControlStrip(
    formattedSeed: String,
    selectedAccent: Color,
    autoRandomize: Boolean,
    onRerollDistrict: () -> Unit,
    onToggleAutoRandomize: (Boolean) -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(CarbonElevated.copy(alpha = 0.90f))
                .border(1.dp, CarbonBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "DISTRICT SEED",
                    style = MaterialTheme.typography.labelSmall,
                    color = HudTextSecondary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
                Box(
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(ObsidianBackdrop.copy(alpha = 0.90f))
                            .border(1.dp, CarbonBorder, RoundedCornerShape(5.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                            .testTag("maps_seed_code"),
                ) {
                    Text(
                        text = formattedSeed,
                        style = MaterialTheme.typography.labelSmall,
                        color = selectedAccent,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            Row(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(selectedAccent.copy(alpha = 0.16f))
                        .border(1.dp, selectedAccent.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                        .clickable(onClick = onRerollDistrict)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                        .testTag("maps_reroll_district_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    tint = selectedAccent,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "Reroll District",
                    style = MaterialTheme.typography.labelSmall,
                    color = selectedAccent,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Auto-Randomize Each Run",
                style = MaterialTheme.typography.labelSmall,
                color = HudTextSecondary,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = autoRandomize,
                onCheckedChange = onToggleAutoRandomize,
                modifier =
                    Modifier
                        .scale(0.75f)
                        .height(24.dp)
                        .testTag("maps_auto_randomize_toggle"),
                colors =
                    SwitchDefaults.colors(
                        checkedThumbColor = selectedAccent,
                        checkedTrackColor = selectedAccent.copy(alpha = 0.30f),
                        checkedBorderColor = selectedAccent,
                        uncheckedThumbColor = HudTextMuted,
                        uncheckedTrackColor = ObsidianBackdrop,
                        uncheckedBorderColor = CarbonBorder,
                    ),
            )
        }
    }
}

// =========================================================================
// 2. TACTICAL FIELD CODEX (5 ENEMY DOSSIERS + 4 ARSENAL BLUEPRINTS)
// =========================================================================
private data class ArsenalIntelEntry(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val badgeRes: Int,
    val accent: Color,
    @DrawableRes val imageRes: Int,
    @StringRes val summaryRes: Int,
    @StringRes val statsLineRes: Int,
)

private val arsenalIntelEntries =
    listOf(
        ArsenalIntelEntry(
            id = "warheads",
            titleRes = R.string.arsenal_warheads_title,
            badgeRes = R.string.arsenal_warheads_badge,
            accent = OrdnanceAmber,
            imageRes = R.drawable.img_wpn_warheads_1796907689640,
            summaryRes = R.string.arsenal_warheads_summary,
            statsLineRes = R.string.arsenal_warheads_stats,
        ),
        ArsenalIntelEntry(
            id = "emp",
            titleRes = R.string.arsenal_emp_title,
            badgeRes = R.string.arsenal_emp_badge,
            accent = AegisCyan,
            imageRes = R.drawable.img_wpn_emp_1796907724945,
            summaryRes = R.string.arsenal_emp_summary,
            statsLineRes = R.string.arsenal_emp_stats,
        ),
        ArsenalIntelEntry(
            id = "orbital",
            titleRes = R.string.arsenal_orbital_title,
            badgeRes = R.string.arsenal_orbital_badge,
            accent = SupplyEmerald,
            imageRes = R.drawable.img_wpn_orbital_1796907724952,
            summaryRes = R.string.arsenal_orbital_summary,
            statsLineRes = R.string.arsenal_orbital_stats,
        ),
        ArsenalIntelEntry(
            id = "nuke",
            titleRes = R.string.arsenal_nuke_title,
            badgeRes = R.string.arsenal_nuke_badge,
            accent = WarheadOrange,
            imageRes = R.drawable.img_wpn_nuke_1796907730011,
            summaryRes = R.string.arsenal_nuke_summary,
            statsLineRes = R.string.arsenal_nuke_stats,
        ),
    )

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CodexOverlay(
    onClose: () -> Unit,
    onReplayTraining: () -> Unit = {},
) {
    var activeTab by remember { mutableStateOf(0) } // 0 = Hostiles, 1 = Arsenal
    val isPortrait = isPortraitLayout()

    TacticalModalDialog(
        paneTitle = stringResource(R.string.modal_pane_codex),
        onDismissRequest = onClose,
        style = TacticalModalStyle.CENTERED,
        dismissOnBackPress = true,
        dismissOnClickOutside = true,
        scrimColor = ObsidianBackdrop.copy(alpha = 0.80f),
        testTag = "codex_modal",
    ) {
        AdaptiveModalSheet(
            modifier = Modifier.consumeModalBackdropPointers(),
            borderColor = AegisCyan.copy(alpha = 0.6f),
            isPortrait = isPortrait,
            scrimColor = Color.Transparent,
            contentAlignment = Alignment.Center,
            outerPadding = 16.dp,
            contentPadding = 16.dp,
            landscapeWidthFraction = 1f,
            landscapeMaxWidth = 780.dp,
            heightFraction = 0.94f,
            surfaceColor = CarbonSurface.copy(alpha = 0.97f),
        ) {
            AdaptiveOverlayHeader(
                title = stringResource(R.string.codex_title),
                leadingIcon = Icons.Filled.MenuBook,
                leadingIconTint = AegisCyan,
                closeTag = "codex_close_button",
                onClose = onClose,
                isPortrait = isPortrait,
                trailingContent = {
                    Row(
                        modifier = Modifier.selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TacticalTabPill(
                            label = stringResource(R.string.codex_tab_hostiles_format, EnemyArchetype.entries.size),
                            selected = activeTab == 0,
                            accentColor = SignalCrimson,
                            modifier = Modifier.testTag("codex_tab_hostiles"),
                            onClick = { activeTab = 0 },
                        )
                        TacticalTabPill(
                            label = stringResource(R.string.codex_tab_arsenal_format, arsenalIntelEntries.size),
                            selected = activeTab == 1,
                            accentColor = OrdnanceAmber,
                            modifier = Modifier.testTag("codex_tab_arsenal"),
                            onClick = { activeTab = 1 },
                        )
                    }
                },
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (activeTab == 0) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(EnemyArchetype.entries, key = { it.name }) { unit ->
                        val accent =
                            when {
                                unit.isBoss -> SignalCrimson
                                unit.isAerial -> AegisCyan
                                else -> OrdnanceAmber
                            }
                        val badge =
                            stringResource(
                                when {
                                    unit.isBoss -> R.string.unit_role_boss
                                    unit.isAerial -> R.string.unit_role_aerial
                                    else -> R.string.unit_role_ground
                                },
                            )
                        CodexDossierCard(
                            title = unit.label,
                            badge = badge,
                            accent = accent,
                            imageRes = unit.portraitRes,
                            imageContentDescription = stringResource(R.string.codex_unit_portrait_cd, unit.label),
                            body = unit.tacticalTip,
                            borderAlpha = 0.55f,
                            badgeAlpha = 0.2f,
                            isPortrait = isPortrait,
                        ) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                IntelStatChip(stringResource(R.string.stat_hp), "${unit.baseHp.toInt()}", SignalCrimson)
                                IntelStatChip(stringResource(R.string.stat_spd), "${unit.speed}", AegisCyan)
                                IntelStatChip(stringResource(R.string.stat_dmg), "${unit.damagePerHit.toInt()}", WarheadOrange)
                                IntelStatChip(stringResource(R.string.stat_bounty), "+${unit.scoreValue}", PrototypeGold)
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(arsenalIntelEntries, key = { it.id }) { entry ->
                        val entryTitle = stringResource(entry.titleRes)
                        CodexDossierCard(
                            title = entryTitle,
                            badge = stringResource(entry.badgeRes),
                            accent = entry.accent,
                            imageRes = entry.imageRes,
                            imageContentDescription = stringResource(R.string.codex_arsenal_art_cd, entryTitle),
                            body = stringResource(entry.summaryRes),
                            borderAlpha = 0.6f,
                            badgeAlpha = 0.18f,
                            isPortrait = isPortrait,
                        ) {
                            Text(
                                text = stringResource(entry.statsLineRes),
                                style = MaterialTheme.typography.labelSmall,
                                color = entry.accent,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onReplayTraining,
                    modifier =
                        Modifier
                            .heightIn(min = 48.dp)
                            .testTag("codex_replay_training_button"),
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
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CodexDossierCard(
    title: String,
    badge: String,
    accent: Color,
    @DrawableRes imageRes: Int,
    imageContentDescription: String,
    body: String,
    borderAlpha: Float,
    badgeAlpha: Float,
    isPortrait: Boolean,
    footer: @Composable () -> Unit,
) {
    Surface(
        color = CarbonElevated.copy(alpha = 0.92f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = borderAlpha)),
    ) {
        val details: @Composable (Modifier) -> Unit = { colModifier ->
            Column(
                modifier = colModifier,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = title.uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.titleMedium,
                        color = HudTextPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                    TacticalBadge(
                        text = badge,
                        accent = accent,
                        fillAlpha = badgeAlpha,
                        borderAlpha = 0.55f,
                    )
                }
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = HudTextSecondary,
                )
                footer()
            }
        }

        if (isPortrait) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AsyncHeroArtImage(
                    resId = imageRes,
                    contentDescription = imageContentDescription,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(8.dp)),
                    maxDimensionPx = 480,
                )
                details(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncHeroArtImage(
                    resId = imageRes,
                    contentDescription = imageContentDescription,
                    modifier =
                        Modifier
                            .width(146.dp)
                            .height(106.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(8.dp)),
                    maxDimensionPx = 480,
                )
                details(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun IntelStatChip(
    label: String,
    value: String,
    color: Color,
) {
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(CarbonSurface)
                .padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = HudTextMuted)
        Text(text = value, style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.Bold)
    }
}
