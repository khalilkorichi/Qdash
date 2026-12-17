package com.qdash.ui.designsystem.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.qdash.ui.designsystem.tokens.ShapeTokens
import com.qdash.ui.designsystem.tokens.SpacingTokens

private val ShimmerLightBase = Color(0xFFE5E7EB)
private val ShimmerDarkBase = Color(0xFF374151)
private val ShimmerLightColors = listOf(ShimmerLightBase, Color(0xFFF3F4F6), ShimmerLightBase)
private val ShimmerDarkColors = listOf(ShimmerDarkBase, Color(0xFF4B5563), ShimmerDarkBase)
private val ShimmerSpec = infiniteRepeatable<Float>(
    animation = tween(
        durationMillis = 1200,
        easing = FastOutSlowInEasing
    ),
    repeatMode = RepeatMode.Restart
)
private val SkeletonBarShape4 = RoundedCornerShape(4.dp)
private val SkeletonBarShape3 = RoundedCornerShape(3.dp)
private val DefaultShimmerShape = RoundedCornerShape(12.dp)

/**
 * Global Skeleton Loading State composable.
 * Renders a list of shimmer-animated card placeholders matching the app's design system.
 */
@Composable
fun AppLoadingState(
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    itemCount: Int = 4
) {
    val surfaceColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    val outlineColor = MaterialTheme.colorScheme.outline
    val cardBorder = remember(outlineColor) { BorderStroke(1.dp, outlineColor.copy(alpha = 0.15f)) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Md),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
    ) {
        repeat(itemCount) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp),
                shape = ShapeTokens.Md,
                color = surfaceColor,
                border = cardBorder
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .shimmerEffect(CircleShape)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .width(110.dp)
                                    .height(14.dp)
                                    .shimmerEffect(SkeletonBarShape4)
                            )
                            Box(
                                modifier = Modifier
                                    .width(65.dp)
                                    .height(10.dp)
                                    .shimmerEffect(SkeletonBarShape3)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .width(80.dp)
                            .height(16.dp)
                            .shimmerEffect(SkeletonBarShape4)
                    )
                }
            }
        }
    }
}

@Composable
fun AppSkeleton(
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = ShapeTokens.Md
) {
    Box(
        modifier = modifier
            .size(width = width, height = height)
            .shimmerEffect(shape)
    )
}

@Composable
fun Modifier.shimmerEffect(
    shape: Shape = DefaultShimmerShape
): Modifier {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isPowerSaveMode = remember(context) {
        val powerManager = context.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
        powerManager?.isPowerSaveMode ?: false
    }
    val isDark = com.qdash.ui.theme.LocalIsDarkTheme.current

    // Power-saving mode mitigation: halt animation cycles entirely
    if (isPowerSaveMode) {
        val staticColor = if (isDark) ShimmerDarkBase else ShimmerLightBase
        return this.background(color = staticColor, shape = shape)
    }

    val colors = if (isDark) ShimmerDarkColors else ShimmerLightColors
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val transition = rememberInfiniteTransition(label = "shimmer_transition")
    val translateAnimation = transition.animateFloat(
        initialValue = 0f,
        targetValue = 2000f,
        animationSpec = ShimmerSpec,
        label = "shimmer_offset"
    )

    // Defer animation read to draw phase and cache gradient brush (0 recompositions/allocs per frame)
    return this
        .clip(shape)
        .drawWithCache {
            val shimmerBrush = Brush.linearGradient(
                colors = colors,
                start = if (isRtl) Offset(1000f, 0f) else Offset.Zero,
                end = if (isRtl) Offset(0f, 1000f) else Offset(1000f, 1000f),
                tileMode = TileMode.Clamp
            )
            onDrawBehind {
                val offset = translateAnimation.value
                val dx = if (isRtl) 1000f - offset else offset - 1000f
                translate(left = dx) {
                    drawRect(
                        brush = shimmerBrush,
                        topLeft = Offset(-dx, 0f),
                        size = size
                    )
                }
            }
        }
}
