package com.qdash.domain.ai

import com.qdash.data.ai.AiDatabaseContextBuilder
import com.qdash.data.ai.GeminiApiClient
import com.qdash.domain.model.Account
import com.qdash.domain.model.AccountType
import com.qdash.presentation.ai.AiSessionTitleFormatter
import com.qdash.presentation.ai.AiSmartBoxResolver
import com.qdash.presentation.ai.SmartBoxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceInputIntelligenceTest {

    @Test
    fun vad_quietRoom_detectsSpeechQuicklyAndEndpointsSnappily() {
        val vad = VoiceActivityDetector(isConversationMode = true, stepMs = 50L)

        // 200 ms ambient silence
        repeat(4) {
            val f = vad.processFrame(0.015f)
            assertEquals(VoiceActivityDetector.Action.CONTINUE, f.action)
            assertFalse(f.speechDetected)
        }

        // Single-frame mic tap/click must NOT false-trigger speech
        assertFalse(vad.processFrame(0.30f).speechDetected)
        assertFalse(vad.processFrame(0.015f).speechDetected)

        // 1 second of actual speech (20 frames)
        var detectedAtFrame = -1
        for (i in 0 until 20) {
            val f = vad.processFrame(0.35f)
            assertEquals(VoiceActivityDetector.Action.CONTINUE, f.action)
            if (f.speechDetected && detectedAtFrame < 0) detectedAtFrame = i
        }
        assertTrue("Speech should be confirmed within 2 active frames", detectedAtFrame in 0..1)
        assertTrue(vad.hasMeaningfulSpeech())

        // Trailing silence should trigger END_OF_SPEECH in ~700 ms (14 frames), much faster than legacy 1050 ms
        var stoppedFrame = -1
        for (i in 1..20) {
            val f = vad.processFrame(0.015f)
            if (f.action == VoiceActivityDetector.Action.END_OF_SPEECH) {
                stoppedFrame = i
                break
            }
        }
        assertTrue("Expected snappy end-of-speech within 16 frames (800ms), got $stoppedFrame", stoppedFrame in 12..16)
    }

    @Test
    fun vad_noisyRoom_adaptsNoiseFloorAndStillEndpointsCleanly() {
        val vad = VoiceActivityDetector(isConversationMode = true, stepMs = 50L)

        // Ambient café/TV noise at RMS 0.12 (previously trapped old fixed 0.06 threshold forever!)
        repeat(6) {
            val f = vad.processFrame(0.12f)
            assertEquals(VoiceActivityDetector.Action.CONTINUE, f.action)
            assertFalse("Ambient noise 0.12 should calibrate as noise, not speech", f.speechDetected)
        }

        // User speaks over background noise at RMS 0.48 for 900 ms
        repeat(18) {
            vad.processFrame(0.48f)
        }
        assertTrue(vad.hasDetectedSpeech)

        // Returns to ambient 0.12 -> MUST still detect end-of-speech instead of hanging for 40s
        var ended = false
        for (i in 1..22) {
            if (vad.processFrame(0.12f).action == VoiceActivityDetector.Action.END_OF_SPEECH) {
                ended = true
                break
            }
        }
        assertTrue("VAD must endpoint cleanly when RMS returns to ambient noise floor", ended)
    }

    @Test
    fun vad_softSpokenUser_detectsQuietVoiceAndSilentTimeoutSavesApiCall() {
        // Soft-spoken user in a quiet room (0.095f — below old fixed 0.14f threshold!)
        val softVad = VoiceActivityDetector(isConversationMode = true, stepMs = 50L)
        repeat(4) { softVad.processFrame(0.01f) }
        repeat(16) { softVad.processFrame(0.095f) }
        assertTrue("Soft speech (0.095f) in quiet room must be detected", softVad.hasDetectedSpeech)

        // Pure silence on auto-continue must time out without triggering END_OF_SPEECH
        val silentVad = VoiceActivityDetector(isConversationMode = true, fromAutoContinue = true, stepMs = 50L)
        var action = VoiceActivityDetector.Action.CONTINUE
        for (i in 0 until 200) {
            action = silentVad.processFrame(0.015f).action
            if (action != VoiceActivityDetector.Action.CONTINUE) break
        }
        assertEquals(VoiceActivityDetector.Action.TIMEOUT_NO_SPEECH, action)
        assertFalse(silentVad.hasMeaningfulSpeech())
    }

    @Test
    fun vad_dictationMode_allowsShortThinkingPauseBeforeAutoStopping() {
        val vad = VoiceActivityDetector(isConversationMode = false, stepMs = 50L)
        repeat(4) { vad.processFrame(0.01f) }
        repeat(20) { vad.processFrame(0.32f) } // 1s speech
        // 800 ms pause mid-sentence should NOT cut off dictation yet
        repeat(16) {
            assertEquals(VoiceActivityDetector.Action.CONTINUE, vad.processFrame(0.01f).action)
        }
        // Continuing silence beyond 1150 ms total should cleanly auto-stop dictation
        var ended = false
        repeat(12) {
            if (vad.processFrame(0.01f).action == VoiceActivityDetector.Action.END_OF_SPEECH) {
                ended = true
            }
        }
        assertTrue("Dictation VAD must auto-stop after sustained silence", ended)
    }

    @Test
    fun vad_immediateSpeechOnFrameZero_detectsWithoutCalibratingVoiceAsNoise() {
        val vad = VoiceActivityDetector(isConversationMode = true, stepMs = 50L)

        // User starts talking immediately at moderate RMS 0.28 right when the mic opens
        repeat(16) {
            vad.processFrame(0.28f)
        }
        assertTrue("Immediate moderate speech on frame 0 must be detected", vad.hasDetectedSpeech)

        // Trailing silence endpoints cleanly
        var ended = false
        for (i in 1..20) {
            if (vad.processFrame(0.02f).action == VoiceActivityDetector.Action.END_OF_SPEECH) {
                ended = true
                break
            }
        }
        assertTrue("Immediate speech must endpoint cleanly after silence", ended)
    }

    @Test
    fun asrNormalization_cleansMetaNoiseAndFixesAlgerianAndMsaSplits() {
        // Pure noise / silence tags become empty
        assertEquals("", AlgerianDialectGuide.normalizeAsrTranscript("[صمت]"))
        assertEquals("", AlgerianDialectGuide.normalizeAsrTranscript("(موسيقى)"))
        assertEquals("", AlgerianDialectGuide.normalizeAsrTranscript("[silence]"))
        assertEquals("", AlgerianDialectGuide.normalizeAsrTranscript("   ...  "))
        assertTrue(AlgerianDialectGuide.isLowQualityTranscript("[صمت]"))
        assertTrue(AlgerianDialectGuide.isLowQualityTranscript("ا"))

        // Strips accidental cloud STT meta prefixes & quotes
        assertEquals(
            "كم رصيدي الحالي؟",
            AlgerianDialectGuide.normalizeAsrTranscript("النص: «كم رصيدي الحالي؟»")
        )
        assertEquals(
            "أضف مصروف خمسة آلاف دينار",
            AlgerianDialectGuide.normalizeAsrTranscript("التفريغ: \"أضف مصروف خمسة آلاف دينار\"")
        )

        // Fixes Algerian currency, telecom, utility, and bank ASR splits
        assertEquals(
            "خلصت سونلغاز بخمسين ألف سنتيم",
            AlgerianDialectGuide.normalizeAsrTranscript("خلصت صون الغاز بخمسين ألف سانتيم")
        )
        assertEquals(
            "فليكسيت في موبيليس وجيزي عبر بريدي موب",
            AlgerianDialectGuide.normalizeAsrTranscript("فلكسيت في موبليس ودجيزي عبر باريدي موب")
        )
        assertEquals(
            "شريت قهوة بخمس لاف من الذهبية في سي سي بي",
            AlgerianDialectGuide.normalizeAsrTranscript("شريت قهوة بخمس تلاف من الدهبية في سيسبي")
        )
        assertEquals(
            "مليونين وخمس مية ألف سنتيم",
            AlgerianDialectGuide.normalizeAsrTranscript("مليو نين وخمس مية ألف صنتيم")
        )
        assertEquals(
            "أضف 500 دينار في اتصالات الجزائر",
            AlgerianDialectGuide.normalizeAsrTranscript("أضف 500 دينا ر في اتصالات الجزاير")
        )
    }

    @Test
    fun nBestSelection_usesConfidenceDomainCuesAndRejectsNonAlgerianDrift() {
        // Prefers pure Algerian over Moroccan currency drift even when rank-0 had slightly higher acoustic score
        val antiMoroccan = AlgerianDialectGuide.pickBestTranscript(
            candidates = listOf("شريت بخمسين درهم", "شريت بخمسين ألف"),
            confidences = floatArrayOf(0.76f, 0.72f)
        )
        assertEquals("شريت بخمسين ألف", antiMoroccan)

        // Prefers pure Algerian over Tunisian drift
        val antiTunisian = AlgerianDialectGuide.pickBestTranscript(
            candidates = listOf("صرفت برشا مليم", "صرفت بزاف سنتيم"),
            confidences = floatArrayOf(0.75f, 0.71f)
        )
        assertEquals("صرفت بزاف سنتيم", antiTunisian)

        // Promotes MSA financial hypothesis over close generic homophone
        val msaBoost = AlgerianDialectGuide.pickBestTranscript(
            candidates = listOf("كم رصيف اليوم", "كم رصيدي اليوم"),
            confidences = floatArrayOf(0.73f, 0.70f)
        )
        assertEquals("كم رصيدي اليوم", msaBoost)

        // Protects very high-confidence clean rank-0 against noisy low-confidence rank-3
        val protectHighConf = AlgerianDialectGuide.pickBestTranscript(
            candidates = listOf("صباح الخير", "شحال رصيدي"),
            confidences = floatArrayOf(0.95f, 0.35f)
        )
        assertEquals("صباح الخير", protectHighConf)

        // Prefers Arabic over Latin transliteration
        assertEquals(
            "شحال راهو رصيدي",
            AlgerianDialectGuide.pickBestTranscript(listOf("chhal raho rasidi", "شحال راهو رصيدي"))
        )
    }

    @Test
    fun sttPromptAndPayload_supportBothMsaAndAlgerianWithSanitizedAccountHints() {
        val prompt = AlgerianDialectGuide.buildSttPrompt(
            listOf("بريدي موب", "الذهبية", "محفظة الدار", "CCP 0012345678", "خ")
        )
        assertTrue(prompt.contains("العربية الفصحى"))
        assertTrue(prompt.contains("الدارجة الجزائرية (ar-DZ)"))
        assertTrue(prompt.contains("ممنوع تحويل الكلام إلى لهجة مغربية"))
        assertTrue(prompt.contains("تونسية"))
        assertTrue(prompt.contains("بريدي موب"))
        assertTrue(prompt.contains("محفظة الدار"))
        // Account names containing 4+ digits (like RIB/CCP numbers) are excluded from hints
        assertFalse(prompt.contains("0012345678"))

        val payload = GeminiApiClient.buildSttPayload(
            audioBase64 = "AAAA",
            mimeType = "audio/mp4",
            accountHints = listOf("بريدي موب"),
            thinkingLevel = "MINIMAL"
        )
        val genConfig = payload.getJSONObject("generationConfig")
        assertEquals(0.0, genConfig.getDouble("temperature"), 0.001)
        assertEquals("MINIMAL", genConfig.getJSONObject("thinkingConfig").getString("thinkingLevel"))
        val sentPrompt = payload.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(1).getString("text")
        assertTrue(sentPrompt.contains("بريدي موب"))

        // TTS payload remains strictly verbatim
        val ttsPayload = GeminiApiClient.buildTtsPayload("رصيدك الحالي خمسين ألف سنتيم.", "Kore")
        val ttsText = ttsPayload.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text")
        assertEquals("رصيدك الحالي خمسين ألف سنتيم.", ttsText)
    }

    @Test
    fun msaAndDarjaAmounts_andVoiceRouting_parseAccurately() {
        // MSA formal spoken currency forms (tanween fath, dual, formal hundreds/thousands)
        val msaCases = listOf(
            "أنفقت ألفاً وخمسمائة دينار" to 1_500.0,
            "أودعت ألفا دينار" to 2_000.0,
            "دفعت مائة ألف دينار" to 100_000.0,
            "سجّل ثلاثمائة وخمسون دينار" to 350.0,
            "دفعت اثنتي عشرة ألف دينار" to 12_000.0,
            "اشتريت بدينارين" to 2.0,
            "أودعت مليوناً" to 10_000.0,
            "استلمت نصف مليون" to 5_000.0,
            "سحبت خمسة وعشرون ألف دينار" to 25_000.0
        )
        for ((input, expected) in msaCases) {
            val parsed = AlgerianCurrencyParser.parseFirstAmountDzd(input)
            assertNotNull("Failed to parse MSA input '$input'", parsed)
            assertEquals("Mismatch for '$input'", expected, parsed!!, 0.01)
        }

        // Recognition mode migration preserves legacy preferCloudStt=true and defaults to SMART_AUTO
        assertEquals(AiVoiceRecognitionMode.SMART_AUTO, AiVoiceRecognitionMode.fromKey("", legacyPreferCloudStt = false))
        assertEquals(AiVoiceRecognitionMode.CLOUD_ACCURATE, AiVoiceRecognitionMode.fromKey("", legacyPreferCloudStt = true))
        assertEquals(AiVoiceRecognitionMode.FAST_DEVICE, AiVoiceRecognitionMode.fromKey("FAST_DEVICE", legacyPreferCloudStt = true))

        // Session title strips spoken MSA & Darja polite openers cleanly
        assertEquals(
            "رصيدي الحالي",
            AiSessionTitleFormatter.buildUnique("من فضلك ما هو رصيدي الحالي؟", emptyList(), "محادثة جديدة")
        )
        assertEquals(
            "مصاريف هذا الشهر",
            AiSessionTitleFormatter.buildUnique("قولي شحال مصاريف هذا الشهر؟", emptyList(), "محادثة جديدة")
        )

        // Full context & smart box routing for both MSA & Darja spoken commands
        assertTrue(AiDatabaseContextBuilder.needsFullContext("أنفقت ألف دينار في البقالة"))
        assertTrue(AiDatabaseContextBuilder.needsFullContext("سحبت خمسين ألف من بريدي موب"))

        val accs = listOf(
            Account(id = 1, name = "بريدي موب", type = AccountType.BARIDIMOB, balance = 10_000.0, color = "#F59E0B", icon = "ccp", currency = "DZD"),
            Account(id = 2, name = "كاش", type = AccountType.CASH, balance = 5_000.0, color = "#10B981", icon = "cash", currency = "DZD")
        )
        val balanceBox = AiSmartBoxResolver.resolve(
            userPrompt = "ما هو رصيدي الآن؟",
            aiReply = "رصيدك الحالي هو 15,000 دج",
            accounts = accs,
            parseAmount = AlgerianCurrencyParser::parseFirstAmountDzd,
            isSelectedAccount = { _, _ -> false },
            isRecentActivity = { false },
            isWalletDistribution = { false },
            isLowBalanceAlert = { false }
        )
        assertEquals(SmartBoxType.WALLET_BALANCE, balanceBox)

        val txBox = AiSmartBoxResolver.resolve(
            userPrompt = "أنفقت ألفاً وخمسمائة دينار في البقالة",
            aiReply = "سأقوم بتسجيل مصروف 1,500 دج",
            accounts = accs,
            parseAmount = AlgerianCurrencyParser::parseFirstAmountDzd,
            isSelectedAccount = { _, _ -> false },
            isRecentActivity = { false },
            isWalletDistribution = { false },
            isLowBalanceAlert = { false }
        )
        assertEquals(SmartBoxType.TRANSACTION_DRAFT, txBox)
    }
}
