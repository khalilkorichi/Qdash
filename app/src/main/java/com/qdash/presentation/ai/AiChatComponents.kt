package com.qdash.presentation.ai

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MicNone
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.ui.designsystem.components.AppCircleIconButton
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.designsystem.tokens.MotionTokens
import com.qdash.ui.designsystem.tokens.ShapeTokens
import com.qdash.ui.theme.LocalIsDarkTheme

private val TypingBubbleShape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp)
private val EmptyRingGlowSpec = infiniteRepeatable<Float>(
    animation = tween(1600, easing = FastOutSlowInEasing),
    repeatMode = RepeatMode.Reverse
)
private val ExpandedInputShape = RoundedCornerShape(22.dp)
private val CollapsedInputShape = RoundedCornerShape(26.dp)
private val PlatformNoFontPadding = PlatformTextStyle(includeFontPadding = false)
private val DefaultImeKeyboardOptions = KeyboardOptions(imeAction = ImeAction.Default)
private val SendImeKeyboardOptions = KeyboardOptions(imeAction = ImeAction.Send)

@Composable
fun TypingIndicator(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(MotionTokens.DurationMedium)) + slideInVertically { it / 2 },
        exit = fadeOut(tween(MotionTokens.DurationMedium)) + shrinkVertically(),
        modifier = modifier
    ) {
        val dotsTransition = rememberInfiniteTransition(label = "typing_dots")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = TypingBubbleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "يفكر...",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    repeat(3) { index ->
                        TypingDot(transition = dotsTransition, delayMillis = index * 150)
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            BotAvatar(size = AiChatConstants.BOT_ICON_SIZE.dp)
        }
    }
}

@Composable
fun QuickActionChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = ShapeTokens.Full,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Start,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        )
    }
}

@Composable
fun QuickActionsRow(
    onQuickActionClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp)
    ) {
        items(AiChatConstants.QUICK_ACTIONS, key = { it }) { action ->
            QuickActionChip(text = action, onClick = { onQuickActionClick(action) })
        }
    }
}

@Composable
fun AiChatEmptyState(
    onQuickActionClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    proactiveInsights: List<String> = emptyList(),
    onStartVoiceAssistant: (() -> Unit)? = null
) {
    val infiniteTransition = rememberInfiniteTransition(label = "empty_state_glow")
    val ringAlphaState = infiniteTransition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.22f,
        animationSpec = EmptyRingGlowSpec,
        label = "empty_state_alpha"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .graphicsLayer { alpha = ringAlphaState.value }
                    .border(
                        width = 1.5.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape
                    )
            )
            BotAvatar(size = 72.dp)
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "مرحباً! أنا مساعد قداشّ",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "اسألني عن رصيدك ومصاريفك، سجّل معاملاتك، أو تحدّث معي صوتياً مباشرة",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 28.dp)
        )

        if (onStartVoiceAssistant != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Surface(
                onClick = onStartVoiceAssistant,
                shape = ShapeTokens.Full,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "تحدّث مع المساعد الصوتي",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))
        QuickActionsRow(onQuickActionClick = onQuickActionClick)

        if (proactiveInsights.isNotEmpty()) {
            Spacer(modifier = Modifier.height(18.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                proactiveInsights.take(3).forEach { insight ->
                    Surface(
                        onClick = { onQuickActionClick("نصائح حول $insight") },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(ColorTokens.Warning.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lightbulb,
                                    contentDescription = null,
                                    tint = ColorTokens.Warning,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = insight.trimStart().removePrefix("💡").trimStart(),
                                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Start,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChatInputBar(
    text: String,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onMicClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    onStop: () -> Unit = {},
    isDictating: Boolean = false,
    isTranscribing: Boolean = false,
    dictationRms: Float = 0f,
    dictationSpeechDetected: Boolean = false,
    onCancelDictation: (() -> Unit)? = null,
    onVoiceAssistantClick: (() -> Unit)? = null,
    placeholder: String = "اكتب رسالتك هنا...",
    showTopDivider: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.background,
    sendEnabled: Boolean = true
) {
    var isFocused by remember { mutableStateOf(false) }
    var isExpanded by remember { mutableStateOf(false) }
    val pillBg = MaterialTheme.colorScheme.surfaceContainer
    val borderColor = when {
        isDictating -> MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
        isFocused -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline
    }
    val showExpandToggle = text.length > 70 || text.contains('\n') || isExpanded

    val colorScheme = MaterialTheme.colorScheme
    val bodyLarge = MaterialTheme.typography.bodyLarge
    val pillShape = if (isExpanded) ExpandedInputShape else CollapsedInputShape
    val pillBorderWidth = if (isFocused || isDictating) 1.25.dp else 1.dp
    val pillBorder = remember(pillBorderWidth, borderColor) { BorderStroke(pillBorderWidth, borderColor) }
    val inputTextStyle = remember(bodyLarge, colorScheme.onSurface) {
        bodyLarge.copy(
            color = colorScheme.onSurface,
            textAlign = TextAlign.Start,
            textDirection = TextDirection.ContentOrRtl,
            platformStyle = PlatformNoFontPadding
        )
    }
    val cursorBrush = remember(colorScheme.primary) { SolidColor(colorScheme.primary) }
    val placeholderColor = remember(colorScheme.onSurfaceVariant) { colorScheme.onSurfaceVariant.copy(alpha = 0.65f) }
    val keyboardOptions = if (isExpanded || isLoading) DefaultImeKeyboardOptions else SendImeKeyboardOptions
    val latestText by rememberUpdatedState(text)
    val latestSendEnabled by rememberUpdatedState(sendEnabled)
    val latestIsExpanded by rememberUpdatedState(isExpanded)
    val latestIsLoading by rememberUpdatedState(isLoading)
    val latestOnSend by rememberUpdatedState(onSend)
    val keyboardActions = remember {
        KeyboardActions(
            onSend = {
                if (latestSendEnabled && latestText.isNotBlank() && !latestIsExpanded && !latestIsLoading) {
                    latestOnSend()
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(containerColor)
    ) {
        if (showTopDivider) {
            HorizontalDivider(thickness = 0.75.dp, color = colorScheme.outline)
        }

        AnimatedVisibility(visible = isDictating || isTranscribing) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 16.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isTranscribing) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        InlineDictationWaveform(
                            rmsLevel = dictationRms,
                            speechDetected = dictationSpeechDetected
                        )
                    }
                    Text(
                        text = when {
                            isTranscribing -> "جارٍ التفريغ السريع بدقة…"
                            dictationSpeechDetected -> "أسمعك بوضوح… توقّف عند الانتهاء"
                            else -> "تحدّث الآن بالفصحى أو الدارجة الجزائرية…"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isTranscribing) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isDictating && onCancelDictation != null) {
                    AppCircleIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "إلغاء الإملاء",
                        onClick = onCancelDictation,
                        size = 26.dp,
                        iconSize = 14.dp,
                        containerColor = Color.Transparent
                    )
                }
            }
        }

        Surface(
            shape = pillShape,
            color = pillBg,
            border = pillBorder,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp, max = if (isExpanded) 200.dp else 120.dp)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (text.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = bodyLarge,
                            color = placeholderColor,
                            textAlign = TextAlign.Start,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = onTextChange,
                        enabled = !isTranscribing,
                        textStyle = inputTextStyle,
                        cursorBrush = cursorBrush,
                        maxLines = if (isExpanded) 10 else 5,
                        keyboardOptions = keyboardOptions,
                        keyboardActions = keyboardActions,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { isFocused = it.isFocused }
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (showExpandToggle) {
                        AppCircleIconButton(
                            icon = if (isExpanded) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
                            contentDescription = if (isExpanded) "تصغير" else "توسيع",
                            onClick = { isExpanded = !isExpanded },
                            size = 34.dp,
                            iconSize = 16.dp,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            containerColor = Color.Transparent
                        )
                    }

                    AppCircleIconButton(
                        icon = if (isDictating) Icons.Rounded.Stop else Icons.Rounded.MicNone,
                        contentDescription = if (isDictating) "إيقاف الإملاء" else "الكتابة الصوتية",
                        onClick = onMicClick,
                        enabled = !isLoading && !isTranscribing,
                        size = 36.dp,
                        iconSize = 19.dp,
                        tint = if (isDictating) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        containerColor = if (isDictating) MaterialTheme.colorScheme.error else Color.Transparent
                    )

                    val actionKey = when {
                        isLoading -> "stop"
                        text.isNotBlank() && sendEnabled -> "send"
                        onVoiceAssistantClick != null -> "voice"
                        else -> "send_disabled"
                    }
                    AnimatedContent(
                        targetState = actionKey,
                        transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(140)) },
                        label = "composer_action"
                    ) { state ->
                        when (state) {
                            "stop" -> AppCircleIconButton(
                                icon = Icons.Rounded.Stop,
                                contentDescription = "إيقاف التوليد",
                                onClick = onStop,
                                size = 38.dp,
                                iconSize = 19.dp,
                                tint = MaterialTheme.colorScheme.onError,
                                containerColor = MaterialTheme.colorScheme.error
                            )
                            "send" -> AppCircleIconButton(
                                icon = Icons.Rounded.ArrowUpward,
                                contentDescription = "إرسال",
                                onClick = onSend,
                                size = 38.dp,
                                iconSize = 20.dp,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                containerColor = MaterialTheme.colorScheme.primary
                            )
                            "voice" -> AppCircleIconButton(
                                icon = Icons.Rounded.GraphicEq,
                                contentDescription = "المساعد الصوتي المباشر",
                                onClick = { onVoiceAssistantClick?.invoke() },
                                enabled = !isDictating && !isTranscribing,
                                size = 38.dp,
                                iconSize = 19.dp,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                containerColor = MaterialTheme.colorScheme.primary
                            )
                            else -> AppCircleIconButton(
                                icon = Icons.Rounded.ArrowUpward,
                                contentDescription = "إرسال",
                                onClick = {},
                                enabled = false,
                                size = 38.dp,
                                iconSize = 20.dp,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineDictationWaveform(
    rmsLevel: Float,
    speechDetected: Boolean
) {
    val weights = remember { floatArrayOf(0.55f, 1.0f, 0.78f, 0.48f) }
    val energy = (if (speechDetected) rmsLevel.coerceAtLeast(0.28f) else rmsLevel.coerceAtLeast(0.08f)).coerceIn(0f, 1f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        modifier = Modifier.height(16.dp)
    ) {
        weights.forEach { w ->
            val barHeight = (4f + 11f * energy * w).dp
            Box(
                modifier = Modifier
                    .width(2.8.dp)
                    .height(barHeight)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error)
            )
        }
    }
}

@Composable
fun BotAvatar(
    size: Dp,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val bg = if (isDark) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primary
    val tint = if (isDark) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimary
    val borderColor = if (isDark) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else Color.Transparent

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .border(if (isDark) 1.dp else 0.dp, borderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size * 0.48f)
        )
    }
}

@Composable
private fun TypingDot(transition: InfiniteTransition, delayMillis: Int) {
    val spec = remember(delayMillis) {
        infiniteRepeatable<Float>(
            animation = keyframes {
                durationMillis = 650
                0f at delayMillis
                -5f at delayMillis + 180
                0f at delayMillis + 360
            },
            repeatMode = RepeatMode.Restart
        )
    }
    val yState = transition.animateFloat(
        initialValue = 0f,
        targetValue = -5f,
        animationSpec = spec,
        label = "typing_dot_y_$delayMillis"
    )

    Box(
        modifier = Modifier
            .size(6.5.dp)
            .graphicsLayer { translationY = yState.value.dp.toPx() }
            .background(MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
    )
}
