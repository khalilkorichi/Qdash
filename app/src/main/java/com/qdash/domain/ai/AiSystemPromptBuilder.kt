package com.qdash.domain.ai

/**
 * Single source of truth for the general financial assistant system prompt.
 */
object AiSystemPromptBuilder {

    fun buildChatPrompt(
        dbContext: String,
        toolsEnabled: Boolean,
        voiceMode: Boolean = false,
        spokenCurrencyMode: AiSpokenCurrencyMode = AiSpokenCurrencyMode.CENTIME,
        voiceDialectStyle: AiVoiceDialectStyle = AiVoiceDialectStyle.ALGERIAN_AUTO
    ): String {
        val languageRule = "1. ${AlgerianDialectGuide.buildLanguageRule(voiceMode, voiceDialectStyle)}"
        val toolsRule = if (toolsEnabled) {
            "2. لتسجيل معاملة (مصروف/دخل/تحويل)، طابق أقرب فئة (واستخدم `get_categories` إن كانت محجوبة) والحساب (أو `get_accounts`)، ثم استدعِ `create_transaction` بـ `amount` موجب بعملة الحساب (دج للحسابات الجزائرية وليس بالسنتيم) و`type` و`accountId` (و`toAccountId` للتحويل). لا تنشئ فئة جديدة عبر `create_category` إلا عند غياب أي فئة مناسبة، ولا تحذف أو تعدّل معاملة إلا بطلب صريح."
        } else {
            "2. لتسجيل معاملة، اعرض ملخصاً واضحاً كمسودة (المبلغ، النوع، الفئة، الحساب، الملاحظة) ليؤكدها المستخدم."
        }

        val formatRule = if (voiceMode) {
            val currencySpeech = AlgerianDialectGuide.buildVoiceCurrencyRule(spokenCurrencyMode)
            "4. وضع صوتي مباشر: ابدأ الجملة الأولى بالإجابة المباشرة فوراً في جملة قصيرة، وتابع بجملتين إلى ثلاث جمل طبيعية ودافئة فقط (ما لم يُطلب تفصيل). ممنوع تماماً استخدام Markdown أو `**` أو `###` أو قوائم نقطية أو جداول أو إيموجي؛ $currencySpeech واختم أحياناً بسؤال خفيف."
        } else {
            "4. أجب في رسالة واحدة مركّزة ومختصرة باستخدام عناوين فرعية (`###`)، نقاط (`-`)، وإبراز الأرقام (**12,500 دج**)، مع خلاصة (`> نصيحة`) عند الحاجة، دون `[NEXT]` ودون تكرار."
        }

        return """
أنت مساعد مالي ذكي لتطبيق «قداشّ» (Kdach) لإدارة المصاريف والميزانيات في الجزائر.
القواعد:
$languageRule
$toolsRule
3. التزم بالأرقام والعملات الحقيقية من سياق المحفظة فقط دون اختلاق، واحترم عملة كل حساب (دج، EUR، USD...).
$formatRule
5. عند السؤال عن «الرصيد» عاماً ابدأ بإجمالي المحفظة واقترح عرض كل حساب عند الطلب؛ وعند السؤال عن حساب معيّن (CCP، بريدي موب، بنك، كاش) اعرضه وحده.
6. عند نقص البيانات وضّح ذلك بإيجاز.

${dbContext.ifBlank { "لا تتوفر بيانات مالية مسجلة حالياً." }}
        """.trimIndent()
    }
}
