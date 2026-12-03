package com.example

import com.example.data.preferences.NewsLanguage
import com.example.data.remote.GoogleNewsRssFetcher
import com.example.data.remote.GoogleNewsRssParser
import com.example.ui.util.ArabicTimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `parse Google News RSS item extracts title source and deduplicated ID`() {
        val sampleRss = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0">
              <channel>
                <item>
                  <title>إطلاق نموذج ذكاء اصطناعي جديد - التقنية اليوم</title>
                  <link>https://news.google.com/rss/articles/CBMiTest123?oc=5</link>
                  <pubDate>Thu, 03 Dec 2026 10:00:00 GMT</pubDate>
                  <description>&lt;a href="https://example.com"&gt;تفاصيل الخبر التقني المهم&lt;/a&gt;</description>
                  <source url="https://tech.example.com">التقنية اليوم</source>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val parsed1 = GoogleNewsRssParser.parse(sampleRss, topic = "الذكاء الاصطناعي", language = "ar")
        val parsed2 = GoogleNewsRssParser.parse(
            sampleRss.replace("?oc=5", "?oc=9"),
            topic = "الذكاء الاصطناعي",
            language = "ar"
        )

        assertEquals(1, parsed1.size)
        val item = parsed1.first()
        assertEquals("إطلاق نموذج ذكاء اصطناعي جديد", item.title)
        assertEquals("التقنية اليوم", item.source)
        assertEquals("تفاصيل الخبر التقني المهم", item.snippet)
        assertFalse(item.isRead)
        assertEquals(item.id, parsed2.first().id)
    }

    @Test
    fun `buildQueries generates Arabic and English Google News RSS URLs`() {
        val fetcher = GoogleNewsRssFetcher()
        val queries = fetcher.buildQueries(
            topics = listOf("الاقتصاد", "AI"),
            preferredLanguage = NewsLanguage.BOTH
        )

        assertTrue(queries.any { it.url.contains("hl=ar&gl=SA&ceid=SA:ar") })
        assertTrue(queries.any { it.url.contains("hl=en-US&gl=US&ceid=US:en") })
    }

    @Test
    fun `ArabicTimeFormatter formats relative minutes and hours cleanly`() {
        val now = 1_700_000_000_000L
        assertEquals("الآن", ArabicTimeFormatter.formatRelativeTime(now - 20_000L, now))
        assertEquals("منذ 5 دقائق", ArabicTimeFormatter.formatRelativeTime(now - 5 * 60_000L, now))
        assertEquals("منذ ساعتين", ArabicTimeFormatter.formatRelativeTime(now - 2 * 3_600_000L, now))
    }
}
