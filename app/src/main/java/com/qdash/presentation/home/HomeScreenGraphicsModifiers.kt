package com.qdash.presentation.home

import android.os.Build
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Applies a hardware-accelerated blur effect on API 31+ (Android 12+).
 * No-op on API 24–30 where software blur causes severe frame drops.
 */
fun Modifier.conditionalBlur(radius: Dp): Modifier {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && radius > 0.dp) {
        this.blur(radius)
    } else {
        this
    }
}

/**
 * Draw-phase deferred variant reading [radiusState] inside [graphicsLayer] so animating
 * blur never recomposes the entire screen tree.
 */
fun Modifier.conditionalBlur(radiusState: State<Dp>): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return this
    return this.graphicsLayer {
        val r = radiusState.value.toPx()
        renderEffect = if (r > 0f) BlurEffect(r, r) else null
    }
}
