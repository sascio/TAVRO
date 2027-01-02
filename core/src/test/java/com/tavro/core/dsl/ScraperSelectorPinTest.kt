package com.tavro.core.dsl

import org.jsoup.Jsoup
import org.jsoup.select.Elements
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Wave 5 selector pin: the exact Jsoup behaviour ScraperDsl and the
 * Cheerio-style DomBridge depend on, pinned BEFORE any Jsoup -> Ksoup
 * swap. Ksoup is a port with a near-identical API, but "near" is where
 * silent scraper breakage hides — when the swap lands, this test runs
 * unchanged against Ksoup (only the import moves) and any selector,
 * text-normalisation or attribute difference fails here instead of on
 * a user's plugin source.
 *
 * Scope is deliberately the used surface only: parse (with/without base
 * URI), select/selectFirst, the DomBridge `:contains("...")` quote
 * rewrite, text()/html()/attr()/absUrl(), sibling navigation, and the
 * ScraperDsl Element extensions on top.
 */
class ScraperSelectorPinTest {

    private val page = """
        <html><head><title>Catalog</title></head><body>
        <div class="grid" id="main-grid">
          <div class="card featured" data-id="1">
            <a class="item-link" href="/movie/999">The   Matrix</a>
            <img class="poster" src="https://img.example.invalid/matrix.jpg" alt="Matrix Poster">
            <span class="rating">8.7</span>
          </div>
          <div class="card" data-id="2">
            <a class="item-link" href="https://other.example.invalid/movie/1000">Dune &amp; Part Two</a>
            <img class="poster" src="/dune.jpg">
            <span class="rating"></span>
          </div>
        </div>
        <ul class="tags"><li>Action</li><li>Sci-Fi</li></ul>
        </body></html>
    """.trimIndent()

    @Test
    fun parseAddsDocumentStructureAndKeepsTitle() {
        val doc = Jsoup.parse("<p>fragment</p>")
        // Fragment input still becomes a full document.
        assertEquals("fragment", doc.selectFirst("body p")!!.text())
        assertEquals("Catalog", Jsoup.parse(page).title())
    }

    @Test
    fun classIdTagAndAttributeSelectors() {
        val doc = Jsoup.parse(page, "https://example.invalid/")
        assertEquals(2, doc.select(".card").size)
        assertEquals(1, doc.select(".card.featured").size)
        assertEquals(1, doc.select("#main-grid").size)
        assertEquals(2, doc.select("div.card").size)
        assertEquals(1, doc.select("[data-id=2]").size)
        assertEquals(2, doc.select("[data-id]").size)
        assertEquals(1, doc.select("a[href^=/movie]").size)
        assertEquals(1, doc.select("a[href$=1000]").size)
        assertEquals(2, doc.select("a[href*=movie]").size)
        // Tag and attribute names match case-insensitively in HTML.
        assertEquals(2, doc.select("DIV.card").size)
        assertEquals(2, doc.select("[DATA-ID]").size)
    }

    @Test
    fun descendantChildAndSiblingCombinators() {
        val doc = Jsoup.parse(page)
        assertEquals(2, doc.select(".grid .item-link").size)
        assertEquals(2, doc.select(".grid > .card").size)
        assertEquals(0, doc.select(".grid > .item-link").size)
        assertEquals(1, doc.select(".card + .card").size)
        assertEquals(1, doc.select(".card ~ .card").size)
        assertEquals(4, doc.select(".rating, .tags li").size)
        assertEquals(2, doc.select("ul.tags > li").size)
    }

    @Test
    fun positionalAndContainsPseudoSelectors() {
        val doc = Jsoup.parse(page)
        assertEquals("1", doc.select(".card:first-child").single().attr("data-id"))
        assertEquals("2", doc.select(".card:last-child").single().attr("data-id"))
        assertEquals("Sci-Fi", doc.select(".tags li:nth-child(2)").single().text())
        // DomBridge rewrites :contains("x") / :contains('x') to the
        // unquoted form Jsoup accepts; both shapes are pinned.
        val quoted = "a:contains(\"Matrix\")"
        val rewritten = quoted.replace(Regex(""":contains\(["']([^"']+)["']\)"""), ":contains($1)")
        assertEquals("a:contains(Matrix)", rewritten)
        assertEquals(1, doc.select(rewritten).size)
        assertEquals(1, doc.select("a:contains(Dune)").size)
        // :contains is case-insensitive in Jsoup.
        assertEquals(1, doc.select("a:contains(matrix)").size)
    }

    @Test
    fun textNormalisesWhitespaceAndDecodesEntities() {
        val doc = Jsoup.parse(page)
        val links = doc.select(".item-link")
        // Runs of whitespace collapse to one space in text().
        assertEquals("The Matrix", links[0].text())
        // &amp; decodes to &.
        assertEquals("Dune & Part Two", links[1].text())
        assertEquals("", doc.select(".rating")[1].text())
    }

    @Test
    fun attrMissingIsEmptyAndAbsUrlUsesBaseUri() {
        val doc = Jsoup.parse(page, "https://example.invalid/list/")
        val first = doc.select(".item-link")[0]
        assertEquals("/movie/999", first.attr("href"))
        assertEquals("https://example.invalid/movie/999", first.absUrl("href"))
        // Missing attribute is "" (DomBridge maps that to __UNDEFINED__).
        assertEquals("", first.attr("data-missing"))
        assertEquals("", first.absUrl("data-missing"))
        // Absolute URLs pass through absUrl unchanged.
        val second = doc.select(".item-link")[1]
        assertEquals("https://other.example.invalid/movie/1000", second.absUrl("href"))
        // Without a base URI, absUrl cannot resolve a relative href.
        val noBase = Jsoup.parse(page)
        assertEquals("", noBase.select(".item-link")[0].absUrl("href"))
    }

    @Test
    fun htmlReturnsInnerMarkup() {
        val doc = Jsoup.parse(page)
        val card = doc.select(".card")[0]
        assertTrue(card.html().contains("""<a class="item-link" href="/movie/999">"""))
        // html() pretty-printing normalises text whitespace too — the
        // source had three spaces, the serialised form has one.
        assertEquals("The Matrix", doc.select(".item-link")[0].html())
    }

    @Test
    fun siblingNavigationAndEmptyElements() {
        val doc = Jsoup.parse(page)
        val firstCard = doc.select(".card")[0]
        val secondCard = doc.select(".card")[1]
        assertEquals(secondCard, firstCard.nextElementSibling())
        assertEquals(firstCard, secondCard.previousElementSibling())
        assertNull(secondCard.nextElementSibling())
        assertNull(firstCard.previousElementSibling())
        assertTrue(Elements().isEmpty())
        assertTrue(doc.select(".does-not-exist").isEmpty())
        assertNull(doc.selectFirst(".does-not-exist"))
    }

    @Test
    fun invalidSelectorThrowsInsteadOfReturningEmpty() {
        // DomBridge catches this and returns "[]"; the throw itself is
        // the pinned behaviour — a parser that silently returns empty
        // would mask plugin selector bugs differently.
        val doc = Jsoup.parse(page)
        try {
            doc.select("div[")
            fail("invalid selector must throw")
        } catch (_: Exception) {
            // expected (SelectorParseException in Jsoup)
        }
    }

    @Test
    fun scraperDslElementExtensionsOnPinnedBehaviour() {
        val doc = Jsoup.parse(page, "https://example.invalid/")
        val cards = doc.select(".card")
        assertEquals("The Matrix", cards[0].textOrNull(".item-link"))
        assertEquals("/movie/999", cards[0].href(".item-link"))
        assertEquals("https://img.example.invalid/matrix.jpg", cards[0].src(".poster"))
        assertEquals("8.7", cards[0].textOrNull(".rating"))
        // Blank text and missing nodes both become null.
        assertNull(cards[1].textOrNull(".rating"))
        assertNull(cards[0].textOrNull(".non_existent"))
        assertNull(cards[0].attrOrNull(".item-link", "data-missing"))
        // Default selectors: href() -> first <a>, src() -> first <img>.
        assertEquals("/movie/999", cards[0].href())
        assertEquals("https://img.example.invalid/matrix.jpg", cards[0].src())
    }
}
