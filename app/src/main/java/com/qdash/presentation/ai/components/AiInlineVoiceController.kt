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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.qdash.domain.ai.AiSpeechReadingMode
import com.qdash.domain.ai.AiSpokenCurrencyMode
import com.qdash.domain.ai.AlgerianDialectGuide
import com.qdash.domain.ai.VoiceActivityDetector
import com.qdash.domain.repository.AiSynthesizedAudio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Stable
class InlineDictationState(
    val isDictating: Boolean,
    val isTranscribing: Boolean,
    val rmsLevel: Float = 0f,
    val speechDetected: Boolean = false,
    val usingCloudStt: Boolean = false,
    val toggle: () -> Unit,
    val cancel: () -> Unit
)

/**
 * Reusable inline speech-to-text controller used across AiChatScreen, MiniChatOverlay,
 * and CardAiChatSheet. Combines warmed on-device Android SpeechRecognizer (with live partial
 * words and MSA/Algerian repair) and automatic failover to Adaptive-VAD + streaming Gemini STT.
 */
@Composable
fun rememberInlineDictationState(
    currentText: String,
    preferCloudStt: Boolean,
    onTranscribeAudio: (suspend (String) -> Result<String>)?,
    onTranscribeAudioStream: (suspend (String, (String) -> Unit) -> Result<String>)? = null,
    onTextUpdated: (String) -> Unit,
    onBeforeStart: () -> Unit = {}
): InlineDictationState = rememberInlineDictationState(
    currentTextProvider = { currentText },
    preferCloudStt = preferCloudStt,
    onTranscribeAudio = onTranscribeAudio,
    onTranscribeAudioStream = onTranscribeAudioStream,
    onTextUpdated = onTextUpdated,
    onBeforeStart = onBeforeStart
)

@Composable
fun rememberInlineDictationState(
    currentTextProvider: () -> String,
    preferCloudStt: Boolean,
    onTranscribeAudio: (suspend (String) -> Result<String>)?,
    onTranscribeAudioStream: (suspend (String, (String) -> Unit) -> Result<String>)? = null,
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
    val latestTranscribeStream by rememberUpdatedState(onTranscribeAudioStream)
    val latestOnTextUpdated by rememberUpdatedState(onTextUpdated)
    val latestOnBeforeStart by rememberUpdatedState(onBeforeStart)

    var isDictating by remember { mutableStateOf(false) }
    var usingCloudStt by remember { mutableStateOf(false) }
    var isTranscribing by remember { mutableStateOf(false) }
    var rmsLevel by remember { mutableFloatStateOf(0f) }
    var speechDetected by remember { mutableStateOf(false) }

    var startCloudJob by remember { mutableStateOf<Job?>(null) }
    var vadPollJob by remember { mutableStateOf<Job?>(null) }
    var transcribeJob by remember { mutableStateOf<Job?>(null) }
    var stopWatchdogJob by remember { mutableStateOf<Job?>(null) }
    var activeVad by remember { mutableStateOf<VoiceActivityDetector?>(null) }
    var dictationBaseText by remember { mutableStateOf("") }

    fun mergeText(existing: String, addition: String): String =
        listOf(existing.trim(), addition.trim()).filter { it.isNotEmpty() }.joinToString(" ")

    fun stopAndTranscribe(manualStop: Boolean) {
        startCloudJob?.cancel()
        startCloudJob = null
        vadPollJob?.cancel()
        vadPollJob = null
        if (usingCloudStt) {
            isDictating = false
            usingCloudStt = false
            rmsLevel = 0f
            speechDetected = false
            val vadSnapshot = activeVad
            activeVad = null
            val streamFn = latestTranscribeStream
            val plainFn = latestTranscribe
            if (streamFn == null && plainFn == null) {
                audioRecorder.cancel()
                return
            }
            val baseText = dictationBaseText
            isTranscribing = true
            transcribeJob?.cancel()
            transcribeJob = scope.launch {
                try {
                    val b64 = audioRecorder.stopAndEncodeBase64()
                    if (b64.isNullOrBlank()) {
                        Toast.makeText(context, "التسجيل قصير جداً، حاول مجدداً.", Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    if (!manualStop && vadSnapshot != null && !vadSnapshot.hasMeaningfulSpeech()) {
                        return@launch
                    }
                    val result = if (streamFn != null) {
                        streamFn(b64) { partial ->
                            val cleanPartial = AlgerianDialectGuide.normalizeAsrTranscript(partial)
                            if (cleanPartial.isNotBlank()) {
                                latestOnTextUpdated(mergeText(baseText, cleanPartial))
                            }
                        }
                    } else {
                        plainFn!!.invoke(b64)
                    }
                    result.fold(
                        onSuccess = { rawSpoken ->
                            val spoken = AlgerianDialectGuide.normalizeAsrTranscript(rawSpoken)
                            if (!AlgerianDialectGuide.isLowQualityTranscript(spoken)) {
                                latestOnTextUpdated(mergeText(baseText, spoken))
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
            val baseText = dictationBaseText
            speechHelper.stopListening()
            isDictating = false
            rmsLevel = 0f
            speechDetected = false
            stopWatchdogJob?.cancel()
            stopWatchdogJob = scope.launch {
                delay(1_200L)
                val fallback = speechHelper.latestPartialTranscript()
                if (!AlgerianDialectGuide.isLowQualityTranscript(fallback)) {
                    latestOnTextUpdated(mergeText(baseText, fallback))
                    speechHelper.cancel()
                }
            }
        }
    }

    fun startCloudDictation() {
        if (latestTranscribeStream == null && latestTranscribe == null) {
            Toast.makeText(context, "التعرف على الصوت غير متوفر على هذا الجهاز.", Toast.LENGTH_SHORT).show()
            isDictating = false
            return
        }
        dictationBaseText = latestTextProvider()
        usingCloudStt = true
        isDictating = true
        rmsLevel = 0f
        speechDetected = false
        startCloudJob?.cancel()
        startCloudJob = scope.launch {
            audioRecorder.startAsync().fold(
                onSuccess = {
                    val vad = VoiceActivityDetector(isConversationMode = false, stepMs = 50L)
                    activeVad = vad
                    vadPollJob?.cancel()
                    vadPollJob = scope.launch {
                        while (isActive && isDictating && usingCloudStt && audioRecorder.isRecording) {
                            val frame = vad.processFrame(audioRecorder.readAmplitudeLevel())
                            rmsLevel = frame.visualLevel
                            speechDetected = frame.speechDetected
                            when (frame.action) {
                                VoiceActivityDetector.Action.END_OF_SPEECH -> {
                                    stopAndTranscribe(manualStop = false)
                                    break
                                }
                                VoiceActivityDetector.Action.TIMEOUT_NO_SPEECH -> {
                                    isDictating = false
                                    usingCloudStt = false
                                    rmsLevel = 0f
                                    speechDetected = false
                                    activeVad = null
                                    audioRecorder.cancel()
                                    break
                                }
                                VoiceActivityDetector.Action.CONTINUE -> Unit
                            }
                            delay(50L)
                        }
                    }
                },
                onFailure = {
                    Toast.makeText(context, "تعذّر بدء تسجيل الميكروفون.", Toast.LENGTH_SHORT).show()
                    isDictating = false
                    usingCloudStt = false
                    rmsLevel = 0f
                    speechDetected = false
                    activeVad = null
                }
            )
        }
    }

    fun cancel() {
        startCloudJob?.cancel()
        startCloudJob = null
        vadPollJob?.cancel()
        vadPollJob = null
        transcribeJob?.cancel()
        transcribeJob = null
        stopWatchdogJob?.cancel()
        stopWatchdogJob = null
        activeVad = null
        speechHelper.cancel()
        audioRecorder.cancel()
        isDictating = false
        usingCloudStt = false
        isTranscribing = false
        rmsLevel = 0f
        speechDetected = false
    }

    fun startAfterPermissionGranted() {
        latestOnBeforeStart()
        val hasCloud = latestTranscribeStream != null || latestTranscribe != null
        val useCloud = (latestPreferCloud || !speechHelper.isAvailable()) && hasCloud
        if (useCloud) {
            startCloudDictation()
        } else {
            val baseText = latestTextProvider()
            dictationBaseText = baseText
            usingCloudStt = false
            isDictating = true
            rmsLevel = 0f
            speechDetected = false
            speechHelper.startListening(
                isConversationMode = false,
                onBeginningOfSpeech = { speechDetected = true },
                onRmsChanged = { rms -> rmsLevel = rms },
                onResult = { spoken ->
                    stopWatchdogJob?.cancel()
                    stopWatchdogJob = null
                    val clean = AlgerianDialectGuide.normalizeAsrTranscript(spoken)
                    if (clean.isNotBlank()) {
                        latestOnTextUpdated(mergeText(baseText, clean))
                    }
                    isDictating = false
                    rmsLevel = 0f
                    speechDetected = false
                },
                onPartialResult = { partial ->
                    speechDetected = true
                    latestOnTextUpdated(mergeText(baseText, partial))
                },
                onEndOfSpeech = {
                    isDictating = false
                    rmsLevel = 0f
                },
                onError = { msg ->
                    stopWatchdogJob?.cancel()
                    stopWatchdogJob = null
                    isDictating = false
                    rmsLevel = 0f
                    speechDetected = false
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
            startCloudJob?.cancel()
            vadPollJob?.cancel()
            transcribeJob?.cancel()
            stopWatchdogJob?.cancel()
            speechHelper.destroy()
            audioRecorder.cancel()
        }
    }

    return InlineDictationState(
        isDictating = isDictating,
        isTranscribing = isTranscribing,
        rmsLevel = rmsLevel,
        speechDetected = speechDetected,
        usingCloudStt = usingCloudStt,
        toggle = {
            if (isTranscribing) return@InlineDictationState
            if (isDictating) {
                stopAndTranscribe(manualStop = true)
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
