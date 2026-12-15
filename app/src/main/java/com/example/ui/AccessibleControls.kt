package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonGlass
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.HudTextMuted
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary

/**
 * Shared accessible Compose primitives for Atom Strike overlays.
 * Exposes explicit roles, toggle/selection states, progress ranges, click labels,
 * and heading semantics following WCAG 2.2 SC 4.1.2 and SC 1.3.1 while preserving
 * the compact tactical visual design.
 */

@Composable
fun TacticalToggleIconButton(
    checked: Boolean,
    onCheckedChange: () -> Unit,
    label: String,
    icon: ImageVector,
    iconTint: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    borderColor: Color = CarbonBorder,
) {
    val stateText = stringResource(if (checked) R.string.a11y_state_on else R.string.a11y_state_off)
    val shape = RoundedCornerShape(10.dp)
    Surface(
        modifier = modifier,
        color = CarbonGlass,
        shape = shape,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Box(
            modifier =
                Modifier
                    .size(48.dp)
                    .clip(shape)
                    .semantics(mergeDescendants = true) {
                        contentDescription = label
                        stateDescription = stateText
                    }.toggleable(
                        value = checked,
                        role = Role.Switch,
                        onValueChange = { onCheckedChange() },
                    ).testTag(testTag),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
            )
        }
    }
}

@Composable
fun TacticalSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    colors: SwitchColors = SwitchDefaults.colors(),
    testTag: String? = null,
) {
    val stateText = stringResource(if (checked) R.string.a11y_state_on else R.string.a11y_state_off)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {
                    stateDescription = stateText
                }.toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = { onCheckedChange() },
                ).then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (subtitle != null) {
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = HudTextPrimary,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = HudTextMuted,
                )
            }
        } else {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = HudTextPrimary,
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = colors,
        )
    }
}

@Composable
fun TacticalSelectableItem(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    role: Role = Role.RadioButton,
    containerColor: Color = CarbonSurface,
    border: BorderStroke? = null,
    shape: Shape = RoundedCornerShape(10.dp),
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    Surface(
        modifier =
            modifier
                .clip(shape)
                .selectable(
                    selected = selected,
                    role = role,
                    onClick = onClick,
                ),
        color = containerColor,
        shape = shape,
        border = border,
    ) {
        Box(
            contentAlignment = contentAlignment,
            content = content,
        )
    }
}

@Composable
fun TacticalTabChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    minHeight: Dp = MinTouchTargetDp,
    horizontalPadding: Dp = 12.dp,
    verticalPadding: Dp = 8.dp,
    maxLines: Int = Int.MAX_VALUE,
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(if (selected) accent.copy(alpha = 0.22f) else CarbonElevated)
                .border(1.dp, if (selected) accent else CarbonBorder, shape)
                .selectable(
                    selected = selected,
                    role = Role.Tab,
                    onClick = onClick,
                ).defaultMinSize(minWidth = MinTouchTargetDp, minHeight = minHeight)
                .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) HudTextPrimary else HudTextSecondary,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = maxLines,
        )
    }
}

@Composable
fun TacticalActionCard(
    onClick: () -> Unit,
    onClickLabel: String,
    modifier: Modifier = Modifier,
    containerColor: Color = CarbonSurface,
    shape: Shape = RoundedCornerShape(12.dp),
    border: BorderStroke? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier =
            modifier
                .clip(shape)
                .semantics(mergeDescendants = true) {}
                .clickable(
                    role = Role.Button,
                    onClickLabel = onClickLabel,
                    onClick = onClick,
                ),
        color = containerColor,
        shape = shape,
        border = border,
        content = content,
    )
}

@Composable
fun TacticalProgressMeter(
    current: Float,
    max: Float,
    barColor: Color,
    modifier: Modifier = Modifier,
    label: String? = null,
    stateText: String? = null,
    barHeight: Dp = 6.dp,
    cornerRadius: Dp = 3.dp,
    trackColor: Color = CarbonSurface,
    border: BorderStroke? = null,
    headerSpacing: Dp = 2.dp,
    header: (@Composable () -> Unit)? = null,
) {
    val safeMax = max.coerceAtLeast(1f)
    val clampedCurrent = current.coerceIn(0f, safeMax)
    val fraction = (clampedCurrent / safeMax).coerceIn(0f, 1f)
    val barShape = RoundedCornerShape(cornerRadius)
    val borderModifier = if (border != null) Modifier.border(border, barShape) else Modifier

    val semanticModifier =
        Modifier.semantics(mergeDescendants = true) {
            progressBarRangeInfo = ProgressBarRangeInfo(clampedCurrent, 0f..safeMax)
            if (label != null) {
                contentDescription = label
            }
            if (stateText != null) {
                stateDescription = stateText
            }
        }

    if (header != null) {
        Column(modifier = modifier.then(semanticModifier)) {
            header()
            Spacer(modifier = Modifier.height(headerSpacing))
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                        .clip(barShape)
                        .background(trackColor)
                        .then(borderModifier),
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth(fraction)
                            .height(barHeight)
                            .background(barColor),
                )
            }
        }
    } else {
        Box(
            modifier =
                modifier
                    .then(semanticModifier)
                    .height(barHeight)
                    .clip(barShape)
                    .background(trackColor)
                    .then(borderModifier),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(fraction)
                        .height(barHeight)
                        .background(barColor),
            )
        }
    }
}

@Composable
fun OverlayHeading(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.headlineMedium,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    Text(
        text = text,
        style = style,
        color = color,
        fontWeight = fontWeight,
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = overflow,
        modifier = modifier.semantics { heading() },
    )
}
