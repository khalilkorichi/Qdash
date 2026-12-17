package com.qdash.ui.designsystem.tokens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

object MotionTokens {
    // Animation Durations (ms)
    val DurationShort = 120
    val DurationMedium = 250
    val DurationLong = 400

    private val cachedTweenShort = tween<Any>(durationMillis = DurationShort)
    private val cachedTweenMedium = tween<Any>(durationMillis = DurationMedium)
    private val cachedTweenLong = tween<Any>(durationMillis = DurationLong)
    private val cachedSpringFluid = spring<Any>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessLow
    )
    private val cachedSpringResponsive = spring<Any>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )
    private val cachedSpringBouncy = spring<Any>(
        dampingRatio = 0.65f,
        stiffness = Spring.StiffnessMedium
    )

    // Tween Specs (cached singletons to avoid per-recomposition allocations)
    @Suppress("UNCHECKED_CAST")
    fun <T> tweenShort(): TweenSpec<T> = cachedTweenShort as TweenSpec<T>

    @Suppress("UNCHECKED_CAST")
    fun <T> tweenMedium(): TweenSpec<T> = cachedTweenMedium as TweenSpec<T>

    @Suppress("UNCHECKED_CAST")
    fun <T> tweenLong(): TweenSpec<T> = cachedTweenLong as TweenSpec<T>

    // Spring Specs for physics-based fluid motions (elastic spring feeling like HeroUI)
    @Suppress("UNCHECKED_CAST")
    fun <T> springFluid(): SpringSpec<T> = cachedSpringFluid as SpringSpec<T>

    @Suppress("UNCHECKED_CAST")
    fun <T> springResponsive(): SpringSpec<T> = cachedSpringResponsive as SpringSpec<T>

    @Suppress("UNCHECKED_CAST")
    fun <T> springBouncy(): SpringSpec<T> = cachedSpringBouncy as SpringSpec<T>
}
