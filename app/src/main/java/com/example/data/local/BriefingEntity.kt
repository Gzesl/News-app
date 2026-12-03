package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_briefings")
data class BriefingEntity(
    @PrimaryKey val id: Int = 1,
    val generatedAtMillis: Long,
    val summaryJson: String,
    val articleCount: Int
)
