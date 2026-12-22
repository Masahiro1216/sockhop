package llm.slop.sockhop.wheel.tagger

import llm.slop.sockhop.wheel.tag.ArtistPhotoFetch
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WikiPhotosTest {
    @Test
    fun searchGivesItemIds() {
        val o = JSONObject("""{"search":[{"id":"Q160103","label":"Travis"},{"id":"Q13605596"},{"id":"P1"}]}""")
        assertEquals(listOf("Q160103", "Q13605596"), WikiPhotos.searchIds(o))
        assertEquals(emptyList<String>(), WikiPhotos.searchIds(JSONObject("{}")))
    }

    @Test
    fun entityGivesArticlesImageAndLogo() {
        val o = JSONObject("""{"entities":{"Q1":{
            "descriptions":{"en":{"value":"Scottish rock band"}},
            "sitelinks":{"jawiki":{"title":"トラヴィス (バンド)"},"enwiki":{"title":"Travis (band)"}},
            "claims":{"P18":[{"mainsnak":{"datavalue":{"value":"Travis 2007.jpg"}}}],
                      "P154":[{"mainsnak":{"datavalue":{"value":"Travis Logo.png"}}}],
                      "P434":[{"mainsnak":{"datavalue":{"value":"22a40b75"}}}]}},
            "Q2":{"descriptions":{"en":{"value":"town"}},"claims":{}}}}""")
        val e = WikiPhotos.entity(o, "Q1")!!
        assertEquals("Scottish rock band", e.about)
        assertEquals("トラヴィス (バンド)", e.wikiTitles[WikiPhotos.JA_WIKI])
        assertEquals("Travis (band)", e.wikiTitles[WikiPhotos.EN_WIKI])
        assertEquals(listOf(WikiPhotos.Source.WIKIDATA to "Travis 2007.jpg", WikiPhotos.Source.LOGO to "Travis Logo.png"), e.images)
        assertTrue(e.musician)
        assertEquals(false, WikiPhotos.entity(o, "Q2")!!.musician) // 音楽のアーティストでない項目は使わない
    }

    @Test
    fun pageImageAndMissingOne() {
        assertEquals("Radiohead.jpg", WikiPhotos.pageImage(JSONObject("""{"query":{"pages":{"12":{"pageimage":"Radiohead.jpg"}}}}""")))
        assertNull(WikiPhotos.pageImage(JSONObject("""{"query":{"pages":{"12":{"title":"Mr.Children"}}}}""")))
    }

    @Test
    fun imagesOnlyFromCommonsWithPlainCredits() {
        val o = JSONObject("""{"query":{"pages":{
            "1":{"title":"File:The Strokes logo.png","imageinfo":[{"thumburl":"https://upload.wikimedia.org/x.png",
                 "descriptionurl":"https://commons.wikimedia.org/wiki/File:The_Strokes_logo.png",
                 "extmetadata":{"LicenseShortName":{"value":"Public domain"},"Artist":{"value":"<a href=\"u\">Some &amp; One</a>"}}}]},
            "-1":{"title":"File:Local only.jpg","missing":""}}}}""")
        val m = WikiPhotos.images(o)
        assertEquals(setOf("The Strokes logo.png"), m.keys)
        val i = m.getValue(WikiPhotos.norm("The_Strokes_logo.png"))
        assertEquals("Public domain", i.license)
        assertEquals("Some & One", i.author)
        // 2026-12-22: The Strokes のロゴは「Unknown author」が見えない span で2回入っていた
        assertEquals("Unknown author", WikiPhotos.plain("Unknown author<span style=\"display: none;\">Unknown author</span>"))
    }

    @Test
    fun urlsStayOnAllowedHosts() {
        listOf(WikiPhotos.searchUrl("Mr.Children", "ja"), WikiPhotos.entitiesUrl(listOf("Q1", "Q2")),
            WikiPhotos.pageImageUrl(WikiPhotos.JA_WIKI, "レディオヘッド"), WikiPhotos.imageInfoUrl(listOf("A b.jpg")))
            .forEach { assertTrue(it, it.startsWith("https://")) }
        assertTrue(WikiPhotos.searchUrl("yung kai", "en").contains("search=yung%20kai"))
        assertTrue(Net.redirectAllowed("upload.wikimedia.org"))
    }

    @Test
    fun creditsReplaceTheSameFolderAndKeepOthers() {
        val first = ArtistPhotoFetch.credits(null, "R:Music/A", "A\tR:Music/A\ta.jpg\tCC\tx\tp")
        val second = ArtistPhotoFetch.credits(first, "R:Music/B", "B\tR:Music/B\tb.jpg\tCC\ty\tp")
        val third = ArtistPhotoFetch.credits(second, "R:Music/A", "A\tR:Music/A\ta2.jpg\tCC\tz\tp")
        val lines = third.trim().lines()
        assertEquals(3, lines.size)
        assertTrue(lines[0].startsWith("artist\t"))
        assertTrue(lines.any { "b.jpg" in it } && lines.any { "a2.jpg" in it } && lines.none { "\ta.jpg" in it })
    }
}
