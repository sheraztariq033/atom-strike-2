package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.ObsidianBackdrop
import com.example.ui.theme.OrdnanceAmber
import java.util.Locale

/**
 * Standardized accessible toggle button with a 48dp minimum touch target, distinct ON/OFF icons,
 * visible state badge, and TalkBack switch semantics with localized stateDescription.
 */
@Composable
fun TacticalToggleButton(
    label: String,
    accessibilityLabel: String,
    checked: Boolean,
    checkedIcon: ImageVector,
    uncheckedIcon: ImageVector,
    activeColor: Color = OrdnanceAmber,
    modifier: Modifier = Modifier,
    onToggle: () -> Unit,
) {
    val stateText = stringResource(if (checked) R.string.state_on else R.string.state_off)
    val badgeText =
        stringResource(
            R.string.toggle_pill_format,
            label,
            stateText.uppercase(Locale.getDefault()),
        )
    val containerColor = if (checked) activeColor else CarbonElevated.copy(alpha = 0.92f)
    val contentColor = if (checked) ObsidianBackdrop else HudTextSecondary
    val borderColor = if (checked) activeColor else CarbonBorder
    val shape = RoundedCornerShape(10.dp)

    Row(
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .widthIn(min = 48.dp)
                .clip(shape)
                .background(containerColor)
                .border(1.dp, borderColor, shape)
                .toggleable(
                    value = checked,
                    role = Role.Switch,
                    onValueChange = { onToggle() },
                ).semantics {
                    contentDescription = accessibilityLabel
                    stateDescription = stateText
                }.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = if (checked) checkedIcon else uncheckedIcon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = badgeText,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Standardized accessible tab pill with a 48dp minimum touch target, non-color selected checkmark
 * indicator, and Role.Tab selection semantics. Place inside a Modifier.selectableGroup() container.
 */
@Composable
fun TacticalTabPill(
    label: String,
    selected: Boolean,
    accentColor: Color = OrdnanceAmber,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    val containerColor = if (selected) accentColor else CarbonElevated.copy(alpha = 0.85f)
    val contentColor = if (selected) ObsidianBackdrop else HudTextSecondary
    val borderColor = if (selected) accentColor else CarbonBorder

    Row(
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .widthIn(min = 48.dp)
                .clip(shape)
                .background(containerColor)
                .border(1.dp, borderColor, shape)
                .selectable(
                    selected = selected,
                    role = Role.Tab,
                    onClick = onClick,
                ).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
