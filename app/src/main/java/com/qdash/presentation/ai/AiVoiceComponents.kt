package com.qdash.presentation.ai

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qdash.domain.ai.AiSpokenCurrencyMode
import com.qdash.domain.ai.AiVoiceDialectStyle
import com.qdash.domain.ai.AiVoiceOption
import com.qdash.domain.ai.AiVoiceRecognitionMode
import com.qdash.domain.model.AiVoiceMode
import com.qdash.domain.model.AiVoiceState
import com.qdash.presentation.ai.components.MarkdownMessageText
import com.qdash.ui.designsystem.components.AppBottomSheet
import com.qdash.ui.designsystem.components.AppCircleButton
import com.qdash.ui.designsystem.components.AppCircleIconButton
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.designsystem.tokens.ShapeTokens
import com.qdash.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.sin

private val VOICE_QUICK_PROMPTS = listOf(
    "شحال راهو رصيدي؟",
    "كم صرفت هذا الشهر؟",
    "سجّل خمسين ألف قضيان",
    "أضف 500 دج قهوة"
)

private val VOICE_SPEED_OPTIONS = listOf(
    0.9f to "\u200E0.9x",
    1.0f to "\u200E1.0x",
    1.15f to "\u200E1.15x"
)

private val VOICE_ORB_RMS_SPEC = tween<Float>(durationMillis = 120, easing = FastOutSlowInEasing)
private val VOICE_ORB_COLOR_SPEC = tween<Color>(durationMillis = 220)
private val VOICE_ORB_PHASE_SPEC = infiniteRepeatable<Float>(
    animation = tween(durationMillis = 1800, easing = LinearEasing),
    repeatMode = RepeatMode.Restart
)
private val VOICE_ORB_SPIN_SPEC = infiniteRepeatable<Float>(
    animation = tween(durationMillis = 1200, easing = LinearEasing),
    repeatMode = RepeatMode.Restart
)

@Composable
internal fun AnimatedVoiceOrb(
    state: AiVoiceState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val isListening = state is AiVoiceState.Listening
    val isSpeaking = state is AiVoiceState.Speaking && !state.isSynthesizing
    val isBusy = state is AiVoiceState.Processing ||
        state is AiVoiceState.Thinking ||
        (state is AiVoiceState.Speaking && state.isSynthesizing)
    val isError = state is AiVoiceState.Error

    val targetRms = when (state) {
        is AiVoiceState.Listening -> state.rmsLevel.coerceIn(0.08f, 1f)
        is AiVoiceState.Speaking -> if (state.isSynthesizing) 0.25f else 0.58f
        else -> 0f
    }
    val smoothRmsState = animateFloatAsState(
        targetValue = targetRms,
        animationSpec = VOICE_ORB_RMS_SPEC,
        label = "voice_orb_rms"
    )

    val transition = rememberInfiniteTransition(label = "voice_orb_motion")
    val phaseState = transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = VOICE_ORB_PHASE_SPEC,
        label = "voice_orb_phase"
    )
    val spinDegState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = VOICE_ORB_SPIN_SPEC,
        label = "voice_orb_spin"
    )

    val accentColorState = animateColorAsState(
        targetValue = when {
            isListening -> MaterialTheme.colorScheme.error
            isError -> ColorTokens.Warning
            else -> MaterialTheme.colorScheme.primary
        },
        animationSpec = VOICE_ORB_COLOR_SPEC,
        label = "voice_orb_accent"
    )
    val coreBgState = animateColorAsState(
        targetValue = when {
            isListening -> MaterialTheme.colorScheme.error
            isDark -> MaterialTheme.colorScheme.surfaceVariant
            else -> MaterialTheme.colorScheme.primary
        },
        animationSpec = VOICE_ORB_COLOR_SPEC,
        label = "voice_orb_core"
    )
    val coreContentColorState = animateColorAsState(
        targetValue = when {
            isListening -> MaterialTheme.colorScheme.onError
            isDark -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onPrimary
        },
        animationSpec = VOICE_ORB_COLOR_SPEC,
        label = "voice_orb_fg"
    )
    val outlineColor = MaterialTheme.colorScheme.outline

    val orbDescription = when {
        isListening -> "إيقاف الاستماع وإرسال"
        state is AiVoiceState.Speaking -> "مقاطعة الرد والتحدث"
        isBusy -> "إلغاء العملية الحالية"
        else -> "ابدأ التحدث"
    }

    Box(
        modifier = modifier
            .size(196.dp)
            .semantics {
                contentDescription = orbDescription
                role = Role.Button
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val minDim = size.minDimension
                    val baseRadius = minDim * 0.27f
                    val outerActiveStroke = Stroke(width = 1.25.dp.toPx())
                    val midActiveStroke = Stroke(width = 1.6.dp.toPx())
                    val outerIdleStroke = Stroke(width = 1.dp.toPx())
                    val midIdleStroke = Stroke(width = 1.2.dp.toPx())
                    val busyPrimaryStroke = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                    val busySecondaryStroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    val coreStroke = Stroke(width = 1.5.dp.toPx())
                    val arcR = baseRadius + 10.dp.toPx()
                    val arcTopLeft = Offset(center.x - arcR, center.y - arcR)
                    val arcSize = Size(arcR * 2f, arcR * 2f)
                    val barCount = 5
                    val barWidth = 4.2.dp.toPx()
                    val gap = 5.dp.toPx()
                    val totalW = barCount * barWidth + (barCount - 1) * gap
                    val startX = center.x - totalW / 2f
                    val maxBarH = baseRadius * 0.92f
                    val minBarH = baseRadius * 0.24f
                    val barCornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)

                    onDrawBehind {
                        val phase = phaseState.value
                        val accentColor = accentColorState.value
                        val coreBg = coreBgState.value
                        val breath = (sin(phase) + 1f) * 0.5f

                        if (isListening || isSpeaking) {
                            val smoothRms = smoothRmsState.value
                            val energy = if (isListening) smoothRms else 0.35f + breath * 0.35f
                            val outerR = baseRadius + minDim * (0.12f + energy * 0.11f)
                            val midR = baseRadius + minDim * (0.06f + energy * 0.06f)
                            drawCircle(
                                color = accentColor.copy(alpha = 0.08f + energy * 0.09f),
                                radius = outerR,
                                center = center
                            )
                            drawCircle(
                                color = accentColor.copy(alpha = 0.22f + energy * 0.16f),
                                radius = outerR,
                                center = center,
                                style = outerActiveStroke
                            )
                            drawCircle(
                                color = accentColor.copy(alpha = 0.32f + energy * 0.2f),
                                radius = midR,
                                center = center,
                                style = midActiveStroke
                            )
                        } else {
                            val outerR = baseRadius + minDim * (0.09f + breath * 0.03f)
                            val midR = baseRadius + minDim * (0.045f + breath * 0.015f)
                            drawCircle(
                                color = outlineColor.copy(alpha = 0.65f - breath * 0.2f),
                                radius = outerR,
                                center = center,
                                style = outerIdleStroke
                            )
                            drawCircle(
                                color = accentColor.copy(alpha = 0.14f + breath * 0.08f),
                                radius = midR,
                                center = center,
                                style = midIdleStroke
                            )
                        }

                        if (isBusy) {
                            val spinDeg = spinDegState.value
                            drawArc(
                                color = accentColor,
                                startAngle = spinDeg,
                                sweepAngle = 105f,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = busyPrimaryStroke
                            )
                            drawArc(
                                color = accentColor.copy(alpha = 0.35f),
                                startAngle = spinDeg + 180f,
                                sweepAngle = 70f,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = busySecondaryStroke
                            )
                        }

                        // Core circular disc
                        drawCircle(color = coreBg, radius = baseRadius, center = center)
                        drawCircle(
                            color = if (isDark && !isListening) accentColor.copy(alpha = 0.55f) else accentColor.copy(alpha = 0.2f),
                            radius = baseRadius,
                            center = center,
                            style = coreStroke
                        )

                        // Reactive vertical equalizer bars while listening or speaking
                        if (isListening || isSpeaking) {
                            val smoothRms = smoothRmsState.value
                            val coreContentColor = coreContentColorState.value
                            for (i in 0 until barCount) {
                                val weight = 1f - kotlin.math.abs(i - 2) * 0.22f
                                val wave = (sin(phase * 1.8f + i * 0.95f) + 1f) * 0.5f
                                val amp = if (isListening) (0.28f + smoothRms * 0.72f) * wave else (0.35f + 0.65f * wave)
                                val h = (minBarH + (maxBarH - minBarH) * amp * weight).coerceAtLeast(minBarH)
                                drawRoundRect(
                                    color = coreContentColor,
                                    topLeft = Offset(startX + i * (barWidth + gap), center.y - h / 2f),
                                    size = Size(barWidth, h),
                                    cornerRadius = barCornerRadius
                                )
                            }
                        }
                    }
                }
        )

        if (!isListening && !isSpeaking) {
            Icon(
                imageVector = when {
                    isError -> Icons.Rounded.Refresh
                    isBusy -> Icons.Rounded.AutoAwesome
                    else -> Icons.Rounded.GraphicEq
                },
                contentDescription = null,
                tint = coreContentColorState.value,
                modifier = Modifier.size(34.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VoiceTranscriptPanel(
    mode: AiVoiceMode,
    state: AiVoiceState,
    messages: List<AiChatMessage>,
    voiceText: String,
    lastVoiceReply: String,
    streamingTextFlow: StateFlow<String>? = null,
    onVoiceTextChange: (String) -> Unit,
    onQuickPromptClick: (String) -> Unit,
    onReplayLastReply: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (mode == AiVoiceMode.DICTATION) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = ShapeTokens.Xl,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                Text(
                    text = "النص المُملَى",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = voiceText,
                    onValueChange = onVoiceTextChange,
                    placeholder = {
                        Text(
                            text = "اضغط على الميكروفون وابدأ التحدث… يمكنك تعديل النص هنا قبل إرساله.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            textAlign = TextAlign.Start,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        lineHeight = 25.sp,
                        textAlign = TextAlign.Start,
                        textDirection = TextDirection.ContentOrRtl
                    ),
                    shape = ShapeTokens.Lg,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .heightIn(min = 110.dp),
                    maxLines = 8
                )
            }
        }
        return
    }

    val recentMessages = remember(messages) { messages.takeLast(6) }
    val listState = rememberLazyListState()
    val hasTransientRow = (state is AiVoiceState.Listening && voiceText.isNotBlank()) ||
        state is AiVoiceState.Processing ||
        state is AiVoiceState.Thinking ||
        state is AiVoiceState.Speaking

    LaunchedEffect(recentMessages.size, hasTransientRow, voiceText) {
        val total = recentMessages.size + if (hasTransientRow) 1 else 0
        if (total > 0) listState.animateScrollToItem(total - 1)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = ShapeTokens.Xl,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            if (recentMessages.isEmpty() && !hasTransientRow) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "تحدّث مع قداشّ بحرية",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "اضغط على الدائرة بالأعلى واسألني عن مصاريفك، وسأردّ عليك صوتياً مباشرة.",
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VOICE_QUICK_PROMPTS.forEach { prompt ->
                            Surface(
                                onClick = { onQuickPromptClick(prompt) },
                                shape = ShapeTokens.Full,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(items = recentMessages, key = { it.id }) { msg ->
                        VoiceTurnBubble(message = msg)
                    }
                    if (hasTransientRow) {
                        item(key = "voice_transient") {
                            VoiceTransientRow(
                                state = state,
                                voiceText = voiceText,
                                lastPersistedAiText = recentMessages.lastOrNull()?.takeIf { !it.isUser }?.text,
                                streamingTextFlow = streamingTextFlow
                            )
                        }
                    }
                }
            }
        }

        if (state is AiVoiceState.Idle && lastVoiceReply.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                onClick = onReplayLastReply,
                shape = ShapeTokens.Full,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "إعادة الاستماع للرد الأخير",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceTransientRow(
    state: AiVoiceState,
    voiceText: String,
    lastPersistedAiText: String?,
    streamingTextFlow: StateFlow<String>?
) {
    val streamed = if (streamingTextFlow != null && (state is AiVoiceState.Thinking || state is AiVoiceState.Speaking)) {
        streamingTextFlow.collectAsStateWithLifecycle().value.trim()
    } else ""

    if (streamed.isNotEmpty() && streamed != lastPersistedAiText) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = if (state is AiVoiceState.Speaking && state.isSynthesizing) "قداشّ · يجهّز الصوت..." else "قداشّ",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
                Surface(
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 4.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.widthIn(max = 320.dp)
                ) {
                    Text(
                        text = streamed,
                        style = MaterialTheme.typography.bodySmall.copy(
                            lineHeight = 21.sp,
                            textDirection = TextDirection.ContentOrRtl
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }
        }
        return
    }

    val label = when {
        state is AiVoiceState.Listening && voiceText.isNotBlank() -> voiceText
        state is AiVoiceState.Processing && voiceText.isNotBlank() -> voiceText
        state is AiVoiceState.Processing -> "جارٍ فهم كلامك..."
        state is AiVoiceState.Thinking -> "يفكر قداشّ في الرد..."
        state is AiVoiceState.Speaking && state.isSynthesizing -> "جارٍ تجهيز الصوت..."
        else -> ""
    }
    if (label.isNotBlank()) {
        Surface(
            shape = ShapeTokens.Lg,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state !is AiVoiceState.Listening) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun VoiceTurnBubble(message: AiChatMessage) {
    val isUser = message.isUser
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.Start else Alignment.End
    ) {
        Text(
            text = if (isUser) "أنت" else "قداشّ",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
        )
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 4.dp else 16.dp,
                bottomEnd = if (isUser) 16.dp else 4.dp
            ),
            color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
            border = if (isUser) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.widthIn(max = if (isUser) 270.dp else 320.dp)
        ) {
            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                if (isUser) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        textAlign = TextAlign.Start
                    )
                } else {
                    MarkdownMessageText(
                        text = message.text,
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 21.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
internal fun VoiceBottomControls(
    mode: AiVoiceMode,
    state: AiVoiceState,
    isMuted: Boolean,
    hasDictationText: Boolean,
    onPrimaryClick: () -> Unit,
    onSwitchToChat: () -> Unit,
    onToggleMute: () -> Unit,
    onClearDictation: () -> Unit,
    onSendDictation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isListening = state is AiVoiceState.Listening
    val isSpeaking = state is AiVoiceState.Speaking && !state.isSynthesizing
    val isBusy = state is AiVoiceState.Processing ||
        state is AiVoiceState.Thinking ||
        (state is AiVoiceState.Speaking && state.isSynthesizing)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        // Start side (Right in RTL): Switch back to text chat
        AppCircleIconButton(
            icon = Icons.Rounded.Keyboard,
            contentDescription = "الانتقال إلى المحادثة النصية",
            onClick = onSwitchToChat,
            size = 48.dp,
            iconSize = 22.dp,
            tint = MaterialTheme.colorScheme.onSurface,
            containerColor = MaterialTheme.colorScheme.surface,
            borderColor = MaterialTheme.colorScheme.outline,
            modifier = Modifier.align(Alignment.CenterStart)
        )

        // Strictly centered primary action button
        val centerBg by animateColorAsState(
            targetValue = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            animationSpec = tween(180),
            label = "voice_center_bg"
        )
        val centerFg = if (isListening) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary
        AppCircleButton(
            onClick = onPrimaryClick,
            contentDescription = when {
                isListening -> "إيقاف الاستماع"
                isSpeaking -> "مقاطعة الرد"
                isBusy -> "إلغاء"
                else -> "اضغط للتحدث"
            },
            size = 74.dp,
            containerColor = centerBg,
            modifier = Modifier.align(Alignment.Center)
        ) {
            if (isBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(26.dp),
                    strokeWidth = 2.6.dp,
                    color = centerFg
                )
            } else {
                Icon(
                    imageVector = if (isListening || isSpeaking) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = null,
                    tint = centerFg,
                    modifier = Modifier.size(30.dp)
                )
            }
        }

        // End side (Left in RTL): Mute/Unmute (Conversation) or Clear + Send (Dictation)
        if (mode == AiVoiceMode.CONVERSATION) {
            AppCircleIconButton(
                icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = if (isMuted) "إلغاء كتم الصوت" else "كتم الرد الصوتي",
                onClick = onToggleMute,
                size = 48.dp,
                iconSize = 22.dp,
                tint = if (isMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                containerColor = MaterialTheme.colorScheme.surface,
                borderColor = if (isMuted) MaterialTheme.colorScheme.error.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline,
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        } else {
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hasDictationText) {
                    AppCircleIconButton(
                        icon = Icons.Rounded.DeleteOutline,
                        contentDescription = "مسح النص",
                        onClick = onClearDictation,
                        size = 42.dp,
                        iconSize = 19.dp,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        containerColor = MaterialTheme.colorScheme.surface,
                        borderColor = MaterialTheme.colorScheme.outline
                    )
                }
                AppCircleIconButton(
                    icon = Icons.Rounded.ArrowUpward,
                    contentDescription = "إرسال الرسالة",
                    onClick = onSendDictation,
                    enabled = hasDictationText && !isListening && !isBusy,
                    size = 48.dp,
                    iconSize = 22.dp,
                    tint = if (hasDictationText) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    containerColor = if (hasDictationText) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                    borderColor = if (hasDictationText) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VoiceSettingsSheet(
    selectedVoiceName: String,
    selectedSpeed: Float,
    autoContinue: Boolean,
    preferCloudHd: Boolean,
    preferCloudStt: Boolean,
    recognitionMode: AiVoiceRecognitionMode = if (preferCloudStt) AiVoiceRecognitionMode.CLOUD_ACCURATE else AiVoiceRecognitionMode.SMART_AUTO,
    smartReader: Boolean = true,
    currencyMode: AiSpokenCurrencyMode = AiSpokenCurrencyMode.CENTIME,
    dialectStyle: AiVoiceDialectStyle = AiVoiceDialectStyle.ALGERIAN_AUTO,
    onSelectVoice: (String) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectCurrencyMode: (AiSpokenCurrencyMode) -> Unit = {},
    onSelectDialectStyle: (AiVoiceDialectStyle) -> Unit = {},
    onSelectRecognitionMode: (AiVoiceRecognitionMode) -> Unit = {},
    onToggleAutoContinue: (Boolean) -> Unit,
    onTogglePreferCloudHd: (Boolean) -> Unit,
    onTogglePreferCloudStt: (Boolean) -> Unit = {},
    onToggleSmartReader: (Boolean) -> Unit = {},
    onDismiss: () -> Unit
) {
    AppBottomSheet(
        onDismissRequest = onDismiss,
        title = "إعدادات المساعد الصوتي",
        subtitle = "خصّص الصوت وسرعة التحدث وطريقة الاستماع."
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "صوت المساعد",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                val rows = AiVoiceOption.entries.chunked(2)
                rows.forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { option ->
                            val isSelected = option.apiVoiceName.equals(selectedVoiceName, ignoreCase = true)
                            Surface(
                                onClick = { onSelectVoice(option.apiVoiceName) },
                                shape = ShapeTokens.Lg,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = option.displayNameAr,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = option.styleAr,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isSelected) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "سرعة النطق",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VOICE_SPEED_OPTIONS.forEach { (value, label) ->
                        val isSelected = kotlin.math.abs(selectedSpeed - value) < 0.03f
                        Surface(
                            onClick = { onSelectSpeed(value) },
                            shape = ShapeTokens.Full,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            VoicePillSelectorSection(
                title = "محرك الفهم الصوتي",
                subtitle = "فهم سريع ودقيق للعربية الفصحى والدارجة الجزائرية ومبالغ السنتيم",
                options = AiVoiceRecognitionMode.entries.map { it to it.labelAr },
                selected = recognitionMode,
                onSelect = { mode ->
                    onSelectRecognitionMode(mode)
                    onTogglePreferCloudStt(mode == AiVoiceRecognitionMode.CLOUD_ACCURATE)
                }
            )

            VoicePillSelectorSection(
                title = "وحدة نطق المبالغ",
                subtitle = "طريقة نطق مبالغ الدينار الجزائري في المساعد الصوتي وقراءة الرسائل",
                options = AiSpokenCurrencyMode.entries.map { it to it.labelAr },
                selected = currencyMode,
                onSelect = onSelectCurrencyMode
            )

            VoicePillSelectorSection(
                title = "أسلوب الحديث (جزائري فقط)",
                subtitle = "يركّز حصرياً على الدارجة الجزائرية دون المغربية أو التونسية",
                options = AiVoiceDialectStyle.entries.map { it to it.labelAr },
                selected = dialectStyle,
                onSelect = onSelectDialectStyle
            )

            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                VoiceSettingToggleRow(
                    title = "قراءة مركّزة بدون عناوين",
                    subtitle = "يقرأ الإجابة المباشرة والنصائح فقط، دون العناوين والجداول والتفاصيل الجانبية",
                    checked = smartReader,
                    onCheckedChange = onToggleSmartReader
                )
                VoiceSettingToggleRow(
                    title = "الاستمرار التلقائي في المحادثة",
                    subtitle = "يستمع لك مجدداً تلقائياً بعد انتهاء الرد الصوتي",
                    checked = autoContinue,
                    onCheckedChange = onToggleAutoContinue
                )
                VoiceSettingToggleRow(
                    title = "صوت قداشّ الطبيعي (HD)",
                    subtitle = "نطق عربي واضح عبر Gemini مع بديل تلقائي من الجهاز",
                    checked = preferCloudHd,
                    onCheckedChange = onTogglePreferCloudHd
                )
            }
        }
    }
}

@Composable
private fun <T> VoicePillSelectorSection(
    title: String,
    subtitle: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Start
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(lineHeight = 16.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Start
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                Surface(
                    onClick = { onSelect(value) },
                    shape = ShapeTokens.Full,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceSettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Start
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Start
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                checkedBorderColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                uncheckedBorderColor = MaterialTheme.colorScheme.outline
            )
        )
    }
}

internal fun voiceStatusLabel(state: AiVoiceState, mode: AiVoiceMode): String = when (state) {
    AiVoiceState.Idle -> if (mode == AiVoiceMode.CONVERSATION) "اضغط للتحدث" else "اضغط لبدء الإملاء"
    is AiVoiceState.Listening -> when {
        state.speechDetected -> "أسمعك بوضوح…"
        state.usingCloudFallback -> "تحدّث الآن (دقة سحابية)…"
        else -> "تحدّث الآن…"
    }
    AiVoiceState.Processing -> "جارٍ فهم كلامك…"
    is AiVoiceState.Thinking -> "يفكر قداشّ…"
    is AiVoiceState.Speaking -> if (state.isSynthesizing) "جارٍ تجهيز الرد الصوتي…" else "يتحدث قداشّ…"
    is AiVoiceState.Transcribed -> "تم التقاط النص، يمكنك الإرسال أو التعديل"
    is AiVoiceState.Error -> state.reason
}

internal fun voiceStatusSubtitle(state: AiVoiceState, mode: AiVoiceMode): String = when (state) {
    AiVoiceState.Idle -> if (mode == AiVoiceMode.CONVERSATION) "بالعربية الفصحى أو الدارجة الجزائرية" else "كتابة صوتية سريعة ودقيقة"
    is AiVoiceState.Listening -> if (state.speechDetected) {
        "توقّف عند الانتهاء وسأفهمك تلقائياً"
    } else {
        "بالعربية الفصحى أو الدارجة الجزائرية · اضغط للإيقاف"
    }
    AiVoiceState.Processing, is AiVoiceState.Thinking -> "اضغط للإلغاء"
    is AiVoiceState.Speaking -> "اضغط في أي لحظة للمقاطعة والتحدث"
    is AiVoiceState.Transcribed -> "راجع النص أو اضغط إرسال"
    is AiVoiceState.Error -> "اضغط لإعادة المحاولة"
}
