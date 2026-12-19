package com.qdash.domain.ai

import kotlin.math.max

/**
 * Pure-Kotlin adaptive Voice Activity Detector (VAD) with dynamic ambient noise-floor calibration
 * and hysteresis endpointing.
 *
 * Solves two common real-world voice input failures:
 * 1. Noisy rooms (TV, café, street, fan) never trap the mic open for 40 seconds.
 * 2. Soft-spoken users or low-gain phone microphones are still detected quickly and reliably.
 */
class VoiceActivityDetector(
    private val isConversationMode: Boolean,
    private val fromAutoContinue: Boolean = false,
    private val stepMs: Long = 50L,
    private val maxDurationMs: Long = 40_000L
) {
    enum class Action {
        CONTINUE,
        END_OF_SPEECH,
        TIMEOUT_NO_SPEECH
    }

    data class FrameResult(
        val action: Action,
        val speechDetected: Boolean,
        val isCurrentlySpeaking: Boolean,
        val visualLevel: Float,
        val elapsedMs: Long
    )

    private var noiseFloor: Float = INITIAL_NOISE_FLOOR
    private var calibratedFrames: Int = 0
    private var consecutiveActiveFrames: Int = 0
    private var activeSpeechFrames: Int = 0
    private var speechStartMs: Long = -1L
    private var quietMs: Long = 0L
    private var elapsedMs: Long = 0L

    var hasDetectedSpeech: Boolean = false
        private set

    var peakRms: Float = 0f
        private set

    private val noSpeechTimeoutMs: Long = when {
        fromAutoContinue -> 6_500L
        isConversationMode -> 12_000L
        else -> 16_000L
    }

    fun processFrame(rawRms: Float): FrameResult {
        val rms = rawRms.coerceIn(0f, 1f)
        if (rms > peakRms) peakRms = rms

        // Fast initial calibration of ambient room noise during the first ~200 ms,
        // ignoring frames >= IMMEDIATE_SPEECH_GUARD so speech starting immediately on frame 0
        // is never mistaken for background noise.
        if (calibratedFrames < CALIBRATION_FRAMES) {
            if (rms < IMMEDIATE_SPEECH_GUARD) {
                noiseFloor = if (calibratedFrames == 0) {
                    rms.coerceAtMost(MAX_CALIBRATION_FLOOR)
                } else {
                    (noiseFloor * 0.65f + rms.coerceAtMost(MAX_CALIBRATION_FLOOR) * 0.35f)
                }
            }
            calibratedFrames++
        }

        val onsetThreshold = (noiseFloor * 2.2f + ONSET_MARGIN).coerceIn(MIN_ONSET_THRESHOLD, MAX_ONSET_THRESHOLD)
        val releaseThreshold = (noiseFloor * 1.35f + RELEASE_MARGIN).coerceIn(MIN_RELEASE_THRESHOLD, onsetThreshold * 0.72f)

        val frameAboveOnset = rms >= onsetThreshold
        val frameAboveRelease = rms >= releaseThreshold

        val isSpeakingNow: Boolean
        if (!hasDetectedSpeech) {
            if (frameAboveOnset) {
                consecutiveActiveFrames++
                if (consecutiveActiveFrames >= REQUIRED_ONSET_FRAMES) {
                    hasDetectedSpeech = true
                    speechStartMs = (elapsedMs - stepMs).coerceAtLeast(0L)
                    activeSpeechFrames += consecutiveActiveFrames
                    quietMs = 0L
                }
            } else {
                consecutiveActiveFrames = 0
                // Slowly track ambient noise drift while waiting for speech.
                noiseFloor = (noiseFloor * 0.92f + rms.coerceAtMost(MAX_CALIBRATION_FLOOR) * 0.08f)
            }
            isSpeakingNow = hasDetectedSpeech
        } else {
            if (frameAboveRelease) {
                activeSpeechFrames++
                quietMs = 0L
                isSpeakingNow = true
            } else {
                quietMs += stepMs
                // Allow slow downward noise-floor adaptation during quiet gaps.
                if (rms < noiseFloor) {
                    noiseFloor = noiseFloor * 0.90f + rms * 0.10f
                }
                isSpeakingNow = false
            }
        }

        // Visual amplitude boosted relative to noise floor so soft voices still animate clearly.
        val relativeEnergy = max(0f, rms - noiseFloor * 0.85f)
        val visualLevel = (relativeEnergy / (1f - noiseFloor * 0.85f).coerceAtLeast(0.25f) * 1.45f)
            .coerceIn(0f, 1f)

        val currentElapsed = elapsedMs
        elapsedMs += stepMs

        val action = when {
            currentElapsed >= maxDurationMs -> {
                if (hasDetectedSpeech) Action.END_OF_SPEECH else Action.TIMEOUT_NO_SPEECH
            }
            !hasDetectedSpeech && currentElapsed >= noSpeechTimeoutMs -> {
                Action.TIMEOUT_NO_SPEECH
            }
            hasDetectedSpeech && quietMs >= silenceLimitMs(currentElapsed) -> {
                Action.END_OF_SPEECH
            }
            else -> Action.CONTINUE
        }

        return FrameResult(
            action = action,
            speechDetected = hasDetectedSpeech,
            isCurrentlySpeaking = isSpeakingNow,
            visualLevel = visualLevel,
            elapsedMs = currentElapsed
        )
    }

    /**
     * Returns true if enough speech energy was captured to justify a cloud STT request
     * when the user manually taps Stop.
     */
    fun hasMeaningfulSpeech(): Boolean =
        hasDetectedSpeech || (activeSpeechFrames >= 1 && peakRms >= MIN_ONSET_THRESHOLD)

    private fun silenceLimitMs(currentElapsedMs: Long): Long {
        val spokenDuration = if (speechStartMs >= 0L) {
            (currentElapsedMs - speechStartMs - quietMs).coerceAtLeast(0L)
        } else {
            activeSpeechFrames * stepMs
        }
        return if (isConversationMode) {
            when {
                spokenDuration < 550L -> 900L
                spokenDuration < 2_200L -> 700L
                else -> 620L
            }
        } else {
            // Dictation allows slightly longer thinking pauses mid-sentence while still auto-stopping.
            when {
                spokenDuration < 700L -> 1_450L
                else -> 1_150L
            }
        }
    }

    companion object {
        private const val INITIAL_NOISE_FLOOR = 0.03f
        private const val CALIBRATION_FRAMES = 4
        private const val IMMEDIATE_SPEECH_GUARD = 0.20f
        private const val MAX_CALIBRATION_FLOOR = 0.18f
        private const val ONSET_MARGIN = 0.038f
        private const val RELEASE_MARGIN = 0.016f
        private const val MIN_ONSET_THRESHOLD = 0.075f
        private const val MAX_ONSET_THRESHOLD = 0.45f
        private const val MIN_RELEASE_THRESHOLD = 0.042f
        private const val REQUIRED_ONSET_FRAMES = 2
    }
}
