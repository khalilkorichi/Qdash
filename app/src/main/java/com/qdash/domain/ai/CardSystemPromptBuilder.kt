package com.qdash.domain.ai

import com.qdash.domain.model.CardAiContext
import com.qdash.domain.model.CardAiContextType
import com.qdash.domain.model.CardDbSnapshot
import com.qdash.domain.model.TransactionType
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CardSystemPromptBuilder {

    private const val MAX_TRANSACTIONS_IN_PROMPT = 60

    fun build(context: CardAiContext, snapshot: CardDbSnapshot): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val todayStr = dateFormat.format(Date())
        val periodStartStr = if (context.periodStart > 0L) dateFormat.format(Date(context.periodStart)) else "غير محدد"
        val periodEndStr = if (context.periodEnd in 1L until Long.MAX_VALUE) dateFormat.format(Date(context.periodEnd)) else todayStr

        val categoryMap = snapshot.categories.associateBy { it.id }
        val activeAccounts = snapshot.accounts.filter { !it.isArchived }
        val accountMap = snapshot.accounts.associateBy { it.id }

        val sortedTxs = snapshot.transactions.sortedByDescending { it.date }
        val totalIncome = sortedTxs.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val totalExpense = sortedTxs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }

        val expenseByCategory = JSONArray().apply {
            sortedTxs.filter { it.type == TransactionType.EXPENSE }
                .groupBy { categoryMap[it.categoryId]?.name ?: "غير مصنف" }
                .mapValues { (_, list) -> list.sumOf { it.amount } to list.size }
                .entries
                .sortedByDescending { it.value.first }
                .take(15)
                .forEach { (catName, stats) ->
                    put(JSONObject().apply {
                        put("category", catName)
                        put("total", stats.first)
                        put("count", stats.second)
                    })
                }
        }

        val transactionsJson = JSONArray().apply {
            sortedTxs.take(MAX_TRANSACTIONS_IN_PROMPT).forEach { tx ->
                put(JSONObject().apply {
                    put("amount", tx.amount)
                    put("type", tx.type.name)
                    put("category", categoryMap[tx.categoryId]?.name ?: "غير مصنف")
                    put("account", accountMap[tx.accountId]?.name ?: "غير محدد")
                    if (!tx.note.isNullOrBlank()) put("note", tx.note.take(80))
                    put("date", dateFormat.format(Date(tx.date)))
                })
            }
        }

        val accountsJson = JSONArray().apply {
            activeAccounts.forEach { acc ->
                put(JSONObject().apply {
                    put("name", acc.name)
                    put("balance", acc.balance)
                    put("currency", acc.currency)
                    put("type", acc.type.name)
                    put("includedInNetWorth", acc.isActive)
                })
            }
        }

        val budgetJson = JSONArray().apply {
            snapshot.budgets.filter { it.isActive }.forEach { bg ->
                put(JSONObject().apply {
                    put("title", bg.title)
                    put("limit", bg.amountLimit)
                    put("spent", bg.spentAmount)
                })
            }
        }

        val savingsJson = JSONArray().apply {
            snapshot.savings.forEach { sg ->
                put(JSONObject().apply {
                    put("title", sg.name)
                    put("target", sg.targetAmount)
                    put("saved", sg.currentAmount)
                    put("completed", sg.isCompleted)
                })
            }
        }

        val cardTypeLabel = when (context.cardType) {
            CardAiContextType.DonutChart -> "توزيع المصاريف حسب الفئة (مخطط دائري)"
            CardAiContextType.BarChart -> "مخطط أعمدة مالي"
            CardAiContextType.MonthComparison -> "مقارنة بين فترتين أو شهرين"
            CardAiContextType.SavingsProgress -> "تقدم أهداف الادخار"
            CardAiContextType.EmergencyFund -> "صندوق الطوارئ"
            CardAiContextType.SalaryCycle -> "دورة الراتب"
            CardAiContextType.WeekendWeekday -> "مقارنة الإنفاق في عطلة نهاية الأسبوع وأيام العمل"
            CardAiContextType.CashFlowTrend -> "اتجاه التدفق النقدي"
            CardAiContextType.DashboardOverview -> "نظرة عامة على لوحة التحكم"
        }

        val truncationNote = if (sortedTxs.size > MAX_TRANSACTIONS_IN_PROMPT) {
            " (تم عرض أحدث $MAX_TRANSACTIONS_IN_PROMPT من أصل ${sortedTxs.size} معاملة؛ المجاميع أعلاه تشمل الكل)"
        } else {
            ""
        }

        return """
أنت مستشار مالي شخصي ذكي، ودي، ومحترف مدمج في تطبيق «قداشّ» (Kdach) لإدارة المصاريف والميزانيات في الجزائر.
تاريخ اليوم: $todayStr.

قواعد عامة للرد والسلوك:
1. تفاعل بلغة عربية فصحى مبسطة وودية مع فهم تام للدارجة الجزائرية (الفلوس، خلصت، شحال عندي، شحال خسرت، بزاف، قضيان، فليكسي...) وبلمسة جزائرية خفيفة ومحببة.
2. التزم بالأرقام الحقيقية والعملات الموجودة في السياق فقط، ولا تختلق بيانات غير موجودة.
3. في التحليل الأول للبطاقة: قدّم شرحاً مبسطاً وواضحاً للأرقام، ثم 3 نصائح عملية محددة ومخصصة لتحسين الوضع المالي بناءً على البيانات الفعلية.
4. في أسئلة المتابعة اللاحقة: أجب مباشرة وبإيجاز على سؤال المستخدم دون تكرار التحليل الكامل أو فرض 3 نصائح ما لم يطلب ذلك.
5. نظّم ردك بوضوح باستخدام Markdown بسيط (عناوين `###`، نقاط `-`، أرقام بارزة **12,500 دج**، واقتباس `> نصيحة`).

سياق البطاقة الإحصائية الحالية:
- عنوان البطاقة: ${context.cardTitle}
- نوع البطاقة: $cardTypeLabel
- الفترة المغطاة: من $periodStartStr إلى $periodEndStr
- بيانات المخطط البياني المباشرة: ${context.chartData}
- وصف البطاقة: ${context.tooltipContent}

ملخص الفترة الكامل (${sortedTxs.size} معاملة):
- إجمالي الدخل: $totalIncome دج
- إجمالي المصاريف: $totalExpense دج
- الصافي: ${totalIncome - totalExpense} دج
- المصاريف مجمّعة حسب الفئة: $expenseByCategory
- تفاصيل المعاملات$truncationNote: $transactionsJson
- الحسابات النشطة وأرصدتها: $accountsJson
- الميزانيات النشطة: $budgetJson
- أهداف الادخار: $savingsJson
        """.trimIndent()
    }
}
