package com.qdash.presentation.ai.components

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.qdash.domain.ai.AlgerianDialectGuide

/**
 * Low-latency, resilient wrapper around Android's SpeechRecognizer tuned for BOTH
 * Modern Standard Arabic (الفصحى) and Algerian Darja (ar-DZ).
 *
 * Key optimizations:
 * - Pre-warmed recognizer instance reuse across turns (avoids 300-500 ms re-bind lag)
 * - Confidence-aware N-best ranking via [AlgerianDialectGuide.pickBestTranscript]
 * - Zero-loss partial recovery when recognizer times out or drops after streaming live words
 * - Automatic locale fallback (`ar-DZ` -> `ar`) on devices missing an explicit `ar-DZ` pack
 * - Exclusive transient audio focus during capture so background audio does not bleed into ASR
 */
class SpeechRecognizerHelper(private val context: Context) {

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private var activeLocale = LOCALE_ALGERIAN
    private var retriedGenericArabicThisTurn = false
    private var latestPartial = ""
    private var focusRequest: AudioFocusRequest? = null

    private val audioManager: AudioManager? by lazy {
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    fun isAvailable(): Boolean = runCatching {
        SpeechRecognizer.isRecognitionAvailable(context)
    }.getOrDefault(false)

    /**
     * Pre-creates and binds the Android SpeechRecognizer service on the main thread
     * so the very first mic tap begins capturing almost instantaneously.
     */
    fun warmUp() {
        if (speechRecognizer != null || !isAvailable()) return
        runCatching {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context)
        }
    }

    fun latestPartialTranscript(): String = latestPartial

    fun startListening(
        isConversationMode: Boolean = true,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
        onReadyForSpeech: () -> Unit = {},
        onBeginningOfSpeech: () -> Unit = {},
        onPartialResult: (String) -> Unit = {},
        onEndOfSpeech: () -> Unit = {},
        onRmsChanged: (Float) -> Unit = {},
        onSilentTimeout: (() -> Unit)? = null,
        onUnavailable: (() -> Unit)? = null
    ) {
        if (isListening) return

        if (!isAvailable()) {
            if (onUnavailable != null) onUnavailable()
            else onError("التعرف على الصوت غير متوفر على هذا الجهاز.")
            return
        }

        retriedGenericArabicThisTurn = false
        latestPartial = ""
        startInternal(
            locale = activeLocale,
            isConversationMode = isConversationMode,
            onResult = onResult,
            onError = onError,
            onReadyForSpeech = onReadyForSpeech,
            onBeginningOfSpeech = onBeginningOfSpeech,
            onPartialResult = onPartialResult,
            onEndOfSpeech = onEndOfSpeech,
            onRmsChanged = onRmsChanged,
            onSilentTimeout = onSilentTimeout,
            onUnavailable = onUnavailable
        )
    }

    private fun startInternal(
        locale: String,
        isConversationMode: Boolean,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
        onReadyForSpeech: () -> Unit,
        onBeginningOfSpeech: () -> Unit,
        onPartialResult: (String) -> Unit,
        onEndOfSpeech: () -> Unit,
        onRmsChanged: (Float) -> Unit,
        onSilentTimeout: (() -> Unit)?,
        onUnavailable: (() -> Unit)?
    ) {
        val recognizer = speechRecognizer ?: runCatching {
            SpeechRecognizer.createSpeechRecognizer(context)
        }.getOrNull()?.also { speechRecognizer = it }

        if (recognizer == null) {
            if (onUnavailable != null) onUnavailable()
            else onError("تعذّر تشغيل خدمة التعرف على الصوت.")
            return
        }

        requestAudioFocus()
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                onReadyForSpeech()
            }

            override fun onBeginningOfSpeech() {
                onBeginningOfSpeech()
            }

            override fun onRmsChanged(rmsdB: Float) {
                // Android typically reports rmsdB in [-2, 10]
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                onRmsChanged(normalized)
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                isListening = false
                abandonAudioFocus()
                onEndOfSpeech()
            }

            override fun onError(error: Int) {
                isListening = false
                abandonAudioFocus()

                val recoveredPartial = latestPartial.takeIf { !AlgerianDialectGuide.isLowQualityTranscript(it) }
                val isRecoverableDrop = error == SpeechRecognizer.ERROR_NO_MATCH ||
                    error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                    error == SpeechRecognizer.ERROR_NETWORK ||
                    error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT
                if (isRecoverableDrop && recoveredPartial != null) {
                    latestPartial = ""
                    onResult(recoveredPartial)
                    return
                }

                // Some Android 13+ OEMs lack an explicit ar-DZ pack; auto-retry once with generic Arabic ("ar").
                val isLanguageUnsupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                        error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)
                if (isLanguageUnsupported && !retriedGenericArabicThisTurn && locale != LOCALE_ARABIC_FALLBACK) {
                    retriedGenericArabicThisTurn = true
                    activeLocale = LOCALE_ARABIC_FALLBACK
                    startInternal(
                        locale = LOCALE_ARABIC_FALLBACK,
                        isConversationMode = isConversationMode,
                        onResult = onResult,
                        onError = onError,
                        onReadyForSpeech = onReadyForSpeech,
                        onBeginningOfSpeech = onBeginningOfSpeech,
                        onPartialResult = onPartialResult,
                        onEndOfSpeech = onEndOfSpeech,
                        onRmsChanged = onRmsChanged,
                        onSilentTimeout = onSilentTimeout,
                        onUnavailable = onUnavailable
                    )
                    return
                }

                val isServerDisconnected = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED
                val shouldResetRecognizer = error == SpeechRecognizer.ERROR_CLIENT ||
                    error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                    isServerDisconnected
                if (shouldResetRecognizer) {
                    resetRecognizerInstance()
                }

                val shouldFallbackToCloud = isServerDisconnected ||
                    isLanguageUnsupported ||
                    error == SpeechRecognizer.ERROR_CLIENT ||
                    error == SpeechRecognizer.ERROR_SERVER ||
                    error == SpeechRecognizer.ERROR_AUDIO ||
                    error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                if (shouldFallbackToCloud && onUnavailable != null) {
                    onUnavailable()
                    return
                }

                if ((error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT || error == SpeechRecognizer.ERROR_NO_MATCH) &&
                    onSilentTimeout != null
                ) {
                    onSilentTimeout()
                    return
                }

                val message = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "خطأ في تسجيل الصوت"
                    SpeechRecognizer.ERROR_CLIENT -> "تعذّر الاتصال بخدمة التعرف على الصوت"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "صلاحية الميكروفون مطلوبة"
                    SpeechRecognizer.ERROR_NETWORK -> "خطأ في الاتصال بالشبكة"
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "انتهت مهلة الاتصال بالشبكة"
                    SpeechRecognizer.ERROR_NO_MATCH -> "لم أسمع كلاماً واضحاً، حاول مجدداً"
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "خدمة الصوت مشغولة حالياً، حاول بعد لحظة"
                    SpeechRecognizer.ERROR_SERVER -> "خطأ مؤقت من خادم الصوت"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "لم يتم التقاط صوت، اضغط وحاول مجدداً"
                    else -> "تعذّر التعرف على الصوت حالياً"
                }
                onError(message)
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                abandonAudioFocus()
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val confidences = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                val best = AlgerianDialectGuide.pickBestTranscript(matches, confidences)
                    ?: latestPartial.takeIf { !AlgerianDialectGuide.isLowQualityTranscript(it) }
                latestPartial = ""
                if (!best.isNullOrEmpty()) {
                    onResult(best)
                } else {
                    onError("لم أسمع كلاماً واضحاً، حاول مجدداً")
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val best = AlgerianDialectGuide.pickBestTranscript(matches)
                if (!best.isNullOrEmpty()) {
                    latestPartial = best
                    onPartialResult(best)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, locale)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            if (isConversationMode) {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 900L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 850L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 600L)
            } else {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1200L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1250L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 850L)
            }
        }

        try {
            recognizer.startListening(intent)
            isListening = true
        } catch (e: Exception) {
            isListening = false
            abandonAudioFocus()
            resetRecognizerInstance()
            Log.e("SpeechRecognizerHelper", "Failed to start listening", e)
            if (onUnavailable != null) onUnavailable()
            else onError("فشل بدء الاستماع: ${e.localizedMessage ?: "خطأ غير متوقع"}")
        }
    }

    fun stopListening() {
        if (!isListening) return
        try {
            speechRecognizer?.stopListening()
        } catch (e: Exception) {
            Log.e("SpeechRecognizerHelper", "Failed to stop listening", e)
        } finally {
            isListening = false
            abandonAudioFocus()
        }
    }

    fun cancel() {
        latestPartial = ""
        try {
            speechRecognizer?.cancel()
        } catch (e: Exception) {
            Log.e("SpeechRecognizerHelper", "Failed to cancel listening", e)
        } finally {
            isListening = false
            abandonAudioFocus()
        }
    }

    fun destroy() {
        latestPartial = ""
        abandonAudioFocus()
        resetRecognizerInstance()
        isListening = false
    }

    private fun resetRecognizerInstance() {
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
    }

    private fun requestAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .build()
                focusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            }
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        }
    }

    companion object {
        private const val LOCALE_ALGERIAN = "ar-DZ"
        private const val LOCALE_ARABIC_FALLBACK = "ar"
    }
}
