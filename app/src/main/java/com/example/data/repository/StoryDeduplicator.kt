package com.example.data.repository

import com.example.data.local.ArticleEntity
import java.text.Normalizer

/** One story in the feed: the card shown ([primary]) and the same story from other sources. */
data class StoryGroup(
    val primary: ArticleEntity,
    val otherSources: List<ArticleEntity>
)

/**
 * Groups the same story covered by several sources (e.g. "… - WPRI.com" and "… - Yahoo") so
 * the feed shows it once. Two articles are the same story when their links match, or their
 * normalized titles (original or Arabic translation) are identical or near-identical, and they
 * were published within a few days of each other.
 */
object StoryDeduplicator {

    private const val MAX_GAP_MILLIS = 3L * 24 * 60 * 60 * 1000
    private const val JACCARD_THRESHOLD = 0.6
    private const val OVERLAP_THRESHOLD = 0.85
    private const val MIN_TOKENS_FOR_OVERLAP = 5

    private class Fingerprint(
        val article: ArticleEntity,
        val linkKey: String,
        val titles: List<String>,
        val tokenSets: List<Set<String>>
    )

    /** Keeps the feed order (by each story's first article); [articles] is expected newest first. */
    fun group(articles: List<ArticleEntity>): List<StoryGroup> {
        if (articles.size < 2) return articles.map { StoryGroup(it, emptyList()) }

        val groups = mutableListOf<MutableList<Fingerprint>>()
        for (article in articles) {
            val fp = fingerprint(article)
            val match = groups.firstOrNull { members -> members.any { sameStory(it, fp) } }
            if (match != null) match.add(fp) else groups.add(mutableListOf(fp))
        }

        return groups.map { members ->
            val all = members.map { it.article }
            val primary = all.maxWith(
                compareBy<ArticleEntity> { if (it.hasAiSummary) 1 else 0 }
                    .thenBy { if (!it.titleAr.isNullOrBlank()) 1 else 0 }
                    .thenBy { it.publishedAtMillis }
            )
            val others = all.asSequence()
                .filter { it.id != primary.id }
                .filterNot { it.source.equals(primary.source, ignoreCase = true) }
                .distinctBy { it.source.trim().lowercase() }
                .toList()
            StoryGroup(primary, others)
        }
    }

    private fun sameStory(a: Fingerprint, b: Fingerprint): Boolean {
        if (kotlin.math.abs(a.article.publishedAtMillis - b.article.publishedAtMillis) > MAX_GAP_MILLIS) return false
        if (a.linkKey.isNotEmpty() && a.linkKey == b.linkKey) return true
        if (a.titles.any { it.isNotEmpty() && it in b.titles }) return true
        return a.tokenSets.any { x -> b.tokenSets.any { y -> similar(x, y) } }
    }

    private fun similar(a: Set<String>, b: Set<String>): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        val common = a.count { it in b }
        if (common == 0) return false
        val jaccard = common.toDouble() / (a.size + b.size - common)
        if (jaccard >= JACCARD_THRESHOLD) return true
        // One headline is a shortened version of the other.
        val minSize = minOf(a.size, b.size)
        return minSize >= MIN_TOKENS_FOR_OVERLAP && common.toDouble() / minSize >= OVERLAP_THRESHOLD
    }

    private fun fingerprint(article: ArticleEntity): Fingerprint {
        val titles = listOfNotNull(article.title, article.titleAr)
            .map { normalizeTitle(it, article.source) }
            .filter { it.isNotEmpty() }
            .distinct()
        return Fingerprint(
            article = article,
            linkKey = normalizeLink(article.link),
            titles = titles,
            tokenSets = titles.map { tokens(it) }
        )
    }

    /** Lowercase, no source suffix ("… - WPRI.com"), no punctuation/diacritics, single spaces. */
    fun normalizeTitle(title: String, source: String = ""): String {
        var t = title.trim()
        // Drop a trailing " - Source" / " | Source" / " — Source" segment.
        val suffix = Regex("\\s+[-–—|:·•]\\s+([^-–—|·•]{1,60})$").find(t)
        if (suffix != null) {
            val tail = suffix.groupValues[1].trim()
            val head = t.substring(0, suffix.range.first)
            val tailIsSource = source.isNotBlank() &&
                (tail.equals(source.trim(), ignoreCase = true) || simplify(tail) == simplify(source))
            val looksLikeSiteName = tail.split(' ').size <= 4 && head.split(' ').size >= 4
            if (tailIsSource || looksLikeSiteName) t = head
        }
        return simplify(t)
    }

    private fun simplify(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFKD)
        val sb = StringBuilder(decomposed.length)
        for (c in decomposed) {
            when {
                Character.getType(c) == Character.NON_SPACING_MARK.toInt() -> Unit // accents, Arabic harakat
                c == 'ـ' -> Unit // tatweel
                c == 'أ' || c == 'إ' || c == 'آ' || c == 'ٱ' -> sb.append('ا')
                c == 'ة' -> sb.append('ه')
                c == 'ى' -> sb.append('ي')
                Character.isLetterOrDigit(c) -> sb.append(c)
                else -> sb.append(' ')
            }
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    private fun tokens(normalized: String): Set<String> =
        normalized.split(' ')
            .filter { it.length > 1 && it !in STOP_WORDS }
            .toSet()

    /** scheme/www/query/fragment-free link, so the same URL from two feeds matches. */
    private fun normalizeLink(link: String): String {
        val noScheme = link.trim().lowercase()
            .substringAfter("://")
            .removePrefix("www.")
            .substringBefore('#')
            .substringBefore('?')
            .trimEnd('/')
        return if (noScheme.contains('/')) noScheme else ""
    }

    private val STOP_WORDS = setOf(
        "the", "a", "an", "of", "to", "in", "on", "for", "and", "or", "at", "by", "with", "from",
        "is", "are", "was", "were", "be", "as", "it", "its", "this", "that", "after", "over", "into",
        "في", "من", "علي", "على", "الي", "إلى", "عن", "مع", "او", "أو", "ان", "أن", "إن", "هذا", "هذه",
        "التي", "الذي", "بعد", "قبل", "حول", "ما", "لا", "قد", "و"
    )
}
