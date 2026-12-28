package com.tavro.core.util

import org.jsoup.Jsoup
import org.jsoup.select.Elements
import org.junit.Assert.*
import org.junit.Test

class JsoupCompatibilityTest {
    @Test fun `DOM methods used by scraper and Cheerio bridge remain compatible`() {
        val doc = Jsoup.parse("<section><a href='/title'>Example</a><img src='poster.jpg'></section>", "https://example.invalid/")
        val first = requireNotNull(doc.selectFirst("a"))
        assertEquals("Example", first.text())
        assertEquals("/title", first.attr("href"))
        assertEquals("https://example.invalid/title", first.absUrl("href"))
        val second = requireNotNull(first.nextElementSibling())
        assertEquals("poster.jpg", second.attr("src"))
        assertEquals(first, second.previousElementSibling())
        assertTrue(doc.select("section a:contains(Example)").isNotEmpty())
        assertEquals("Example", first.html())
        assertTrue(Elements().isEmpty())
    }
}
