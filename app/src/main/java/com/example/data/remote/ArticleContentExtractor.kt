package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.util.Base64
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.io.ByteArrayInputStream
import java.util.concurrent.TimeUnit

/** Plain text extracted from a news web page, ready to be translated / formatted. */
data class ExtractedArticle(
    val finalUrl: String,
    val title: String,
    val paragraphs: List<String>
) {
    val text: String get() = paragraphs.joinToString("\n\n")
}

/**
 * Downloads an article page and extracts its readable body text, so the in-app reader can show
 * it without opening the browser. Google News RSS links (news.google.com/rss/articles/...) are
 * first resolved to the publisher's URL.
 */
class ArticleContentExtractor(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
) {

    suspend fun extract(url: String): ExtractedArticle? = withContext(Dispatchers.IO) {
        val target = if (isGoogleNewsLink(url)) resolveGoogleNewsUrl(url) else url
        if (target == null) return@withContext null
        val (doc, finalUrl) = download(target) ?: return@withContext null
        // Still on Google News: the publisher URL couldn't be resolved.
        if (isGoogleNewsLink(finalUrl)) return@withContext null
        runCatching { parse(doc, finalUrl) }.getOrNull()
    }

    // ---- Google News link resolution -------------------------------------------------------

    private fun isGoogleNewsLink(url: String): Boolean {
        val host = url.toHttpUrlOrNull()?.host ?: return false
        return host == "news.google.com"
    }

    private fun resolveGoogleNewsUrl(url: String): String? {
        val parsed = url.toHttpUrlOrNull() ?: return null
        val segments = parsed.pathSegments
        val idx = segments.indexOf("articles")
        val articleId = if (idx >= 0) segments.getOrNull(idx + 1) else segments.lastOrNull()
        if (articleId.isNullOrBlank()) return null

        decodeLegacyId(articleId)?.let { return it }
        return decodeViaBatchExecute(articleId)
    }

    /** Older Google News ids embed the publisher URL directly in a base64 protobuf. */
    private fun decodeLegacyId(articleId: String): String? = try {
        val bytes = Base64.decode(articleId, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        val text = String(bytes, Charsets.ISO_8859_1)
        val start = text.indexOf("http")
        if (start < 0) null
        else text.substring(start)
            .takeWhile { it.code in 0x21..0x7E }
            .takeIf { it.toHttpUrlOrNull() != null }
    } catch (_: Exception) {
        null
    }

    /** Newer ids need a signed request to Google News' batchexecute endpoint. */
    private fun decodeViaBatchExecute(articleId: String): String? = try {
        val doc = download("https://news.google.com/rss/articles/$articleId")?.first
            ?: download("https://news.google.com/articles/$articleId")?.first
        val node = doc?.selectFirst("[data-n-a-sg][data-n-a-ts]")
        val signature = node?.attr("data-n-a-sg").orEmpty()
        val timestamp = node?.attr("data-n-a-ts").orEmpty()
        // Some pages still expose the publisher URL directly.
        val direct = doc?.selectFirst("[data-n-au]")?.attr("data-n-au")?.takeIf { it.startsWith("http") }
        if (direct != null) direct
        else if (signature.isBlank() || timestamp.isBlank()) null
        else {
            val inner = "[\"garturlreq\",[[\"X\",\"X\",[\"X\",\"X\"],null,null,1,1,\"US:en\",null,1,null,null,null,null,null,0,1]," +
                "\"X\",\"X\",1,[1,1,1],1,1,null,0,0,null,0],\"$articleId\",$timestamp,\"$signature\"]"
            val fReq = JSONArray().put(JSONArray().put(JSONArray().put("Fbv4je").put(inner).put(JSONObject.NULL).put("generic")))
            val request = Request.Builder()
                .url("https://news.google.com/_/DotsSplashUi/data/batchexecute")
                .header("User-Agent", USER_AGENT)
                .post(FormBody.Builder().add("f.req", fReq.toString()).build())
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string().orEmpty()
                val payload = body.split("\n\n").getOrNull(1) ?: return null
                val outer = JSONArray(payload)
                (0 until outer.length()).firstNotNullOfOrNull { i ->
                    val entry = outer.optJSONArray(i) ?: return@firstNotNullOfOrNull null
                    val data = entry.optString(2).takeIf { it.startsWith("[") } ?: return@firstNotNullOfOrNull null
                    JSONArray(data).optString(1).takeIf { it.startsWith("http") }
                }
            }
        }
    } catch (_: Exception) {
        null
    }

    // ---- Download & parse ---------------------------------------------------------------------

    /** Returns the parsed page and its final URL (after redirects). */
    private fun download(url: String): Pair<Document, String>? = try {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "ar,en;q=0.8")
            .header("Cookie", "CONSENT=YES+")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val finalUrl = response.request.url.toString()
            val bytes = response.peekBody(MAX_BODY_BYTES).bytes()
            val charset = response.body?.contentType()?.charset()?.name()
            Jsoup.parse(ByteArrayInputStream(bytes), charset, finalUrl) to finalUrl
        }
    } catch (_: Exception) {
        null
    }

    private fun parse(doc: Document, url: String): ExtractedArticle? {
        val title = doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?.takeIf { it.isNotBlank() } ?: doc.title().trim()

        val fromJsonLd = jsonLdBody(doc)
        val fromDom = domParagraphs(doc)

        val paragraphs = when {
            fromDom.sumOf { it.length } >= MIN_TEXT_CHARS -> fromDom
            fromJsonLd.sumOf { it.length } >= MIN_TEXT_CHARS -> fromJsonLd
            fromDom.size >= fromJsonLd.size -> fromDom
            else -> fromJsonLd
        }
        val capped = cap(paragraphs)
        if (capped.sumOf { it.length } < MIN_TEXT_CHARS) return null
        return ExtractedArticle(finalUrl = url, title = title, paragraphs = capped)
    }

    private fun jsonLdBody(doc: Document): List<String> {
        for (script in doc.select("script[type=application/ld+json]")) {
            val body = runCatching { findArticleBody(script.data().trim()) }.getOrNull()
            if (!body.isNullOrBlank()) {
                return body.split(Regex("\\n\\s*\\n|\\n"))
                    .map { it.trim() }
                    .filter { it.length >= MIN_PARAGRAPH_CHARS }
            }
        }
        return emptyList()
    }

    private fun findArticleBody(json: String): String? {
        val value: Any = if (json.startsWith("[")) JSONArray(json) else JSONObject(json)
        return searchArticleBody(value)
    }

    private fun searchArticleBody(value: Any?): String? = when (value) {
        is JSONObject -> value.optString("articleBody").takeIf { it.isNotBlank() }
            ?: value.keys().asSequence().firstNotNullOfOrNull { searchArticleBody(value.opt(it)) }
        is JSONArray -> (0 until value.length()).firstNotNullOfOrNull { searchArticleBody(value.opt(it)) }
        else -> null
    }

    private fun domParagraphs(doc: Document): List<String> {
        doc.select(
            "script, style, noscript, iframe, svg, form, nav, footer, aside, button, " +
                "figure figcaption, [role=navigation], [role=banner], [role=contentinfo]"
        ).remove()
        // Class-based noise (related links, share bars...): only small blocks, so a page whose
        // <body class="has-share-bar"> doesn't lose its whole content.
        doc.select(
            "[class*=related], [class*=share], [class*=social], [class*=newsletter], " +
                "[class*=comment], [class*=advert], [class*=promo], [id*=related], [id*=comment]"
        ).filter { it.select("p").size <= 2 }.forEach { it.remove() }

        val containers = listOfNotNull(
            doc.selectFirst("[itemprop=articleBody]"),
            doc.select("article").maxByOrNull { paragraphText(it).sumOf { p -> p.length } },
            doc.selectFirst("main"),
            densestParagraphParent(doc)
        )
        return containers
            .map { paragraphText(it) }
            .maxByOrNull { list -> list.sumOf { it.length } }
            .orEmpty()
    }

    private fun paragraphText(root: Element): List<String> =
        root.select("p, h2, h3, li").mapNotNull { el ->
            if (el.tagName() == "li" && el.parents().any { it.tagName() == "nav" }) return@mapNotNull null
            val text = el.text().replace(Regex("\\s+"), " ").trim()
            val minLen = if (el.tagName() == "p") MIN_PARAGRAPH_CHARS else 60
            text.takeIf { it.length >= minLen }
        }.distinct()

    /** The element whose direct <p> children hold the most text: a decent article-body guess. */
    private fun densestParagraphParent(doc: Document): Element? =
        doc.select("p").groupBy { it.parent() }
            .filterKeys { it != null }
            .maxByOrNull { (_, ps) -> ps.sumOf { it.text().length } }
            ?.key

    private fun cap(paragraphs: List<String>): List<String> {
        var total = 0
        return paragraphs.takeWhile { p ->
            total += p.length
            total <= MAX_TEXT_CHARS || total == p.length
        }
    }

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"
        private const val MAX_BODY_BYTES = 3L * 1024 * 1024
        private const val MIN_PARAGRAPH_CHARS = 40
        private const val MIN_TEXT_CHARS = 300
        private const val MAX_TEXT_CHARS = 12_000
    }
}
