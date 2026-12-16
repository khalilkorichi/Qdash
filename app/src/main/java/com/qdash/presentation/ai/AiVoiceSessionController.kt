package com.qdash.presentation.ai

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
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
    private val speechHelper = SpeechRecognizerHelper(context)
    private val audioRecorder = AiAudioRecorder(context)
    private val voiceSpeaker = AiVoiceSpeaker(context)

    private var rmsPollJob: Job? = null
    private var transcribeJob: Job? = null
    private var speakJob: Job? = null
    private var autoContinueJob: Job? = null
    private var usingCloudStt = false
    private var pendingAutoContinue = false
    private var isActiveScreen = true
    private var generation = 0L

    private var requestMicPermission: (() -> Unit)? = null

    val isDeviceSttAvailable: Boolean get() = speechHelper.isAvailable()

    fun bindPermissionRequester(requester: () -> Unit) {
        requestMicPermission = requester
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
                // Barge-in: immediately interrupt playback and listen
                stopAudioAndJobs()
                pendingAutoContinue = false
                requestMicPermission?.invoke()
            }
            AiVoiceState.Processing, is AiVoiceState.Thinking -> {
                stopAudioAndJobs()
                viewModel.stopGenerating()
                viewModel.setVoiceIdle()
            }
            AiVoiceState.Idle, is AiVoiceState.Transcribed, is AiVoiceState.Error -> {
                pendingAutoContinue = false
                requestMicPermission?.invoke()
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
                val silentTimeoutMs = if (fromAutoContinue) 7_500L else 15_000L
                viewModel.startVoiceListening(clearExistingText = isConversation, usingCloudFallback = true)
                rmsPollJob?.cancel()
                rmsPollJob = scope.launch {
                    var peakRms = 0f
                    var quietMs = 0L
                    var elapsedMs = 0L
                    val stepMs = 100L
                    while (isActive && gen == generation && audioRecorder.isRecording) {
                        val rms = audioRecorder.readAmplitudeLevel()
                        viewModel.updateVoiceRms(rms)
                        if (rms > peakRms) peakRms = rms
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
                                if (quietMs >= 1_800L) {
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
        val text = rawText.trim()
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
        val gen = ++generation
        viewModel.sendVoiceConversationTurn(spokenText) { reply ->
            if (!isActiveScreen || gen != generation) return@sendVoiceConversationTurn
            val state = viewModel.uiState.value
            if (state.isVoiceMuted || state.voiceMode != AiVoiceMode.CONVERSATION) {
                viewModel.setVoiceIdle()
            } else {
                speakReply(reply, gen, allowAutoContinue = state.voiceAutoContinue)
            }
        }
    }

    private fun speakReply(reply: String, gen: Long, allowAutoContinue: Boolean) {
        val prefs = viewModel.uiState.value
        viewModel.setVoiceSpeaking(replyText = reply, isSynthesizing = prefs.voicePreferCloudHd)
        speakJob?.cancel()
        speakJob = scope.launch {
            var spoke = false
            try {
                spoke = voiceSpeaker.speak(
                    rawText = reply,
                    voiceName = prefs.voiceName,
                    speed = prefs.voiceSpeed,
                    preferCloudHd = prefs.voicePreferCloudHd,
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
            viewModel.setVoiceIdle()
            val latest = viewModel.uiState.value
            if (spoke && allowAutoContinue && !latest.isVoiceMuted && latest.voiceMode == AiVoiceMode.CONVERSATION) {
                autoContinueJob?.cancel()
                autoContinueJob = scope.launch {
                    delay(450L)
                    if (isActiveScreen && gen == generation && viewModel.voiceState.value is AiVoiceState.Idle) {
                        pendingAutoContinue = true
                        requestMicPermission?.invoke()
                    }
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
