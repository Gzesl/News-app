package com.example.data.remote

import com.example.data.local.ArticleEntity
import com.example.data.preferences.NewsLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class GoogleNewsRssFetcher(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {

    companion object {
        /** Topic labels used only when the user has no saved topics (general headlines). */
        const val HEADLINES_TOPIC_AR = "أبرز الأخبار"
        const val HEADLINES_TOPIC_EN = "Top Stories"
        val HEADLINES_TOPICS = listOf(HEADLINES_TOPIC_AR, HEADLINES_TOPIC_EN)
    }

    data class FeedQuery(
        val url: String,
        val topicLabel: String,
        val language: String
    )

    suspend fun fetchFeed(
        topics: List<String>,
        preferredLanguage: NewsLanguage
    ): Result<List<ArticleEntity>> = withContext(Dispatchers.IO) {
        try {
            val queries = buildQueries(topics, preferredLanguage)
            val fetchedAt = System.currentTimeMillis()
            val results = coroutineScope {
                queries.map { query ->
                    async {
                        fetchSingleQuery(query, fetchedAt)
                    }
                }.awaitAll()
            }

            val allArticles = results.flatten()
                .distinctBy { it.id }
                .sortedByDescending { it.publishedAtMillis }

            if (allArticles.isEmpty() && results.all { it.isEmpty() }) {
                Result.success(emptyList())
            } else {
                Result.success(allArticles)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal fun buildQueries(
        topics: List<String>,
        preferredLanguage: NewsLanguage
    ): List<FeedQuery> {
        val queries = mutableListOf<FeedQuery>()
        val cleanTopics = topics.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

        if (cleanTopics.isEmpty()) {
            if (preferredLanguage == NewsLanguage.BOTH || preferredLanguage == NewsLanguage.ARABIC) {
                queries.add(
                    FeedQuery(
                        url = "https://news.google.com/rss?hl=ar&gl=SA&ceid=SA:ar",
                        topicLabel = HEADLINES_TOPIC_AR,
                        language = "ar"
                    )
                )
            }
            if (preferredLanguage == NewsLanguage.BOTH || preferredLanguage == NewsLanguage.ENGLISH) {
                queries.add(
                    FeedQuery(
                        url = "https://news.google.com/rss?hl=en-US&gl=US&ceid=US:en",
                        topicLabel = HEADLINES_TOPIC_EN,
                        language = "en"
                    )
                )
            }
            return queries
        }

        // Strictly the user's saved topics: no default or headline queries are mixed in.
        for (topic in cleanTopics) {
            val encoded = URLEncoder.encode(topic, "UTF-8")
            val isArabicTopic = topic.any { it in '\u0600'..'\u06FF' }

            when (preferredLanguage) {
                NewsLanguage.ARABIC -> {
                    queries.add(
                        FeedQuery(
                            url = "https://news.google.com/rss/search?q=$encoded&hl=ar&gl=SA&ceid=SA:ar",
                            topicLabel = topic,
                            language = "ar"
                        )
                    )
                }
                NewsLanguage.ENGLISH -> {
                    queries.add(
                        FeedQuery(
                            url = "https://news.google.com/rss/search?q=$encoded&hl=en-US&gl=US&ceid=US:en",
                            topicLabel = topic,
                            language = "en"
                        )
                    )
                }
                NewsLanguage.BOTH -> {
                    if (isArabicTopic) {
                        queries.add(
                            FeedQuery(
                                url = "https://news.google.com/rss/search?q=$encoded&hl=ar&gl=SA&ceid=SA:ar",
                                topicLabel = topic,
                                language = "ar"
                            )
                        )
                    } else {
                        queries.add(
                            FeedQuery(
                                url = "https://news.google.com/rss/search?q=$encoded&hl=en-US&gl=US&ceid=US:en",
                                topicLabel = topic,
                                language = "en"
                            )
                        )
                    }
                }
            }
        }

        return queries
    }

    /** One feed query; empty on any error. Bounded by the client's call timeout. */
    internal fun fetchSingleQuery(query: FeedQuery, fetchedAt: Long): List<ArticleEntity> {
        return try {
            val request = Request.Builder()
                .url(query.url)
                .header("User-Agent", "Mozilla/5.0 (Android; NabdhNews/1.0)")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val body = response.body?.string() ?: return emptyList()
                GoogleNewsRssParser.parse(
                    xmlContent = body,
                    topic = query.topicLabel,
                    language = query.language,
                    fetchedAtMillis = fetchedAt
                ).take(10)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
