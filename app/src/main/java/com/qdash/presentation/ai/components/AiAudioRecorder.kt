package com.qdash.presentation.ai.components

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Lightweight AAC/M4A voice recorder used for:
 * 1. Devices/emulators lacking Android's built-in SpeechRecognizer service (e.g. MuMu, Huawei)
 * 2. Users opting into high-accuracy Gemini Darija/Arabic transcription
 */
class AiAudioRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    @Volatile
    var isRecording: Boolean = false
        private set

    fun start(): Result<Unit> {
        val sources = listOf(MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC)
        var lastError: Exception? = null
        for (source in sources) {
            cancel()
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
                    setAudioEncodingBitRate(32_000)
                    setMaxDuration(45_000)
                    setOutputFile(file.absolutePath)
                    prepare()
                    start()
                }
                recorder = mr
                outputFile = file
                isRecording = true
                return Result.success(Unit)
            } catch (e: Exception) {
                lastError = e
                runCatching { mr?.reset() }
                runCatching { mr?.release() }
                runCatching { file.delete() }
                recorder = null
                outputFile = null
                isRecording = false
            }
        }
        return Result.failure(lastError ?: IllegalStateException("Unable to start MediaRecorder"))
    }

    fun readAmplitudeLevel(): Float {
        if (!isRecording) return 0f
        return try {
            val raw = recorder?.maxAmplitude ?: 0
            (raw / 14_000f).coerceIn(0f, 1f)
        } catch (_: Exception) {
            0f
        }
    }

    suspend fun stopAndEncodeBase64(): String? = withContext(Dispatchers.IO) {
        val mr = recorder
        val file = outputFile
        recorder = null
        outputFile = null
        isRecording = false
        if (mr == null || file == null) return@withContext null
        try {
            runCatching { mr.stop() }
            runCatching { mr.reset() }
            runCatching { mr.release() }
            if (!file.exists() || file.length() < 600L) return@withContext null
            val bytes = file.readBytes()
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { file.delete() }
        }
    }

    fun cancel() {
        isRecording = false
        val mr = recorder
        val file = outputFile
        recorder = null
        outputFile = null
        if (mr != null) {
            runCatching { mr.stop() }
            runCatching { mr.reset() }
            runCatching { mr.release() }
        }
        if (file != null) {
            runCatching { file.delete() }
        }
    }
}
