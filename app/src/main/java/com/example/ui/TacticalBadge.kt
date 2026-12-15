package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.HudTextPrimary

internal const val TACTICAL_BADGE_MIN_FILL_ALPHA = 0.14f
internal const val TACTICAL_BADGE_MAX_FILL_ALPHA = 0.22f
internal val TacticalBadgeTextColor: Color = HudTextPrimary

/**
 * Shared high-contrast tinted badge that preserves brand accent fills (14%-22%) and borders
 * while rendering label text in [HudTextPrimary] for WCAG 2.2 AA readability.
 */
@Composable
fun TacticalBadge(
    text: String,
    accent: Color,
    modifier: Modifier = Modifier,
    fillAlpha: Float = 0.18f,
    borderAlpha: Float = 0.55f,
    cornerRadius: Dp = 5.dp,
    horizontalPadding: Dp = 6.dp,
    verticalPadding: Dp = 2.dp,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val clampedFillAlpha =
        fillAlpha.coerceIn(
            TACTICAL_BADGE_MIN_FILL_ALPHA,
            TACTICAL_BADGE_MAX_FILL_ALPHA,
        )
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(accent.copy(alpha = clampedFillAlpha))
                .border(1.dp, accent.copy(alpha = borderAlpha), shape)
                .padding(horizontal = horizontalPadding, vertical = verticalPadding),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = TacticalBadgeTextColor,
            fontWeight = FontWeight.Bold,
            maxLines = maxLines,
            overflow = overflow,
        )
    }
}
