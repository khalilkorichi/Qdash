package com.qdash.data

import com.qdash.data.ai.providers.parseGeminiModelConfig
import com.qdash.domain.ai.AiThinkingLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GeminiProviderTest {

    @Test
    fun parseGeminiModelConfig_hydrogenHigh() {
        val config = parseGeminiModelConfig("gemini-4-hydrogen-high")
        assertEquals("gemini-4-hydrogen", config.apiModelId)
        assertEquals(AiThinkingLevel.HIGH, config.thinkingLevel)
        assertNull(config.thinkingBudget)
    }

    @Test
    fun parseGeminiModelConfig_hydrogenDefaultMedium() {
        val config = parseGeminiModelConfig("gemini-4-hydrogen")
        assertEquals("gemini-4-hydrogen", config.apiModelId)
        assertEquals(AiThinkingLevel.MEDIUM, config.thinkingLevel)
        assertNull(config.thinkingBudget)
    }

    @Test
    fun parseGeminiModelConfig_hydrogenLow() {
        val config = parseGeminiModelConfig("gemini-4-hydrogen-low")
        assertEquals("gemini-4-hydrogen", config.apiModelId)
        assertEquals(AiThinkingLevel.LOW, config.thinkingLevel)
        assertNull(config.thinkingBudget)
    }

    @Test
    fun parseGeminiModelConfig_35FlashLite() {
        val config = parseGeminiModelConfig("gemini-3.5-flash-lite")
        assertEquals("gemini-3.5-flash-lite", config.apiModelId)
        assertEquals(AiThinkingLevel.LOW, config.thinkingLevel)
        assertNull(config.thinkingBudget)
    }

    @Test
    fun parseGeminiModelConfig_25FlashLite_zeroBudget() {
        val config = parseGeminiModelConfig("gemini-2.5-flash-lite")
        assertEquals("gemini-2.5-flash-lite", config.apiModelId)
        assertNull(config.thinkingLevel)
        assertEquals(0, config.thinkingBudget)
    }

    @Test
    fun parseGeminiModelConfig_legacyMigrations() {
        val high = parseGeminiModelConfig("gemini-3.6-flash-high")
        assertEquals("gemini-4-hydrogen", high.apiModelId)
        assertEquals(AiThinkingLevel.HIGH, high.thinkingLevel)

        val pro = parseGeminiModelConfig("gemini-2.5-pro")
        assertEquals("gemini-3.8-flash", pro.apiModelId)
        assertEquals(AiThinkingLevel.MEDIUM, pro.thinkingLevel)
    }
}
