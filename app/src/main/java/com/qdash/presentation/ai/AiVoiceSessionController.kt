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
import com.qdash.domain.ai.AlgerianDialectGuide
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

    private var rmsPollJob: Job? = null
    private var transcribeJob: Job? = null
    private var speakJob: Job? = null
    private var autoContinueJob: Job? = null
    private var activeStreamSession: AiVoiceSpeaker.VoiceStreamSession? = null
    private var usingCloudStt = false
    private var pendingAutoContinue = false
    private var isActiveScreen = true
    private var generation = 0L

    private var requestMicPermission: (() -> Unit)? = null

    init {
        viewModel.warmUpAi()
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
            is AiVoiceState.Listening -> stopListeningAndProcess()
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
        rmsPollJob?.cancel()
        rmsPollJob = null
        transcribeJob?.cancel()
        transcribeJob = null
        activeStreamSession?.cancel()
        activeStreamSession = null
        speakJob?.cancel()
        speakJob = null
        autoContinueJob?.cancel()
        autoContinueJob = null
        speechHelper.cancel()
        audioRecorder.cancel()
        voiceSpeaker.stop()
        usingCloudStt = false
    }

    private fun beginListening(fromAutoContinue: Boolean = false) {
        if (!isActiveScreen) return
        stopAudioAndJobs()
        val gen = ++generation
        val preferCloud = viewModel.uiState.value.voicePreferCloudStt
        if (preferCloud || !speechHelper.isAvailable()) {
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
            onReadyForSpeech = {
                if (gen == generation) {
                    viewModel.startVoiceListening(clearExistingText = false, usingCloudFallback = false)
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
                if (gen == generation) handleTranscriptReady(text, gen)
            },
            onError = { message ->
                if (gen == generation) viewModel.setVoiceError(message, canRetry = true)
            },
            onUnavailable = {
                if (gen == generation) startCloudListening(gen, fromAutoContinue)
            }
        )
    }

    private fun startCloudListening(gen: Long, fromAutoContinue: Boolean) {
        audioRecorder.start().fold(
            onSuccess = {
                usingCloudStt = true
                val isConversation = viewModel.uiState.value.voiceMode == AiVoiceMode.CONVERSATION
                val silentTimeoutMs = if (fromAutoContinue) 7_000L else 14_000L
                viewModel.startVoiceListening(clearExistingText = isConversation, usingCloudFallback = true)
                rmsPollJob?.cancel()
                rmsPollJob = scope.launch {
                    var peakRms = 0f
                    var speechStartMs = -1L
                    var quietMs = 0L
                    var elapsedMs = 0L
                    val stepMs = 50L
                    while (isActive && gen == generation && audioRecorder.isRecording) {
                        val rms = audioRecorder.readAmplitudeLevel()
                        viewModel.updateVoiceRms(rms)
                        if (rms > peakRms) peakRms = rms
                        if (speechStartMs < 0L && rms > 0.14f) speechStartMs = elapsedMs
                        if (elapsedMs >= 40_000L) {
                            if (peakRms > 0.14f) stopListeningAndProcess()
                            else {
                                stopAudioAndJobs()
                                viewModel.setVoiceIdle()
                            }
                            break
                        }
                        if (peakRms <= 0.14f && elapsedMs >= silentTimeoutMs) {
                            stopAudioAndJobs()
                            viewModel.setVoiceIdle()
                            break
                        }
                        if (isConversation && peakRms > 0.14f) {
                            if (rms < 0.06f) {
                                quietMs += stepMs
                                val spokenDuration = if (speechStartMs >= 0L) elapsedMs - speechStartMs else elapsedMs
                                val silenceLimitMs = if (spokenDuration < 600L) 1_300L else 1_050L
                                if (quietMs >= silenceLimitMs) {
                                    stopListeningAndProcess()
                                    break
                                }
                            } else {
                                quietMs = 0L
                            }
                        }
                        delay(stepMs)
                        elapsedMs += stepMs
                    }
                }
            },
            onFailure = {
                usingCloudStt = false
                viewModel.setVoiceError("تعذّر بدء تسجيل الميكروفون.", canRetry = true)
            }
        )
    }

    private fun stopListeningAndProcess() {
        val gen = generation
        rmsPollJob?.cancel()
        rmsPollJob = null
        if (usingCloudStt) {
            usingCloudStt = false
            viewModel.setVoiceProcessing()
            transcribeJob?.cancel()
            transcribeJob = scope.launch {
                val b64 = audioRecorder.stopAndEncodeBase64()
                if (gen != generation) return@launch
                if (b64.isNullOrBlank()) {
                    viewModel.setVoiceError("التسجيل قصير جداً، اضغط وحاول مجدداً.", canRetry = true)
                    return@launch
                }
                viewModel.transcribeAudioClip(b64).fold(
                    onSuccess = { spoken ->
                        if (gen != generation) return@fold
                        if (spoken.isBlank()) {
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
