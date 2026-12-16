# دليل نظام ونماذج ومزوّدي الذكاء الاصطناعي في تطبيق قداشّ (FinTrack-DZ)

آخر تحديث: **ديسمبر 2026** (بعد الفحص المباشر لنقاط النهاية وقوائم النماذج لكل مزوّد).

---

## 1. الهيكلية الموحّدة الجديدة

تم توحيد جميع مسارات الذكاء الاصطناعي (الدردشة العامة، النافذة العائمة، مساعد بطاقات التحليلات، ملخص واقتراح الصفحة الرئيسية، ماسح الفواتير، والتصنيف الذكي) عبر محرك واحد ومصدر حقيقة واحد للنماذج:

| الطبقة / الملف | المسؤولية |
| :--- | :--- |
| `domain/ai/AiModelCatalog.kt` | مصدر الحقيقة الوحيد (50 نموذجاً)، ترحيل المعرّفات القديمة، وسلاسل البدائل الخالية من التكرار `(provider, apiModelId)`. |
| `domain/ai/AiSystemPromptBuilder.kt` | موجه النظام الموحد للمحادثة العامة. |
| `domain/ai/CardSystemPromptBuilder.kt` | موجه سياق بطاقات التحليلات (بالتاريخ الحالي، أسماء الفئات، وتجميع كامل للمعاملات). |
| `data/ai/AiApiKeyResolver.kt` | جلب مفاتيح الـ API وفق أولوية موحّدة مع الإبقاء على آلية المفاتيح المشفّرة الاحتياطية للمزوّدين المدمجين. |
| `data/ai/AiHttpClient.kt` | إعداد `OkHttpClient` (تفضيل IPv4، مهل موحّدة)، إرجاع استجابات قابلة للإلغاء، تصنيف الأخطاء (`AuthFailure` / `RateLimitFailure` / `NetworkFailure` / `ConfigurationFailure`)، تنظيف وسوم `<think>`، وتطبيع سجل المحادثة. |
| `data/ai/GeminiApiClient.kt` | عميل Gemini `v1beta` (دعم `thinkingLevel` و`thinkingBudget`، تجاهل أجزاء `thought: true`، استدعاء الأدوات المتوازي والمتعدد الجولات مع الحفاظ على `thoughtSignature`، إعادة المحاولة التلقائية لنماذج Gemma، والرؤية). |
| `data/ai/OpenAiCompatibleClient.kt` | عميل موحّد لـ OpenRouter وOpenCode Zen وNVIDIA NIM وAgentRouter (ترويسات قياسية فقط دون انتحال، دعم أدوات متوازية، إزالة `<think>`، ومعالجة `content` النصي والمصفوفي والفارغ). |
| `data/ai/AiToolExecutor.kt` | مخططات أدوات موحّدة (7 أدوات تشمل الحذف والتحويلات) مع التحقق الصارم من المبالغ والحسابات ومنع تكرار الفئات. |
| `data/ai/AiDatabaseContextBuilder.kt` | بناء ملخص مالي دقيق من **كامل** المعاملات (مع تحويل العملات عبر `CurrencyValuationHelper`). |
| `data/ai/AiCatalogService.kt` | فحص توفر النماذج وحالة المزوّدين بدون استهلاك حصة (طلبات قراءة `GET /models` فقط، مع `GET /auth/key` لـ OpenRouter). |
| `data/repository/AiRepositoryImpl.kt` | تنسيق سلسلة البدائل، تخزين بصمات مفاتيح المصادقة الفاشلة مؤقتاً لتفادي إعادة المحاولة على نفس المفتاح المعطّل، وتفريغها تلقائياً عند تغيير المفتاح. |

---

## 2. المزوّدون الخمسة وسلسلة النماذج (50 نموذجاً)

> **النموذج الافتراضي العام:** `gemini-4-hydrogen`
> **النموذج الافتراضي السريع (JSON / الصفحة الرئيسية / التصنيف):** `gemini-3.5-flash-lite`

### 1. Google Gemini (`https://generativelanguage.googleapis.com/v1beta`) — 14 نموذجاً
- **المفتاح المدمج:** نشط (HTTP 200).
- **الطبقة المجانية / القياسية:**
  - `gemini-4-hydrogen` (متوازن / `MEDIUM`)، `gemini-4-hydrogen-low` (`LOW`)، `gemini-4-hydrogen-high` (`HIGH`)
  - `gemini-3.8-flash` (`MEDIUM`)، `gemini-flash-latest`
  - `gemini-3.5-flash-lite` (`LOW`)، `gemini-3.1-flash-lite` (`LOW`)، `gemini-flash-lite-latest`
  - `gemini-2.5-flash-lite` (`thinkingBudget = 0`)
  - `gemma-4-31b-it`، `gemma-4-26b-a4b-it` (مفتوحة المصدر مع توافق تلقائي للأدوات وتعليمات النظام)
- **يتطلب مفتاحاً مدفوعاً (Billing):**
  - `gemini-4-neon`، `gemini-4-carbon`، `gemini-3.1-pro-preview`

### 2. OpenRouter (`https://openrouter.ai/api/v1`) — 18 نموذجاً
- **الطبقة المجانية (12 نموذجاً، جميعها تدعم الأدوات):**
  - `openrouter/free`، `google/gemma-4-31b-it:free`، `google/gemma-4-26b-a4b-it:free`، `z-ai/glm-5.3:free`
  - `nvidia/nemotron-3.5-super-vl:free`، `nvidia/nemotron-3.5-lightning:free`، `nvidia/nemotron-3-ultra-550b-a55b:free`، `nvidia/nemotron-3-nano-omni-30b-a3b-reasoning:free`
  - `recursive/flint-v1.1:free`، `scaledown/toolcall:free`، `scaledown/toolcall-fast:free`، `liquid/lfm-3-1.7b:free`
- **مدفوعة (6 نماذج):**
  - `anthropic/claude-sonnet-5.5`، `anthropic/claude-opus-4.8`، `openai/gpt-5.5`، `openai/gpt-5.4-mini`، `deepseek/deepseek-v4.1-flash`، `deepseek/deepseek-v4-pro`
- **ملاحظة حالة المفتاح المدمج (ديسمبر 2026):** أعاد `POST /chat/completions` رمز **401 (`User not found`)**. لتشغيل نماذج OpenRouter، أضف مفتاحك الخاص من **الإعدادات ← متقدمة ← مفاتيح الذكاء الاصطناعي الخاصة**.

### 3. OpenCode Zen (`https://opencode.ai/zen/v1`) — 7 نماذج (بادئة داخلية `opencode/`)
- `deepseek-v4.1-flash-free`، `nemotron-3.5-super-vl-free`، `nemotron-3.5-lightning-free`، `mimo-v2.6-flash-free`، `hy4-flash-free`، `flint-v1.1-free`، `big-pickle`
- **ملاحظة حالة المفتاح المدمج (ديسمبر 2026):** أعاد رمز **401 (`api_key_expired`)**. أضف مفتاحاً جديداً من الإعدادات عند الحاجة.

### 4. NVIDIA NIM (`https://integrate.api.nvidia.com/v1`) — 7 نماذج (بادئة داخلية `nvidia-nim/`)
- `z-ai/glm-5.3-flash`، `qwen/qwen4-35b-a3b`، `moonshotai/kimi-k3.1-pro`، `minimaxai/minimax-m3.1-flash`
- `nvidia/nemotron-3.5-super-vl-120b-a12b`، `nvidia/nemotron-3.5-lightning-30b-a3b`، `stepfun-ai/step-5-preview`
- **ملاحظة:** لا يوجد مفتاح مدمج؛ يتطلب إدخال مفتاح `nvapi-...` الخاص بك في الإعدادات.

### 5. AgentRouter (`https://agentrouter.org/v1`) — 4 نماذج (بادئة داخلية `agentrouter/`)
- `glm-5.3`، `deepseek-v4-flash`، `gpt-5.6-sol`، `claude-opus-4-8`
- **ملاحظة:** لا يوجد مفتاح مدمج؛ يتطلب إدخال مفتاح خاص في الإعدادات. يعمل بترويسات HTTP قياسية فقط.

---

## 3. أولوية جلب مفاتيح الـ API والتنبيه الأمني

يتم حل المفتاح لكل مزوّد عبر `AiApiKeyResolver` بالترتيب التالي:
1. **المفتاح الخاص المحفوظ محلياً (BYOK)** من **الإعدادات ← متقدمة ← مفاتيح الذكاء الاصطناعي الخاصة** (يدعم المزوّدين الخمسة).
2. **System Property** (مثل `-DGEMINI_API_KEY`).
3. **متغير البيئة** (`GEMINI_API_KEY`، `OPENROUTER_API_KEY`، `OPENCODE_API_KEY`، `NVIDIA_API_KEY`، `AGENT_ROUTER_API_KEY`).
4. **BuildConfig** (المولّد من البيئة أثناء البناء).
5. **المفتاح الاحتياطي المدمج** (لـ Gemini وOpenRouter وOpenCode فقط عند عدم تشغيل وضع الاختبار).

> **تنبيه أمني مهم:**
> تم حذف كلمة مرور فك التشفير والنصوص المشفّرة من هذا الملف التوثيقي. تشفير مفاتيح API بكلمة مرور ثابتة داخل تطبيق عميل في مستودع عام لا يحمي المفاتيح من الاستخراج، وهو السبب الأرجح لإلغاء/تعطيل المفاتيح المدمجة تلقائياً. يُنصح بتدوير المفاتيح المدمجة ونقلها إلى خادم وسيط (Backend Proxy) أو الاعتماد على مفاتيح المستخدم الخاصة (BYOK) وحقنها عبر `local.properties` / أسرار CI فقط.

---

## 4. فحص التوفر بدون استهلاك الحصة واختبار النماذج

- عند الضغط على زر **التحديث** في منتقي النماذج (`AiModelPickerSheet`)، يستدعي التطبيق `GET /models` فقط لمعرفة النماذج المدرجة لدى كل مزوّد دون إرسال أي طلب توليد نصي.
- عند الضغط على أيقونة **الاختبار** بجانب نموذج محدد، يُرسل طلب خفيف (`pingModel`) لذلك النموذج فقط دون تفعيل البدائل ويعرض زمن الاستجابة (بالملي ثانية) أو سبب الفشل الدقيق.
