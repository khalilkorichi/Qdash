package com.qdash.data.ai

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class GeminiAudioWavTest {

    @Test
    fun extractSampleRate_parsesRateOrFallsBack() {
        assertEquals(24_000, GeminiApiClient.extractSampleRate("audio/l16;codec=pcm;rate=24000"))
        assertEquals(16_000, GeminiApiClient.extractSampleRate("audio/pcm; RATE=16000; channels=1"))
        assertEquals(24_000, GeminiApiClient.extractSampleRate("audio/pcm"))
        assertEquals(24_000, GeminiApiClient.extractSampleRate("audio/pcm;rate=999999"))
    }

    @Test
    fun pcm16ToWav_writesValid44ByteRiffHeaderAndPayload() {
        val pcm = byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x7F, -0x01)
        val wav = GeminiApiClient.pcm16ToWav(pcm, sampleRate = 24_000, channels = 1)

        assertEquals(44 + pcm.size, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(wav, 12, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))

        val buf = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(36 + pcm.size, buf.getInt(4))
        assertEquals(16, buf.getInt(16))
        assertEquals(1.toShort(), buf.getShort(20)) // PCM
        assertEquals(1.toShort(), buf.getShort(22)) // mono
        assertEquals(24_000, buf.getInt(24))
        assertEquals(48_000, buf.getInt(28)) // byteRate
        assertEquals(2.toShort(), buf.getShort(32)) // blockAlign
        assertEquals(16.toShort(), buf.getShort(34)) // bitsPerSample
        assertEquals(pcm.size, buf.getInt(40))

        assertArrayEquals(pcm, wav.copyOfRange(44, wav.size))
    }

    @Test
    fun buildTtsPayload_sendsVerbatimTextWithoutInstructionPrefix() {
        val spoken = "رصيدك الحالي هو صفر دينار جزائري."
        val payload = GeminiApiClient.buildTtsPayload("  $spoken  ", "Puck")

        val sentText = payload.getJSONArray("contents")
            .getJSONObject(0)
            .getJSONArray("parts")
            .getJSONObject(0)
            .getString("text")
        val voice = payload.getJSONObject("generationConfig")
            .getJSONObject("speechConfig")
            .getJSONObject("voiceConfig")
            .getJSONObject("prebuiltVoiceConfig")
            .getString("voiceName")

        assertEquals(spoken, sentText)
        assertEquals("Puck", voice)
    }
}
