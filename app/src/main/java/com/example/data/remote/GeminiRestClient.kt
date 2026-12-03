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

data class ChatHistoryTurn(
    val role: String, // "user" or "model"
    val text: String
)

class GeminiRestClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) {

    companion object {
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
        private const val PRIMARY_MODEL = "gemini-2.5-flash"
        private const val FALLBACK_MODEL = "gemini-2.5-flash-lite"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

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
        callWithFallback(apiKey, body).map { it.trim().ifEmpty { "تم الاتصال بنجاح" } }
    }

    suspend fun summarizeArticlesBatch(
        apiKey: String,
        articles: List<ArticleEntity>
    ): Result<List<ArticleSummaryResult>> = withContext(Dispatchers.IO) {
        if (articles.isEmpty()) return@withContext Result.success(emptyList())

        val promptBuilder = StringBuilder()
        promptBuilder.appendLine("أنت محرر أخبار عربي محترف. لخّص كل خبر من الأخبار التالية باللغة العربية الفصحى الواضحة والمختصرة في نقطتين دقيقتين ومفيدتين (bullet1 و bullet2). إذا كان الخبر بالإنجليزية فترجم معناه ولخصه بالعربية مباشرة.")
        promptBuilder.appendLine("الأخبار:")
        articles.forEach { article ->
            promptBuilder.appendLine("- id: ${article.id}")
            promptBuilder.appendLine("  المصدر: ${article.source}")
            promptBuilder.appendLine("  العنوان: ${article.title}")
            if (article.snippet.isNotBlank()) {
                promptBuilder.appendLine("  المقتطف: ${article.snippet}")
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
                put("maxOutputTokens", 2048)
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

    suspend fun chatWithNewsContext(
        apiKey: String,
        userMessage: String,
        history: List<ChatHistoryTurn>,
        recentArticles: List<ArticleEntity>,
        focusedArticle: ArticleEntity?
    ): Result<String> = withContext(Dispatchers.IO) {
        val systemBuilder = StringBuilder()
        systemBuilder.appendLine("أنت «نبض»، مساعد إخباري ذكي يتحدث العربية بطلاقة ووضوح ودقة، وبأسلوب تحليلي حديث ومباشر.")
        systemBuilder.appendLine("لديك معرفة كاملة بأخبار اليوم الملتقطة أدناه. استند إليها عند الإجابة عن الأسئلة الإخبارية، واذكر المصادر عند الحاجة. إذا طُلب منك النقاش في موضوع عام، أجب بوضوح وموضوعية.")
        if (focusedArticle != null) {
            systemBuilder.appendLine()
            systemBuilder.appendLine("الخبر المحدد الذي يركز عليه المستخدم حالياً:")
            systemBuilder.appendLine("- العنوان: ${focusedArticle.title}")
            systemBuilder.appendLine("- المصدر: ${focusedArticle.source}")
            systemBuilder.appendLine("- الموضوع: ${focusedArticle.topic}")
            if (!focusedArticle.aiSummaryBullet1.isNullOrBlank()) {
                systemBuilder.appendLine("- ملخص: ${focusedArticle.aiSummaryBullet1} | ${focusedArticle.aiSummaryBullet2.orEmpty()}")
            }
            if (focusedArticle.snippet.isNotBlank()) {
                systemBuilder.appendLine("- التفاصيل المتاحة: ${focusedArticle.snippet}")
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

    private fun callWithFallback(apiKey: String, payload: JSONObject): Result<String> {
        val primary = executeGenerateContent(apiKey, PRIMARY_MODEL, payload)
        if (primary.isSuccess) return primary

        val errorMsg = primary.exceptionOrNull()?.message.orEmpty()
        val isTransient = errorMsg.contains("429") ||
            errorMsg.contains("503") ||
            errorMsg.contains("504") ||
            errorMsg.contains("timeout", ignoreCase = true)

        return if (isTransient) {
            executeGenerateContent(apiKey, FALLBACK_MODEL, payload)
        } else {
            primary
        }
    }

    private fun executeGenerateContent(
        apiKey: String,
        model: String,
        payload: JSONObject
    ): Result<String> {
        return try {
            val url = "$BASE_URL/$model:generateContent"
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
                    val friendly = when (response.code) {
                        400, 401, 403 -> "مفتاح Gemini API غير صالح أو لا يملك الصلاحية (${response.code}). تحقق من المفتاح في تبويب اهتماماتي."
                        429 -> "تم تجاوز الحد المجاني لطلبات Gemini حالياً (429). حاول بعد قليل."
                        else -> "خطأ من خادم Gemini (${response.code}): ${apiMessage ?: response.message}"
                    }
                    return Result.failure(IllegalStateException(friendly))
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
            Result.failure(IllegalStateException("تعذر الاتصال بخدمة Gemini: ${e.localizedMessage ?: "خطأ غير معروف"}"))
        }
    }
}
