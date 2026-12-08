package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "articles")
data class ArticleEntity(
    @PrimaryKey val id: String,
    val title: String,
    val link: String,
    val source: String,
    val topic: String,
    val language: String,
    val publishedAtMillis: Long,
    val fetchedAtMillis: Long,
    val snippet: String,
    val aiSummaryBullet1: String? = null,
    val aiSummaryBullet2: String? = null,
    val isRead: Boolean = false,
    /** Arabic translation of [title] for non-Arabic articles (null until translated). */
    val titleAr: String? = null,
    /** Cached in-app reader content (ArabicArticle JSON), null until first opened. */
    val readerContentAr: String? = null,
    /** Cached «ملخص كامل» (FullArticleSummary JSON), null until first requested. */
    val fullSummaryAr: String? = null
) {
    /** The headline to show: the Arabic translation when available. */
    val displayTitle: String
        get() = titleAr?.takeIf { it.isNotBlank() } ?: title

    /** [snippet] without feed boilerplate (hnrss "Article URL:/Comments URL:", bare links…). */
    val displaySnippet: String
        get() = com.example.data.remote.SnippetCleaner.clean(snippet)

    val isTranslated: Boolean
        get() = !titleAr.isNullOrBlank() && titleAr != title

    val hasAiSummary: Boolean
        get() = !aiSummaryBullet1.isNullOrBlank() && !aiSummaryBullet2.isNullOrBlank()
}
