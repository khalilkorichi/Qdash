package com.qdash.ui.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.qdash.ui.designsystem.tokens.ShapeTokens
import com.qdash.ui.designsystem.tokens.SpacingTokens

/**
 * Reusable 2-item Segmented Pill Toggle component matching Qdash Design Tokens.
 *
 * @param option1Label  Label for the first option (RTL: right side).
 * @param option2Label  Label for the second option (RTL: left side).
 * @param selectedIndex 0 for option1, 1 for option2.
 * @param onOptionSelected Callback when an option is tapped.
 * @param enabled       When false, the toggle is faded out and non-interactive.
 */
@Composable
fun SegmentedPillToggle(
    option1Label: String,
    option2Label: String,
    selectedIndex: Int,
    onOptionSelected: (Int) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    option1Icon: ImageVector? = null,
    option2Icon: ImageVector? = null
) {
    val containerBg = MaterialTheme.colorScheme.surfaceContainerHigh

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(ShapeTokens.Full)
            .background(containerBg)
            .border(1.dp, MaterialTheme.colorScheme.outline, ShapeTokens.Full)
            .padding(SpacingTokens.Xs)
            .alpha(if (enabled) 1.0f else 0.45f),
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
    ) {
        // Option 1 (RTL: Right side)
        PillItem(
            label = option1Label,
            icon = option1Icon,
            isSelected = selectedIndex == 0,
            onClick = { if (enabled) onOptionSelected(0) },
            modifier = Modifier.weight(1f)
        )

        // Option 2 (RTL: Left side)
        PillItem(
            label = option2Label,
            icon = option2Icon,
            isSelected = selectedIndex == 1,
            onClick = { if (enabled) onOptionSelected(1) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun PillItem(
    label: String,
    icon: ImageVector?,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val targetBg = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
    val targetTextColor = if (isSelected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    val animatedBgState = animateColorAsState(
        targetValue = targetBg,
        animationSpec = PillColorSpec,
        label = "pillBg"
    )
    val animatedTextColor by animateColorAsState(
        targetValue = targetTextColor,
        animationSpec = PillColorSpec,
        label = "pillText"
    )
    val labelMedium = MaterialTheme.typography.labelMedium
    val labelStyle = remember(isSelected, labelMedium) {
        labelMedium.copy(
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
        )
    }

    Box(
        modifier = modifier
            .clip(ShapeTokens.Full)
            .drawBehind {
                val color = animatedBgState.value
                if (color.alpha > 0f) drawRect(color)
            }
            .clickable(onClick = onClick)
            .padding(vertical = SpacingTokens.Sm),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = animatedTextColor,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = labelStyle,
                color = animatedTextColor,
                maxLines = 1
            )
        }
    }
}

private const val DurationMs = 200
private val PillColorSpec = tween<Color>(DurationMs)
