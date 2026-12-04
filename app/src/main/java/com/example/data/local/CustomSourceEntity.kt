package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/** How a custom source is fetched. */
enum class SourceFeedType {
    /** Direct RSS 2.0 / RSS 1.0 feed. */
    RSS,

    /** Direct Atom feed. */
    ATOM,

    /** Website without a discoverable feed: fetched via Google News `site:<domain>`. */
    WEBSITE
}

@Entity(tableName = "custom_sources")
data class CustomSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** What the user entered (website URL, domain or feed URL), normalized to https://… */
    val url: String,
    /** One of [SourceFeedType] names. */
    val feedType: String,
    /** Resolved feed URL for RSS/ATOM, or the site's host for WEBSITE. */
    val feedUrl: String,
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
) {
    val type: SourceFeedType
        get() = SourceFeedType.entries.firstOrNull { it.name == feedType } ?: SourceFeedType.WEBSITE
}
