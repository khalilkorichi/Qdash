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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FloatingAiBubble(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isDocked: Boolean = false,
    onToggleDock: (() -> Unit)? = null
) {
    // One-time startup scale and alpha animatables
    val scale = remember { Animatable(1.0f) }
    val alpha = remember { Animatable(0.7f) }

    LaunchedEffect(Unit) {
        launch {
            scale.animateTo(
                targetValue = 1.7f,
                animationSpec = tween(durationMillis = 2200, easing = FastOutSlowInEasing)
            )
        }
        launch {
            alpha.animateTo(
                targetValue = 0.0f,
                animationSpec = tween(durationMillis = 2200, easing = FastOutSlowInEasing)
            )
        }
    }

    val appearance = com.qdash.ui.theme.LocalAppearanceConfig.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val aiGradient = remember(appearance, primaryColor, secondaryColor) {
        Brush.linearGradient(
            colors = com.qdash.ui.theme.deriveAiGradient(appearance, primaryColor, secondaryColor)
        )
    }

    if (isDocked) {
        // Compact edge-docked tab (long-press FAB to dock; tap to restore)
        Box(
            modifier = modifier
                .width(34.dp)
                .height(48.dp)
                .shadow(elevation = 6.dp, shape = RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp))
                .clip(RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp))
                .background(aiGradient)
                .border(
                    BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                    RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp)
                )
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { onToggleDock?.invoke() }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = "إظهار المساعد الذكي",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
        return
    }

    // Single-tap AI FAB Sphere; long-press docks compactly to screen edge
    Box(
        modifier = modifier
            .size(72.dp)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = { onToggleDock?.invoke() }
            ),
        contentAlignment = Alignment.Center
    ) {
        // One-time pulsing glowing ring behind the FAB
        Box(
            modifier = Modifier
                .fillMaxSize()
                .scale(scale.value)
                .background(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = alpha.value),
                    shape = CircleShape
                )
        )

        // Main AI FAB (Glossy Premium sphere styling)
        Box(
            modifier = Modifier
                .size(56.dp)
                .shadow(elevation = 10.dp, shape = CircleShape)
                .clip(CircleShape)
                .border(
                    BorderStroke(1.5.dp, Color.White.copy(alpha = 0.35f)),
                    CircleShape
                )
                .background(brush = aiGradient),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = "الذكاء الاصطناعي (اضغط مطولاً للتصغير)",
                tint = Color.White,
                modifier = Modifier.size(25.dp)
            )
        }
    }
}
