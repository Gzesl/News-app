package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ArticleDao {
    @Query("SELECT * FROM articles ORDER BY publishedAtMillis DESC")
    fun observeAllArticles(): Flow<List<ArticleEntity>>

    @Query("SELECT * FROM articles WHERE publishedAtMillis >= :sinceMillis ORDER BY publishedAtMillis DESC")
    suspend fun getArticlesSince(sinceMillis: Long): List<ArticleEntity>

    @Query("SELECT * FROM articles ORDER BY publishedAtMillis DESC LIMIT :limit")
    suspend fun getTopArticles(limit: Int): List<ArticleEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertArticlesIgnoreDuplicates(articles: List<ArticleEntity>): List<Long>

    @Query("UPDATE articles SET isRead = 1 WHERE id = :articleId")
    suspend fun markAsRead(articleId: String)

    @Query("UPDATE articles SET aiSummaryBullet1 = :bullet1, aiSummaryBullet2 = :bullet2 WHERE id = :articleId")
    suspend fun updateAiSummary(articleId: String, bullet1: String, bullet2: String)

    @Query("UPDATE articles SET titleAr = :titleAr WHERE id = :articleId")
    suspend fun updateArabicTitle(articleId: String, titleAr: String)

    @Query("UPDATE articles SET readerContentAr = :content WHERE id = :articleId")
    suspend fun updateReaderContent(articleId: String, content: String)

    @Query("UPDATE articles SET fullSummaryAr = :content WHERE id = :articleId")
    suspend fun updateFullSummary(articleId: String, content: String)

    @Query("SELECT * FROM articles WHERE id = :articleId LIMIT 1")
    suspend fun getArticleById(articleId: String): ArticleEntity?

    @Query("DELETE FROM articles WHERE fetchedAtMillis < :olderThanMillis AND isRead = 1")
    suspend fun pruneOldReadArticles(olderThanMillis: Long)

    @Query("DELETE FROM articles")
    suspend fun clearAllArticles()

    @Query("SELECT DISTINCT topic FROM articles")
    suspend fun getCachedTopics(): List<String>

    @Query("DELETE FROM articles WHERE topic IN (:topics)")
    suspend fun deleteArticlesWithTopics(topics: List<String>): Int

    @Query("SELECT COUNT(*) FROM articles")
    fun observeArticleCount(): Flow<Int>

    @Query("SELECT * FROM daily_briefings WHERE id = 1 LIMIT 1")
    fun observeLatestBriefing(): Flow<BriefingEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBriefing(briefing: BriefingEntity)

    @Query("DELETE FROM daily_briefings")
    suspend fun clearBriefings()
}
