package com.qdash.presentation.ai

import com.qdash.domain.ai.AiChatSessionSummary
import com.qdash.domain.ai.AiSessionGrouper
import com.qdash.domain.ai.AiSessionTimeGroup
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
}
