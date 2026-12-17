package com.qdash.presentation.notifications

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.FilterListOff
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.AppNotification
import com.qdash.domain.model.NotificationType
import com.qdash.ui.designsystem.components.shimmerEffect
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.designsystem.tokens.MotionTokens
import com.qdash.ui.designsystem.tokens.ShapeTokens
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwipeableNotificationItem(
    notification: AppNotification,
    staggerIndex: Int,
    onMarkAsRead: (AppNotification) -> Unit,
    onDelete: (AppNotification) -> Unit,
    onActionClick: (AppNotification, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val shouldStagger = staggerIndex in 0..7
    val enterProgress = remember(notification.id) {
        Animatable(if (shouldStagger) 0f else 1f)
    }
    LaunchedEffect(notification.id) {
        if (shouldStagger && enterProgress.value < 1f) {
            delay((staggerIndex * 32L).coerceAtMost(192L))
            enterProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 300,
                    easing = EntranceEasing
                )
            )
        }
    }

    val currentOnDelete by rememberUpdatedState(onDelete)
    val currentOnMarkAsRead by rememberUpdatedState(onMarkAsRead)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (!notification.isRead) {
                        currentOnMarkAsRead(notification)
                    }
                    false // Snap back after marking read
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    currentOnDelete(notification)
                    true
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    LaunchedEffect(notification.id) {
        if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
            dismissState.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = !notification.isRead,
        enableDismissFromEndToStart = true,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .graphicsLayer {
                alpha = enterProgress.value
                translationY = (1f - enterProgress.value) * 26f
            },
        backgroundContent = {
            val direction = dismissState.dismissDirection
            if (direction != SwipeToDismissBoxValue.Settled) {
                val isMarkRead = direction == SwipeToDismissBoxValue.StartToEnd
                val accentColor = if (isMarkRead) ColorTokens.Success else MaterialTheme.colorScheme.error
                val alignment = if (isMarkRead) Alignment.CenterStart else Alignment.CenterEnd
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(ShapeTokens.Xl)
                        .background(accentColor.copy(alpha = 0.14f))
                        .border(1.dp, accentColor.copy(alpha = 0.30f), ShapeTokens.Xl)
                        .padding(horizontal = 20.dp),
                    contentAlignment = alignment
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isMarkRead) Icons.Default.DoneAll else Icons.Default.DeleteOutline,
                            contentDescription = if (isMarkRead) "تحديد كمقروء" else "حذف",
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (isMarkRead) "مقروء" else "حذف",
                            color = accentColor,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        },
        content = {
            NotificationItemCard(
                notification = notification,
                onMarkAsRead = onMarkAsRead,
                onDelete = onDelete,
                onActionClick = onActionClick
            )
        }
    )
}

@Composable
internal fun NotificationItemCard(
    notification: AppNotification,
    onMarkAsRead: (AppNotification) -> Unit,
    onDelete: (AppNotification) -> Unit,
    onActionClick: (AppNotification, String) -> Unit
) {
    val effectiveType = remember(notification) { notification.effectiveType() }
    val actionSpec = remember(notification) { resolveNotificationAction(notification) }
    val visual = notificationVisual(effectiveType)
    val categoryLabel = remember(effectiveType) { notificationCategoryLabel(effectiveType) }
    val isDark = com.qdash.ui.theme.LocalIsDarkTheme.current
    val errorColor = MaterialTheme.colorScheme.error
    val successColor = if (isDark) ColorTokens.SuccessDark else Color(0xFF16A34A)

    val baseSurface = if (isDark) ColorTokens.CardDark else ColorTokens.SurfaceLight
    val defaultBorder = if (isDark) ColorTokens.BorderDark else ColorTokens.BorderLight

    // Composite unread tint onto opaque base surface so SwipeToDismissBox background never bleeds through
    val targetBg = if (!notification.isRead) {
        visual.color.copy(alpha = if (isDark) 0.11f else 0.045f).compositeOver(baseSurface)
    } else {
        baseSurface
    }
    val targetBorder = if (!notification.isRead) {
        visual.color.copy(alpha = if (isDark) 0.36f else 0.24f)
    } else {
        defaultBorder
    }

    val animatedBg by animateColorAsState(
        targetValue = targetBg,
        animationSpec = MotionTokens.tweenMedium(),
        label = "notif_card_bg"
    )
    val animatedBorder by animateColorAsState(
        targetValue = targetBorder,
        animationSpec = MotionTokens.tweenMedium(),
        label = "notif_card_border"
    )

    val cardInteractionSource = remember { MutableInteractionSource() }
    val isCardPressed by cardInteractionSource.collectIsPressedAsState()
    val cardScaleState = animateFloatAsState(
        targetValue = if (isCardPressed) 0.985f else 1f,
        animationSpec = MotionTokens.springResponsive(),
        label = "notif_card_scale"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val s = cardScaleState.value
                scaleX = s
                scaleY = s
            }
            .clip(ShapeTokens.Xl)
            .clickable(
                interactionSource = cardInteractionSource,
                indication = NotifCardBoundedRipple,
                onClick = { onActionClick(notification, actionSpec.route) }
            )
            .testTag("notification_item_${notification.id}"),
        shape = ShapeTokens.Xl,
        color = animatedBg,
        border = BorderStroke(1.dp, animatedBorder),
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            // ── Header: Leading Icon Circle + Category Badge / Time / Title + Unread Dot ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(visual.color.copy(alpha = if (isDark) 0.16f else 0.10f), CircleShape)
                        .border(1.dp, visual.color.copy(alpha = 0.22f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = visual.icon,
                        contentDescription = null,
                        tint = visual.color,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(ShapeTokens.Full)
                                .background(visual.color.copy(alpha = if (isDark) 0.18f else 0.10f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = categoryLabel,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = visual.color,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = "•",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        )
                        Text(
                            text = timeAgo(notification.timestamp),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            maxLines = 1
                        )
                    }

                    Text(
                        text = notification.title,
                        fontWeight = if (!notification.isRead) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 14.5.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                AnimatedVisibility(
                    visible = !notification.isRead,
                    enter = fadeIn(MotionTokens.tweenShort()) + scaleIn(initialScale = 0.6f),
                    exit = fadeOut(MotionTokens.tweenShort()) + scaleOut(targetScale = 0.6f)
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .size(16.dp)
                            .background(visual.color.copy(alpha = 0.18f), CircleShape)
                            .testTag("unread_dot_${notification.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(visual.color, CircleShape)
                        )
                    }
                }
            }

            // ── Body Message ──────────────────────────────────────────────────────────────────
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = notification.message,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            // ── Action Footer Bar ─────────────────────────────────────────────────────────────
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(
                thickness = 0.8.dp,
                color = if (isDark) ColorTokens.BorderDark.copy(alpha = 0.85f) else ColorTokens.BorderLight
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NotificationPrimaryActionButton(
                    actionSpec = actionSpec,
                    accentColor = visual.color,
                    isDark = isDark,
                    onClick = { onActionClick(notification, actionSpec.route) },
                    modifier = Modifier.testTag("notification_action_${notification.id}")
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnimatedVisibility(
                        visible = !notification.isRead,
                        enter = fadeIn(MotionTokens.tweenShort()) +
                            scaleIn(initialScale = 0.8f) +
                            expandHorizontally(expandFrom = Alignment.CenterHorizontally),
                        exit = fadeOut(MotionTokens.tweenShort()) +
                            scaleOut(targetScale = 0.8f) +
                            shrinkHorizontally(shrinkTowards = Alignment.CenterHorizontally)
                    ) {
                        NotificationCircleIconButton(
                            icon = Icons.Default.Done,
                            contentDescription = "تعليم كمقروء",
                            tint = successColor,
                            containerColor = successColor.copy(alpha = if (isDark) 0.14f else 0.10f),
                            borderColor = successColor.copy(alpha = if (isDark) 0.30f else 0.24f),
                            onClick = { onMarkAsRead(notification) },
                            size = 34.dp,
                            iconSize = 17.dp,
                            modifier = Modifier.testTag("mark_read_${notification.id}")
                        )
                    }

                    NotificationCircleIconButton(
                        icon = Icons.Default.DeleteOutline,
                        contentDescription = "حذف الإشعار",
                        tint = errorColor,
                        containerColor = errorColor.copy(alpha = if (isDark) 0.13f else 0.08f),
                        borderColor = errorColor.copy(alpha = if (isDark) 0.28f else 0.20f),
                        onClick = { onDelete(notification) },
                        size = 34.dp,
                        iconSize = 17.dp,
                        modifier = Modifier.testTag("delete_notification_${notification.id}")
                    )
                }
            }
        }
    }
}

private val NotifCardBoundedRipple = ripple(bounded = true)

@Composable
private fun NotificationPrimaryActionButton(
    actionSpec: NotificationActionSpec,
    accentColor: Color,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = MotionTokens.springResponsive(),
        label = "action_pill_scale"
    )

    val containerColor = if (actionSpec.isHighlighted) {
        accentColor
    } else {
        accentColor.copy(alpha = if (isDark) 0.16f else 0.10f)
    }
    val contentColor = if (actionSpec.isHighlighted) {
        if (isDark) ColorTokens.BackgroundDark else Color.White
    } else {
        accentColor
    }
    val borderColor = if (actionSpec.isHighlighted) {
        accentColor
    } else {
        accentColor.copy(alpha = if (isDark) 0.32f else 0.24f)
    }

    Row(
        modifier = modifier
            .graphicsLayer {
                val s = scaleState.value
                scaleX = s
                scaleY = s
            }
            .heightIn(min = 34.dp)
            .clip(ShapeTokens.Full)
            .background(containerColor)
            .border(1.dp, borderColor, ShapeTokens.Full)
            .clickable(
                interactionSource = interactionSource,
                indication = NotifCardBoundedRipple,
                onClick = onClick
            )
            .padding(horizontal = 13.dp, vertical = 7.dp)
            .semantics { role = Role.Button },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = actionSpec.icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = actionSpec.label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

