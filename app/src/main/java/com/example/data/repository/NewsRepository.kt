package com.example.data.repository

import com.example.data.local.ArticleDao
import com.example.data.local.ArticleEntity
import com.example.data.local.BriefingEntity
import com.example.data.local.CustomSourceDao
import com.example.data.local.CustomSourceEntity
import com.example.data.preferences.NewsLanguage
import com.example.data.preferences.SecurePreferencesRepository
import com.example.data.remote.ArabicArticle
import com.example.data.remote.ArticleContentExtractor
import com.example.data.remote.ChatHistoryTurn
import com.example.data.remote.CustomSourceFetcher
import com.example.data.remote.DailyBriefingDigest
import com.example.data.remote.FullArticleSummary
import com.example.data.remote.GeminiModelSettings
import com.example.data.remote.GeminiRestClient
import com.example.data.remote.GoogleNewsRssFetcher
import com.example.data.remote.GoogleNewsRssParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger

data class CachedBriefing(
    val generatedAtMillis: Long,
    val articleCount: Int,
    val digest: DailyBriefingDigest
)

class NewsRepository(
    private val articleDao: ArticleDao,
    private val preferences: SecurePreferencesRepository,
    private val customSourceDao: CustomSourceDao,
    private val rssFetcher: GoogleNewsRssFetcher = GoogleNewsRssFetcher(),
    private val customSourceFetcher: CustomSourceFetcher = CustomSourceFetcher(),
    private val contentExtractor: ArticleContentExtractor = ArticleContentExtractor(),
    private val geminiClient: GeminiRestClient = GeminiRestClient(
        settingsProvider = { preferences.getGeminiModelSettings() }
    )
) {

    val customSources: Flow<List<CustomSourceEntity>> = customSourceDao.observeAll()

    /**
     * Discover feed: only articles whose topic is one of the user's saved topics or the
     * name of an enabled custom source (general headlines only when neither exists),
     * minus muted keywords.
     */
    val filteredArticles: Flow<List<ArticleEntity>> = combine(
        articleDao.observeAllArticles(),
        preferences.favoriteTopics,
        customSources,
        preferences.mutedKeywords
    ) { articles, topics, sources, muted ->
        val active = activeTopicKeys(topics, sources.enabledNames())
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

    /**
     * Fetches every topic query and enabled site in parallel (at most [MAX_PARALLEL_FETCHES] at
     * once, each capped by the HTTP call timeout) and stores each source's articles as soon as
     * it answers, so the feed (observed from Room) fills in progressively. No AI work happens
     * here: Arabic titles and summaries are produced afterwards, on demand or for the visible
     * cards in small background batches.
     *
     * [onProgress] receives (finished sources, total sources).
     */
    suspend fun refreshNews(onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): Result<Int> =
        withContext(Dispatchers.IO) {
            val topics = preferences.favoriteTopics.first()
            val lang = preferences.preferredLanguage.first()
            val muted = preferences.mutedKeywords.first()

            val sources = customSourceDao.getEnabled()
            val sourceNames = sources.map { it.name }

            // Drop cached articles of topics/sources the user no longer follows before re-querying.
            purgeStaleArticles(topics, sourceNames)

            // Topic queries (general headlines only when there are no topics AND no custom sources).
            val queries = if (topics.isNotEmpty() || sources.isEmpty()) rssFetcher.buildQueries(topics, lang) else emptyList()
            val total = queries.size + sources.size
            if (total == 0) return@withContext Result.success(0)

            val active = activeTopicKeys(topics, sourceNames)
            val fetchedAt = System.currentTimeMillis()
            val stored = AtomicInteger(0)
            val answered = AtomicInteger(0)
            val finished = AtomicInteger(0)
            val gate = Semaphore(MAX_PARALLEL_FETCHES)
            onProgress(0, total)

            suspend fun store(articles: List<ArticleEntity>) {
                if (articles.isNotEmpty()) answered.incrementAndGet()
                val clean = articles
                    .distinctBy { it.id }
                    .filter { normalizeTopic(it.topic) in active && !isMuted(it, muted) }
                if (clean.isNotEmpty()) {
                    articleDao.insertArticlesIgnoreDuplicates(clean)
                    stored.addAndGet(clean.size)
                }
            }

            coroutineScope {
                queries.forEach { query ->
                    launch {
                        gate.withPermit { store(rssFetcher.fetchSingleQuery(query, fetchedAt)) }
                        onProgress(finished.incrementAndGet(), total)
                    }
                }
                sources.forEach { source ->
                    launch {
                        gate.withPermit {
                            val articles = runCatching { customSourceFetcher.fetchSource(source, lang, fetchedAt) }
                                .getOrDefault(emptyList())
                            store(articles)
                        }
                        onProgress(finished.incrementAndGet(), total)
                    }
                }
            }

            val sevenDaysAgo = System.currentTimeMillis() - (7L * 24 * 60 * 60 * 1000)
            articleDao.pruneOldReadArticles(sevenDaysAgo)

            if (answered.get() == 0) Result.failure(Exception("تعذر جلب الأخبار"))
            else Result.success(stored.get())
        }

    suspend fun summarizeSingleArticle(article: ArticleEntity): Result<Unit> {
        val apiKey = preferences.getGeminiApiKey()
            ?: return Result.failure(IllegalStateException("يرجى إضافة مفتاح Gemini API في تبويب «اهتماماتي» أولاً."))

        val result = geminiClient.summarizeArticlesBatch(apiKey, listOf(article))
        val item = result.getOrNull()?.firstOrNull()
            ?: return Result.failure(result.exceptionOrNull() ?: IllegalStateException("تعذر تلخيص الخبر."))

        articleDao.updateAiSummary(item.id, item.bullet1, item.bullet2)
        translateTitles(apiKey, listOf(article))
        return Result.success(Unit)
    }

    /**
     * Arabic for what is on screen (both «اكتشف» and «المواقع المضافة»): translates the
     * non-Arabic headlines of [articles] and writes «ملخص ذكي» summaries for the first
     * [summarizeLimit] without one. Results are cached in Room; failures are silent.
     */
    suspend fun ensureArabicFor(articles: List<ArticleEntity>, summarizeLimit: Int = 6) {
        if (articles.isEmpty()) return
        val apiKey = preferences.getGeminiApiKey()
        if (apiKey.isNullOrBlank()) return
        translateTitles(apiKey, articles)
        val unsummarized = articles.filter { !it.hasAiSummary }.take(summarizeLimit)
        if (unsummarized.isNotEmpty()) {
            geminiClient.summarizeArticlesBatch(apiKey, unsummarized).getOrNull()?.forEach { res ->
                articleDao.updateAiSummary(res.id, res.bullet1, res.bullet2)
            }
        }
    }

    /** True when [article]'s headline is not Arabic and has no cached translation yet. */
    private fun needsTitleTranslation(article: ArticleEntity): Boolean =
        article.titleAr.isNullOrBlank() && !isArabicText(article.title)

    private fun isArabicText(text: String): Boolean =
        GoogleNewsRssParser.detectLanguage(text, fallback = "ar") == "ar"

    /** Translates (and caches in Room) non-Arabic headlines, in batches of 20. Failures are silent. */
    private suspend fun translateTitles(apiKey: String, articles: List<ArticleEntity>) {
        articles.filter(::needsTitleTranslation)
            .take(MAX_TITLE_TRANSLATIONS_PER_REFRESH)
            .chunked(20)
            .forEach { batch ->
                val result = geminiClient.translateTitlesBatch(apiKey, batch).getOrNull() ?: return
                val ids = batch.map { it.id }.toSet()
                result.filterKeys { it in ids }.forEach { (id, titleAr) ->
                    articleDao.updateArabicTitle(id, titleAr)
                }
            }
    }

    /**
     * Content for the in-app reader: the article's full text extracted from its web page and
     * rewritten/translated into Arabic paragraphs (cached in Room). Arabic pages are shown as
     * extracted, without needing Gemini. When the page can't be extracted, Gemini writes a
     * short Arabic overview from the RSS snippet and summary instead (not cached).
     */
    suspend fun loadArabicReader(articleId: String, forceRefresh: Boolean = false): Result<ArabicArticle> {
        val article = articleDao.getArticleById(articleId)
            ?: return Result.failure(IllegalStateException("لم يعد هذا الخبر متوفراً."))

        if (!forceRefresh) {
            article.readerContentAr?.let { cached ->
                runCatching { ArabicArticle.fromJson(cached) }.getOrNull()
                    ?.takeIf { it.paragraphs.isNotEmpty() }
                    ?.let { return Result.success(it) }
            }
        }

        val extracted = contentExtractor.extract(article.link)
        val apiKey = preferences.getGeminiApiKey()

        // Arabic article: show the extracted text as is (fast, faithful, no API key needed).
        if (extracted != null && isArabicText(extracted.text)) {
            val content = ArabicArticle(title = article.displayTitle, paragraphs = extracted.paragraphs)
            articleDao.updateReaderContent(article.id, content.toJson())
            return Result.success(content)
        }

        if (apiKey.isNullOrBlank()) {
            return Result.failure(
                IllegalStateException("أضف مفتاح Gemini API في تبويب «اهتماماتي» لعرض هذا الخبر مترجماً إلى العربية داخل التطبيق.")
            )
        }

        val fallbackContext = buildString {
            if (!article.titleAr.isNullOrBlank()) appendLine("العنوان بالعربية: ${article.titleAr}")
            if (article.displaySnippet.isNotBlank()) appendLine("المقتطف: ${article.displaySnippet}")
            article.aiSummaryBullet1?.takeIf { it.isNotBlank() }?.let { appendLine("ملخص: $it") }
            article.aiSummaryBullet2?.takeIf { it.isNotBlank() }?.let { appendLine("ملخص: $it") }
        }
        val result = geminiClient.formatArticleArabic(
            apiKey = apiKey,
            title = extracted?.title?.takeIf { it.isNotBlank() } ?: article.title,
            source = article.source,
            articleText = extracted?.text.orEmpty(),
            fallbackContext = fallbackContext
        )
        val content = result.getOrElse { return Result.failure(it) }
            .let { it.copy(title = it.title.ifBlank { article.displayTitle }, isFullText = extracted != null) }

        if (content.isFullText) articleDao.updateReaderContent(article.id, content.toJson())
        if (article.titleAr.isNullOrBlank() && !isArabicText(article.title) && content.title.isNotBlank()) {
            articleDao.updateArabicTitle(article.id, content.title)
        }
        return Result.success(content)
    }

    /**
     * «ملخص كامل»: a comprehensive Arabic summary written from the article's full text (the
     * cached reader text when available, otherwise extracted from the page). Cached in Room when
     * built from the full text; a snippet-only summary is shown but not cached.
     */
    suspend fun loadFullSummary(articleId: String, forceRefresh: Boolean = false): Result<FullArticleSummary> {
        val article = articleDao.getArticleById(articleId)
            ?: return Result.failure(IllegalStateException("لم يعد هذا الخبر متوفراً."))

        if (!forceRefresh) {
            article.fullSummaryAr?.let { cached ->
                runCatching { FullArticleSummary.fromJson(cached) }.getOrNull()
                    ?.takeIf { it.isUsable }
                    ?.let { return Result.success(it) }
            }
        }

        val apiKey = preferences.getGeminiApiKey()
        if (apiKey.isNullOrBlank()) {
            return Result.failure(
                IllegalStateException("أضف مفتاح Gemini API في تبويب «اهتماماتي» لإنشاء ملخص كامل للخبر.")
            )
        }

        val cachedReader = article.readerContentAr
            ?.let { runCatching { ArabicArticle.fromJson(it) }.getOrNull() }
            ?.takeIf { it.isFullText && it.paragraphs.isNotEmpty() }
        val extracted = if (cachedReader == null) contentExtractor.extract(article.link) else null
        val articleText = cachedReader?.paragraphs?.joinToString("\n\n") ?: extracted?.text.orEmpty()

        val fallbackContext = buildString {
            if (!article.titleAr.isNullOrBlank()) appendLine("العنوان بالعربية: ${article.titleAr}")
            if (article.displaySnippet.isNotBlank()) appendLine("المقتطف: ${article.displaySnippet}")
            article.aiSummaryBullet1?.takeIf { it.isNotBlank() }?.let { appendLine("ملخص: $it") }
            article.aiSummaryBullet2?.takeIf { it.isNotBlank() }?.let { appendLine("ملخص: $it") }
        }
        val summary = geminiClient.summarizeArticleFull(
            apiKey = apiKey,
            title = extracted?.title?.takeIf { it.isNotBlank() } ?: article.title,
            source = article.source,
            articleText = articleText,
            fallbackContext = fallbackContext
        ).getOrElse { return Result.failure(it) }
            .let { it.copy(headline = it.headline.ifBlank { article.displayTitle }, isFullText = articleText.isNotBlank()) }

        if (summary.isFullText) articleDao.updateFullSummary(article.id, summary.toJson())
        return Result.success(summary)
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
            refreshNews()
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
        purgeStaleArticles()
    }

    /**
     * Resolves [rawUrl] (domain, website or RSS/Atom URL), saves it as an enabled custom
     * source named [rawName] and caches its first articles.
     */
    suspend fun addCustomSource(rawName: String, rawUrl: String): Result<CustomSourceEntity> {
        val normalized = CustomSourceFetcher.normalizeUrl(rawUrl)
            ?: return Result.failure(IllegalArgumentException("الرابط غير صالح. أدخل نطاقاً مثل example.com أو رابطاً كاملاً."))
        if (customSourceDao.findByUrl(normalized.toString()) != null) {
            return Result.failure(IllegalArgumentException("هذا الموقع مضاف مسبقاً."))
        }
        val name = rawName.trim().ifEmpty { normalized.host.removePrefix("www.") }
        val existingNames = customSources.first().map { normalizeTopic(it.name) }
        if (normalizeTopic(name) in existingNames) {
            return Result.failure(IllegalArgumentException("يوجد مصدر آخر بالاسم «$name». اختر اسماً مختلفاً."))
        }

        val lang = preferences.preferredLanguage.first()
        val resolved = customSourceFetcher.resolve(normalized.toString(), name, lang)
            .getOrElse { return Result.failure(it) }

        val entity = CustomSourceEntity(
            name = name,
            url = resolved.normalizedUrl,
            feedType = resolved.feedType.name,
            feedUrl = resolved.feedUrl,
            isEnabled = true
        )
        val id = customSourceDao.insert(entity)

        val muted = preferences.mutedKeywords.first()
        val initial = resolved.sampleArticles
            .filter { matchesLanguage(it.language, lang) }
            .filterNot { isMuted(it, muted) }
            .take(15)
        if (initial.isNotEmpty()) articleDao.insertArticlesIgnoreDuplicates(initial)

        return Result.success(entity.copy(id = id))
    }

    suspend fun setCustomSourceEnabled(id: Long, enabled: Boolean) {
        customSourceDao.setEnabled(id, enabled)
        purgeStaleArticles()
    }

    suspend fun deleteCustomSource(id: Long) {
        customSourceDao.deleteById(id)
        purgeStaleArticles()
    }

    /** Fetches a source without saving anything; returns the articles it currently serves. */
    suspend fun testCustomSource(id: Long): Result<List<ArticleEntity>> {
        val source = customSourceDao.getById(id)
            ?: return Result.failure(IllegalStateException("المصدر غير موجود."))
        val lang = preferences.preferredLanguage.first()
        return runCatching { customSourceFetcher.fetchSource(source, lang) }
    }

    /** Deletes cached articles whose topic is neither a saved topic nor an enabled source. */
    suspend fun purgeStaleArticles(
        topics: List<String>? = null,
        sourceNames: List<String>? = null
    ): Int {
        val active = activeTopicKeys(
            topics ?: preferences.favoriteTopics.first(),
            sourceNames ?: customSourceDao.getEnabled().map { it.name }
        )
        val stale = articleDao.getCachedTopics().filter { normalizeTopic(it) !in active }
        if (stale.isEmpty()) return 0
        return stale.chunked(500).sumOf { articleDao.deleteArticlesWithTopics(it) }
    }

    private fun activeTopicKeys(topics: List<String>, sourceNames: List<String>): Set<String> {
        val clean = (topics + sourceNames).map { normalizeTopic(it) }.filter { it.isNotEmpty() }
        val effective = clean.ifEmpty { GoogleNewsRssFetcher.HEADLINES_TOPICS.map { normalizeTopic(it) } }
        return effective.toSet()
    }

    private fun List<CustomSourceEntity>.enabledNames(): List<String> =
        filter { it.isEnabled }.map { it.name }

    private fun matchesLanguage(articleLanguage: String, preferred: NewsLanguage): Boolean = when (preferred) {
        NewsLanguage.BOTH -> true
        NewsLanguage.ARABIC -> articleLanguage == "ar"
        NewsLanguage.ENGLISH -> articleLanguage == "en"
    }

    private fun normalizeTopic(topic: String): String = topic.trim().lowercase()
    suspend fun addMutedKeyword(keyword: String) = preferences.addMutedKeyword(keyword)
    suspend fun removeMutedKeyword(keyword: String) = preferences.removeMutedKeyword(keyword)
    suspend fun setPreferredLanguage(language: NewsLanguage) = preferences.setPreferredLanguage(language)

    suspend fun saveGeminiApiKey(key: String) = preferences.saveGeminiApiKey(key)
    suspend fun clearGeminiApiKey() = preferences.clearGeminiApiKey()
    suspend fun verifyGeminiApiKey(key: String): Result<String> = geminiClient.verifyApiKey(key)

    val geminiModelSettings: Flow<GeminiModelSettings> = preferences.geminiModelSettings
    suspend fun setGeminiModel(model: String) = preferences.setGeminiModel(model)
    suspend fun migrateGeminiModelPreference() = preferences.migrateGeminiModelPreference()
    suspend fun setGeminiAutoFallback(enabled: Boolean) = preferences.setGeminiAutoFallback(enabled)

    /** Model that answered the last successful AI request (null until one succeeds). */
    val lastWorkingGeminiModel: String? get() = geminiClient.lastWorkingModel

    suspend fun clearCache() {
        articleDao.clearAllArticles()
        articleDao.clearBriefings()
    }

    private fun isMuted(article: ArticleEntity, muted: List<String>): Boolean {
        return muted.any { kw ->
            val k = kw.trim()
            k.isNotEmpty() && (
                article.title.contains(k, ignoreCase = true) ||
                    article.titleAr.orEmpty().contains(k, ignoreCase = true) ||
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

    private companion object {
        const val MAX_TITLE_TRANSLATIONS_PER_REFRESH = 40
        /** Sources fetched at the same time during a refresh. */
        const val MAX_PARALLEL_FETCHES = 8
    }
}
