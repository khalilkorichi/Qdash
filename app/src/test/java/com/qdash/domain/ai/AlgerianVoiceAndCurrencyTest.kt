package com.qdash.domain.ai

import com.qdash.core.utils.AmountConversionEngine
import com.qdash.data.ai.GeminiApiClient
import com.qdash.domain.model.CardAiContext
import com.qdash.domain.model.CardAiContextType
import com.qdash.domain.model.CardDbSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlgerianVoiceAndCurrencyTest {

    @Test
    fun parser_handlesPopularAlgerianCentimeExpressions() {
        val cases = listOf(
            "ألف" to 10.0,
            "ألف سنتيم" to 10.0,
            "ألفين" to 20.0,
            "ألف ونص" to 15.0,
            "ألف وخمس مية" to 15.0,
            "ألف وخمسمية" to 15.0,
            "ألفين ونص" to 25.0,
            "ثلاث لاف" to 30.0,
            "تلتلاف" to 30.0,
            "3 لاف" to 30.0,
            "أربع لاف" to 40.0,
            "ربعتلاف" to 40.0,
            "خمس لاف" to 50.0,
            "خمستلاف" to 50.0,
            "ست لاف" to 60.0,
            "سبع لاف" to 70.0,
            "ثمان لاف" to 80.0,
            "تسع لاف" to 90.0,
            "عشر لاف" to 100.0,
            "عشرتلاف" to 100.0,
            "عشرة آلاف" to 100.0,
            "حداش ألف" to 110.0,
            "ثناش ألف" to 120.0,
            "طناش ألف" to 120.0,
            "ثلطاش ألف" to 130.0,
            "ربعطاش ألف" to 140.0,
            "خمسطاش ألف" to 150.0,
            "خمسطاشن ألف" to 150.0,
            "خمسة عشر ألف" to 150.0,
            "سطاش ألف" to 160.0,
            "سبعطاش ألف" to 170.0,
            "ثمنطاش ألف" to 180.0,
            "تسعطاش ألف" to 190.0,
            "عشرين ألف" to 200.0,
            "خمسة وعشرين ألف" to 250.0,
            "ثلاثين ألف" to 300.0,
            "أربعين ألف" to 400.0,
            "خمسين ألف" to 500.0,
            "50 ألف" to 500.0,
            "50 ألف سنتيم" to 500.0,
            "50000 سنتيم" to 500.0,
            "50 000 سنتيم" to 500.0,
            "50,000 سونتيم" to 500.0,
            "مية ألف" to 1_000.0,
            "مية وعشرين ألف" to 1_200.0,
            "مية وخمسين ألف" to 1_500.0,
            "150 ألف" to 1_500.0,
            "ميتين ألف" to 2_000.0,
            "ميتين وخمسين ألف" to 2_500.0,
            "ثلاث مية ألف" to 3_000.0,
            "ثلاثمية ألف" to 3_000.0,
            "تلتمية ألف" to 3_000.0,
            "ربع مية ألف" to 4_000.0,
            "ربعمية ألف" to 4_000.0,
            "أربع مية ألف" to 4_000.0,
            "خمس مية ألف" to 5_000.0,
            "خمسمية ألف" to 5_000.0,
            "نص مليون" to 5_000.0,
            "ربع مليون" to 2_500.0,
            "مليون" to 10_000.0,
            "مليون سنتيم" to 10_000.0,
            "مليون ومية" to 11_000.0,
            "مليون ومية ألف" to 11_000.0,
            "مليون وميتين" to 12_000.0,
            "مليون و200" to 12_000.0,
            "مليون وربع" to 12_500.0,
            "مليون وميتين وخمسين" to 12_500.0,
            "مليون وميتين وخمسين ألف" to 12_500.0,
            "مليون وربع مية" to 14_000.0,
            "مليون غير ربع" to 7_500.0,
            "مليون إلا ربع" to 7_500.0,
            "مليون وغير ربع" to 7_500.0,
            "مليون ونص" to 15_000.0,
            "مليون و500" to 15_000.0,
            "1.5 مليون" to 15_000.0,
            "1,5 مليون" to 15_000.0,
            "مليون وخمسين" to 10_500.0,
            "مليون وخمسين ألف" to 10_500.0,
            "مليون وخمس لاف" to 10_050.0,
            "مليونين" to 20_000.0,
            "زوج ملايين" to 20_000.0,
            "زوج ملايين ونص" to 25_000.0,
            "مليونين ونص" to 25_000.0,
            "2.5 ملايين" to 25_000.0,
            "ثلاث ملايين" to 30_000.0,
            "ثلاثة ملايين" to 30_000.0,
            "ربع ملايين" to 40_000.0,
            "أربع ملايين" to 40_000.0,
            "خمس ملايين وميتين" to 52_000.0,
            "عشر ملايين" to 100_000.0,
            "عشرين مليون" to 200_000.0,
            "مية مليون" to 1_000_000.0,
            "مليار" to 10_000_000.0,
            "مليار ونص" to 15_000_000.0,
            "مليار وميتين" to 12_000_000.0,
            "مليار وميتين مليون" to 12_000_000.0,
            "زوج ملاير" to 20_000_000.0,
            "مليارين" to 20_000_000.0,
            "نص مليار" to 5_000_000.0
        )
        for ((input, expected) in cases) {
            val actual = AlgerianCurrencyParser.parseFirstAmountDzd(input)
            assertNotNull("Failed to parse '$input'", actual)
            assertEquals("Mismatch for '$input'", expected, actual!!, 0.01)
        }
    }

    @Test
    fun parser_handlesExplicitDzdPrepositionsDorosAndFrenchMixed() {
        assertEquals(500.0, AlgerianCurrencyParser.parseFirstAmountDzd("500 دج")!!, 0.01)
        assertEquals(500.0, AlgerianCurrencyParser.parseFirstAmountDzd("٥٠٠ دج")!!, 0.01)
        assertEquals(500.0, AlgerianCurrencyParser.parseFirstAmountDzd("500 DA")!!, 0.01)
        assertEquals(500.0, AlgerianCurrencyParser.parseFirstAmountDzd("500 DZD")!!, 0.01)
        assertEquals(5_000.0, AlgerianCurrencyParser.parseFirstAmountDzd("5 آلاف دينار")!!, 0.01)
        assertEquals(50_000.0, AlgerianCurrencyParser.parseFirstAmountDzd("50 ألف دينار جزائري")!!, 0.01)
        assertEquals(1_000_000.0, AlgerianCurrencyParser.parseFirstAmountDzd("مليون دينار")!!, 0.01)
        assertEquals(1_000_000.0, AlgerianCurrencyParser.parseFirstAmountDzd("1 مليون دج")!!, 0.01)

        // Attached Arabic prepositions
        assertEquals(10.0, AlgerianCurrencyParser.parseFirstAmountDzd("شريت خبز بألف")!!, 0.01)
        assertEquals(20.0, AlgerianCurrencyParser.parseFirstAmountDzd("شريت حليب بألفين")!!, 0.01)
        assertEquals(500.0, AlgerianCurrencyParser.parseFirstAmountDzd("سلكت الضو بخمسين ألف")!!, 0.01)
        assertEquals(1_000.0, AlgerianCurrencyParser.parseFirstAmountDzd("شريت قضيان بمية ألف")!!, 0.01)
        assertEquals(15_000.0, AlgerianCurrencyParser.parseFirstAmountDzd("خلصت الكراء بمليون ونص")!!, 0.01)
        assertEquals(500.0, AlgerianCurrencyParser.parseFirstAmountDzd("دفعت بـ50 ألف")!!, 0.01)

        // Sub-10 DZD centimes, francs, doros
        assertEquals(5.0, AlgerianCurrencyParser.parseFirstAmountDzd("خمسمية سنتيم")!!, 0.01)
        assertEquals(2.0, AlgerianCurrencyParser.parseFirstAmountDzd("ميتين فرنك")!!, 0.01)
        assertEquals(5.0, AlgerianCurrencyParser.parseFirstAmountDzd("مية دورو")!!, 0.01)
        assertEquals(10.0, AlgerianCurrencyParser.parseFirstAmountDzd("ميتين دورو")!!, 0.01)
        assertEquals(2.5, AlgerianCurrencyParser.parseFirstAmountDzd("50 دورو")!!, 0.01)

        // French-mixed Algerian
        assertEquals(1_500.0, AlgerianCurrencyParser.parseFirstAmountDzd("150 mille")!!, 0.01)
        assertEquals(20_000.0, AlgerianCurrencyParser.parseFirstAmountDzd("2 millions")!!, 0.01)
        assertEquals(500.0, AlgerianCurrencyParser.parseFirstAmountDzd("50 000 centimes")!!, 0.01)
    }

    @Test
    fun parser_rejectsForeignMoroccanTunisianCurrenciesAndFalsePositives() {
        assertNull(AlgerianCurrencyParser.parseFirstAmountDzd("100 درهم"))
        assertNull(AlgerianCurrencyParser.parseFirstAmountDzd("500 ريال"))
        assertNull(AlgerianCurrencyParser.parseFirstAmountDzd("500 مليم"))
        assertNull(AlgerianCurrencyParser.parseFirstAmountDzd("100 EUR"))
        assertNull(AlgerianCurrencyParser.parseFirstAmountDzd("50 USD"))
        assertNull(AlgerianCurrencyParser.parseFirstAmountDzd("12%"))
        assertNull(AlgerianCurrencyParser.parseFirstAmountDzd("ألف مبروك"))
        assertNull(AlgerianCurrencyParser.parseFirstAmountDzd("ألف شكر"))
        assertNull(AlgerianCurrencyParser.parseFirstAmountDzd("عام 2026"))
        assertNull(AlgerianCurrencyParser.parseFirstAmountDzd("2026-12-17"))
        assertNull(AlgerianCurrencyParser.parseFirstAmountDzd("14:30"))
        assertNull(AlgerianCurrencyParser.parseFirstAmountDzd("شريت زوج خبزات"))

        // Trailing non-money counts are NOT absorbed into centimes
        assertEquals(200.0, AlgerianCurrencyParser.parseFirstAmountDzd("شريت 3 بطاطا بعشرين ألف")!!, 0.01)
        assertEquals(10_000.0, AlgerianCurrencyParser.parseFirstAmountDzd("خليت مليون و 3 أيام")!!, 0.01)
        assertEquals(500.0, AlgerianCurrencyParser.parseFirstAmountDzd("صرفت 50 ألف و 2 خبز")!!, 0.01)
    }

    @Test
    fun colloquialWords_andParser_roundTripAcrossAllMagnitudes() {
        val amounts = listOf(
            0.5, 1.0, 2.0, 5.0, 10.0, 15.0, 20.0, 25.0, 30.0, 50.0, 75.0, 100.0,
            110.0, 120.0, 150.0, 200.0, 250.0, 500.0, 1_000.0, 1_200.0, 1_500.0,
            1_700.0, 2_000.0, 2_500.0, 3_000.0, 5_000.0, 10_000.0, 12_500.0, 15_000.0,
            20_000.0, 24_500.0, 25_000.0, 30_000.0, 50_000.0, 100_000.0, 200_000.0,
            1_000_000.0, 10_000_000.0, 12_000_000.0, 15_000_000.0, 20_000_000.0
        )
        for (amt in amounts) {
            val words = AmountConversionEngine.getAlgerianColloquialWords(amt)
            val parsed = AlgerianCurrencyParser.parseFirstAmountDzd(words)
            assertNotNull("Round-trip failed for $amt -> '$words'", parsed)
            assertEquals("Round-trip mismatch for $amt -> '$words'", amt, parsed!!, 0.01)
        }
        assertEquals("خمسين سنتيم", AmountConversionEngine.getAlgerianColloquialWords(0.5))
        assertEquals("خمسطاش ألف سنتيم", AmountConversionEngine.getAlgerianColloquialWords(150.0))
        assertEquals("مية وخمسين ألف سنتيم", AmountConversionEngine.getAlgerianColloquialWords(1_500.0))
        assertEquals("مليون وميتين وخمسين ألف سنتيم", AmountConversionEngine.getAlgerianColloquialWords(12_500.0))
        assertEquals("زوج ملايين ونص سنتيم", AmountConversionEngine.getAlgerianColloquialWords(25_000.0))
        assertEquals("مليار وميتين مليون سنتيم", AmountConversionEngine.getAlgerianColloquialWords(12_000_000.0))
        assertEquals("مليار ونص سنتيم", AmountConversionEngine.getAlgerianColloquialWords(15_000_000.0))
        assertEquals("زوج ملاير سنتيم", AmountConversionEngine.getAlgerianColloquialWords(20_000_000.0))
    }

    @Test
    fun annotatePromptForModel_onlyAnnotatesCentimeMentions() {
        assertEquals("كم رصيدي؟", AlgerianCurrencyParser.annotatePromptForModel("كم رصيدي؟"))
        assertEquals("أضف 500 دج قهوة", AlgerianCurrencyParser.annotatePromptForModel("أضف 500 دج قهوة"))

        val annotated = AlgerianCurrencyParser.annotatePromptForModel("شريت قهوة بخمس لاف وقضيان بمليون ونص")
        assertTrue(annotated.startsWith("شريت قهوة بخمس لاف وقضيان بمليون ونص"))
        assertTrue(annotated.contains("50 دج"))
        assertTrue(annotated.contains("15,000 دج"))
    }

    @Test
    fun speechTextFormatter_supportsCentimeDinarAndBothModes() {
        val centime = AiSpeechTextFormatter.toSpokenArabic(
            "رصيدك هو **25,000 دج** وصرفت **1,500 DZD** ومعك **100 EUR** (24,500 DZD).",
            currencyMode = AiSpokenCurrencyMode.CENTIME
        )
        assertTrue(centime.contains("زوج ملايين ونص سنتيم"))
        assertTrue(centime.contains("مية وخمسين ألف سنتيم"))
        assertTrue(centime.contains("100 يورو"))
        assertTrue(centime.contains("زوج ملايين وأربع مية وخمسين ألف سنتيم"))
        assertFalse(centime.contains("دينار جزائري"))

        // Deduplicates already-paired DZD + centime expressions
        val dedupA = AiSpeechTextFormatter.toSpokenArabic(
            "رصيدك 25,000 دج (زوج ملايين ونص سنتيم).",
            currencyMode = AiSpokenCurrencyMode.CENTIME
        )
        assertEquals(1, Regex("زوج ملايين ونص سنتيم").findAll(dedupA).count())

        val dedupB = AiSpeechTextFormatter.toSpokenArabic(
            "رصيدك زوج ملايين ونص سنتيم (25,000 دج).",
            currencyMode = AiSpokenCurrencyMode.CENTIME
        )
        assertEquals(1, Regex("زوج ملايين ونص سنتيم").findAll(dedupB).count())

        val dedupZero = AiSpeechTextFormatter.toSpokenArabic(
            "رصيدك 0 دج (صفر سنتيم).",
            currencyMode = AiSpokenCurrencyMode.CENTIME
        )
        assertEquals(1, Regex("صفر سنتيم").findAll(dedupZero).count())

        // Raw numeric centimes & negative amounts & scaled DZD & ranges
        val misc = AiSpeechTextFormatter.toSpokenArabic(
            "المبلغ 50,000 سنتيم، الصافي -500 دج، و5 آلاف دينار، بين 500 - 1000 دج.",
            currencyMode = AiSpokenCurrencyMode.CENTIME
        )
        assertTrue(misc.contains("خمسين ألف سنتيم"))
        assertTrue(misc.contains("ناقص خمسين ألف سنتيم"))
        assertTrue(misc.contains("خمس مية ألف سنتيم"))
        assertFalse("Range dash should not emit ناقص: $misc", misc.contains("ناقص مية ألف"))

        // BOTH mode includes dinar and centime without tripling existing pairs
        val both = AiSpeechTextFormatter.toSpokenArabic(
            "رصيدك 1,500 دج.",
            currencyMode = AiSpokenCurrencyMode.BOTH
        )
        assertTrue(both.contains("1,500 دينار جزائري"))
        assertTrue(both.contains("مية وخمسين ألف سنتيم"))

        val bothPaired = AiSpeechTextFormatter.toSpokenArabic(
            "تم إضافة **100,000 دج** (عشرة ملايين سنتيم).",
            currencyMode = AiSpokenCurrencyMode.BOTH
        )
        assertEquals(1, Regex("سنتيم").findAll(bothPaired).count())

        val centimePairedTenMillion = AiSpeechTextFormatter.toSpokenArabic(
            "تم إضافة **100,000 دج** (عشرة ملايين سنتيم).",
            currencyMode = AiSpokenCurrencyMode.CENTIME
        )
        assertEquals(1, Regex("سنتيم").findAll(centimePairedTenMillion).count())
        assertTrue(centimePairedTenMillion.contains("عشر ملايين سنتيم"))

        // Word-only centime answer heading is kept in FOCUSED mode
        val headingAnswer = AiSpeechTextFormatter.toSpokenArabic(
            "### رصيدك الحالي مليون ونص سنتيم\n- التفاصيل:\n- الحساب: بريدي موب",
            mode = AiSpeechReadingMode.FOCUSED,
            currencyMode = AiSpokenCurrencyMode.CENTIME
        )
        assertTrue(headingAnswer.contains("مليون ونص سنتيم"))
    }

    @Test
    fun dialectGuide_enforcesStrictAlgerianBoundaryAndVerbatimTts() {
        val stt = AlgerianDialectGuide.STT_PROMPT_ALGERIAN
        assertTrue(stt.contains("ar-DZ"))
        assertTrue(stt.contains("ممنوع تحويل الكلام إلى لهجة مغربية"))
        assertTrue(stt.contains("تونسية"))
        assertTrue(stt.contains("سنتيم"))

        val voiceCentimePrompt = AiSystemPromptBuilder.buildChatPrompt(
            dbContext = "سياق",
            toolsEnabled = true,
            voiceMode = true,
            spokenCurrencyMode = AiSpokenCurrencyMode.CENTIME,
            voiceDialectStyle = AiVoiceDialectStyle.ALGERIAN_DARJA
        )
        assertTrue(voiceCentimePrompt.contains("دابا"))
        assertTrue(voiceCentimePrompt.contains("برشا"))
        assertTrue(voiceCentimePrompt.contains("مليم"))
        assertTrue(voiceCentimePrompt.contains("السنتيم الشعبي الجزائري"))
        assertTrue(voiceCentimePrompt.contains("دارجة جزائرية طبيعية"))

        val cardPrompt = CardSystemPromptBuilder.build(
            CardAiContext(
                cardId = "c1",
                cardTitle = "نظرة عامة",
                cardType = CardAiContextType.DashboardOverview,
                chartData = "{}",
                periodStart = 0L,
                periodEnd = 0L,
                tooltipContent = ""
            ),
            CardDbSnapshot(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        )
        assertTrue(cardPrompt.contains("ar-DZ"))
        assertTrue(cardPrompt.contains("مليون = 10,000 دج"))

        // Gemini TTS payload stays strictly verbatim (never prepends instructions)
        val payload = GeminiApiClient.buildTtsPayload("رصيدك زوج ملايين ونص سنتيم.", "Kore")
        val sentText = payload.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text")
        assertEquals("رصيدك زوج ملايين ونص سنتيم.", sentText)

        // Safe ASR normalization and N-best selection
        assertEquals("شريت بخمسين ألف سنتيم في سونلغاز", AlgerianDialectGuide.normalizeAsrTranscript("شريت بخمسين ألف سن تيم في سونالغاز"))
        assertEquals("حولت لـ سي سي بي عبر بريدي موب", AlgerianDialectGuide.normalizeAsrTranscript("حولت لـ سيسيبي عبر بريدي مو"))
        assertEquals("شحال راهو رصيدي", AlgerianDialectGuide.pickBestTranscript(listOf("shal raho", "شحال راهو رصيدي")))
        assertEquals("خمسين ألف سنتيم", AlgerianDialectGuide.pickBestTranscript(listOf("خمسين سنة", "خمسين ألف سنتيم")))
    }
}
