package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.ObsidianBackdrop

/**
 * Shared accessible minimum touch-target dimension (48dp) used across all interactive controls.
 */
internal val MinTouchTargetDp: Dp = 48.dp

/**
 * Threshold above which compact horizontal control rows adapt into stacked or wrapping layouts
 * so 200% Android system font scaling stays legible without crowding or clipping.
 */
internal const val EXPANDED_FONT_SCALE_THRESHOLD: Float = 1.35f

@Composable
internal fun isExpandedFontScale(): Boolean = LocalDensity.current.fontScale >= EXPANDED_FONT_SCALE_THRESHOLD

/**
 * Minimum-bound filled action button that expands cleanly with scaled `sp` typography
 * while maintaining at least a 48dp touch target height.
 */
@Composable
internal fun ScalablePrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    iconSize: Dp = 20.dp,
    shape: Shape = RoundedCornerShape(10.dp),
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    textStyle: TextStyle = MaterialTheme.typography.labelLarge,
    fontWeight: FontWeight = FontWeight.Bold,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = MinTouchTargetDp),
        shape = shape,
        colors = colors,
        contentPadding = contentPadding,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(iconSize),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = textStyle,
            fontWeight = fontWeight,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Minimum-bound outlined action button that expands cleanly with scaled `sp` typography
 * while maintaining at least a 48dp touch target height.
 */
@Composable
internal fun ScalableOutlinedActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    iconSize: Dp = 18.dp,
    shape: Shape = RoundedCornerShape(10.dp),
    border: BorderStroke? = BorderStroke(1.dp, CarbonBorder),
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    textStyle: TextStyle = MaterialTheme.typography.labelMedium,
    fontWeight: FontWeight = FontWeight.Bold,
    textColor: Color = Color.Unspecified,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = MinTouchTargetDp),
        shape = shape,
        border = border,
        colors = colors,
        contentPadding = contentPadding,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(iconSize),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = textStyle,
            color = textColor,
            fontWeight = fontWeight,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Minimum-bound filter chip / tab pill that grows vertically and horizontally with scaled text
 * and preserves at least a 48dp touch height.
 */
@Composable
internal fun ScalableFilterChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
    horizontalPadding: Dp = 12.dp,
    verticalPadding: Dp = 8.dp,
) {
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(if (selected) accentColor.copy(alpha = 0.22f) else CarbonElevated)
                .border(1.dp, if (selected) accentColor else CarbonBorder, shape)
                .selectable(selected = selected, role = Role.Tab, onClick = onClick)
                .defaultMinSize(minWidth = MinTouchTargetDp, minHeight = MinTouchTargetDp)
                .padding(horizontal = horizontalPadding, vertical = verticalPadding),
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

/**
 * Minimum-bound HUD / status badge that sizes to its scaled text content without clipping.
 */
@Composable
internal fun ScalableHudBadge(
    text: String,
    textColor: Color,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    shape: Shape = RoundedCornerShape(6.dp),
    horizontalPadding: Dp = 7.dp,
    verticalPadding: Dp = 3.dp,
    fontWeight: FontWeight = FontWeight.Bold,
    leadingIcon: ImageVector? = null,
    iconSize: Dp = 13.dp,
) {
    Row(
        modifier =
            modifier
                .clip(shape)
                .background(backgroundColor)
                .then(
                    if (borderColor != null) Modifier.border(1.dp, borderColor, shape) else Modifier,
                ).padding(horizontal = horizontalPadding, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(iconSize),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            fontWeight = fontWeight,
        )
    }
}

/**
 * Shared vertically scrollable modal container inside safe drawing insets.
 * Centers modal content when it fits within the viewport and enables smooth vertical scrolling
 * when scaled typography or compact landscape heights exceed the screen height.
 */
@Composable
internal fun ScalableScrollableModal(
    modifier: Modifier = Modifier,
    scrimAlpha: Float = 0.80f,
    maxWidth: Dp = 880.dp,
    horizontalPadding: Dp = 16.dp,
    verticalPadding: Dp = 10.dp,
    contentAlignment: Alignment.Horizontal = Alignment.CenterHorizontally,
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxSize()
                .background(ObsidianBackdrop.copy(alpha = scrimAlpha))
                .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val viewportMinHeight = (maxHeight - verticalPadding * 2).coerceAtLeast(0.dp)
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = horizontalPadding, vertical = verticalPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier =
                    Modifier
                        .widthIn(max = maxWidth)
                        .fillMaxWidth()
                        .heightIn(min = viewportMinHeight),
                horizontalAlignment = contentAlignment,
                verticalArrangement = Arrangement.Center,
                content = content,
            )
        }
    }
}
