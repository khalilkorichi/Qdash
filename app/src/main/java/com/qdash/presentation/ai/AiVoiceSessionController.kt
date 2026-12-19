package com.qdash.presentation.ai

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.qdash.domain.ai.AiSpeechReadingMode
import com.qdash.domain.ai.AiSpeechTextFormatter
import com.qdash.domain.ai.AiVoiceRecognitionMode
import com.qdash.domain.ai.AlgerianDialectGuide
import com.qdash.domain.ai.VoiceActivityDetector
import com.qdash.domain.model.AiVoiceMode
import com.qdash.domain.model.AiVoiceState
import com.qdash.presentation.ai.components.AiAudioRecorder
import com.qdash.presentation.ai.components.AiVoiceSpeaker
import com.qdash.presentation.ai.components.SpeechRecognizerHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Stable
internal class AiVoiceSessionController(
    context: Context,
    private val viewModel: AiChatViewModel,
    private val scope: CoroutineScope
) {
    private val appContext = context.applicationContext
    private val speechHelper = SpeechRecognizerHelper(context)
    private val audioRecorder = AiAudioRecorder(context)
    private val voiceSpeaker = AiVoiceSpeaker(context)

    private var startCloudJob: Job? = null
    private var rmsPollJob: Job? = null
    private var deviceStopWatchdogJob: Job? = null
    private var transcribeJob: Job? = null
    private var speakJob: Job? = null
    private var autoContinueJob: Job? = null
    private var activeStreamSession: AiVoiceSpeaker.VoiceStreamSession? = null
    private var activeVad: VoiceActivityDetector? = null
    private var usingCloudStt = false
    private var pendingAutoContinue = false
    private var isActiveScreen = true
    private var generation = 0L
    private var sessionDeviceFailures = 0

    private var requestMicPermission: (() -> Unit)? = null

    init {
        viewModel.warmUpVoicePipeline()
        if (viewModel.uiState.value.voiceRecognitionMode != AiVoiceRecognitionMode.CLOUD_ACCURATE) {
            speechHelper.warmUp()
        }
        if (!viewModel.uiState.value.voicePreferCloudHd) {
            voiceSpeaker.warmUpDeviceTts(scope)
        }
    }

    val isDeviceSttAvailable: Boolean get() = speechHelper.isAvailable()

    fun bindPermissionRequester(requester: () -> Unit) {
        requestMicPermission = requester
    }

    private fun ensureMicAndListen(fromAutoContinue: Boolean) {
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            pendingAutoContinue = false
            beginListening(fromAutoContinue = fromAutoContinue)
        } else {
            pendingAutoContinue = fromAutoContinue
            requestMicPermission?.invoke()
        }
    }

    fun onPermissionResult(granted: Boolean) {
        val fromAuto = pendingAutoContinue
        pendingAutoContinue = false
        if (!granted) {
            viewModel.setVoiceError("يرجى منح إذن الميكروفون للاستخدام الصوتي.", canRetry = true)
            return
        }
        beginListening(fromAutoContinue = fromAuto)
    }

    fun onPrimaryAction() {
        when (viewModel.voiceState.value) {
            is AiVoiceState.Listening -> stopListeningAndProcess(manualStop = true)
            is AiVoiceState.Speaking -> {
                // Barge-in: immediately interrupt LLM stream & playback, then listen
                stopAudioAndJobs()
                viewModel.stopGenerating()
                ensureMicAndListen(fromAutoContinue = false)
            }
            AiVoiceState.Processing, is AiVoiceState.Thinking -> {
                stopAudioAndJobs()
                viewModel.stopGenerating()
                viewModel.setVoiceIdle()
            }
            AiVoiceState.Idle, is AiVoiceState.Transcribed, is AiVoiceState.Error -> {
                ensureMicAndListen(fromAutoContinue = false)
            }
        }
    }

    fun onSendQuickPrompt(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isBlank()) return
        stopAudioAndJobs()
        if (viewModel.uiState.value.voiceMode == AiVoiceMode.CONVERSATION) {
            submitConversationTurn(trimmed)
        } else {
            viewModel.updateVoicePartial(trimmed)
            viewModel.stopVoiceListening()
        }
    }

    fun onReplayLastReply() {
        val reply = viewModel.uiState.value.lastVoiceReply.trim()
        if (reply.isBlank()) return
        stopAudioAndJobs()
        val gen = ++generation
        speakReply(reply, gen, allowAutoContinue = false)
    }

    fun onSwitchMode(mode: AiVoiceMode) {
        if (viewModel.uiState.value.voiceMode == mode) return
        stopAudioAndJobs()
        viewModel.stopGenerating()
        viewModel.setVoiceMode(mode)
        if (mode == AiVoiceMode.DICTATION) {
            viewModel.clearVoiceInput()
        } else {
            viewModel.setVoiceIdle()
        }
    }

    fun onToggleMute() {
        viewModel.toggleVoiceMuted()
        if (viewModel.uiState.value.isVoiceMuted) {
            activeStreamSession?.cancel()
            activeStreamSession = null
            speakJob?.cancel()
            speakJob = null
            autoContinueJob?.cancel()
            autoContinueJob = null
            voiceSpeaker.stop()
            if (viewModel.voiceState.value is AiVoiceState.Speaking) {
                viewModel.setVoiceIdle()
            }
        }
    }

    fun onNewConversation() {
        stopAudioAndJobs()
        viewModel.createNewSession()
        viewModel.clearVoiceInput()
    }

    fun stopAll() {
        stopAudioAndJobs()
    }

    fun release() {
        isActiveScreen = false
        stopAudioAndJobs()
        speechHelper.destroy()
        voiceSpeaker.release()
    }

    private fun stopAudioAndJobs() {
        generation++
        startCloudJob?.cancel()
        startCloudJob = null
        rmsPollJob?.cancel()
        rmsPollJob = null
        deviceStopWatchdogJob?.cancel()
        deviceStopWatchdogJob = null
        transcribeJob?.cancel()
        transcribeJob = null
        activeStreamSession?.cancel()
        activeStreamSession = null
        speakJob?.cancel()
        speakJob = null
        autoContinueJob?.cancel()
        autoContinueJob = null
        activeVad = null
        speechHelper.cancel()
        audioRecorder.cancel()
        voiceSpeaker.stop()
        usingCloudStt = false
    }

    private fun beginListening(fromAutoContinue: Boolean = false) {
        if (!isActiveScreen) return
        stopAudioAndJobs()
        val gen = ++generation
        viewModel.warmUpVoicePipeline()
        val recMode = viewModel.uiState.value.voiceRecognitionMode
        val forceCloud = recMode == AiVoiceRecognitionMode.CLOUD_ACCURATE ||
            !speechHelper.isAvailable() ||
            (recMode == AiVoiceRecognitionMode.SMART_AUTO && sessionDeviceFailures >= 2)
        if (forceCloud) {
            startCloudListening(gen, fromAutoContinue)
        } else {
            startDeviceListening(gen, fromAutoContinue)
        }
    }

    private fun startDeviceListening(gen: Long, fromAutoContinue: Boolean) {
        usingCloudStt = false
        val isConversation = viewModel.uiState.value.voiceMode == AiVoiceMode.CONVERSATION
        viewModel.startVoiceListening(clearExistingText = isConversation, usingCloudFallback = false)
        speechHelper.startListening(
            isConversationMode = isConversation,
            onReadyForSpeech = {
                if (gen == generation) {
                    viewModel.startVoiceListening(clearExistingText = false, usingCloudFallback = false)
                }
            },
            onBeginningOfSpeech = {
                if (gen == generation) {
                    viewModel.updateVoiceRms(0.26f, speechDetected = true)
                    viewModel.warmUpVoicePipeline()
                }
            },
            onRmsChanged = { rms ->
                if (gen == generation) viewModel.updateVoiceRms(rms)
            },
            onPartialResult = { partial ->
                if (gen == generation) viewModel.updateVoicePartial(partial)
            },
            onEndOfSpeech = {
                if (gen == generation && viewModel.voiceState.value is AiVoiceState.Listening) {
                    viewModel.setVoiceProcessing()
                }
            },
            onResult = { text ->
                if (gen == generation) {
                    deviceStopWatchdogJob?.cancel()
                    deviceStopWatchdogJob = null
                    sessionDeviceFailures = 0
                    handleTranscriptReady(text, gen)
                }
            },
            onSilentTimeout = if (fromAutoContinue) {
                {
                    if (gen == generation) {
                        deviceStopWatchdogJob?.cancel()
                        deviceStopWatchdogJob = null
                        viewModel.setVoiceIdle()
                    }
                }
            } else null,
            onError = { message ->
                if (gen == generation) {
                    deviceStopWatchdogJob?.cancel()
                    deviceStopWatchdogJob = null
                    viewModel.setVoiceError(message, canRetry = true)
                }
            },
            onUnavailable = {
                if (gen == generation) {
                    deviceStopWatchdogJob?.cancel()
                    deviceStopWatchdogJob = null
                    sessionDeviceFailures++
                    startCloudListening(gen, fromAutoContinue)
                }
            }
        )
    }

    private fun startCloudListening(gen: Long, fromAutoContinue: Boolean) {
        val isConversation = viewModel.uiState.value.voiceMode == AiVoiceMode.CONVERSATION
        usingCloudStt = true
        viewModel.startVoiceListening(clearExistingText = isConversation, usingCloudFallback = true)
        startCloudJob?.cancel()
        startCloudJob = scope.launch {
            val startResult = audioRecorder.startAsync()
            if (gen != generation || !isActiveScreen) {
                audioRecorder.cancel()
                return@launch
            }
            startResult.fold(
                onSuccess = {
                    val vad = VoiceActivityDetector(
                        isConversationMode = isConversation,
                        fromAutoContinue = fromAutoContinue,
                        stepMs = VAD_STEP_MS
                    )
                    activeVad = vad
                    var warmedOnSpeech = false
                    rmsPollJob?.cancel()
                    rmsPollJob = scope.launch {
                        while (isActive && gen == generation && audioRecorder.isRecording) {
                            val rawRms = audioRecorder.readAmplitudeLevel()
                            val frame = vad.processFrame(rawRms)
                            viewModel.updateVoiceRms(
                                rmsLevel = frame.visualLevel,
                                speechDetected = frame.speechDetected
                            )
                            if (frame.speechDetected && !warmedOnSpeech) {
                                warmedOnSpeech = true
                                viewModel.warmUpVoicePipeline()
                            }
                            when (frame.action) {
                                VoiceActivityDetector.Action.END_OF_SPEECH -> {
                                    stopListeningAndProcess(manualStop = false)
                                    break
                                }
                                VoiceActivityDetector.Action.TIMEOUT_NO_SPEECH -> {
                                    stopAudioAndJobs()
                                    viewModel.setVoiceIdle()
                                    break
                                }
                                VoiceActivityDetector.Action.CONTINUE -> Unit
                            }
                            delay(VAD_STEP_MS)
                        }
                    }
                },
                onFailure = {
                    usingCloudStt = false
                    activeVad = null
                    viewModel.setVoiceError("تعذّر بدء تسجيل الميكروفون.", canRetry = true)
                }
            )
        }
    }

    private fun stopListeningAndProcess(manualStop: Boolean) {
        val gen = generation
        startCloudJob?.cancel()
        startCloudJob = null
        rmsPollJob?.cancel()
        rmsPollJob = null
        if (usingCloudStt) {
            usingCloudStt = false
            val vadSnapshot = activeVad
            activeVad = null
            viewModel.setVoiceProcessing()
            transcribeJob?.cancel()
            transcribeJob = scope.launch {
                val b64 = audioRecorder.stopAndEncodeBase64()
                if (gen != generation) return@launch
                if (b64.isNullOrBlank()) {
                    viewModel.setVoiceError("التسجيل قصير جداً، اضغط وتحدّث بوضوح.", canRetry = true)
                    return@launch
                }
                if (!manualStop && vadSnapshot != null && !vadSnapshot.hasMeaningfulSpeech()) {
                    viewModel.setVoiceIdle()
                    return@launch
                }
                viewModel.transcribeAudioClipStream(
                    audioBase64 = b64,
                    onPartialTranscript = { partial ->
                        if (gen == generation && partial.isNotBlank()) {
                            viewModel.updateVoicePartial(partial)
                        }
                    }
                ).fold(
                    onSuccess = { spoken ->
                        if (gen != generation) return@fold
                        if (AlgerianDialectGuide.isLowQualityTranscript(spoken)) {
                            viewModel.setVoiceError("لم أسمع كلاماً واضحاً، حاول مجدداً.", canRetry = true)
                        } else {
                            handleTranscriptReady(spoken, gen)
                        }
                    },
                    onFailure = { err ->
                        if (gen == generation) {
                            viewModel.setVoiceError(err.message ?: "تعذّر تحويل الصوت إلى نص.", canRetry = true)
                        }
                    }
                )
            }
        } else {
            speechHelper.stopListening()
            viewModel.setVoiceProcessing()
            deviceStopWatchdogJob?.cancel()
            deviceStopWatchdogJob = scope.launch {
                delay(1_500L)
                if (gen == generation && viewModel.voiceState.value == AiVoiceState.Processing) {
                    val fallbackPartial = speechHelper.latestPartialTranscript()
                        .ifBlank { viewModel.voiceText.value }
                    speechHelper.cancel()
                    if (!AlgerianDialectGuide.isLowQualityTranscript(fallbackPartial)) {
                        handleTranscriptReady(fallbackPartial, gen)
                    } else {
                        viewModel.setVoiceError("لم أسمع كلاماً واضحاً، حاول مجدداً.", canRetry = true)
                    }
                }
            }
        }
    }

    private fun handleTranscriptReady(rawText: String, gen: Long) {
        val text = AlgerianDialectGuide.normalizeAsrTranscript(rawText)
        if (text.isBlank()) {
            viewModel.setVoiceIdle()
            return
        }
        val mode = viewModel.uiState.value.voiceMode
        if (mode == AiVoiceMode.DICTATION) {
            viewModel.updateVoicePartial(text)
            viewModel.stopVoiceListening()
        } else {
            if (gen == generation) submitConversationTurn(text)
        }
    }

    private fun submitConversationTurn(spokenText: String) {
        viewModel.stopGenerating()
        val gen = ++generation
        val prefs = viewModel.uiState.value
        val readingMode = if (prefs.voiceSmartReader) AiSpeechReadingMode.FOCUSED else AiSpeechReadingMode.FULL
        val currencyMode = prefs.voiceCurrencyMode
        val shouldSpeak = !prefs.isVoiceMuted && prefs.voiceMode == AiVoiceMode.CONVERSATION
        val bufferLock = Any()
        var latestReplyText = ""
        var rawBuffer = ""
        var consumedLen = 0
        var isFirstSentence = true
        var playbackStarted = false

        val streamSession: AiVoiceSpeaker.VoiceStreamSession? = if (shouldSpeak) {
            voiceSpeaker.openStreamSession(
                scope = scope,
                voiceName = prefs.voiceName,
                speed = prefs.voiceSpeed,
                preferCloudHd = prefs.voicePreferCloudHd,
                readingMode = readingMode,
                currencyMode = currencyMode,
                synthesizeCloudStream = { spoken, voice, onChunk ->
                    viewModel.synthesizeVoiceReplyStream(spoken, voice, onChunk)
                },
                synthesizeCloud = { spoken, voice -> viewModel.synthesizeVoiceReply(spoken, voice) },
                onPlaybackStarted = {
                    if (gen == generation) {
                        playbackStarted = true
                        viewModel.setVoiceSpeaking(latestReplyText, isSynthesizing = false)
                    }
                },
                onInfo = { info ->
                    if (gen == generation) viewModel.setVoiceInfoBanner(info)
                }
            ).also { activeStreamSession = it }
        } else null

        viewModel.sendVoiceConversationTurn(
            spokenText = spokenText,
            onPartialReply = { partial ->
                if (!isActiveScreen || gen != generation || streamSession == null) return@sendVoiceConversationTurn
                if (viewModel.uiState.value.isVoiceMuted) return@sendVoiceConversationTurn
                val normalized = if (partial.contains("[NEXT]")) partial.replace("[NEXT]", "\n\n") else partial
                val toEnqueue: List<String>
                synchronized(bufferLock) {
                    latestReplyText = normalized
                    if (normalized.length < consumedLen) {
                        if (!streamSession.hasEnqueuedAny) {
                            rawBuffer = ""
                            consumedLen = 0
                            isFirstSentence = true
                        } else {
                            return@sendVoiceConversationTurn
                        }
                    }
                    val delta = normalized.substring(consumedLen)
                    consumedLen = normalized.length
                    if (delta.isEmpty()) return@sendVoiceConversationTurn
                    val (ready, tail) = AiSpeechTextFormatter.extractReadySentences(
                        buffer = rawBuffer + delta,
                        isFirst = isFirstSentence
                    )
                    toEnqueue = ready
                    rawBuffer = tail
                    if (ready.isNotEmpty()) isFirstSentence = false
                }
                if (toEnqueue.isNotEmpty()) {
                    var queuedAny = false
                    for (sentence in toEnqueue) {
                        if (streamSession.enqueue(sentence)) queuedAny = true
                    }
                    if (queuedAny && !playbackStarted && viewModel.voiceState.value is AiVoiceState.Thinking) {
                        viewModel.setVoiceSpeaking(latestReplyText, isSynthesizing = true)
                    }
                }
            },
            onReplyReady = { reply ->
                if (!isActiveScreen || gen != generation) {
                    streamSession?.cancel()
                    return@sendVoiceConversationTurn
                }
                val state = viewModel.uiState.value
                if (streamSession == null || state.isVoiceMuted || state.voiceMode != AiVoiceMode.CONVERSATION) {
                    streamSession?.cancel()
                    if (activeStreamSession === streamSession) activeStreamSession = null
                    viewModel.setVoiceIdle()
                    return@sendVoiceConversationTurn
                }
                val tailToFlush: String
                synchronized(bufferLock) {
                    latestReplyText = reply
                    val extra = if (reply.length > consumedLen) reply.substring(consumedLen) else ""
                    consumedLen = reply.length
                    tailToFlush = (rawBuffer + extra).trim()
                    rawBuffer = ""
                }
                if (tailToFlush.isNotEmpty()) {
                    streamSession.enqueue(tailToFlush)
                }
                if (!streamSession.hasEnqueuedAny && reply.isNotBlank()) {
                    val fallbackSpoken = AiSpeechTextFormatter.toSpokenArabic(
                        markdown = reply,
                        mode = readingMode,
                        fallbackToRawIfEmpty = true,
                        currencyMode = currencyMode
                    )
                    streamSession.enqueuePreformatted(fallbackSpoken)
                }
                streamSession.finishInput()
                viewModel.setVoiceSpeaking(reply, isSynthesizing = !playbackStarted)
                speakJob?.cancel()
                speakJob = scope.launch {
                    val spoke = try {
                        streamSession.awaitCompletion()
                    } catch (e: CancellationException) {
                        throw e
                    } finally {
                        if (activeStreamSession === streamSession) activeStreamSession = null
                    }
                    if (!isActiveScreen || gen != generation) return@launch
                    if (!spoke && reply.isNotBlank()) {
                        viewModel.setVoiceInfoBanner("تعذّر تشغيل الصوت حالياً — تم عرض الرد نصياً.")
                    }
                    finishVoiceTurn(spoke, gen, allowAutoContinue = state.voiceAutoContinue)
                }
            },
            onTurnError = {
                streamSession?.cancel()
                if (activeStreamSession === streamSession) activeStreamSession = null
            }
        )
    }

    private fun speakReply(reply: String, gen: Long, allowAutoContinue: Boolean) {
        val prefs = viewModel.uiState.value
        val readingMode = if (prefs.voiceSmartReader) AiSpeechReadingMode.FOCUSED else AiSpeechReadingMode.FULL
        viewModel.setVoiceSpeaking(replyText = reply, isSynthesizing = prefs.voicePreferCloudHd)
        speakJob?.cancel()
        speakJob = scope.launch {
            val spoke = try {
                voiceSpeaker.speak(
                    rawText = reply,
                    voiceName = prefs.voiceName,
                    speed = prefs.voiceSpeed,
                    preferCloudHd = prefs.voicePreferCloudHd,
                    readingMode = readingMode,
                    currencyMode = prefs.voiceCurrencyMode,
                    synthesizeCloudStream = { spoken, voice, onChunk ->
                        viewModel.synthesizeVoiceReplyStream(spoken, voice, onChunk)
                    },
                    synthesizeCloud = { spoken, voice -> viewModel.synthesizeVoiceReply(spoken, voice) },
                    onSynthesizing = {
                        if (gen == generation) viewModel.setVoiceSpeaking(reply, isSynthesizing = true)
                    },
                    onPlaybackStarted = {
                        if (gen == generation) viewModel.setVoiceSpeaking(reply, isSynthesizing = false)
                    },
                    onInfo = { info ->
                        if (gen == generation) viewModel.setVoiceInfoBanner(info)
                    }
                )
            } catch (e: CancellationException) {
                throw e
            }
            if (!isActiveScreen || gen != generation) return@launch
            finishVoiceTurn(spoke, gen, allowAutoContinue)
        }
    }

    private fun finishVoiceTurn(spoke: Boolean, gen: Long, allowAutoContinue: Boolean) {
        viewModel.setVoiceIdle()
        val latest = viewModel.uiState.value
        if (spoke && allowAutoContinue && !latest.isVoiceMuted && latest.voiceMode == AiVoiceMode.CONVERSATION) {
            autoContinueJob?.cancel()
            autoContinueJob = scope.launch {
                delay(180L)
                if (isActiveScreen && gen == generation && viewModel.voiceState.value is AiVoiceState.Idle) {
                    ensureMicAndListen(fromAutoContinue = true)
                }
            }
        }
    }

    companion object {
        private const val VAD_STEP_MS = 50L
    }
}

@Composable
internal fun rememberAiVoiceSessionController(viewModel: AiChatViewModel): AiVoiceSessionController {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val controller = remember(context, viewModel) { AiVoiceSessionController(context, viewModel, scope) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = controller::onPermissionResult
    )
    controller.bindPermissionRequester { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
    DisposableEffect(controller) {
        onDispose { controller.release() }
    }
    return controller
}
