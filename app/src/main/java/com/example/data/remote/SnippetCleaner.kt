package com.example.data.remote

/**
 * Removes feed boilerplate from RSS descriptions so it never shows up as a "summary":
 * Hacker News / hnrss.org lines ("Article URL: …", "Comments URL: …", "Points: …",
 * "# Comments: …"), WordPress footers ("The post … appeared first on …"), "Read more" links
 * and bare URLs. Returns "" when nothing meaningful is left.
 */
object SnippetCleaner {

    private val LABELED_LINES = Regex(
        "(?i)(?:\\b(?:article url|comments url)\\s*:\\s*\\S*|\\bpoints\\s*:\\s*\\d+|#\\s*comments\\s*:\\s*\\d+|\\b(?:url|link)\\s*:(?=\\s*(?:https?://|www\\.)))"
    )
    private val URLS = Regex("(?i)\\b(?:https?://|www\\.)\\S+")
    private val WP_FOOTER = Regex("(?i)the post .{0,300}? appeared first on .{0,120}?(\\.|$)")
    private val READ_MORE = Regex("(?i)(continue reading|read more|read the full story|\\[(?:…|\\.\\.\\.)\\]|اقرأ المزيد|تابع القراءة)[^.]*")
    private val SPACES = Regex("\\s+")
    private const val MIN_USEFUL_CHARS = 25

    fun clean(raw: String): String {
        if (raw.isBlank()) return ""
        val cleaned = raw
            .replace(WP_FOOTER, " ")
            .replace(LABELED_LINES, " ")
            .replace(URLS, " ")
            .replace(READ_MORE, " ")
            .replace(SPACES, " ")
            .trim()
            .trim('-', '·', '|', ':', '•', ' ')
        return if (cleaned.count { it.isLetter() } < MIN_USEFUL_CHARS) "" else cleaned
    }
}
