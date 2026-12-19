package com.qdash.presentation.ai.components

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Lightweight, high-clarity 16 kHz / 24 kbps mono AAC/M4A voice recorder used for:
 * 1. Streaming Gemini cloud transcription (MSA + Algerian Darja)
 * 2. Automatic seamless failover when Android's built-in SpeechRecognizer is unavailable or errors
 *
 * Uses VOICE_RECOGNITION -> VOICE_COMMUNICATION (hardware AEC/NS) -> MIC fallback,
 * transient exclusive audio focus, and non-blocking IO startup to prevent main-thread jank.
 */
class AiAudioRecorder(private val context: Context) {

    private val lock = Any()
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var focusRequest: AudioFocusRequest? = null

    @Volatile
    var isRecording: Boolean = false
        private set

    private val audioManager: AudioManager? by lazy {
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    suspend fun startAsync(): Result<Unit> = withContext(Dispatchers.IO) { start() }

    fun start(): Result<Unit> {
        val sources = listOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.MIC
        )
        var lastError: Exception? = null
        requestAudioFocus()
        for (source in sources) {
            releaseRecorderOnly()
            val file = File(context.cacheDir, "qdash_voice_${System.nanoTime()}.m4a")
            var mr: MediaRecorder? = null
            try {
                mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    MediaRecorder(context)
                } else {
                    @Suppress("DEPRECATION")
                    MediaRecorder()
                }
                mr.apply {
                    setAudioSource(source)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setAudioSamplingRate(16_000)
                    setAudioChannels(1)
                    setAudioEncodingBitRate(24_000)
                    setMaxDuration(45_000)
                    setOutputFile(file.absolutePath)
                    prepare()
                    start()
                }
                synchronized(lock) {
                    recorder = mr
                    outputFile = file
                    isRecording = true
                }
                return Result.success(Unit)
            } catch (e: Exception) {
                lastError = e
                runCatching { mr?.reset() }
                runCatching { mr?.release() }
                runCatching { file.delete() }
                synchronized(lock) {
                    recorder = null
                    outputFile = null
                    isRecording = false
                }
            }
        }
        abandonAudioFocus()
        return Result.failure(lastError ?: IllegalStateException("Unable to start MediaRecorder"))
    }

    fun readAmplitudeLevel(): Float {
        if (!isRecording) return 0f
        return try {
            val raw = synchronized(lock) { recorder?.maxAmplitude ?: 0 }
            (raw / 12_500f).coerceIn(0f, 1f)
        } catch (_: Exception) {
            0f
        }
    }

    suspend fun stopAndEncodeBase64(): String? = withContext(Dispatchers.IO) {
        val mr: MediaRecorder?
        val file: File?
        synchronized(lock) {
            mr = recorder
            file = outputFile
            recorder = null
            outputFile = null
            isRecording = false
        }
        abandonAudioFocus()
        if (mr == null || file == null) return@withContext null
        try {
            runCatching { mr.stop() }
            runCatching { mr.reset() }
            runCatching { mr.release() }
            if (!file.exists() || file.length() < MIN_AUDIO_BYTES) return@withContext null
            val bytes = file.readBytes()
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { file.delete() }
        }
    }

    fun cancel() {
        releaseRecorderOnly()
        abandonAudioFocus()
    }

    private fun releaseRecorderOnly() {
        val mr: MediaRecorder?
        val file: File?
        synchronized(lock) {
            isRecording = false
            mr = recorder
            file = outputFile
            recorder = null
            outputFile = null
        }
        if (mr != null) {
            runCatching { mr.stop() }
            runCatching { mr.reset() }
            runCatching { mr.release() }
        }
        if (file != null) {
            runCatching { file.delete() }
        }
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
        private const val MIN_AUDIO_BYTES = 700L
    }
}
