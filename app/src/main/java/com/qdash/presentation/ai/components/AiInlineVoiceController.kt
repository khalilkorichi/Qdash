package com.qdash.presentation.ai.components

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.qdash.domain.ai.AiSpeechReadingMode
import com.qdash.domain.ai.AiSpokenCurrencyMode
import com.qdash.domain.repository.AiSynthesizedAudio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Stable
class InlineDictationState(
    val isDictating: Boolean,
    val isTranscribing: Boolean,
    val toggle: () -> Unit,
    val cancel: () -> Unit
)

/**
 * Reusable inline speech-to-text controller used across AiChatScreen, MiniChatOverlay,
 * and CardAiChatSheet. Uses Android's SpeechRecognizer when available, and automatically
 * falls back to AiAudioRecorder + Gemini cloud transcription on devices lacking it
 * (or when the user opts into high-accuracy cloud STT).
 */
@Composable
fun rememberInlineDictationState(
    currentText: String,
    preferCloudStt: Boolean,
    onTranscribeAudio: (suspend (String) -> Result<String>)?,
    onTextUpdated: (String) -> Unit,
    onBeforeStart: () -> Unit = {}
): InlineDictationState = rememberInlineDictationState(
    currentTextProvider = { currentText },
    preferCloudStt = preferCloudStt,
    onTranscribeAudio = onTranscribeAudio,
    onTextUpdated = onTextUpdated,
    onBeforeStart = onBeforeStart
)

@Composable
fun rememberInlineDictationState(
    currentTextProvider: () -> String,
    preferCloudStt: Boolean,
    onTranscribeAudio: (suspend (String) -> Result<String>)?,
    onTextUpdated: (String) -> Unit,
    onBeforeStart: () -> Unit = {}
): InlineDictationState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val speechHelper = remember(context) { SpeechRecognizerHelper(context) }
    val audioRecorder = remember(context) { AiAudioRecorder(context) }

    val latestTextProvider by rememberUpdatedState(currentTextProvider)
    val latestPreferCloud by rememberUpdatedState(preferCloudStt)
    val latestTranscribe by rememberUpdatedState(onTranscribeAudio)
    val latestOnTextUpdated by rememberUpdatedState(onTextUpdated)
    val latestOnBeforeStart by rememberUpdatedState(onBeforeStart)

    var isDictating by remember { mutableStateOf(false) }
    var usingCloudStt by remember { mutableStateOf(false) }
    var isTranscribing by remember { mutableStateOf(false) }
    var transcribeJob by remember { mutableStateOf<Job?>(null) }

    fun mergeText(existing: String, addition: String): String =
        listOf(existing.trim(), addition.trim()).filter { it.isNotEmpty() }.joinToString(" ")

    fun startCloudDictation() {
        if (latestTranscribe == null) {
            Toast.makeText(context, "التعرف على الصوت غير متوفر على هذا الجهاز.", Toast.LENGTH_SHORT).show()
            isDictating = false
            return
        }
        audioRecorder.start().fold(
            onSuccess = {
                usingCloudStt = true
                isDictating = true
            },
            onFailure = {
                Toast.makeText(context, "تعذّر بدء تسجيل الميكروفون.", Toast.LENGTH_SHORT).show()
                isDictating = false
                usingCloudStt = false
            }
        )
    }

    fun stopAndTranscribe() {
        if (usingCloudStt) {
            isDictating = false
            usingCloudStt = false
            val transcriber = latestTranscribe ?: run {
                audioRecorder.cancel()
                return
            }
            isTranscribing = true
            transcribeJob?.cancel()
            transcribeJob = scope.launch {
                try {
                    val b64 = audioRecorder.stopAndEncodeBase64()
                    if (b64.isNullOrBlank()) {
                        Toast.makeText(context, "التسجيل قصير جداً، حاول مجدداً.", Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    transcriber(b64).fold(
                        onSuccess = { spoken ->
                            if (spoken.isNotBlank()) {
                                latestOnTextUpdated(mergeText(latestTextProvider(), spoken))
                            } else {
                                Toast.makeText(context, "لم يتم التقاط كلام واضح.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onFailure = { err ->
                            Toast.makeText(
                                context,
                                err.message ?: "تعذّر تحويل الصوت إلى نص.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    )
                } finally {
                    isTranscribing = false
                }
            }
        } else {
            speechHelper.stopListening()
            isDictating = false
        }
    }

    fun cancel() {
        transcribeJob?.cancel()
        transcribeJob = null
        speechHelper.cancel()
        audioRecorder.cancel()
        isDictating = false
        usingCloudStt = false
        isTranscribing = false
    }

    fun startAfterPermissionGranted() {
        latestOnBeforeStart()
        val useCloud = (latestPreferCloud || !speechHelper.isAvailable()) && latestTranscribe != null
        if (useCloud) {
            startCloudDictation()
        } else {
            val baseText = latestTextProvider()
            usingCloudStt = false
            isDictating = true
            speechHelper.startListening(
                onResult = { spoken ->
                    latestOnTextUpdated(mergeText(baseText, spoken))
                    isDictating = false
                },
                onPartialResult = { partial ->
                    latestOnTextUpdated(mergeText(baseText, partial))
                },
                onEndOfSpeech = { isDictating = false },
                onError = { msg ->
                    isDictating = false
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                },
                onUnavailable = { startCloudDictation() }
            )
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(context, "يرجى منح إذن الميكروفون للاستخدام الصوتي.", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        startAfterPermissionGranted()
    }

    DisposableEffect(speechHelper, audioRecorder) {
        onDispose {
            transcribeJob?.cancel()
            speechHelper.destroy()
            audioRecorder.cancel()
        }
    }

    return InlineDictationState(
        isDictating = isDictating,
        isTranscribing = isTranscribing,
        toggle = {
            if (isTranscribing) return@InlineDictationState
            if (isDictating) {
                stopAndTranscribe()
            } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                startAfterPermissionGranted()
            } else {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        cancel = ::cancel
    )
}

@Stable
class AiMessageSpeakerState(
    val toggle: (messageId: String, rawText: String) -> Unit,
    val stop: () -> Unit
)

/**
 * Reusable read-aloud controller for AI chat message bubbles.
 */
@Composable
fun rememberAiMessageSpeaker(
    voiceName: String,
    voiceSpeed: Float,
    preferCloudHd: Boolean,
    speakingMessageId: String?,
    onSpeakingIdChange: (String?) -> Unit,
    onSynthesize: (suspend (String, String) -> Result<AiSynthesizedAudio>)?,
    onSynthesizeStream: CloudTtsStreamer? = null,
    readingMode: AiSpeechReadingMode = AiSpeechReadingMode.FOCUSED,
    currencyMode: AiSpokenCurrencyMode = AiSpokenCurrencyMode.CENTIME
): AiMessageSpeakerState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val voiceSpeaker = remember(context) { AiVoiceSpeaker(context) }

    val latestVoiceName by rememberUpdatedState(voiceName)
    val latestSpeed by rememberUpdatedState(voiceSpeed)
    val latestPreferHd by rememberUpdatedState(preferCloudHd)
    val latestSpeakingId by rememberUpdatedState(speakingMessageId)
    val latestOnSpeakingIdChange by rememberUpdatedState(onSpeakingIdChange)
    val latestOnSynthesize by rememberUpdatedState(onSynthesize)
    val latestOnSynthesizeStream by rememberUpdatedState(onSynthesizeStream)
    val latestReadingMode by rememberUpdatedState(readingMode)
    val latestCurrencyMode by rememberUpdatedState(currencyMode)

    val activeRef = remember { arrayOfNulls<String>(1) }
    var speakJob by remember { mutableStateOf<Job?>(null) }

    fun stop() {
        speakJob?.cancel()
        speakJob = null
        voiceSpeaker.stop()
        if (activeRef[0] != null || latestSpeakingId != null) {
            activeRef[0] = null
            latestOnSpeakingIdChange(null)
        }
    }

    fun toggle(messageId: String, rawText: String) {
        if (activeRef[0] == messageId || latestSpeakingId == messageId) {
            stop()
            return
        }
        stop()
        activeRef[0] = messageId
        latestOnSpeakingIdChange(messageId)
        speakJob = scope.launch {
            try {
                voiceSpeaker.speak(
                    rawText = rawText,
                    voiceName = latestVoiceName,
                    speed = latestSpeed,
                    preferCloudHd = latestPreferHd,
                    readingMode = latestReadingMode,
                    currencyMode = latestCurrencyMode,
                    synthesizeCloudStream = latestOnSynthesizeStream,
                    synthesizeCloud = latestOnSynthesize,
                    onInfo = { info ->
                        if (info != null) Toast.makeText(context, info, Toast.LENGTH_SHORT).show()
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (activeRef[0] == messageId) {
                    activeRef[0] = null
                    latestOnSpeakingIdChange(null)
                }
            }
        }
    }

    DisposableEffect(voiceSpeaker) {
        onDispose {
            speakJob?.cancel()
            activeRef[0] = null
            voiceSpeaker.release()
            latestOnSpeakingIdChange(null)
        }
    }

    return AiMessageSpeakerState(toggle = ::toggle, stop = ::stop)
}
