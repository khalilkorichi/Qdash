package com.qdash.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import com.qdash.ui.designsystem.tokens.ColorTokens

// Legacy definitions linked cleanly to ColorTokens for single source of truth compliance
val Primary = ColorTokens.Primary
val PrimaryDark = ColorTokens.PrimaryDark
val PrimaryLight = ColorTokens.PrimaryLight

val IncomeGreen: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalSemanticColors.current.income

val ExpenseRed: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalSemanticColors.current.expense

val SavingsAmber = ColorTokens.Warning
val TransferBlue = ColorTokens.Info

// Dark Theme Surfaces
val BackgroundDark = ColorTokens.BackgroundDark
val SurfaceDark = ColorTokens.SurfaceDark
val CardDark = ColorTokens.CardDark
val ElevatedSurfaceDark = ColorTokens.ElevatedSurfaceDark
val TextMutedDark = ColorTokens.TextMutedDark
val DividerDark = ColorTokens.DividerDark

// Light Theme Surfaces
val BackgroundLight = ColorTokens.BackgroundLight
val SurfaceLight = ColorTokens.SurfaceLight
val CardLight = ColorTokens.CardLight
val TextGray = ColorTokens.TextGray
