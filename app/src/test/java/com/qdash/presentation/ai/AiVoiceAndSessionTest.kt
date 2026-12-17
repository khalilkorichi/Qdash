package com.qdash.presentation.ai

import com.qdash.domain.ai.AiChatSessionSummary
import com.qdash.domain.ai.AiSessionGrouper
import com.qdash.domain.ai.AiSessionTimeGroup
import com.qdash.domain.ai.AiSpeechReadingMode
import com.qdash.domain.ai.AiSpeechTextFormatter
import com.qdash.domain.ai.AiVoiceOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AiVoiceAndSessionTest {

    private fun fixedNoonMillis(): Long = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 16, 12, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Test
    fun sessionGrouper_groupsAndSortsDescendingAcrossTimeBuckets() {
        val now = fixedNoonMillis()
        val hour = 3_600_000L
        val day = 24 * hour

        val older = AiChatSessionSummary("قديمة", "نص", now - 20 * day, 2)
        val week = AiChatSessionSummary("هذا الأسبوع", "نص", now - 3 * day, 4)
        val yesterday = AiChatSessionSummary("أمس", "نص", now - day, 3)
        val todayOld = AiChatSessionSummary("صباح اليوم", "نص", now - 2 * hour, 1)
        val todayNew = AiChatSessionSummary("الآن", "نص", now - 60_000L, 5)

        val grouped = AiSessionGrouper.group(listOf(older, todayOld, yesterday, todayNew, week), now)

        assertEquals(
            listOf(
                AiSessionTimeGroup.TODAY,
                AiSessionTimeGroup.YESTERDAY,
                AiSessionTimeGroup.THIS_WEEK,
                AiSessionTimeGroup.OLDER
            ),
            grouped.map { it.first }
        )
        assertEquals(listOf("الآن", "صباح اليوم"), grouped[0].second.map { it.title })
    }

    @Test
    fun sessionGrouper_cleanPreviewStripsMarkdownCodeAndNextTag() {
        val raw = "### **ملخص** الرصيد\n```json\n{\"a\":1}\n```\n[NEXT] ممتاز `جداً`"
        assertEquals("ملخص الرصيد ممتاز جداً", AiSessionGrouper.cleanPreview(raw))
    }

    @Test
    fun sessionGrouper_formatsCountsAndRelativeTimes() {
        val now = fixedNoonMillis()
        assertEquals("الآن", AiSessionGrouper.formatRelativeTime(now - 10_000L, now))
        assertEquals("منذ 5 د", AiSessionGrouper.formatRelativeTime(now - 5 * 60_000L, now))
        assertEquals("منذ 2 س", AiSessionGrouper.formatRelativeTime(now - 2 * 3_600_000L, now))
        assertEquals("أمس", AiSessionGrouper.formatRelativeTime(now - 24 * 3_600_000L, now))

        assertEquals("لا توجد محادثات", AiSessionGrouper.formatSessionCount(0))
        assertEquals("محادثة واحدة", AiSessionGrouper.formatSessionCount(1))
        assertEquals("محادثتان", AiSessionGrouper.formatSessionCount(2))
        assertEquals("5 محادثات", AiSessionGrouper.formatSessionCount(5))
        assertEquals("12 محادثة", AiSessionGrouper.formatSessionCount(12))
    }

    @Test
    fun normalizeRename_rejectsInvalidAndDeduplicatesCollisions() {
        val existing = listOf("ميزانية", "ميزانية (2)", "أخرى")
        val def = AiChatViewModel.NEW_SESSION_TITLE

        assertNull(AiSessionTitleFormatter.normalizeRename("   ", "أخرى", existing, def))
        assertNull(AiSessionTitleFormatter.normalizeRename(def, "أخرى", existing, def))
        assertNull(AiSessionTitleFormatter.normalizeRename("أخرى", "أخرى", existing, def))
        assertEquals("ميزانية (3)", AiSessionTitleFormatter.normalizeRename("  ميزانية ", "أخرى", existing, def))
        assertEquals("عنوان جديد", AiSessionTitleFormatter.normalizeRename("عنوان   جديد", "أخرى", existing, def))
    }

    @Test
    fun speechTextFormatter_cleansMarkdownAndExpandsAlgerianUnits() {
        val md = "## **رصيدك** في حساب CCP هو 1500 دج (زيادة 12%)\n```kt\nval x = 1\n```\n- [تفاصيل](https://example.com) [NEXT] أحسنت!"
        val spoken = AiSpeechTextFormatter.toSpokenArabic(md)

        assertFalse(spoken.contains("**"))
        assertFalse(spoken.contains("```"))
        assertFalse(spoken.contains("https://"))
        assertFalse(spoken.contains("[NEXT]"))
        assertTrue(spoken.contains("سي سي بي"))
        assertTrue(spoken.contains("دينار جزائري"))
        assertTrue(spoken.contains("12 بالمئة"))
        assertTrue(spoken.contains("تفاصيل"))
    }

    @Test
    fun speechTextFormatter_splitsLongTextWithinChunkLimit() {
        val sentence = "هذا مثال قصير عن مصاريف الشهر الحالي."
        val longText = List(12) { sentence }.joinToString(" ")
        val chunks = AiSpeechTextFormatter.splitIntoChunks(longText, maxChunkChars = 120)

        assertTrue(chunks.size >= 3)
        assertTrue(chunks.all { it.length <= 120 })
    }

    @Test
    fun voiceOption_resolvesCaseInsensitiveWithKoreDefault() {
        assertEquals(AiVoiceOption.PUCK, AiVoiceOption.fromApiName("puck"))
        assertEquals(AiVoiceOption.CHARON, AiVoiceOption.fromApiName("Charon"))
        assertEquals(AiVoiceOption.KORE, AiVoiceOption.fromApiName("unknown"))
        assertEquals(AiVoiceOption.KORE, AiVoiceOption.fromApiName(null))
    }

    @Test
    fun speechTextFormatter_focusedMode_stripsHeadingsDatesAndTipLabels() {
        val reply = """
            ### مصاريف هذا الشهر

            لم تقم بأي مصاريف مسجلة خلال هذا الشهر (ديسمبر 2026). إجمالي المصاريف هو **0.0 دج**.

            > **نصيحة:** يمكنك البدء بتسجيل مصاريفك اليومية (مثل القهوة أو النقل) لنساعدك بدقة!
        """.trimIndent()
        val spoken = AiSpeechTextFormatter.toSpokenArabic(reply)

        assertFalse("Heading should be skipped: $spoken", spoken.contains("مصاريف هذا الشهر"))
        assertFalse("Date-only paren should be skipped: $spoken", spoken.contains("ديسمبر 2026"))
        assertFalse("Trailing .0 should be stripped: $spoken", spoken.contains("0.0"))
        assertFalse("Robotic tip label should be stripped: $spoken", spoken.contains("نصيحة:"))
        assertFalse("Double periods should be collapsed: $spoken", spoken.contains(".."))
        assertTrue(spoken.contains("لم تقم بأي مصاريف مسجلة خلال هذا الشهر"))
        assertTrue(spoken.contains("0 دينار جزائري"))
        assertTrue(spoken.contains("يمكنك البدء بتسجيل مصاريفك اليومية"))
    }

    @Test
    fun speechTextFormatter_focusedMode_deduplicatesCurrencyAndStripsCardMetaAndTables() {
        val reply = """
            ### 📊 تحليل بطاقة: توزيع المصاريف حسب الفئة
            - عنوان البطاقة: توزيع المصاريف
            - الفترة المغطاة: 2026-12-01 إلى 2026-12-17
            - **المعرّف:** 42
            - **النوع:** EXPENSE

            يبلغ رصيدك الحالي **0 دج** (0.0 DZD)، ومعك **100 EUR** (24,500 DZD) في حسابك (ID: 5) [افتراضي].

            | الفئة | المبلغ |
            |---|---|
            | طعام | 12,500 دج |
            | نقل | 5,000 دج |

            **3 نصائح عملية:**
            1. **حدد سقفاً للبقالة:** خصص 3,000.00 دج أسبوعياً.
            2. **راجع اشتراكاتك:** ألغِ أي خدمة غير مستخدمة.

            > **تنبيه:** حافظ على رصيد احتياطي!
        """.trimIndent()

        val focused = AiSpeechTextFormatter.toSpokenArabic(reply, mode = AiSpeechReadingMode.FOCUSED)
        assertFalse(focused.contains("تحليل بطاقة"))
        assertFalse(focused.contains("عنوان البطاقة"))
        assertFalse(focused.contains("الفترة المغطاة"))
        assertFalse(focused.contains("42"))
        assertFalse(focused.contains("EXPENSE"))
        assertFalse(focused.contains("ID"))
        assertFalse(focused.contains("افتراضي"))
        assertFalse(focused.contains("12,500")) // table row skipped in focused mode
        assertFalse(focused.contains("3 نصائح عملية"))
        assertFalse(focused.contains("3,000.00"))
        // Duplicate 0 DZD collapses to a single mention, while 100 EUR (24,500 DZD) stays both
        assertEquals(1, Regex("(?<![\\d,])0 دينار جزائري").findAll(focused).count())
        assertFalse(focused.contains("0 دينار جزائري، 0 دينار جزائري"))
        assertTrue(focused.contains("100 يورو"))
        assertTrue(focused.contains("24,500 دينار جزائري"))
        assertTrue(focused.contains("حدد سقفاً للبقالة")) // Arabic tanween preserved (not split!)
        assertTrue(focused.contains("3,000 دينار جزائري"))
        assertTrue(focused.contains("راجع اشتراكاتك"))
        assertTrue(focused.contains("تنبيه، حافظ على رصيد احتياطي!"))

        // FULL mode retains heading & table cells
        val full = AiSpeechTextFormatter.toSpokenArabic(reply, mode = AiSpeechReadingMode.FULL)
        assertTrue(full.contains("تحليل بطاقة"))
        assertTrue(full.contains("12,500 دينار جزائري"))
    }

    @Test
    fun speechTextFormatter_preservesArabicDiacritics_longReplies_andHeadingOnlyFallback() {
        val withDiacritics = "مرحباً بك في قداشّ، سجّل مصاريفك حالياً بمبلغ 12.50 دج."
        val spoken = AiSpeechTextFormatter.toSpokenArabic(withDiacritics)
        assertTrue(spoken.contains("مرحباً"))
        assertTrue(spoken.contains("قداشّ"))
        assertTrue(spoken.contains("سجّل"))
        assertTrue(spoken.contains("حالياً"))
        assertTrue(spoken.contains("12.50 دينار جزائري"))

        // Long reply (> 1,200 chars) is NOT truncated at 850 chars so ending tips are still read
        val body = (1..20).joinToString("\n") { i -> "التوصية رقم $i هي متابعة مصاريفك اليومية بدقة وتقليل النفقات غير الضرورية." }
        val longReply = "### ملخص\n$body\n> **نصيحة:** لا تنسَ الادخار نهاية الشهر!"
        val longSpoken = AiSpeechTextFormatter.toSpokenArabic(longReply)
        assertTrue("Long reply should exceed 1200 chars: ${longSpoken.length}", longSpoken.length > 1_200)
        assertTrue("Ending tip must be preserved", longSpoken.contains("لا تنسَ الادخار نهاية الشهر!"))

        // Heading-only reply falls back when fallbackToRawIfEmpty=true, returns blank for incremental streaming chunks
        assertEquals(
            "تم تسجيل المعاملة بنجاح.",
            AiSpeechTextFormatter.toSpokenArabic("### ✅ تم تسجيل المعاملة بنجاح", fallbackToRawIfEmpty = true)
        )
        assertEquals(
            "",
            AiSpeechTextFormatter.toSpokenArabic("### ✅ تم تسجيل المعاملة بنجاح", fallbackToRawIfEmpty = false)
        )
    }
}
