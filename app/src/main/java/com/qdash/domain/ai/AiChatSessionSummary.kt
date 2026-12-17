package com.qdash.domain.ai

import androidx.compose.runtime.Immutable
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Immutable
data class AiChatSessionSummary(
    val title: String,
    val lastMessage: String,
    val lastTimestamp: Long,
    val messageCount: Int
)

enum class AiSessionTimeGroup(val labelAr: String) {
    TODAY("اليوم"),
    YESTERDAY("أمس"),
    THIS_WEEK("آخر 7 أيام"),
    OLDER("أقدم")
}

object AiSessionGrouper {
    private val NEXT_REGEX = Regex("\\[NEXT]", RegexOption.IGNORE_CASE)
    private val CODE_FENCE_REGEX = Regex("```[\\s\\S]*?```")
    private val MD_SYMBOLS_REGEX = Regex("[#*_`>~|]+")
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val dayMonthFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("d MMM", Locale.forLanguageTag("ar-DZ"))
    }

    fun group(
        sessions: List<AiChatSessionSummary>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<Pair<AiSessionTimeGroup, List<AiChatSessionSummary>>> {
        if (sessions.isEmpty()) return emptyList()
        val todayStart = startOfDayMillis(nowMillis, 0)
        val yesterdayStart = startOfDayMillis(nowMillis, -1)
        val weekStart = startOfDayMillis(nowMillis, -6)

        val buckets = linkedMapOf<AiSessionTimeGroup, MutableList<AiChatSessionSummary>>()
        val ordered = sessions.sortedByDescending { it.lastTimestamp }
        for (session in ordered) {
            val group = when {
                session.lastTimestamp >= todayStart -> AiSessionTimeGroup.TODAY
                session.lastTimestamp >= yesterdayStart -> AiSessionTimeGroup.YESTERDAY
                session.lastTimestamp >= weekStart -> AiSessionTimeGroup.THIS_WEEK
                else -> AiSessionTimeGroup.OLDER
            }
            buckets.getOrPut(group) { mutableListOf() }.add(session)
        }
        return buckets.entries.map { it.key to it.value }
    }

    fun cleanPreview(raw: String, maxChars: Int = 90): String {
        val stripped = raw
            .let { NEXT_REGEX.replace(it, " ") }
            .let { CODE_FENCE_REGEX.replace(it, " ") }
            .let { MD_SYMBOLS_REGEX.replace(it, "") }
            .let { WHITESPACE_REGEX.replace(it, " ") }
            .trim()
        if (stripped.length <= maxChars) return stripped
        return stripped.take(maxChars - 1).trimEnd() + "…"
    }

    fun formatRelativeTime(timestamp: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diffMs = (nowMillis - timestamp).coerceAtLeast(0L)
        val minutes = diffMs / 60_000L
        val hours = diffMs / 3_600_000L
        val todayStart = startOfDayMillis(nowMillis, 0)
        val yesterdayStart = startOfDayMillis(nowMillis, -1)
        return when {
            minutes < 1L -> "الآن"
            minutes < 60L -> "منذ $minutes د"
            timestamp >= todayStart -> "منذ $hours س"
            timestamp >= yesterdayStart -> "أمس"
            else -> dayMonthFormat.get()!!.format(Date(timestamp))
        }
    }

    fun formatSessionCount(count: Int): String = when {
        count == 0 -> "لا توجد محادثات"
        count == 1 -> "محادثة واحدة"
        count == 2 -> "محادثتان"
        count in 3..10 -> "$count محادثات"
        else -> "$count محادثة"
    }

    fun formatMessageCount(count: Int): String = when {
        count <= 0 -> ""
        count == 1 -> "رسالة"
        count == 2 -> "رسالتان"
        count in 3..10 -> "$count رسائل"
        else -> "$count رسالة"
    }

    private fun startOfDayMillis(baseMillis: Long, dayOffset: Int): Long =
        Calendar.getInstance().apply {
            timeInMillis = baseMillis
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
}
