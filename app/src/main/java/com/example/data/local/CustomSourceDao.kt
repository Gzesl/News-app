package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomSourceDao {
    @Query("SELECT * FROM custom_sources ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CustomSourceEntity>>

    @Query("SELECT * FROM custom_sources WHERE isEnabled = 1 ORDER BY createdAt DESC")
    suspend fun getEnabled(): List<CustomSourceEntity>

    @Query("SELECT * FROM custom_sources WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CustomSourceEntity?

    @Query("SELECT * FROM custom_sources WHERE lower(url) = lower(:url) OR lower(feedUrl) = lower(:url) LIMIT 1")
    suspend fun findByUrl(url: String): CustomSourceEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(source: CustomSourceEntity): Long

    @Query("UPDATE custom_sources SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM custom_sources WHERE id = :id")
    suspend fun deleteById(id: Long)
}
