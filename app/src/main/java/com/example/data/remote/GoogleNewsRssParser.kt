package com.example.data.remote

import com.example.data.local.ArticleEntity
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.xml.parsers.DocumentBuilderFactory

object GoogleNewsRssParser {

    private val rfcDatePatterns = listOf(
        "EEE, dd MMM yyyy HH:mm:ss zzz",
        "EEE, dd MMM yyyy HH:mm:ss Z",
        "EEE, d MMM yyyy HH:mm:ss zzz",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"
    )

    /** Feed formats recognised by [detectFeedFormat]. */
    enum class FeedFormat { RSS, ATOM }

    fun parse(
        xmlContent: String,
        topic: String,
        language: String,
        fetchedAtMillis: Long = System.currentTimeMillis(),
        sourceOverride: String? = null,
        detectLanguagePerItem: Boolean = false
    ): List<ArticleEntity> {
        if (xmlContent.isBlank()) return emptyList()

        return try {
            val document = parseXml(xmlContent) ?: return emptyList()
            val isAtom = document.documentElement?.nodeName?.substringAfter(':') == "feed"
            val itemNodes = document.getElementsByTagName(if (isAtom) "entry" else "item")

            buildList {
                for (i in 0 until itemNodes.length) {
                    val node = itemNodes.item(i)
                    if (node.nodeType != Node.ELEMENT_NODE) continue
                    val element = node as Element
                    val title = getChildText(element, "title")
                    val itemLanguage = if (detectLanguagePerItem) detectLanguage(title, language) else language
                    val entity = if (isAtom) {
                        buildArticleEntity(
                            rawTitle = title,
                            rawLink = getAtomLink(element),
                            rawPubDate = getChildText(element, "published")
                                .ifBlank { getChildText(element, "updated") },
                            rawDescription = getChildText(element, "summary")
                                .ifBlank { getChildText(element, "content") },
                            rawSource = sourceOverride.orEmpty(),
                            rawGuid = getChildText(element, "id"),
                            topic = topic,
                            language = itemLanguage,
                            fetchedAtMillis = fetchedAtMillis
                        )
                    } else {
                        buildArticleEntity(
                            rawTitle = title,
                            rawLink = getChildText(element, "link"),
                            rawPubDate = getChildText(element, "pubDate")
                                .ifBlank { getChildText(element, "dc:date") },
                            rawDescription = getChildText(element, "description"),
                            rawSource = sourceOverride ?: getChildText(element, "source"),
                            rawGuid = getChildText(element, "guid"),
                            topic = topic,
                            language = itemLanguage,
                            fetchedAtMillis = fetchedAtMillis
                        )
                    }
                    if (entity != null) add(entity)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Returns RSS or ATOM if [content] is a parseable feed document, null otherwise. */
    fun detectFeedFormat(content: String): FeedFormat? {
        val head = content.trimStart().take(2048).lowercase(Locale.ROOT)
        if (!(head.startsWith("<?xml") || head.contains("<rss") || head.contains("<feed") || head.contains("<rdf:rdf"))) {
            return null
        }
        val root = runCatching { parseXml(content)?.documentElement?.nodeName }.getOrNull()
            ?.lowercase(Locale.ROOT) ?: return null
        return when {
            root == "rss" || root.endsWith("rdf") -> FeedFormat.RSS
            root.substringAfter(':') == "feed" -> FeedFormat.ATOM
            else -> null
        }
    }

    /** "ar" if the text is mostly Arabic script, "en" if mostly Latin, else [fallback]. */
    fun detectLanguage(text: String, fallback: String): String {
        var arabic = 0
        var latin = 0
        for (c in text) {
            when {
                c in '\u0600'..'\u06FF' || c in '\u0750'..'\u077F' -> arabic++
                c in 'A'..'Z' || c in 'a'..'z' -> latin++
            }
        }
        return when {
            arabic == 0 && latin == 0 -> fallback
            arabic >= latin -> "ar"
            else -> "en"
        }
    }

    private fun parseXml(xmlContent: String): org.w3c.dom.Document? {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val builder = factory.newDocumentBuilder()
        return builder.parse(InputSource(StringReader(xmlContent.trim().removePrefix("\uFEFF"))))
    }

    /** Atom: prefer <link rel="alternate" href>, else the first <link href>. */
    private fun getAtomLink(entry: Element): String {
        val links = entry.getElementsByTagName("link")
        var fallback = ""
        for (i in 0 until links.length) {
            val link = links.item(i) as? Element ?: continue
            if (link.parentNode != entry) continue
            val href = link.getAttribute("href").trim()
            if (href.isEmpty()) continue
            val rel = link.getAttribute("rel").trim()
            if (rel.isEmpty() || rel == "alternate") return href
            if (fallback.isEmpty()) fallback = href
        }
        return fallback
    }

    private fun getChildText(parent: Element, tagName: String): String {
        val list = parent.getElementsByTagName(tagName)
        if (list.length == 0) return ""
        return list.item(0)?.textContent?.trim().orEmpty()
    }

    private fun buildArticleEntity(
        rawTitle: String,
        rawLink: String,
        rawPubDate: String,
        rawDescription: String,
        rawSource: String,
        rawGuid: String,
        topic: String,
        language: String,
        fetchedAtMillis: Long
    ): ArticleEntity? {
        val decodedTitle = decodeHtmlEntities(rawTitle).trim()
        val cleanLink = rawLink.trim()
        if (decodedTitle.isBlank() || cleanLink.isBlank()) return null

        val extractedSource: String
        val cleanHeadline: String
        val dashIdx = decodedTitle.lastIndexOf(" - ")
        if (rawSource.isNotBlank()) {
            extractedSource = decodeHtmlEntities(rawSource).trim()
            cleanHeadline = if (dashIdx > 0 && decodedTitle.substring(dashIdx + 3).trim().equals(extractedSource, ignoreCase = true)) {
                decodedTitle.substring(0, dashIdx).trim()
            } else {
                decodedTitle
            }
        } else if (dashIdx > 0) {
            cleanHeadline = decodedTitle.substring(0, dashIdx).trim()
            extractedSource = decodedTitle.substring(dashIdx + 3).trim()
        } else {
            cleanHeadline = decodedTitle
            extractedSource = if (language == "ar") "أخبار Google" else "Google News"
        }

        val cleanSnippet = stripHtml(rawDescription)
            .replace(cleanHeadline, "")
            .replace(extractedSource, "")
            .trim()
            .trim('-', '·', '|', ' ')
            .take(260)

        val publishedMillis = parsePubDate(rawPubDate) ?: fetchedAtMillis
        val canonicalKey = normalizeIdKey(cleanLink, rawGuid, cleanHeadline, extractedSource)

        return ArticleEntity(
            id = sha256(canonicalKey),
            title = cleanHeadline,
            link = cleanLink,
            source = extractedSource,
            topic = topic,
            language = language,
            publishedAtMillis = publishedMillis,
            fetchedAtMillis = fetchedAtMillis,
            snippet = cleanSnippet,
            isRead = false
        )
    }

    internal fun parsePubDate(rawDate: String): Long? {
        if (rawDate.isBlank()) return null
        val trimmed = rawDate.trim()
        for (pattern in rfcDatePatterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = sdf.parse(trimmed)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return null
    }

    internal fun stripHtml(html: String): String {
        if (html.isBlank()) return ""
        val withoutTags = html
            .replace(Regex("<script[^>]*>.*?</script>", RegexOption.DOT_MATCHES_ALL), " ")
            .replace(Regex("<style[^>]*>.*?</style>", RegexOption.DOT_MATCHES_ALL), " ")
            .replace(Regex("<[^>]+>"), " ")
        return decodeHtmlEntities(withoutTags)
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    internal fun decodeHtmlEntities(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace("&laquo;", "«")
            .replace("&raquo;", "»")
            .replace("&ndash;", "–")
            .replace("&mdash;", "—")
            .replace(Regex("&#(\\d+);")) { match ->
                val code = match.groupValues[1].toIntOrNull()
                if (code != null && code in 32..65535) code.toChar().toString() else ""
            }
    }

    private fun normalizeIdKey(link: String, guid: String, title: String, source: String): String {
        val normalizedUrl = link.substringBefore("?").trim().lowercase(Locale.ROOT)
        return if (normalizedUrl.contains("news.google.com/rss/articles/") || normalizedUrl.length > 30) {
            normalizedUrl
        } else if (guid.isNotBlank()) {
            guid.trim().lowercase(Locale.ROOT)
        } else {
            "${title.lowercase(Locale.ROOT)}|${source.lowercase(Locale.ROOT)}"
        }
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
