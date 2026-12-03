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
        "yyyy-MM-dd'T'HH:mm:ssXXX"
    )

    fun parse(
        xmlContent: String,
        topic: String,
        language: String,
        fetchedAtMillis: Long = System.currentTimeMillis()
    ): List<ArticleEntity> {
        if (xmlContent.isBlank()) return emptyList()

        return try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            }
            val builder = factory.newDocumentBuilder()
            val document = builder.parse(InputSource(StringReader(xmlContent.trim())))
            val itemNodes = document.getElementsByTagName("item")

            buildList {
                for (i in 0 until itemNodes.length) {
                    val node = itemNodes.item(i)
                    if (node.nodeType == Node.ELEMENT_NODE) {
                        val element = node as Element
                        val entity = buildArticleEntity(
                            rawTitle = getChildText(element, "title"),
                            rawLink = getChildText(element, "link"),
                            rawPubDate = getChildText(element, "pubDate"),
                            rawDescription = getChildText(element, "description"),
                            rawSource = getChildText(element, "source"),
                            rawGuid = getChildText(element, "guid"),
                            topic = topic,
                            language = language,
                            fetchedAtMillis = fetchedAtMillis
                        )
                        if (entity != null) {
                            add(entity)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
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
