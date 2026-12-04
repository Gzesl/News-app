package com.example.data.repository

import com.example.data.local.ArticleDao
import com.example.data.local.ArticleEntity
import com.example.data.local.BriefingEntity
import com.example.data.preferences.NewsLanguage
import com.example.data.preferences.SecurePreferencesRepository
import com.example.data.remote.ChatHistoryTurn
import com.example.data.remote.DailyBriefingDigest
import com.example.data.remote.GeminiRestClient
import com.example.data.remote.GoogleNewsRssFetcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

data class CachedBriefing(
    val generatedAtMillis: Long,
    val articleCount: Int,
    val digest: DailyBriefingDigest
)

class NewsRepository(
    private val articleDao: ArticleDao,
    private val preferences: SecurePreferencesRepository,
    private val rssFetcher: GoogleNewsRssFetcher = GoogleNewsRssFetcher(),
    private val geminiClient: GeminiRestClient = GeminiRestClient()
) {

    /**
     * Discover feed: only articles whose topic is one of the user's saved topics
     * (or the general headlines when no topic is saved), minus muted keywords.
     */
    val filteredArticles: Flow<List<ArticleEntity>> = combine(
        articleDao.observeAllArticles(),
        preferences.favoriteTopics,
        preferences.mutedKeywords
    ) { articles, topics, muted ->
        val active = activeTopicKeys(topics)
        articles.filter { article ->
            normalizeTopic(article.topic) in active && !isMuted(article, muted)
        }
    }

    val articleCount: Flow<Int> = articleDao.observeArticleCount()

    val latestBriefing: Flow<CachedBriefing?> = articleDao.observeLatestBriefing().map { entity ->
        if (entity == null) null
        else runCatching {
            CachedBriefing(
                generatedAtMillis = entity.generatedAtMillis,
                articleCount = entity.articleCount,
                digest = geminiClient.parseDailyBriefingJson(entity.summaryJson)
            )
        }.getOrNull()
    }

    val favoriteTopics: Flow<List<String>> = preferences.favoriteTopics
    val mutedKeywords: Flow<List<String>> = preferences.mutedKeywords
    val preferredLanguage: Flow<NewsLanguage> = preferences.preferredLanguage
    val hasApiKey: Flow<Boolean> = preferences.hasApiKey
    val maskedApiKey: Flow<String?> = preferences.maskedApiKey

    suspend fun refreshNewsAndSummarize(summarizeNew: Boolean = true): Result<Int> {
        val topics = preferences.favoriteTopics.first()
        val lang = preferences.preferredLanguage.first()
        val muted = preferences.mutedKeywords.first()

        // Drop cached articles of topics the user no longer follows before re-querying.
        purgeArticlesOutsideTopics(topics)

        val fetchResult = rssFetcher.fetchFeed(topics, lang)
        if (fetchResult.isFailure) {
            return Result.failure(fetchResult.exceptionOrNull() ?: Exception("تعذر جلب الأخبار"))
        }

        val active = activeTopicKeys(topics)
        val fetched = fetchResult.getOrNull().orEmpty()
            .filter { normalizeTopic(it.topic) in active }
            .filterNot { isMuted(it, muted) }

        if (fetched.isNotEmpty()) {
            articleDao.insertArticlesIgnoreDuplicates(fetched)
        }

        val sevenDaysAgo = System.currentTimeMillis() - (7L * 24 * 60 * 60 * 1000)
        articleDao.pruneOldReadArticles(sevenDaysAgo)

        if (summarizeNew) {
            val apiKey = preferences.getGeminiApiKey()
            if (!apiKey.isNullOrBlank()) {
                val recent = articleDao.getTopArticles(20)
                val unsummarized = recent.filter { !it.hasAiSummary && !isMuted(it, muted) }.take(6)
                if (unsummarized.isNotEmpty()) {
                    val sumResult = geminiClient.summarizeArticlesBatch(apiKey, unsummarized)
                    sumResult.getOrNull()?.forEach { res ->
                        articleDao.updateAiSummary(res.id, res.bullet1, res.bullet2)
                    }
                }
            }
        }

        return Result.success(fetched.size)
    }

    suspend fun summarizeSingleArticle(article: ArticleEntity): Result<Unit> {
        val apiKey = preferences.getGeminiApiKey()
            ?: return Result.failure(IllegalStateException("يرجى إضافة مفتاح Gemini API في تبويب «اهتماماتي» أولاً."))

        val result = geminiClient.summarizeArticlesBatch(apiKey, listOf(article))
        val item = result.getOrNull()?.firstOrNull()
            ?: return Result.failure(result.exceptionOrNull() ?: IllegalStateException("تعذر تلخيص الخبر."))

        articleDao.updateAiSummary(item.id, item.bullet1, item.bullet2)
        return Result.success(Unit)
    }

    suspend fun markAsRead(articleId: String) {
        articleDao.markAsRead(articleId)
    }

    suspend fun generateDailyBriefing(): Result<CachedBriefing> {
        val apiKey = preferences.getGeminiApiKey()
            ?: return Result.failure(IllegalStateException("يرجى إدخال مفتاح Gemini API في تبويب «اهتماماتي» لتوليد ملخص اليوم."))

        val muted = preferences.mutedKeywords.first()
        val last24h = System.currentTimeMillis() - (24L * 60 * 60 * 1000)
        var recent = articleDao.getArticlesSince(last24h).filterNot { isMuted(it, muted) }
        if (recent.isEmpty()) {
            refreshNewsAndSummarize(summarizeNew = false)
            recent = articleDao.getArticlesSince(last24h).filterNot { isMuted(it, muted) }
        }
        if (recent.isEmpty()) {
            recent = articleDao.getTopArticles(20).filterNot { isMuted(it, muted) }
        }
        if (recent.isEmpty()) {
            return Result.failure(IllegalStateException("لا توجد أخبار متوفرة حالياً. اسحب للتحديث في تبويب «اكتشف»."))
        }

        val result = geminiClient.generateDailyBriefing(apiKey, recent)
        if (result.isFailure) {
            return Result.failure(result.exceptionOrNull() ?: IllegalStateException("تعذر توليد الملخص."))
        }

        val digest = result.getOrThrow()
        val serialized = serializeBriefing(digest)
        val now = System.currentTimeMillis()
        articleDao.upsertBriefing(
            BriefingEntity(
                id = 1,
                generatedAtMillis = now,
                summaryJson = serialized,
                articleCount = recent.size
            )
        )
        return Result.success(CachedBriefing(now, recent.size, digest))
    }

    suspend fun sendAssistantMessage(
        userMessage: String,
        history: List<ChatHistoryTurn>,
        focusedArticle: ArticleEntity?
    ): Result<String> {
        val apiKey = preferences.getGeminiApiKey()
            ?: return Result.failure(IllegalStateException("يرجى إدخال مفتاح Gemini API في تبويب «اهتماماتي» لبدء المحادثة."))

        val muted = preferences.mutedKeywords.first()
        val recent = articleDao.getTopArticles(25).filterNot { isMuted(it, muted) }
        return geminiClient.chatWithNewsContext(
            apiKey = apiKey,
            userMessage = userMessage,
            history = history,
            recentArticles = recent,
            focusedArticle = focusedArticle
        )
    }

    suspend fun addTopic(topic: String) = preferences.addTopic(topic)
    suspend fun removeTopic(topic: String) {
        preferences.removeTopic(topic)
        purgeArticlesOutsideTopics(preferences.favoriteTopics.first())
    }

    /** Deletes cached articles whose topic is not in [topics] (case-insensitive). */
    suspend fun purgeArticlesOutsideTopics(topics: List<String>): Int {
        val active = activeTopicKeys(topics)
        val stale = articleDao.getCachedTopics().filter { normalizeTopic(it) !in active }
        if (stale.isEmpty()) return 0
        return stale.chunked(500).sumOf { articleDao.deleteArticlesWithTopics(it) }
    }

    private fun activeTopicKeys(topics: List<String>): Set<String> {
        val clean = topics.map { normalizeTopic(it) }.filter { it.isNotEmpty() }
        val effective = clean.ifEmpty { GoogleNewsRssFetcher.HEADLINES_TOPICS.map { normalizeTopic(it) } }
        return effective.toSet()
    }

    private fun normalizeTopic(topic: String): String = topic.trim().lowercase()
    suspend fun addMutedKeyword(keyword: String) = preferences.addMutedKeyword(keyword)
    suspend fun removeMutedKeyword(keyword: String) = preferences.removeMutedKeyword(keyword)
    suspend fun setPreferredLanguage(language: NewsLanguage) = preferences.setPreferredLanguage(language)

    suspend fun saveGeminiApiKey(key: String) = preferences.saveGeminiApiKey(key)
    suspend fun clearGeminiApiKey() = preferences.clearGeminiApiKey()
    suspend fun verifyGeminiApiKey(key: String): Result<String> = geminiClient.verifyApiKey(key)

    suspend fun clearCache() {
        articleDao.clearAllArticles()
        articleDao.clearBriefings()
    }

    private fun isMuted(article: ArticleEntity, muted: List<String>): Boolean {
        return muted.any { kw ->
            val k = kw.trim()
            k.isNotEmpty() && (
                article.title.contains(k, ignoreCase = true) ||
                    article.snippet.contains(k, ignoreCase = true) ||
                    article.source.contains(k, ignoreCase = true)
                )
        }
    }

    private fun serializeBriefing(digest: DailyBriefingDigest): String {
        return JSONObject().apply {
            put("title", digest.title)
            put("executiveSummary", digest.executiveSummary)
            put("sections", JSONArray().apply {
                digest.sections.forEach { sec ->
                    put(JSONObject().apply {
                        put("topic", sec.topic)
                        put("summaryPoints", JSONArray(sec.summaryPoints))
                        put("keyStories", JSONArray(sec.keyStories))
                    })
                }
            })
        }.toString()
    }
}
