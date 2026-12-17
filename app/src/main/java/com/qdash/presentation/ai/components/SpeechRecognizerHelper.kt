package com.qdash.presentation.ai.components

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.qdash.domain.ai.AlgerianDialectGuide

class SpeechRecognizerHelper(private val context: Context) {

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false

    fun isAvailable(): Boolean = runCatching {
        SpeechRecognizer.isRecognitionAvailable(context)
    }.getOrDefault(false)

    fun startListening(
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
        onReadyForSpeech: () -> Unit = {},
        onPartialResult: (String) -> Unit = {},
        onEndOfSpeech: () -> Unit = {},
        onRmsChanged: (Float) -> Unit = {},
        onUnavailable: (() -> Unit)? = null
    ) {
        if (isListening) return

        if (!isAvailable()) {
            if (onUnavailable != null) onUnavailable()
            else onError("التعرف على الصوت غير متوفر على هذا الجهاز.")
            return
        }

        speechRecognizer?.destroy()
        speechRecognizer = null

        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    onReadyForSpeech()
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    // Android typically reports rmsdB in [-2, 10]
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    onRmsChanged(normalized)
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    isListening = false
                    onEndOfSpeech()
                }

                override fun onError(error: Int) {
                    isListening = false
                    val isServerDisconnected = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED
                    if ((error == SpeechRecognizer.ERROR_CLIENT || isServerDisconnected) && onUnavailable != null) {
                        onUnavailable()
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
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = AlgerianDialectGuide.pickBestTranscript(matches)
                    if (!best.isNullOrEmpty()) {
                        onResult(best)
                    } else {
                        onError("لم أسمع كلاماً واضحاً، حاول مجدداً")
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull()?.let(AlgerianDialectGuide::normalizeAsrTranscript)
                    if (!best.isNullOrEmpty()) {
                        onPartialResult(best)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-DZ")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-DZ")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1000L)
        }

        try {
            speechRecognizer?.startListening(intent)
            isListening = true
        } catch (e: Exception) {
            isListening = false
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
        }
    }

    fun cancel() {
        try {
            speechRecognizer?.cancel()
        } catch (e: Exception) {
            Log.e("SpeechRecognizerHelper", "Failed to cancel listening", e)
        } finally {
            isListening = false
        }
    }

    fun destroy() {
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
        isListening = false
    }
}
