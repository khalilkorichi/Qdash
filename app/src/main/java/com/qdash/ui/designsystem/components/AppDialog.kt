package com.qdash.ui.designsystem.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.designsystem.tokens.ShapeTokens
import com.qdash.ui.theme.LocalAppearanceConfig
import com.qdash.ui.theme.LocalIsDarkTheme
import com.qdash.ui.theme.scaleShape

private val DialogAlphaSpec = tween<Float>(durationMillis = 150, easing = LinearOutSlowInEasing)
private val DialogTranslateSpec = tween<Float>(durationMillis = 150, easing = FastOutSlowInEasing)

@Composable
fun AppDialog(
    onDismissRequest: () -> Unit,
    title: String,
    text: String,
    confirmButtonText: String,
    onConfirm: () -> Unit,
    dismissButtonText: String? = null,
    onDismiss: (() -> Unit)? = null,
    isDestructive: Boolean = false,
    icon: (@Composable () -> Unit)? = null
) {
    Dialog(onDismissRequest = onDismissRequest) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            val transitionState = remember { MutableTransitionState(false).apply { targetState = true } }
            val transition = rememberTransition(transitionState, label = "dialog_entrance")
            
            val alphaState = transition.animateFloat(
                transitionSpec = { DialogAlphaSpec },
                label = "dialog_alpha"
            ) { state ->
                if (state) 1f else 0f
            }
            
            val translateYState = transition.animateFloat(
                transitionSpec = { DialogTranslateSpec },
                label = "dialog_translateY"
            ) { state ->
                if (state) 0f else 20f
            }

            val cornerStyle = LocalAppearanceConfig.current.cornerStyle
            val dialogShape = remember(cornerStyle) { cornerStyle.scaleShape(ShapeTokens.Xl) }
            val outlineColor = MaterialTheme.colorScheme.outline
            val dialogBorder = remember(outlineColor) { BorderStroke(width = 1.dp, color = outlineColor) }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .graphicsLayer {
                        alpha = alphaState.value
                        translationY = translateYState.value
                    },
                shape = dialogShape,
                colors = CardDefaults.cardColors(
                    containerColor = if (LocalIsDarkTheme.current) {
                        MaterialTheme.colorScheme.surfaceVariant
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ),
                border = dialogBorder
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.Start // In RTL, Start = Right
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (icon != null) {
                            Box(contentAlignment = Alignment.Center) {
                                icon()
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp
                            ),
                            color = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Start,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            lineHeight = 22.sp,
                            fontSize = 14.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (dismissButtonText != null) {
                            AppButton(
                                onClick = {
                                    onDismiss?.invoke()
                                    onDismissRequest()
                                },
                                modifier = Modifier.weight(1f),
                                variant = ButtonVariant.LIGHT,
                                intent = ButtonIntent.PRIMARY
                            ) {
                                Text(dismissButtonText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }

                        AppButton(
                            onClick = {
                                onConfirm()
                                onDismissRequest()
                            },
                            modifier = Modifier.weight(1.5f),
                            variant = ButtonVariant.SOLID,
                            intent = if (isDestructive) ButtonIntent.DANGER else ButtonIntent.PRIMARY
                        ) {
                            Text(confirmButtonText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Slot-based Notion-sleek dialog matching [AppDialog]'s exact visual language, RTL layout,
 * border, and smooth entrance animation — designed to replace raw Material AlertDialogs.
 */
@Composable
fun AppCustomDialog(
    onDismissRequest: () -> Unit,
    title: String,
    subtitle: String? = null,
    isDestructive: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
    confirmButtonText: String? = null,
    onConfirm: (() -> Unit)? = null,
    confirmEnabled: Boolean = true,
    dismissButtonText: String? = "إلغاء",
    onDismiss: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismissRequest) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            val transitionState = remember { MutableTransitionState(false).apply { targetState = true } }
            val transition = rememberTransition(transitionState, label = "custom_dialog_entrance")

            val alphaState = transition.animateFloat(
                transitionSpec = { DialogAlphaSpec },
                label = "custom_dialog_alpha"
            ) { state -> if (state) 1f else 0f }

            val translateYState = transition.animateFloat(
                transitionSpec = { DialogTranslateSpec },
                label = "custom_dialog_translateY"
            ) { state -> if (state) 0f else 20f }

            val cornerStyle = LocalAppearanceConfig.current.cornerStyle
            val dialogShape = remember(cornerStyle) { cornerStyle.scaleShape(ShapeTokens.Xl) }
            val outlineColor = MaterialTheme.colorScheme.outline
            val dialogBorder = remember(outlineColor) { BorderStroke(1.dp, outlineColor) }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
                    .graphicsLayer {
                        alpha = alphaState.value
                        translationY = translateYState.value
                    },
                shape = dialogShape,
                colors = CardDefaults.cardColors(
                    containerColor = if (LocalIsDarkTheme.current) {
                        MaterialTheme.colorScheme.surfaceVariant
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ),
                border = dialogBorder
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (icon != null) {
                            Box(contentAlignment = Alignment.Center) { icon() }
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp
                                ),
                                color = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Start
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Start
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    content()

                    if (confirmButtonText != null || dismissButtonText != null) {
                        Spacer(modifier = Modifier.height(20.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (dismissButtonText != null) {
                                AppButton(
                                    onClick = {
                                        onDismiss?.invoke()
                                        onDismissRequest()
                                    },
                                    modifier = Modifier.weight(1f),
                                    variant = ButtonVariant.LIGHT,
                                    intent = ButtonIntent.PRIMARY
                                ) {
                                    Text(dismissButtonText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                            if (confirmButtonText != null && onConfirm != null) {
                                AppButton(
                                    onClick = onConfirm,
                                    enabled = confirmEnabled,
                                    modifier = Modifier.weight(1.4f),
                                    variant = ButtonVariant.SOLID,
                                    intent = if (isDestructive) ButtonIntent.DANGER else ButtonIntent.PRIMARY
                                ) {
                                    Text(confirmButtonText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
