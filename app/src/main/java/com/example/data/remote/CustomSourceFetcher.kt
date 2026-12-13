package com.example.data.remote

import com.example.data.local.ArticleEntity
import com.example.data.local.CustomSourceEntity
import com.example.data.local.SourceFeedType
import com.example.data.preferences.NewsLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Result of resolving what the user typed into a fetchable source. */
data class ResolvedSource(
    val normalizedUrl: String,
    val host: String,
    val feedType: SourceFeedType,
    val feedUrl: String,
    val sampleArticles: List<ArticleEntity>
)

/**
 * Resolves user-entered websites/feeds and fetches their articles.
 *
 * Resolution order: the URL itself as an RSS/Atom feed → `<link rel="alternate">` feeds
 * advertised by the page → common feed paths (/feed, /rss, …) → Google News RSS
 * `site:<domain>` search as a fallback for sites without a feed.
 */
class CustomSourceFetcher(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        // Hard cap per request, so one slow or unreachable site never stalls a refresh.
        .callTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
) {

    /** Fetches articles from every enabled [sources], tagging each with the source's name. */
    suspend fun fetchAll(
        sources: List<CustomSourceEntity>,
        preferredLanguage: NewsLanguage
    ): List<ArticleEntity> = withContext(Dispatchers.IO) {
        val fetchedAt = System.currentTimeMillis()
        coroutineScope {
            sources.map { source ->
                async { runCatching { fetchSource(source, preferredLanguage, fetchedAt) }.getOrDefault(emptyList()) }
            }.awaitAll()
        }.flatten().distinctBy { it.id }
    }

    /** Fetches a single source; throws [IOException] with an Arabic message on failure. */
    suspend fun fetchSource(
        source: CustomSourceEntity,
        preferredLanguage: NewsLanguage,
        fetchedAt: Long = System.currentTimeMillis()
    ): List<ArticleEntity> = withContext(Dispatchers.IO) {
        val articles = when (source.type) {
            SourceFeedType.RSS, SourceFeedType.ATOM -> {
                val body = download(source.feedUrl)
                    ?: throw IOException("تعذر الوصول إلى خلاصة الموقع.")
                parseFeed(body, source.name, fetchedAt)
            }
            SourceFeedType.WEBSITE -> fetchGoogleSiteSearch(source.feedUrl, source.name, preferredLanguage, fetchedAt)
        }
        articles
            .filter { matchesLanguage(it.language, preferredLanguage) }
            .sortedByDescending { it.publishedAtMillis }
            .take(MAX_ARTICLES_PER_SOURCE)
    }

    /** Resolves [rawInput] (domain, website URL or feed URL) into a fetchable source. */
    suspend fun resolve(
        rawInput: String,
        sourceName: String,
        preferredLanguage: NewsLanguage
    ): Result<ResolvedSource> = withContext(Dispatchers.IO) {
        runCatching {
            val url = normalizeUrl(rawInput) ?: throw IOException("الرابط غير صالح. أدخل نطاقاً مثل example.com أو رابطاً كاملاً.")
            val host = url.host.removePrefix("www.")
            val fetchedAt = System.currentTimeMillis()

            // 1. The URL itself is a feed.
            val page = download(url.toString())
            if (page != null) {
                GoogleNewsRssParser.detectFeedFormat(page)?.let { format ->
                    val articles = parseFeed(page, sourceName, fetchedAt)
                    if (articles.isNotEmpty()) {
                        return@runCatching ResolvedSource(url.toString(), host, format.toType(), url.toString(), articles)
                    }
                }

                // 2. Feeds advertised in the page's <head>.
                for (candidate in discoverFeedLinks(page, url)) {
                    tryFeed(candidate, sourceName, fetchedAt)?.let { (format, articles) ->
                        return@runCatching ResolvedSource(url.toString(), host, format.toType(), candidate, articles)
                    }
                }
            }

            // 3. Common feed locations.
            for (path in COMMON_FEED_PATHS) {
                val candidate = url.resolve(path)?.toString() ?: continue
                tryFeed(candidate, sourceName, fetchedAt)?.let { (format, articles) ->
                    return@runCatching ResolvedSource(url.toString(), host, format.toType(), candidate, articles)
                }
            }

            // 4. No feed: Google News headlines from this domain.
            val fallback = fetchGoogleSiteSearch(host, sourceName, preferredLanguage, fetchedAt)
            if (fallback.isEmpty()) {
                throw IOException("لم يُعثر على خلاصة RSS/Atom ولا على أخبار من $host في Google News.")
            }
            ResolvedSource(url.toString(), host, SourceFeedType.WEBSITE, host, fallback)
        }
    }

    private fun tryFeed(
        feedUrl: String,
        sourceName: String,
        fetchedAt: Long
    ): Pair<GoogleNewsRssParser.FeedFormat, List<ArticleEntity>>? {
        val body = download(feedUrl) ?: return null
        val format = GoogleNewsRssParser.detectFeedFormat(body) ?: return null
        val articles = parseFeed(body, sourceName, fetchedAt)
        return if (articles.isEmpty()) null else format to articles
    }

    private fun parseFeed(body: String, sourceName: String, fetchedAt: Long): List<ArticleEntity> =
        GoogleNewsRssParser.parse(
            xmlContent = body,
            topic = sourceName,
            language = "ar",
            fetchedAtMillis = fetchedAt,
            sourceOverride = sourceName,
            detectLanguagePerItem = true
        )

    private fun fetchGoogleSiteSearch(
        host: String,
        sourceName: String,
        preferredLanguage: NewsLanguage,
        fetchedAt: Long
    ): List<ArticleEntity> {
        val query = URLEncoder.encode("site:$host", "UTF-8")
        val editions = when (preferredLanguage) {
            NewsLanguage.ARABIC -> listOf("hl=ar&gl=SA&ceid=SA:ar" to "ar")
            NewsLanguage.ENGLISH -> listOf("hl=en-US&gl=US&ceid=US:en" to "en")
            NewsLanguage.BOTH -> listOf("hl=ar&gl=SA&ceid=SA:ar" to "ar", "hl=en-US&gl=US&ceid=US:en" to "en")
        }
        return editions.flatMap { (params, lang) ->
            val body = download("https://news.google.com/rss/search?q=$query&$params") ?: return@flatMap emptyList()
            GoogleNewsRssParser.parse(
                xmlContent = body,
                topic = sourceName,
                language = lang,
                fetchedAtMillis = fetchedAt,
                sourceOverride = sourceName,
                detectLanguagePerItem = true
            )
        }.distinctBy { it.id }
    }

    private fun download(url: String): String? = try {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Android; NabdhNews/1.0)")
            .header("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml, text/html;q=0.9, */*;q=0.8")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) null else response.peekBody(MAX_BODY_BYTES).string()
        }
    } catch (_: Exception) {
        null
    }

    private fun matchesLanguage(articleLanguage: String, preferred: NewsLanguage): Boolean = when (preferred) {
        NewsLanguage.BOTH -> true
        NewsLanguage.ARABIC -> articleLanguage == "ar"
        NewsLanguage.ENGLISH -> articleLanguage == "en"
    }

    private fun GoogleNewsRssParser.FeedFormat.toType(): SourceFeedType = when (this) {
        GoogleNewsRssParser.FeedFormat.RSS -> SourceFeedType.RSS
        GoogleNewsRssParser.FeedFormat.ATOM -> SourceFeedType.ATOM
    }

    companion object {
        private const val MAX_ARTICLES_PER_SOURCE = 15
        private const val MAX_BODY_BYTES = 3L * 1024 * 1024
        private val COMMON_FEED_PATHS = listOf("/feed", "/rss", "/rss.xml", "/feed.xml", "/atom.xml", "/index.xml", "/feeds/posts/default")

        private val LINK_TAG = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)
        private fun attr(tag: String, name: String): String? =
            Regex("\\b$name\\s*=\\s*(\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", RegexOption.IGNORE_CASE)
                .find(tag)?.let { m -> m.groupValues.drop(2).firstOrNull { it.isNotEmpty() } }

        /** Normalizes "example.com", "www.example.com/path" or full URLs to an https HttpUrl. */
        fun normalizeUrl(raw: String): HttpUrl? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.contains(' ')) return null
            val withScheme = if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(trimmed)) trimmed else "https://$trimmed"
            val url = withScheme.toHttpUrlOrNull() ?: return null
            if (!url.host.contains('.')) return null
            return url
        }

        /** Extracts RSS/Atom URLs from `<link rel="alternate" type="application/rss+xml" href=…>` tags. */
        fun discoverFeedLinks(html: String, base: HttpUrl): List<String> {
            val head = html.take(200_000)
            return LINK_TAG.findAll(head).mapNotNull { match ->
                val tag = match.value
                val rel = attr(tag, "rel")?.lowercase(Locale.ROOT).orEmpty()
                val type = attr(tag, "type")?.lowercase(Locale.ROOT).orEmpty()
                val href = attr(tag, "href")?.replace("&amp;", "&") ?: return@mapNotNull null
                if ("alternate" !in rel) return@mapNotNull null
                if (type != "application/rss+xml" && type != "application/atom+xml" && type != "application/xml" && type != "text/xml") {
                    return@mapNotNull null
                }
                base.resolve(href)?.toString()
            }.distinct().take(5).toList()
        }
    }
}
