package com.qdash.presentation.ai.components

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.qdash.domain.ai.AiSpeechReadingMode
import com.qdash.domain.ai.AiSpeechTextFormatter
import com.qdash.domain.ai.AiSpokenCurrencyMode
import com.qdash.domain.repository.AiSynthesizedAudio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume

typealias CloudTtsStreamer = suspend (
    text: String,
    voiceName: String,
    onAudioChunk: suspend (bytes: ByteArray, mimeType: String) -> Unit
) -> Result<Unit>

/**
 * Low-latency hybrid Arabic voice speaker:
 * 1. Primary (streaming HD): Gemini SSE PCM16LE (`audio/l16; rate=24000`) streamed directly into
 *    a shared `AudioTrack` (`MODE_STREAM`) so playback begins in ~300–430 ms (0 ms on LRU hit).
 * 2. Fallback (single-shot HD): WAV/MP3 bytes played via `MediaPlayer` or stripped-WAV `AudioTrack`.
 * 3. Automatic fallback: Android on-device `TextToSpeech` (ar-DZ -> ar-SA -> ar-EG -> ar).
 * Guarantees gapless multi-sentence playback, instant barge-in interruption, and clean release.
 */
class AiVoiceSpeaker(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val playerLock = Any()
    private val playbackToken = AtomicLong(0L)

    private var audioTrack: AudioTrack? = null
    private var audioTrackSampleRate = 0
    private var audioTrackSpeed = 1.0f
    private var audioTrackStarted = false
    private var audioTrackWrittenFrames = 0L

    private var mediaPlayer: MediaPlayer? = null
    private var activeTempFile: File? = null
    private var tts: TextToSpeech? = null
    private var ttsInitialized = false
    private var focusRequest: AudioFocusRequest? = null

    fun warmUpDeviceTts(scope: CoroutineScope) {
        if (ttsInitialized && tts != null) return
        scope.launch { ensureTtsInitialized() }
    }

    suspend fun speak(
        rawText: String,
        voiceName: String = "Kore",
        speed: Float = 1.0f,
        preferCloudHd: Boolean = true,
        readingMode: AiSpeechReadingMode = AiSpeechReadingMode.FOCUSED,
        currencyMode: AiSpokenCurrencyMode = AiSpokenCurrencyMode.CENTIME,
        synthesizeCloudStream: CloudTtsStreamer? = null,
        synthesizeCloud: (suspend (String, String) -> Result<AiSynthesizedAudio>)? = null,
        onSynthesizing: () -> Unit = {},
        onPlaybackStarted: () -> Unit = {},
        onInfo: (String?) -> Unit = {}
    ): Boolean {
        stop()
        val spoken = AiSpeechTextFormatter.toSpokenArabic(
            markdown = rawText,
            mode = readingMode,
            fallbackToRawIfEmpty = true,
            currencyMode = currencyMode
        )
        if (spoken.isBlank()) return false

        val chunks = AiSpeechTextFormatter.splitForStreaming(
            spokenText = spoken,
            firstChunkMaxChars = FIRST_CLOUD_CHUNK_CHARS,
            nextChunkMaxChars = NEXT_CLOUD_CHUNK_CHARS
        )
        if (chunks.isEmpty()) return false

        val token = playbackToken.incrementAndGet()
        val startedFlag = AtomicBoolean(false)
        val notifyStarted: () -> Unit = {
            if (startedFlag.compareAndSet(false, true) && playbackToken.get() == token) {
                postMain(onPlaybackStarted)
            }
        }
        requestAudioFocus()
        try {
            var cloudDisabled = !preferCloudHd
            var spokeAny = false
            var fallbackNoticeShown = false
            val hasCloudProvider = preferCloudHd && (synthesizeCloudStream != null || synthesizeCloud != null)
            if (hasCloudProvider) postMain(onSynthesizing)

            for (chunk in chunks) {
                if (playbackToken.get() != token) break
                var playedChunk = false
                if (!cloudDisabled && synthesizeCloudStream != null) {
                    playedChunk = streamSingleUtterance(
                        spoken = chunk,
                        voiceName = voiceName,
                        speed = speed,
                        token = token,
                        synthesizeCloudStream = synthesizeCloudStream,
                        onPlaybackStarted = notifyStarted
                    )
                } else if (!cloudDisabled && synthesizeCloud != null && playbackToken.get() == token) {
                    val audio = synthesizeCloud(chunk, voiceName).getOrNull()
                    if (audio != null && audio.bytes.isNotEmpty() && playbackToken.get() == token) {
                        playedChunk = playSingleAudio(audio, speed, token, notifyStarted)
                    }
                }
                if (!playedChunk && playbackToken.get() == token) {
                    cloudDisabled = true
                    drainAudioTrack(token)
                    cleanupAudioTrack()
                    playedChunk = speakWithDeviceTts(chunk, speed, notifyStarted)
                    if (playedChunk && hasCloudProvider && !fallbackNoticeShown) {
                        fallbackNoticeShown = true
                        postMain { onInfo("تم استخدام صوت الجهاز تلقائياً.") }
                    }
                }
                if (playedChunk) spokeAny = true
            }

            if (spokeAny) {
                if (playbackToken.get() == token) drainAudioTrack(token)
                return true
            }

            if (playbackToken.get() == token) {
                postMain { onInfo("تعذّر تشغيل الصوت حالياً — تم عرض الرد نصياً.") }
            }
            return false
        } catch (e: CancellationException) {
            stop()
            throw e
        } finally {
            cleanupAudioTrack()
            cleanupMediaPlayer()
            abandonAudioFocus()
        }
    }

    /**
     * Opens a pipelined multi-sentence streaming playback session backed by a shared gapless
     * `AudioTrack`. Call [VoiceStreamSession.enqueue] as soon as each sentence finishes streaming
     * from the LLM, then [VoiceStreamSession.finishInput] and [VoiceStreamSession.awaitCompletion].
     */
    fun openStreamSession(
        scope: CoroutineScope,
        voiceName: String = "Kore",
        speed: Float = 1.0f,
        preferCloudHd: Boolean = true,
        readingMode: AiSpeechReadingMode = AiSpeechReadingMode.FOCUSED,
        currencyMode: AiSpokenCurrencyMode = AiSpokenCurrencyMode.CENTIME,
        synthesizeCloudStream: CloudTtsStreamer? = null,
        synthesizeCloud: (suspend (String, String) -> Result<AiSynthesizedAudio>)? = null,
        onPlaybackStarted: () -> Unit = {},
        onInfo: (String?) -> Unit = {}
    ): VoiceStreamSession {
        stop()
        val token = playbackToken.incrementAndGet()
        val session = VoiceStreamSession(
            scope = scope,
            token = token,
            voiceName = voiceName,
            speed = speed,
            preferCloudHd = preferCloudHd,
            readingMode = readingMode,
            currencyMode = currencyMode,
            synthesizeCloudStream = synthesizeCloudStream,
            synthesizeCloud = synthesizeCloud,
            onPlaybackStarted = onPlaybackStarted,
            onInfo = onInfo
        )
        session.start()
        return session
    }

    inner class VoiceStreamSession internal constructor(
        private val scope: CoroutineScope,
        private val token: Long,
        private val voiceName: String,
        private val speed: Float,
        private val preferCloudHd: Boolean,
        private val readingMode: AiSpeechReadingMode,
        private val currencyMode: AiSpokenCurrencyMode,
        private val synthesizeCloudStream: CloudTtsStreamer?,
        private val synthesizeCloud: (suspend (String, String) -> Result<AiSynthesizedAudio>)?,
        private val onPlaybackStarted: () -> Unit,
        private val onInfo: (String?) -> Unit
    ) {
        private val queue = Channel<String>(Channel.UNLIMITED)
        private val startedFlag = AtomicBoolean(false)
        private val enqueuedFlag = AtomicBoolean(false)
        private val cloudFallbackNoticeShown = AtomicBoolean(false)
        @Volatile
        private var cloudDisabledForSession = !preferCloudHd
        @Volatile
        private var spokeAny = false
        private var workerJob: Job? = null

        val hasEnqueuedAny: Boolean get() = enqueuedFlag.get()
        val hasPlaybackStarted: Boolean get() = startedFlag.get()

        internal fun start() {
            workerJob = scope.launch(Dispatchers.IO) {
                var focusAcquired = false
                val notifyStarted: () -> Unit = {
                    if (startedFlag.compareAndSet(false, true) && playbackToken.get() == token) {
                        postMain(onPlaybackStarted)
                    }
                }
                try {
                    for (spoken in queue) {
                        if (playbackToken.get() != token) break
                        if (spoken.isBlank()) continue
                        if (!focusAcquired) {
                            requestAudioFocus()
                            focusAcquired = true
                        }
                        var playedSentence = false
                        if (!cloudDisabledForSession && synthesizeCloudStream != null) {
                            playedSentence = streamSingleUtterance(
                                spoken = spoken,
                                voiceName = voiceName,
                                speed = speed,
                                token = token,
                                synthesizeCloudStream = synthesizeCloudStream,
                                onPlaybackStarted = notifyStarted
                            )
                        } else if (!cloudDisabledForSession && synthesizeCloud != null) {
                            val audio = synthesizeCloud(spoken, voiceName).getOrNull()
                            if (audio != null && audio.bytes.isNotEmpty() && playbackToken.get() == token) {
                                playedSentence = playSingleAudio(audio, speed, token, notifyStarted)
                            }
                        }

                        if (!playedSentence && playbackToken.get() == token) {
                            cloudDisabledForSession = true
                            drainAudioTrack(token)
                            cleanupAudioTrack()
                            val nativePlayed = speakWithDeviceTts(spoken, speed, notifyStarted)
                            if (nativePlayed) {
                                playedSentence = true
                                if (preferCloudHd && (synthesizeCloudStream != null || synthesizeCloud != null) &&
                                    cloudFallbackNoticeShown.compareAndSet(false, true)
                                ) {
                                    postMain { onInfo("تم استخدام صوت الجهاز تلقائياً.") }
                                }
                            }
                        }
                        if (playedSentence) spokeAny = true
                    }
                    if (playbackToken.get() == token && spokeAny) {
                        drainAudioTrack(token)
                    }
                } catch (e: CancellationException) {
                    throw e
                } finally {
                    if (playbackToken.get() == token) {
                        cleanupAudioTrack()
                        cleanupMediaPlayer()
                        if (focusAcquired) abandonAudioFocus()
                    } else if (focusAcquired) {
                        abandonAudioFocus()
                    }
                }
            }
        }

        /**
         * Formats and queues a streamed chunk according to [readingMode]. Returns `false` if the
         * chunk contained only skipped headings or metadata so callers avoid premature TTS state.
         */
        fun enqueue(rawSentence: String): Boolean {
            if (playbackToken.get() != token) return false
            val trimmed = rawSentence.trim()
            if (trimmed.isEmpty()) return false
            val spoken = AiSpeechTextFormatter.toSpokenArabic(
                markdown = trimmed,
                maxChars = 1_600,
                mode = readingMode,
                fallbackToRawIfEmpty = false,
                currencyMode = currencyMode
            )
            if (spoken.isBlank()) return false
            return enqueuePreformatted(spoken)
        }

        fun enqueuePreformatted(spoken: String): Boolean {
            if (playbackToken.get() != token) return false
            val clean = spoken.trim()
            if (clean.isEmpty()) return false
            val parts = AiSpeechTextFormatter.splitForStreaming(
                spokenText = clean,
                firstChunkMaxChars = FIRST_CLOUD_CHUNK_CHARS,
                nextChunkMaxChars = NEXT_CLOUD_CHUNK_CHARS
            )
            var sentAny = false
            for (part in parts) {
                if (part.isNotBlank() && queue.trySend(part).isSuccess) {
                    enqueuedFlag.set(true)
                    sentAny = true
                }
            }
            return sentAny
        }

        fun finishInput() {
            queue.close()
        }

        suspend fun awaitCompletion(): Boolean {
            queue.close()
            workerJob?.join()
            return spokeAny
        }

        fun cancel() {
            queue.close()
            workerJob?.cancel()
            workerJob = null
            if (playbackToken.get() == token) {
                stop()
            }
        }
    }

    private suspend fun streamSingleUtterance(
        spoken: String,
        voiceName: String,
        speed: Float,
        token: Long,
        synthesizeCloudStream: CloudTtsStreamer,
        onPlaybackStarted: () -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        var deliveredPcm = false
        var nonPcmMime: String? = null
        val nonPcmBuffer = ByteArrayOutputStream()
        var pendingPcmByte: Byte? = null

        val result = synthesizeCloudStream(spoken, voiceName) { rawBytes, mime ->
            if (playbackToken.get() != token || rawBytes.isEmpty()) return@synthesizeCloudStream
            val lower = mime.lowercase()
            if (lower.startsWith("audio/l16") || lower.startsWith("audio/pcm")) {
                val sampleRate = parseSampleRate(mime)
                val aligned = alignPcm16(pendingPcmByte, rawBytes)
                pendingPcmByte = aligned.second
                val chunk = aligned.first
                if (chunk.isNotEmpty() && writePcmChunk(chunk, 0, chunk.size, sampleRate, speed, token, onPlaybackStarted)) {
                    deliveredPcm = true
                }
            } else if (!deliveredPcm) {
                if (nonPcmMime == null) nonPcmMime = mime
                nonPcmBuffer.write(rawBytes)
            }
        }

        if (playbackToken.get() != token) return@withContext false
        if (deliveredPcm) return@withContext true

        val buffered = nonPcmBuffer.toByteArray()
        if (result.isSuccess && buffered.isNotEmpty()) {
            return@withContext playSingleAudio(
                AiSynthesizedAudio(buffered, nonPcmMime ?: "audio/wav"),
                speed,
                token,
                onPlaybackStarted
            )
        }
        false
    }

    private suspend fun playSingleAudio(
        audio: AiSynthesizedAudio,
        speed: Float,
        token: Long,
        onPlaybackStarted: () -> Unit
    ): Boolean {
        val wavInfo = stripWavHeaderIfPcm(audio.bytes)
        if (wavInfo != null) {
            val (sampleRate, dataOffset, dataSize) = wavInfo
            val evenSize = dataSize and 1.inv()
            if (evenSize > 0) {
                return withContext(Dispatchers.IO) {
                    writePcmChunk(audio.bytes, dataOffset, evenSize, sampleRate, speed, token, onPlaybackStarted)
                }
            }
        }
        return playAudioBytes(audio, speed, onPlaybackStarted)
    }

    private fun alignPcm16(carry: Byte?, incoming: ByteArray): Pair<ByteArray, Byte?> {
        val combined = if (carry != null) {
            ByteArray(incoming.size + 1).also {
                it[0] = carry
                System.arraycopy(incoming, 0, it, 1, incoming.size)
            }
        } else {
            incoming
        }
        return if (combined.size % 2 == 0) {
            combined to null
        } else if (combined.size == 1) {
            EMPTY_BYTES to combined[0]
        } else {
            combined.copyOf(combined.size - 1) to combined.last()
        }
    }

    private fun ensureAudioTrack(sampleRate: Int, speed: Float, token: Long): AudioTrack? {
        val clampedSpeed = speed.coerceIn(0.75f, 1.5f)
        synchronized(playerLock) {
            if (playbackToken.get() != token) return null
            val existing = audioTrack
            if (existing != null && audioTrackSampleRate == sampleRate && audioTrackSpeed == clampedSpeed) {
                return existing
            }
        }
        // Rate or speed changed: cleanly drain/release old track before creating the new one
        cleanupAudioTrack()
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        // 1.0 s cushion (~48 KB @ 24 kHz mono) for gapless multi-sentence streaming
        val bufferSize = maxOf(minBuf * 4, sampleRate * 2)
        val created = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
                .also { track ->
                    if (clampedSpeed != 1.0f) {
                        runCatching { track.playbackParams = PlaybackParams().setSpeed(clampedSpeed) }
                    }
                }
        } catch (_: Exception) {
            return null
        }
        synchronized(playerLock) {
            if (playbackToken.get() != token) {
                runCatching { created.release() }
                return null
            }
            audioTrack = created
            audioTrackSampleRate = sampleRate
            audioTrackSpeed = clampedSpeed
            audioTrackStarted = false
            audioTrackWrittenFrames = 0L
            return created
        }
    }

    private fun writePcmChunk(
        pcm: ByteArray,
        offset: Int,
        length: Int,
        sampleRate: Int,
        speed: Float,
        token: Long,
        onPlaybackStarted: () -> Unit
    ): Boolean {
        if (length <= 0 || playbackToken.get() != token) return false
        val track = ensureAudioTrack(sampleRate, speed, token) ?: return false
        var pos = offset
        val end = offset + length
        var wroteAny = false
        while (pos < end && playbackToken.get() == token) {
            val step = minOf(PCM_WRITE_SLICE_BYTES, end - pos)
            val written = try {
                track.write(pcm, pos, step, AudioTrack.WRITE_BLOCKING)
            } catch (_: IllegalStateException) {
                return wroteAny
            }
            if (written <= 0) break
            wroteAny = true
            pos += written
            val shouldStart = synchronized(playerLock) {
                if (audioTrack !== track || playbackToken.get() != token) return wroteAny
                audioTrackWrittenFrames += (written / 2L)
                if (!audioTrackStarted) {
                    audioTrackStarted = true
                    true
                } else {
                    false
                }
            }
            if (shouldStart) {
                runCatching { track.play() }
                onPlaybackStarted()
            }
        }
        return wroteAny
    }

    private suspend fun drainAudioTrack(token: Long) = withContext(Dispatchers.IO) {
        var track: AudioTrack? = null
        var targetFrames = 0L
        var sampleRate = 24_000
        var speed = 1.0f
        synchronized(playerLock) {
            val t = audioTrack ?: return@withContext
            if (!audioTrackStarted || playbackToken.get() != token) return@withContext
            track = t
            targetFrames = audioTrackWrittenFrames
            sampleRate = audioTrackSampleRate.coerceAtLeast(8_000)
            speed = audioTrackSpeed.coerceIn(0.75f, 1.5f)
        }
        val active = track ?: return@withContext
        val initialHead = try {
            active.playbackHeadPosition.toLong() and 0xFFFFFFFFL
        } catch (_: IllegalStateException) {
            return@withContext
        }
        runCatching { active.stop() }
        val remainingFrames = (targetFrames - initialHead).coerceAtLeast(0L)
        val effectiveRate = (sampleRate * speed).toLong().coerceAtLeast(1L)
        val maxWaitMs = ((remainingFrames * 1000L) / effectiveRate).coerceIn(180L, 3_500L) + 350L
        var waitedMs = 0L
        while (isActive && playbackToken.get() == token && waitedMs < maxWaitMs) {
            val done = try {
                val head = active.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                head >= targetFrames || active.playState == AudioTrack.PLAYSTATE_STOPPED
            } catch (_: IllegalStateException) {
                true
            }
            if (done) break
            delay(35L)
            waitedMs += 35L
        }
    }

    private fun cleanupAudioTrack() {
        val track = synchronized(playerLock) {
            val t = audioTrack
            audioTrack = null
            audioTrackStarted = false
            audioTrackWrittenFrames = 0L
            t
        } ?: return
        runCatching { track.pause() }
        runCatching { track.flush() }
        runCatching { track.stop() }
        runCatching { track.release() }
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
                if (loc.country.isEmpty()) {
                    runCatching {
                        engine.voices?.firstOrNull {
                            it.locale.language.equals("ar", ignoreCase = true) &&
                                it.locale.country.uppercase(Locale.US) !in setOf("MA", "TN")
                        }?.let { engine.voice = it }
                    }
                }
                picked = true
                break
            }
        }
        if (!picked) return false

        engine.setSpeechRate(speed.coerceIn(0.75f, 1.4f))
        val chunks = AiSpeechTextFormatter.splitForStreaming(spoken)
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
        playbackToken.incrementAndGet()
        cleanupAudioTrack()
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

    private fun postMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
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

    companion object {
        private const val PCM_WRITE_SLICE_BYTES = 4_096
        private const val FIRST_CLOUD_CHUNK_CHARS = 220
        private const val NEXT_CLOUD_CHUNK_CHARS = 340
        private val EMPTY_BYTES = ByteArray(0)
        private val RATE_REGEX = Regex("rate=(\\d+)", RegexOption.IGNORE_CASE)

        internal fun parseSampleRate(mimeType: String, defaultRate: Int = 24_000): Int =
            RATE_REGEX.find(mimeType)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 8_000..96_000 }
                ?: defaultRate

        /**
         * Parses a standard RIFF/WAVE header if it contains mono 16-bit PCM and returns
         * `(sampleRate, dataOffset, dataSize)` so cached WAV entries play directly via `AudioTrack`.
         */
        internal fun stripWavHeaderIfPcm(bytes: ByteArray): Triple<Int, Int, Int>? {
            if (bytes.size < 44) return null
            if (bytes[0] != 'R'.code.toByte() || bytes[1] != 'I'.code.toByte() ||
                bytes[2] != 'F'.code.toByte() || bytes[3] != 'F'.code.toByte() ||
                bytes[8] != 'W'.code.toByte() || bytes[9] != 'A'.code.toByte() ||
                bytes[10] != 'V'.code.toByte() || bytes[11] != 'E'.code.toByte()
            ) return null

            fun u16(o: Int): Int = (bytes[o].toInt() and 0xFF) or ((bytes[o + 1].toInt() and 0xFF) shl 8)
            fun u32(o: Int): Int = (bytes[o].toInt() and 0xFF) or
                ((bytes[o + 1].toInt() and 0xFF) shl 8) or
                ((bytes[o + 2].toInt() and 0xFF) shl 16) or
                ((bytes[o + 3].toInt() and 0xFF) shl 24)

            var pos = 12
            var sampleRate = 0
            while (pos + 8 <= bytes.size) {
                val id0 = bytes[pos].toInt().toChar()
                val id1 = bytes[pos + 1].toInt().toChar()
                val id2 = bytes[pos + 2].toInt().toChar()
                val id3 = bytes[pos + 3].toInt().toChar()
                val chunkSize = u32(pos + 4)
                val bodyStart = pos + 8
                if (chunkSize < 0 || bodyStart + chunkSize > bytes.size) return null
                if (id0 == 'f' && id1 == 'm' && id2 == 't' && id3 == ' ') {
                    if (chunkSize < 16) return null
                    val audioFormat = u16(bodyStart)
                    val channels = u16(bodyStart + 2)
                    val sr = u32(bodyStart + 4)
                    val bits = u16(bodyStart + 14)
                    if (audioFormat != 1 || channels != 1 || bits != 16 || sr !in 8_000..96_000) return null
                    sampleRate = sr
                } else if (id0 == 'd' && id1 == 'a' && id2 == 't' && id3 == 'a') {
                    if (sampleRate == 0) return null
                    return Triple(sampleRate, bodyStart, chunkSize)
                }
                pos = bodyStart + chunkSize + (chunkSize and 1)
            }
            return null
        }
    }
}
