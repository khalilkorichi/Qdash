package com.qdash.presentation.ai.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.launch

private val DockedBubbleShape = RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp)
private val PulseTweenSpec = tween<Float>(durationMillis = 1600, easing = FastOutSlowInEasing)

/**
 * QDash-styled floating AI launcher button matching the app's sleek Notion monochrome identity.
 * Single tap toggles the mini chat; long press docks cleanly to the screen edge.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FloatingAiBubble(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isDocked: Boolean = false,
    onToggleDock: (() -> Unit)? = null
) {
    val isDark = LocalIsDarkTheme.current
    val orbBg = if (isDark) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primary
    val orbIconTint = if (isDark) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimary
    val orbBorder = if (isDark) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.22f)
    }

    if (isDocked) {
        Box(
            modifier = modifier
                .width(34.dp)
                .height(48.dp)
                .shadow(elevation = 6.dp, shape = DockedBubbleShape)
                .clip(DockedBubbleShape)
                .background(orbBg)
                .border(
                    BorderStroke(1.dp, orbBorder),
                    DockedBubbleShape
                )
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { onToggleDock?.invoke() }
                )
                .semantics {
                    contentDescription = "إظهار المساعد الذكي"
                    role = Role.Button
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = orbIconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        return
    }

    val scale = remember { Animatable(1.0f) }
    val alpha = remember { Animatable(0.28f) }

    LaunchedEffect(Unit) {
        launch {
            scale.animateTo(1.45f, PulseTweenSpec)
        }
        launch {
            alpha.animateTo(0f, PulseTweenSpec)
        }
    }

    val pulseColor = if (isDark) MaterialTheme.colorScheme.primary else ColorTokens.Primary
    val bubbleRipple = remember(orbIconTint) { ripple(bounded = true, color = orbIconTint) }
    val orbBorderStroke = remember(orbBorder) { BorderStroke(1.25.dp, orbBorder) }

    Box(
        modifier = modifier.size(60.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .graphicsLayer {
                    val a = alpha.value
                    this.alpha = if (a > 0.01f) a else 0f
                    if (a > 0.01f) {
                        val s = scale.value
                        scaleX = s
                        scaleY = s
                    }
                }
                .border(
                    width = 1.5.dp,
                    color = pulseColor,
                    shape = CircleShape
                )
        )

        Box(
            modifier = Modifier
                .size(54.dp)
                .shadow(elevation = if (isDark) 12.dp else 8.dp, shape = CircleShape)
                .clip(CircleShape)
                .background(orbBg)
                .border(orbBorderStroke, CircleShape)
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = bubbleRipple,
                    onClick = onClick,
                    onLongClick = { onToggleDock?.invoke() }
                )
                .semantics {
                    contentDescription = "مساعد قداشّ الذكي"
                    role = Role.Button
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = orbIconTint,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}
