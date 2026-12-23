package llm.slop.sockhop.wheel.tagger

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WikiCoversTest {
    private fun page(index: Int, title: String, about: String, image: String?) = """"$index$index":{"index":$index,"title":"$title",
        "description":"$about"${if (image == null) "" else ""","thumbnail":{"source":"https://upload.wikimedia.org/$image?utm_source=x"}"""}}"""

    private fun answer(vararg pages: String) = JSONObject("""{"query":{"pages":{${pages.joinToString(",")}}}}""")

    /** 2026-12-23 に「BOLERO Mr.Children」で返ってきた形 */
    @Test
    fun onlyAlbumsByTheArtistInSearchOrder() {
        val o = answer(
            page(8, "Discovery (Mr. Children album)", "1999 studio album by Mr. Children", "d.jpg"),
            page(1, "Bolero (Mr. Children album)", "1997 studio album by Mr. Children", "b.jpg"),
            page(2, "Mr. Children", "Japanese pop rock band", "band.jpg"),
            page(3, "Es (Theme of Es)", "1995 single by Mr. Children", "es.jpg"),
            page(4, "Bolero (other)", "2001 studio album by Someone Else", "o.jpg"),
            page(5, "Atomic Heart (album)", "1994 studio album by Mr. Children", null),
        )
        val c = WikiCovers.covers(o, "Mr.Children")
        assertEquals(listOf("Bolero (Mr. Children album)", "Discovery (Mr. Children album)"), c.map { it.title })
        assertEquals("https://upload.wikimedia.org/b.jpg", c[0].url)
    }

    @Test
    fun namesWithoutLatinLettersAreLeftToThePerson() {
        val o = answer(page(1, "Hachimitsu", "1995 studio album by Spitz", "h.jpg"), page(2, "Pixies (EP)", "2002 EP by Pixies", "p.jpg"))
        assertEquals(2, WikiCovers.covers(o, "スピッツ").size)
        assertEquals(listOf("Pixies (EP)"), WikiCovers.covers(o, "Pixies").map { it.title })
    }

    @Test
    fun nothingFoundAndTooMany() {
        assertTrue(WikiCovers.covers(JSONObject("{}"), "Pixies").isEmpty())
        val many = answer(*(1..9).map { page(it, "A$it", "2000 studio album by Pixies", "$it.jpg") }.toTypedArray())
        assertEquals(WikiCovers.MAX, WikiCovers.covers(many, "Pixies").size)
    }

    @Test
    fun searchUrlIsEncoded() {
        val u = WikiCovers.searchUrl("深海", "Mr.Children & Co")
        assertTrue(u, u.startsWith("https://en.wikipedia.org/") && "gsrsearch=%E6%B7%B1%E6%B5%B7%20Mr.Children%20%26%20Co&" in u)
    }
}
