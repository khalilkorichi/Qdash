package com.qdash.presentation.ai.components

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.qdash.domain.ai.AiSpeechTextFormatter
import com.qdash.domain.repository.AiSynthesizedAudio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Hybrid Arabic voice speaker:
 * 1. Primary (optional HD): Gemini natural TTS (`audio/wav`) played via MediaPlayer with assistant AudioFocus.
 * 2. Automatic fallback: Android on-device `TextToSpeech` (ar-DZ -> ar-SA -> ar-EG -> ar).
 * Guarantees safe cleanup of temporary files, instant barge-in interruption, and zero crashes when TTS is absent.
 */
class AiVoiceSpeaker(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var mediaPlayer: MediaPlayer? = null
    private var activeTempFile: File? = null
    private var tts: TextToSpeech? = null
    private var ttsInitialized = false
    private var focusRequest: AudioFocusRequest? = null

    suspend fun speak(
        rawText: String,
        voiceName: String = "Kore",
        speed: Float = 1.0f,
        preferCloudHd: Boolean = true,
        synthesizeCloud: (suspend (String, String) -> Result<AiSynthesizedAudio>)? = null,
        onSynthesizing: () -> Unit = {},
        onPlaybackStarted: () -> Unit = {},
        onInfo: (String?) -> Unit = {}
    ): Boolean {
        stop()
        val spoken = AiSpeechTextFormatter.toSpokenArabic(rawText)
        if (spoken.isBlank()) return false

        requestAudioFocus()
        try {
            if (preferCloudHd && synthesizeCloud != null) {
                onSynthesizing()
                val cloudResult = synthesizeCloud(spoken, voiceName)
                val audio = cloudResult.getOrNull()
                if (audio != null && audio.bytes.isNotEmpty()) {
                    val played = playAudioBytes(audio, speed, onPlaybackStarted)
                    if (played) return true
                }
            }

            val nativePlayed = speakWithDeviceTts(spoken, speed, onPlaybackStarted)
            if (nativePlayed) {
                if (preferCloudHd && synthesizeCloud != null) {
                    onInfo("تم استخدام صوت الجهاز تلقائياً.")
                }
                return true
            }

            onInfo("تعذّر تشغيل الصوت حالياً — تم عرض الرد نصياً.")
            return false
        } catch (e: CancellationException) {
            stop()
            throw e
        } finally {
            cleanupMediaPlayer()
            abandonAudioFocus()
        }
    }

    private suspend fun playAudioBytes(
        audio: AiSynthesizedAudio,
        speed: Float,
        onPlaybackStarted: () -> Unit
    ): Boolean {
        val ext = if (audio.mimeType.contains("mpeg") || audio.mimeType.contains("mp3")) "mp3" else "wav"
        val file = withContext(Dispatchers.IO) {
            File(context.cacheDir, "qdash_tts_${System.nanoTime()}.$ext").apply {
                writeBytes(audio.bytes)
            }
        }
        activeTempFile = file

        return withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                val player = MediaPlayer()
                mediaPlayer = player
                cont.invokeOnCancellation {
                    cleanupMediaPlayer()
                }
                try {
                    player.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    player.setDataSource(file.absolutePath)
                    player.setOnPreparedListener { mp ->
                        if (speed != 1.0f) {
                            runCatching {
                                mp.playbackParams = PlaybackParams().setSpeed(speed.coerceIn(0.75f, 1.5f))
                            }
                        }
                        onPlaybackStarted()
                        mp.start()
                    }
                    player.setOnCompletionListener {
                        cleanupMediaPlayer()
                        if (cont.isActive) cont.resume(true)
                    }
                    player.setOnErrorListener { _, _, _ ->
                        cleanupMediaPlayer()
                        if (cont.isActive) cont.resume(false)
                        true
                    }
                    player.prepareAsync()
                } catch (_: Exception) {
                    cleanupMediaPlayer()
                    if (cont.isActive) cont.resume(false)
                }
            }
        }
    }

    private suspend fun speakWithDeviceTts(
        spoken: String,
        speed: Float,
        onPlaybackStarted: () -> Unit
    ): Boolean {
        val engine = ensureTtsInitialized() ?: return false
        val locales = listOf(
            Locale.forLanguageTag("ar-DZ"),
            Locale.forLanguageTag("ar-SA"),
            Locale.forLanguageTag("ar-EG"),
            Locale.forLanguageTag("ar")
        )
        var picked = false
        for (loc in locales) {
            val res = runCatching { engine.isLanguageAvailable(loc) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (res >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = loc
                picked = true
                break
            }
        }
        if (!picked) return false

        engine.setSpeechRate(speed.coerceIn(0.75f, 1.4f))
        val chunks = AiSpeechTextFormatter.splitIntoChunks(spoken)
        if (chunks.isEmpty()) return false

        return suspendCancellableCoroutine { cont ->
            val batchId = System.nanoTime()
            val lastId = "qdash_${batchId}_${chunks.lastIndex}"
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    if (utteranceId == "qdash_${batchId}_0") {
                        onPlaybackStarted()
                    }
                }

                override fun onDone(utteranceId: String?) {
                    if (utteranceId == lastId && cont.isActive) {
                        cont.resume(true)
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (cont.isActive) cont.resume(false)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    if (cont.isActive) cont.resume(false)
                }
            })
            cont.invokeOnCancellation {
                runCatching { engine.stop() }
            }
            chunks.forEachIndexed { index, chunk ->
                val mode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                engine.speak(chunk, mode, null, "qdash_${batchId}_$index")
            }
        }
    }

    private suspend fun ensureTtsInitialized(): TextToSpeech? {
        if (ttsInitialized && tts != null) return tts
        return withTimeoutOrNull(3_000L) {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine { cont ->
                    var instance: TextToSpeech? = null
                    instance = try {
                        TextToSpeech(context.applicationContext) { status ->
                            if (status == TextToSpeech.SUCCESS && instance != null) {
                                tts = instance
                                ttsInitialized = true
                                if (cont.isActive) cont.resume(instance)
                            } else {
                                if (cont.isActive) cont.resume(null)
                            }
                        }
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(null)
                        null
                    }
                }
            }
        }
    }

    fun stop() {
        cleanupMediaPlayer()
        runCatching { tts?.stop() }
        abandonAudioFocus()
    }

    fun release() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
        ttsInitialized = false
    }

    private fun cleanupMediaPlayer() {
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.reset() }
            runCatching { mp.release() }
        }
        val f = activeTempFile
        activeTempFile = null
        if (f != null) {
            runCatching { f.delete() }
        }
    }

    private fun requestAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .build()
            focusRequest = req
            runCatching { am.requestAudioFocus(req) }
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            }
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { runCatching { am.abandonAudioFocusRequest(it) } }
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            runCatching { am.abandonAudioFocus(null) }
        }
    }
}
