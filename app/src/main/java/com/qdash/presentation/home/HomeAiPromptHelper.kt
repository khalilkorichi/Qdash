package com.qdash.presentation.home

import androidx.compose.runtime.Immutable
import com.qdash.domain.model.Category
import com.qdash.domain.model.CategoryType
import com.qdash.domain.model.ContextAwareSuggestion
import com.qdash.domain.model.Transaction
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Immutable
internal data class ParsedHomeAiPayload(
    val suggestion: ContextAwareSuggestion?,
    val insights: List<String>
)

internal object HomeAiPromptHelper {

    fun buildCombinedPrompt(
        currentHour: Int,
        grossAssetsDzd: Double,
        thisMonthIncome: Double,
        thisMonthExpense: Double,
        categories: List<Category>,
        recentTxs: List<Transaction>
    ): String {
        val categoryMap = categories.associateBy { it.id }
        val dateFmt = SimpleDateFormat("dd/MM HH:mm", Locale.US)
        val recentTxsStr = recentTxs.joinToString("\n") { tx ->
            val catName = categoryMap[tx.categoryId]?.name ?: "غير مصنف"
            "Date: ${dateFmt.format(Date(tx.date))}, Type: ${tx.type.name}, Category: $catName, Amount: ${tx.amount} DZD, Note: ${tx.note ?: ""}"
        }
        val dayOfWeek = SimpleDateFormat("EEEE", Locale.forLanguageTag("ar-DZ")).format(Date())
        val categoriesListStr = categories
            .filter { it.type == CategoryType.EXPENSE }
            .take(40)
            .joinToString("، ") { it.name }

        return """
            أنت محلل مالي ذكي لتطبيق مصاريف جزائري (قداشّ).
            الوقت الحالي: الساعة $currentHour (0-23)، اليوم: $dayOfWeek.
            الرصيد الإجمالي النشط: $grossAssetsDzd DZD.
            دخل الشهر الحالي: $thisMonthIncome DZD | مصاريف الشهر الحالي: $thisMonthExpense DZD.
            فئات المصاريف المتاحة: $categoriesListStr
            آخر المعاملات:
            $recentTxsStr

            أرجع كائن JSON خام واحد فقط بدون أي شرح أو علامات Markdown بهذا الشكل تماماً:
            {
              "suggestion": {
                "title": "عنوان قصير بالعربية لمعاملة يُرجّح تسجيلها في هذا الوقت",
                "suggestionText": "سؤال ودي قصير بالعربية",
                "note": "وصف افتراضي مختصر بالعربية",
                "defaultAmount": 350.0,
                "targetKeyword": "كلمة من اسم أقرب فئة متاحة",
                "iconName": "LightMode | Coffee | ShoppingCart | NightsStay | AutoAwesome"
              },
              "insights": [
                "💡 نصيحة أو ملاحظة شخصية مختصرة من جملة واحدة مبنية على الأرقام الفعلية",
                "📉 توقع أو نصيحة توفير ثانية واقعية للجزائر"
              ]
            }
            اجعل قائمة insights تحتوي على 2 إلى 3 جمل قصيرة مع إيموجي.
        """.trimIndent()
    }

    fun parseCombinedResponse(rawReply: String): ParsedHomeAiPayload? {
        val start = rawReply.indexOf('{')
        val end = rawReply.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val root = JSONObject(rawReply.substring(start, end + 1))

        val suggestion = root.optJSONObject("suggestion")?.let { s ->
            val amount = s.optDouble("defaultAmount", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: 0.0
            val text = s.optString("suggestionText", "").takeIf { !s.isNull("suggestionText") && it.isNotBlank() }
            if (text != null && amount > 0.0) {
                ContextAwareSuggestion(
                    title = s.optString("title", "اقتراح سريع").ifBlank { "اقتراح سريع" },
                    suggestionText = text,
                    note = s.optString("note", text).ifBlank { text },
                    defaultAmount = amount,
                    targetKeyword = s.optString("targetKeyword", "طعام"),
                    iconName = s.optString("iconName", "AutoAwesome")
                )
            } else null
        }

        val insights = buildList {
            val arr = root.optJSONArray("insights")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    if (!arr.isNull(i)) {
                        val item = arr.optString(i, "").trim()
                        if (item.isNotBlank() && !item.equals("null", ignoreCase = true)) add(item)
                    }
                }
            }
        }
        return ParsedHomeAiPayload(suggestion = suggestion, insights = insights)
    }
}
