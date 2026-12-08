package com.example.data.remote

import com.example.data.local.ArticleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ArticleSummaryResult(
    val id: String,
    val bullet1: String,
    val bullet2: String
)

data class BriefingTopicSection(
    val topic: String,
    val summaryPoints: List<String>,
    val keyStories: List<String>
)

data class DailyBriefingDigest(
    val title: String,
    val executiveSummary: String,
    val sections: List<BriefingTopicSection>
)

/** An article rewritten in Arabic for the in-app reader (cached as JSON in Room). */
data class ArabicArticle(
    val title: String,
    val paragraphs: List<String>,
    /** False when only the RSS snippet/summary was available (full text couldn't be fetched). */
    val isFullText: Boolean = true
) {
    fun toJson(): String = JSONObject().apply {
        put("title", title)
        put("paragraphs", JSONArray(paragraphs))
        put("isFullText", isFullText)
    }.toString()

    companion object {
        fun fromJson(json: String): ArabicArticle {
            val obj = JSONObject(json)
            val arr = obj.optJSONArray("paragraphs") ?: JSONArray()
            val paragraphs = (0 until arr.length()).map { arr.optString(it).trim() }.filter { it.isNotBlank() }
            return ArabicArticle(
                title = obj.optString("title").trim(),
                paragraphs = paragraphs,
                isFullText = obj.optBoolean("isFullText", true)
            )
        }
    }
}

/** «ملخص كامل»: a structured Arabic summary of one article (cached as JSON in Room). */
data class FullArticleSummary(
    val headline: String,
    /** What the story is about, in 2–4 sentences. */
    val overview: String,
    val keyPoints: List<String>,
    /** Figures, names, dates and places mentioned in the article. */
    val keyFacts: List<String>,
    /** Background that helps understand the story; may be empty. */
    val context: String,
    /** Why it matters / what it means for the reader. */
    val takeaway: String,
    /** False when only the RSS snippet was available (full text couldn't be fetched). */
    val isFullText: Boolean = true
) {
    val isUsable: Boolean
        get() = overview.isNotBlank() && keyPoints.isNotEmpty()

    fun toJson(): String = JSONObject().apply {
        put("headline", headline)
        put("overview", overview)
        put("keyPoints", JSONArray(keyPoints))
        put("keyFacts", JSONArray(keyFacts))
        put("context", context)
        put("takeaway", takeaway)
        put("isFullText", isFullText)
    }.toString()

    companion object {
        private fun JSONObject.strings(name: String): List<String> {
            val arr = optJSONArray(name) ?: return emptyList()
            return (0 until arr.length()).map { arr.optString(it).trim() }.filter { it.isNotBlank() }
        }

        fun fromJson(json: String): FullArticleSummary {
            val obj = JSONObject(json)
            return FullArticleSummary(
                headline = obj.optString("headline").trim(),
                overview = obj.optString("overview").trim(),
                keyPoints = obj.strings("keyPoints"),
                keyFacts = obj.strings("keyFacts"),
                context = obj.optString("context").trim(),
                takeaway = obj.optString("takeaway").trim(),
                isFullText = obj.optBoolean("isFullText", true)
            )
        }
    }
}

data class ChatHistoryTurn(
    val role: String, // "user" or "model"
    val text: String
)

/** A failed Gemini HTTP call; [retryWithOtherModel] marks errors another model may not have. */
class GeminiApiException(
    message: String,
    val httpCode: Int? = null,
    val retryWithOtherModel: Boolean = false,
    val modelUnavailable: Boolean = false
) : IllegalStateException(message)

class GeminiRestClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build(),
    private val settingsProvider: suspend () -> GeminiModelSettings = { GeminiModelSettings() }
) {

    companion object {
        private const val MODELS_URL = "${GeminiModels.API_BASE}/models"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    /** Last model that answered successfully; tried first in automatic mode. */
    @Volatile
    var lastWorkingModel: String? = null
        private set

    /** Models the key turned out not to have (404), skipped for the rest of the session. */
    private val unavailableModels = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    suspend fun verifyApiKey(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().put(JSONObject().put("text", "قل: تم الاتصال بنجاح")))
                })
            })
            put("generationConfig", JSONObject().apply {
                put("maxOutputTokens", 32)
                put("temperature", 0.1)
            })
        }
        callWithFallback(apiKey, body).map { text ->
            val ok = text.trim().ifEmpty { "تم الاتصال بنجاح" }
            lastWorkingModel?.let { "$ok (${GeminiModels.label(it)})" } ?: ok
        }
    }

    suspend fun summarizeArticlesBatch(
        apiKey: String,
        articles: List<ArticleEntity>
    ): Result<List<ArticleSummaryResult>> = withContext(Dispatchers.IO) {
        if (articles.isEmpty()) return@withContext Result.success(emptyList())

        val promptBuilder = StringBuilder()
        promptBuilder.appendLine("أنت محرر أخبار عربي محترف. لخّص كل خبر من الأخبار التالية بالعربية الفصحى الواضحة في نقطتين مفيدتين:")
        promptBuilder.appendLine("- bullet1: جملة كاملة تشرح ماذا حدث ومن المعني به وأين ومتى إن كان ذلك معروفاً.")
        promptBuilder.appendLine("- bullet2: جملة كاملة بأهم تفصيل أو رقم أو سبب أو نتيجة، أو بما يعنيه الخبر للقارئ.")
        promptBuilder.appendLine("لا تكرر العنوان حرفياً، وكل نقطة بين 15 و35 كلمة. إذا كان الخبر بلغة أخرى فترجم معناه ولخصه بالعربية مباشرة. إذا لم يتوفر مقتطف فاعتمد على العنوان وحده دون اختلاق تفاصيل، ولا تذكر روابط أو عدد النقاط والتعليقات.")
        promptBuilder.appendLine("الأخبار:")
        articles.forEach { article ->
            promptBuilder.appendLine("- id: ${article.id}")
            promptBuilder.appendLine("  المصدر: ${article.source}")
            promptBuilder.appendLine("  العنوان: ${article.title}")
            val snippet = article.displaySnippet
            if (snippet.isNotBlank()) {
                promptBuilder.appendLine("  المقتطف: $snippet")
            }
        }

        val schema = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("summaries", JSONObject().apply {
                    put("type", "ARRAY")
                    put("items", JSONObject().apply {
                        put("type", "OBJECT")
                        put("properties", JSONObject().apply {
                            put("id", JSONObject().put("type", "STRING"))
                            put("bullet1", JSONObject().put("type", "STRING"))
                            put("bullet2", JSONObject().put("type", "STRING"))
                        })
                        put("required", JSONArray().put("id").put("bullet1").put("bullet2"))
                    })
                })
            })
            put("required", JSONArray().put("summaries"))
        }

        val requestBody = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", promptBuilder.toString())))
            }))
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("responseSchema", schema)
                put("temperature", 0.3)
                put("maxOutputTokens", 4096)
            })
        }

        callWithFallback(apiKey, requestBody).mapCatching { jsonText ->
            val root = JSONObject(jsonText)
            val arr = root.getJSONArray("summaries")
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.optString("id")
                    val b1 = obj.optString("bullet1").trim()
                    val b2 = obj.optString("bullet2").trim()
                    if (id.isNotBlank() && b1.isNotBlank() && b2.isNotBlank()) {
                        add(ArticleSummaryResult(id = id, bullet1 = b1, bullet2 = b2))
                    }
                }
            }
        }
    }

    suspend fun generateDailyBriefing(
        apiKey: String,
        articles: List<ArticleEntity>
    ): Result<DailyBriefingDigest> = withContext(Dispatchers.IO) {
        if (articles.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("لا توجد أخبار كافية خلال آخر ٢٤ ساعة."))
        }

        val grouped = articles.take(35).groupBy { it.topic }
        val promptBuilder = StringBuilder()
        promptBuilder.appendLine("أنت رئيس تحرير نشرة إخبارية عربية تنفيذية. قم بتوليد «ملخص اليوم» باللغة العربية الفصحى الأنيقة انطلاقاً من أخبار آخر ٢٤ ساعة المجمعة حسب الموضوع.")
        promptBuilder.appendLine("اكتب نظرة تنفيذية شاملة في فقرة واحدة مركزة، ثم أنشئ قسماً لكل موضوع رئيسي يتضمن أهم النقاط التحليلية (٢ إلى ٤ نقاط) وعناوين أبرز الأخبار المرتبطة.")
        promptBuilder.appendLine()
        grouped.forEach { (topic, list) ->
            promptBuilder.appendLine("### الموضوع: $topic")
            list.take(6).forEach { a ->
                promptBuilder.appendLine("- [${a.source}] ${a.title} ${if (a.snippet.isNotBlank()) ": ${a.snippet}" else ""}")
            }
            promptBuilder.appendLine()
        }

        val schema = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("title", JSONObject().put("type", "STRING"))
                put("executiveSummary", JSONObject().put("type", "STRING"))
                put("sections", JSONObject().apply {
                    put("type", "ARRAY")
                    put("items", JSONObject().apply {
                        put("type", "OBJECT")
                        put("properties", JSONObject().apply {
                            put("topic", JSONObject().put("type", "STRING"))
                            put("summaryPoints", JSONObject().apply {
                                put("type", "ARRAY")
                                put("items", JSONObject().put("type", "STRING"))
                            })
                            put("keyStories", JSONObject().apply {
                                put("type", "ARRAY")
                                put("items", JSONObject().put("type", "STRING"))
                            })
                        })
                        put("required", JSONArray().put("topic").put("summaryPoints").put("keyStories"))
                    })
                })
            })
            put("required", JSONArray().put("title").put("executiveSummary").put("sections"))
        }

        val requestBody = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", promptBuilder.toString())))
            }))
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("responseSchema", schema)
                put("temperature", 0.35)
                put("maxOutputTokens", 4096)
            })
        }

        callWithFallback(apiKey, requestBody).mapCatching { rawJson ->
            parseDailyBriefingJson(rawJson)
        }
    }

    fun parseDailyBriefingJson(rawJson: String): DailyBriefingDigest {
        val root = JSONObject(rawJson)
        val title = root.optString("title", "ملخص اليوم الإخباري")
        val exec = root.optString("executiveSummary", "")
        val sectionsArr = root.optJSONArray("sections") ?: JSONArray()
        val sections = buildList {
            for (i in 0 until sectionsArr.length()) {
                val sec = sectionsArr.getJSONObject(i)
                val topic = sec.optString("topic")
                val ptsArr = sec.optJSONArray("summaryPoints") ?: JSONArray()
                val storiesArr = sec.optJSONArray("keyStories") ?: JSONArray()
                val points = (0 until ptsArr.length()).mapNotNull { ptsArr.optString(it).takeIf { s -> s.isNotBlank() } }
                val stories = (0 until storiesArr.length()).mapNotNull { storiesArr.optString(it).takeIf { s -> s.isNotBlank() } }
                if (topic.isNotBlank() && points.isNotEmpty()) {
                    add(BriefingTopicSection(topic = topic, summaryPoints = points, keyStories = stories))
                }
            }
        }
        return DailyBriefingDigest(title = title, executiveSummary = exec, sections = sections)
    }

    /** Translates non-Arabic headlines into natural Arabic. Returns id -> Arabic title. */
    suspend fun translateTitlesBatch(
        apiKey: String,
        articles: List<ArticleEntity>
    ): Result<Map<String, String>> = withContext(Dispatchers.IO) {
        if (articles.isEmpty()) return@withContext Result.success(emptyMap())

        val prompt = StringBuilder()
        prompt.appendLine("أنت مترجم صحفي محترف. ترجم عناوين الأخبار التالية إلى عربية فصحى واضحة وطبيعية بأسلوب العناوين الصحفية العربية.")
        prompt.appendLine("حافظ على أسماء الأعلام والأرقام بدقة، ولا تضف معلومات غير موجودة، وأزل اسم المصدر إن ظهر في نهاية العنوان.")
        prompt.appendLine("العناوين:")
        articles.forEach { a ->
            prompt.appendLine("- id: ${a.id}")
            prompt.appendLine("  title: ${a.title}")
        }

        val schema = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("translations", JSONObject().apply {
                    put("type", "ARRAY")
                    put("items", JSONObject().apply {
                        put("type", "OBJECT")
                        put("properties", JSONObject().apply {
                            put("id", JSONObject().put("type", "STRING"))
                            put("titleAr", JSONObject().put("type", "STRING"))
                        })
                        put("required", JSONArray().put("id").put("titleAr"))
                    })
                })
            })
            put("required", JSONArray().put("translations"))
        }

        callWithFallback(apiKey, jsonRequest(prompt.toString(), schema, 0.2, 2048)).mapCatching { jsonText ->
            val arr = JSONObject(jsonText).getJSONArray("translations")
            buildMap {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.optString("id")
                    val titleAr = obj.optString("titleAr").trim()
                    if (id.isNotBlank() && titleAr.isNotBlank()) put(id, titleAr)
                }
            }
        }
    }

    /**
     * Turns extracted article text (any language) into a clean Arabic article for the in-app
     * reader. When [articleText] is empty, writes a short Arabic overview from [fallbackContext].
     */
    suspend fun formatArticleArabic(
        apiKey: String,
        title: String,
        source: String,
        articleText: String,
        fallbackContext: String
    ): Result<ArabicArticle> = withContext(Dispatchers.IO) {
        val prompt = StringBuilder()
        if (articleText.isNotBlank()) {
            prompt.appendLine("أنت محرر صحفي عربي محترف. أعد كتابة نص الخبر التالي بالعربية الفصحى الواضحة في فقرات مترابطة وسهلة القراءة.")
            prompt.appendLine("إن كان النص بلغة أخرى فترجمه ترجمة أمينة وطبيعية. حافظ على كل الحقائق والأرقام والأسماء والاقتباسات، ولا تضف معلومات من عندك.")
            prompt.appendLine("احذف ما لا يخص الخبر (الإعلانات، روابط «اقرأ أيضاً»، دعوات الاشتراك، حقوق النشر، قوائم التنقل).")
            prompt.appendLine("اجعل كل فقرة من 2 إلى 4 جمل، واكتب عنواناً عربياً دقيقاً.")
        } else {
            prompt.appendLine("أنت محرر صحفي عربي محترف. تعذر جلب النص الكامل لهذا الخبر، فاكتب عرضاً عربياً موجزاً وواضحاً (فقرتين إلى ثلاث) اعتماداً فقط على المعلومات المتاحة أدناه، دون اختلاق أي تفاصيل.")
            prompt.appendLine("اكتب عنواناً عربياً دقيقاً.")
        }
        prompt.appendLine()
        prompt.appendLine("المصدر: $source")
        prompt.appendLine("العنوان الأصلي: $title")
        if (articleText.isNotBlank()) {
            prompt.appendLine("نص الخبر:")
            prompt.appendLine(articleText)
        } else {
            prompt.appendLine("المعلومات المتاحة:")
            prompt.appendLine(fallbackContext)
        }

        val schema = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("title", JSONObject().put("type", "STRING"))
                put("paragraphs", JSONObject().apply {
                    put("type", "ARRAY")
                    put("items", JSONObject().put("type", "STRING"))
                })
            })
            put("required", JSONArray().put("title").put("paragraphs"))
        }

        callWithFallback(apiKey, jsonRequest(prompt.toString(), schema, 0.3, 8192)).mapCatching { jsonText ->
            val parsed = ArabicArticle.fromJson(jsonText)
            if (parsed.paragraphs.isEmpty()) throw IllegalStateException("لم يُرجع Gemini نصاً للخبر.")
            parsed
        }
    }

    /**
     * «ملخص كامل»: a comprehensive, structured Arabic summary of one article from its full
     * text ([articleText]); when that is empty, from [fallbackContext] only, without inventing.
     */
    suspend fun summarizeArticleFull(
        apiKey: String,
        title: String,
        source: String,
        articleText: String,
        fallbackContext: String
    ): Result<FullArticleSummary> = withContext(Dispatchers.IO) {
        val prompt = StringBuilder()
        prompt.appendLine("أنت محرر صحفي عربي محترف. اكتب ملخصاً عربياً شاملاً وواضحاً لهذا الخبر يغني القارئ عن قراءة المقال كاملاً، بالعربية الفصحى السهلة.")
        prompt.appendLine("إن كان النص بلغة أخرى فاكتب الملخص بالعربية مباشرة، واكتب أسماء الأعلام كما تُكتب عادة في الصحافة العربية.")
        prompt.appendLine("اعتمد فقط على المعلومات الواردة أدناه، ولا تضف أي معلومة أو رقم من عندك. تجاهل الإعلانات وروابط «اقرأ أيضاً» ودعوات الاشتراك.")
        prompt.appendLine("الحقول المطلوبة:")
        prompt.appendLine("- headline: عنوان عربي دقيق للخبر.")
        prompt.appendLine("- overview: فقرة من 2 إلى 4 جمل تشرح موضوع الخبر: ماذا حدث، ومن المعني، وأين ومتى.")
        prompt.appendLine("- keyPoints: من 3 إلى 6 نقاط، كل نقطة جملة كاملة مفهومة وحدها تغطي فكرة رئيسية مختلفة.")
        prompt.appendLine("- keyFacts: الأرقام والإحصاءات والأسماء والجهات والتواريخ والأماكن المذكورة، كل عنصر سطر قصير مثل «القيمة: 2.5 مليار دولار». اتركها فارغة إن لم يرد شيء منها.")
        prompt.appendLine("- context: خلفية تساعد على فهم الخبر إن وردت في النص (جملة إلى ثلاث)، أو نص فارغ.")
        prompt.appendLine("- takeaway: الخلاصة العملية: لماذا يهم هذا الخبر وما الذي يعنيه للقارئ أو ما المتوقع بعده (جملة إلى جملتين).")
        if (articleText.isBlank()) {
            prompt.appendLine("تنبيه: تعذر جلب نص المقال، فالمتاح هو العنوان والمقتطف فقط؛ اكتب ما تسمح به هذه المعلومات دون اختلاق، ويجوز أن تكون keyPoints نقطتين أو ثلاثاً.")
        }
        prompt.appendLine()
        prompt.appendLine("المصدر: $source")
        prompt.appendLine("العنوان الأصلي: $title")
        if (articleText.isNotBlank()) {
            prompt.appendLine("نص المقال:")
            prompt.appendLine(articleText)
        } else {
            prompt.appendLine("المعلومات المتاحة:")
            prompt.appendLine(fallbackContext)
        }

        val stringList = JSONObject().apply {
            put("type", "ARRAY")
            put("items", JSONObject().put("type", "STRING"))
        }
        val schema = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("headline", JSONObject().put("type", "STRING"))
                put("overview", JSONObject().put("type", "STRING"))
                put("keyPoints", stringList)
                put("keyFacts", JSONObject(stringList.toString()))
                put("context", JSONObject().put("type", "STRING"))
                put("takeaway", JSONObject().put("type", "STRING"))
            })
            put(
                "required",
                JSONArray().put("headline").put("overview").put("keyPoints").put("keyFacts").put("context").put("takeaway")
            )
            put(
                "propertyOrdering",
                JSONArray().put("headline").put("overview").put("keyPoints").put("keyFacts").put("context").put("takeaway")
            )
        }

        callWithFallback(apiKey, jsonRequest(prompt.toString(), schema, 0.3, 4096)).mapCatching { jsonText ->
            val parsed = FullArticleSummary.fromJson(jsonText)
            if (!parsed.isUsable) throw IllegalStateException("لم يُرجع Gemini ملخصاً للخبر.")
            parsed
        }
    }

    private fun jsonRequest(prompt: String, schema: JSONObject, temperature: Double, maxTokens: Int) =
        JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            }))
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("responseSchema", schema)
                put("temperature", temperature)
                put("maxOutputTokens", maxTokens)
            })
        }

    suspend fun chatWithNewsContext(
        apiKey: String,
        userMessage: String,
        history: List<ChatHistoryTurn>,
        recentArticles: List<ArticleEntity>,
        focusedArticle: ArticleEntity?
    ): Result<String> = withContext(Dispatchers.IO) {
        val systemBuilder = StringBuilder()
        systemBuilder.appendLine("أنت مساعد «حديث الساعة»، مساعد إخباري ذكي يتحدث العربية بطلاقة ووضوح ودقة، وبأسلوب تحليلي حديث ومباشر.")
        systemBuilder.appendLine("لديك معرفة كاملة بأخبار اليوم الملتقطة أدناه. استند إليها عند الإجابة عن الأسئلة الإخبارية، واذكر المصادر عند الحاجة. إذا طُلب منك النقاش في موضوع عام، أجب بوضوح وموضوعية.")
        if (focusedArticle != null) {
            systemBuilder.appendLine()
            systemBuilder.appendLine("الخبر المحدد الذي يركز عليه المستخدم حالياً:")
            systemBuilder.appendLine("- العنوان: ${focusedArticle.displayTitle}")
            systemBuilder.appendLine("- المصدر: ${focusedArticle.source}")
            systemBuilder.appendLine("- الموضوع: ${focusedArticle.topic}")
            if (!focusedArticle.aiSummaryBullet1.isNullOrBlank()) {
                systemBuilder.appendLine("- ملخص: ${focusedArticle.aiSummaryBullet1} | ${focusedArticle.aiSummaryBullet2.orEmpty()}")
            }
            if (focusedArticle.displaySnippet.isNotBlank()) {
                systemBuilder.appendLine("- التفاصيل المتاحة: ${focusedArticle.displaySnippet}")
            }
        }
        if (recentArticles.isNotEmpty()) {
            systemBuilder.appendLine()
            systemBuilder.appendLine("قائمة أبرز أخبار اليوم المتوفرة في الخلاصة:")
            recentArticles.take(25).forEachIndexed { idx, a ->
                systemBuilder.appendLine("${idx + 1}. [${a.topic} - ${a.source}] ${a.title}")
            }
        }

        val contentsArray = JSONArray()
        history.takeLast(12).forEach { turn ->
            contentsArray.put(JSONObject().apply {
                put("role", turn.role)
                put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
            })
        }
        contentsArray.put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
        })

        val requestBody = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemBuilder.toString())))
            })
            put("contents", contentsArray)
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.5)
                put("maxOutputTokens", 2048)
            })
        }

        callWithFallback(apiKey, requestBody)
    }

    /**
     * Calls generateContent with the user's preferred model, then (if automatic fallback is
     * on) the next models of [GeminiModels.FALLBACK_CHAIN] whenever a model is retired (404),
     * unsupported, rate-limited or temporarily unavailable. If every known model is gone, the
     * Flash models the key can actually use are discovered via ListModels.
     */
    private suspend fun callWithFallback(apiKey: String, payload: JSONObject): Result<String> {
        val settings = settingsProvider()
        // The requested model is always tried; fallbacks already found retired are skipped.
        val ordered = settings.candidateModels(lastWorkingModel)
        val candidates = listOf(ordered.first()) + ordered.drop(1).filterNot { it in unavailableModels }

        var lastError: GeminiApiException? = null
        var allUnavailable = true
        for (model in candidates) {
            val result = executeGenerateContent(apiKey, model, payload)
            if (result.isSuccess) {
                lastWorkingModel = model
                return result
            }
            val error = result.exceptionOrNull() as? GeminiApiException
                ?: return result
            lastError = error
            if (error.modelUnavailable) unavailableModels.add(model) else allUnavailable = false
            if (!error.retryWithOtherModel) return result
        }

        // Every configured model was retired: ask the API which Flash models this key has.
        if (settings.autoFallback && allUnavailable) {
            for (model in discoverFlashModels(apiKey).filterNot { it in candidates }.take(3)) {
                val result = executeGenerateContent(apiKey, model, payload)
                if (result.isSuccess) {
                    lastWorkingModel = model
                    return result
                }
                val error = result.exceptionOrNull() as? GeminiApiException ?: return result
                lastError = error
                if (!error.retryWithOtherModel) return result
            }
        }

        val message = when {
            lastError == null -> "تعذر الاتصال بخدمة Gemini."
            allUnavailable && !settings.autoFallback ->
                "النموذج ${GeminiModels.label(candidates.first())} لم يعد متاحاً. اختر نموذجاً آخر أو فعّل التبديل التلقائي في تبويب «اهتماماتي»."
            allUnavailable ->
                "لا يتوفر حالياً أي نموذج Gemini مدعوم لهذا المفتاح. جرّب لاحقاً أو أنشئ مفتاحاً جديداً من Google AI Studio."
            else -> lastError.message ?: "تعذر الاتصال بخدمة Gemini."
        }
        return Result.failure(GeminiApiException(message, lastError?.httpCode))
    }

    /** Flash models (generateContent-capable) available to [apiKey], newest first, lite preferred. */
    private fun discoverFlashModels(apiKey: String): List<String> = try {
        val request = Request.Builder()
            .url("$MODELS_URL?pageSize=200")
            .header("x-goog-api-key", apiKey.trim())
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val models = JSONObject(response.body?.string().orEmpty()).optJSONArray("models") ?: return emptyList()
            buildList {
                for (i in 0 until models.length()) {
                    val m = models.optJSONObject(i) ?: continue
                    val name = GeminiModels.normalize(m.optString("name"))
                    val methods = m.optJSONArray("supportedGenerationMethods")
                    val canGenerate = methods != null && (0 until methods.length()).any { methods.optString(it) == "generateContent" }
                    if (canGenerate && name.startsWith("gemini-") && "flash" in name && !GeminiModels.isRetired(name) &&
                        listOf("image", "tts", "audio", "live", "thinking", "exp", "preview").none { it in name }
                    ) add(name)
                }
            }.sortedWith(
                compareByDescending<String> { versionOf(it) }
                    .thenByDescending { "lite" in it }
            )
        }
    } catch (_: Exception) {
        emptyList()
    }

    private fun versionOf(model: String): Double =
        Regex("gemini-(\\d+(?:\\.\\d+)?)").find(model)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0

    private fun executeGenerateContent(
        apiKey: String,
        model: String,
        payload: JSONObject
    ): Result<String> {
        return try {
            val url = "$MODELS_URL/${GeminiModels.normalize(model)}:generateContent"
            val body = payload.toString().toRequestBody(JSON_MEDIA_TYPE)
            val request = Request.Builder()
                .url(url)
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey.trim())
                .post(body)
                .build()

            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val apiMessage = runCatching {
                        JSONObject(rawBody).optJSONObject("error")?.optString("message")
                    }.getOrNull()
                    val lowerMsg = apiMessage.orEmpty().lowercase()
                    val modelGone = response.code == 404 ||
                        (response.code == 400 && "model" in lowerMsg &&
                            listOf("not found", "no longer available", "not supported", "deprecated", "is not available").any { it in lowerMsg })
                    val transient = response.code == 429 || response.code == 500 ||
                        response.code == 502 || response.code == 503 || response.code == 504
                    val friendly = when {
                        modelGone -> "النموذج $model غير متاح حالياً."
                        response.code == 400 || response.code == 401 || response.code == 403 ->
                            "مفتاح Gemini API غير صالح أو لا يملك الصلاحية (${response.code}). تحقق من المفتاح في تبويب اهتماماتي."
                        response.code == 429 -> "تم تجاوز الحد المجاني لطلبات Gemini حالياً (429). حاول بعد قليل."
                        transient -> "خدمة Gemini مشغولة مؤقتاً (${response.code}). حاول بعد قليل."
                        else -> "خطأ من خادم Gemini (${response.code}): ${apiMessage ?: response.message}"
                    }
                    return Result.failure(
                        GeminiApiException(
                            message = friendly,
                            httpCode = response.code,
                            retryWithOtherModel = modelGone || transient,
                            modelUnavailable = modelGone
                        )
                    )
                }

                val json = JSONObject(rawBody)
                val candidates = json.optJSONArray("candidates")
                val firstCandidate = candidates?.optJSONObject(0)
                val parts = firstCandidate?.optJSONObject("content")?.optJSONArray("parts")
                val textBuilder = StringBuilder()
                if (parts != null) {
                    for (i in 0 until parts.length()) {
                        textBuilder.append(parts.optJSONObject(i)?.optString("text").orEmpty())
                    }
                }
                val resultText = textBuilder.toString().trim()
                if (resultText.isEmpty()) {
                    Result.failure(IllegalStateException("لم يُرجع Gemini أي نص للاستجابة."))
                } else {
                    Result.success(resultText)
                }
            }
        } catch (e: Exception) {
            val timeout = e is java.io.InterruptedIOException
            Result.failure(
                GeminiApiException(
                    message = if (timeout) "انتهت مهلة الاتصال بخدمة Gemini. حاول مرة أخرى."
                    else "تعذر الاتصال بخدمة Gemini: ${e.localizedMessage ?: "خطأ غير معروف"}",
                    retryWithOtherModel = timeout
                )
            )
        }
    }
}
