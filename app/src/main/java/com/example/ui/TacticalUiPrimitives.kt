package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonGlass
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.OrdnanceAmber
import java.text.NumberFormat
import java.util.Locale

@Composable
internal fun rememberIntegerFormatter(): NumberFormat {
    val locale = Locale.getDefault()
    return remember(locale) {
        NumberFormat.getIntegerInstance(locale)
    }
}

@Composable
internal fun TacticalPillTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = OrdnanceAmber,
    height: Dp = 36.dp,
    horizontalPadding: Dp = 12.dp,
    verticalPadding: Dp = 8.dp,
    testTag: String? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    TacticalTabChip(
        label = label,
        selected = selected,
        accent = accent,
        onClick = onClick,
        modifier = modifier.then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        minHeight = height,
        horizontalPadding = horizontalPadding,
        verticalPadding = verticalPadding,
        maxLines = maxLines,
    )
}

@Composable
internal fun TacticalProgressBar(
    progress: Float,
    fillColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    cornerRadius: Dp = 3.dp,
    trackColor: Color = CarbonSurface,
    border: BorderStroke? = null,
    overlayContent: @Composable BoxScope.() -> Unit = {},
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier =
            modifier
                .height(height)
                .clip(shape)
                .background(trackColor)
                .then(if (border != null) Modifier.border(border, shape) else Modifier),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .height(height)
                    .background(fillColor),
        )
        overlayContent()
    }
}

@Composable
internal fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    borderColor: Color = CarbonBorder,
    stateDescription: String? = null,
    focusRequester: FocusRequester? = null,
) {
    Surface(
        modifier = modifier,
        color = CarbonGlass,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, borderColor),
    ) {
        IconButton(
            onClick = onClick,
            modifier =
                Modifier
                    .size(48.dp)
                    .then(
                        if (focusRequester != null) {
                            Modifier.focusRequester(focusRequester)
                        } else {
                            Modifier
                        },
                    ).testTag(testTag)
                    .then(
                        if (stateDescription != null) {
                            Modifier.semantics {
                                this.stateDescription = stateDescription
                            }
                        } else {
                            Modifier
                        },
                    ),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
            )
        }
    }
}
