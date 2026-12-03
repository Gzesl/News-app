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
    val isRead: Boolean = false
) {
    val hasAiSummary: Boolean
        get() = !aiSummaryBullet1.isNullOrBlank() && !aiSummaryBullet2.isNullOrBlank()
}
