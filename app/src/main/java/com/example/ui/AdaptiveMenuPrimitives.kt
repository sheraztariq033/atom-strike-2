package com.example.ui

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.OrdnanceAmber

/**
 * Returns true when the current configuration is in portrait orientation.
 */
@Composable
internal fun isPortraitLayout(): Boolean = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT

/**
 * Shared modal sheet container that spans full width in portrait while preserving
 * docked or max-width sheet proportions in landscape.
 */
@Composable
internal fun AdaptiveModalSheet(
    borderColor: Color,
    isPortrait: Boolean = isPortraitLayout(),
    scrimColor: Color = Color.Transparent,
    contentAlignment: Alignment = Alignment.TopStart,
    outerPadding: Dp = 12.dp,
    contentPadding: Dp = 16.dp,
    landscapeWidthFraction: Float = 1f,
    landscapeMaxWidth: Dp = 680.dp,
    heightFraction: Float = 1f,
    surfaceColor: Color = CarbonSurface.copy(alpha = 0.96f),
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetModifier =
        if (isPortrait) {
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(heightFraction)
        } else {
            Modifier
                .fillMaxHeight(heightFraction)
                .fillMaxWidth(landscapeWidthFraction)
                .widthIn(max = landscapeMaxWidth)
        }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(scrimColor)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(outerPadding),
        contentAlignment = contentAlignment,
    ) {
        Surface(
            modifier = sheetModifier,
            color = surfaceColor,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, borderColor),
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content,
            )
        }
    }
}

/**
 * Shared overlay header with icon, title, optional subtitle, 48dp close button,
 * and optional accessory controls (e.g. tab pills) that stack below the title in portrait.
 */
@Composable
internal fun AdaptiveOverlayHeader(
    title: String,
    closeTag: String,
    onClose: () -> Unit,
    isPortrait: Boolean = isPortraitLayout(),
    subtitle: String? = null,
    titleColor: Color = HudTextPrimary,
    leadingIcon: ImageVector? = null,
    leadingIconTint: Color = HudTextPrimary,
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
) {
    val expandedFontScale = isExpandedFontScale()
    val stackTrailing = isPortrait || expandedFontScale

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = leadingIconTint,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    OverlayHeading(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = titleColor,
                        maxLines = if (expandedFontScale) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = HudTextSecondary,
                            maxLines = if (expandedFontScale) 3 else 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!stackTrailing && trailingContent != null) {
                    trailingContent()
                }
                IconButton(
                    onClick = onClose,
                    modifier =
                        Modifier
                            .size(MinTouchTargetDp)
                            .testTag(closeTag),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.close),
                        tint = HudTextPrimary,
                    )
                }
            }
        }

        if (stackTrailing && trailingContent != null) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                content = trailingContent,
            )
        }
    }
}

/**
 * Shared horizontally scrollable row for filter chips so narrow portrait screens never clip controls.
 */
@Composable
internal fun AdaptiveFilterChipRow(
    modifier: Modifier = Modifier,
    spacing: Dp = 8.dp,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * Shared tactical filter chip with consistent styling, 48dp minimum touch target, and optional testTag.
 */
@Composable
internal fun AdaptiveFilterChip(
    label: String,
    selected: Boolean,
    accentColor: Color = OrdnanceAmber,
    minHeight: Dp = MinTouchTargetDp,
    tag: String? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val chipModifier =
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) accentColor.copy(alpha = 0.22f) else CarbonElevated)
            .border(1.dp, if (selected) accentColor else CarbonBorder, RoundedCornerShape(8.dp))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .defaultMinSize(minWidth = MinTouchTargetDp, minHeight = minHeight)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .let { if (tag != null) it.testTag(tag) else it }

    Box(
        modifier = chipModifier,
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) HudTextPrimary else HudTextSecondary,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}
