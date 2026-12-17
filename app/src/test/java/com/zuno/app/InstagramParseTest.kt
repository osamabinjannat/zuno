package com.zuno.app

import com.zuno.app.data.InstagramExtractor
import com.zuno.app.data.MediaType
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InstagramParseTest {

    private val url = "https://www.instagram.com/p/ABCDEFGHIJK/"

    @Test fun shortcodeDecodesToMediaId() {
        assertEquals("1", InstagramExtractor.shortcodeToPk("B"))
        assertEquals("64", InstagramExtractor.shortcodeToPk("BA"))
        assertEquals("4095", InstagramExtractor.shortcodeToPk("__"))
        // Only the first 11 characters encode the id (private posts append more).
        assertEquals(InstagramExtractor.shortcodeToPk("ABCDEFGHIJK"), InstagramExtractor.shortcodeToPk("ABCDEFGHIJKxyz"))
    }

    @Test fun newFormatVideoPicksLargestAndOffersQualities() {
        val media = JSONObject(
            """{"code":"ABCDEFGHIJK","media_type":2,"product_type":"clips",
               "caption":{"text":"Sunset reel\nsecond line"},"user":{"username":"someone"},
               "image_versions2":{"candidates":[{"url":"https://cdn/i_small.jpg","width":320,"height":568},
                                                 {"url":"https://cdn/i_big.jpg","width":1080,"height":1920}]},
               "video_versions":[{"url":"https://cdn/v480.mp4","width":480,"height":852},
                                 {"url":"https://cdn/v720.mp4","width":720,"height":1280}]}"""
        )
        val p = InstagramExtractor.parse(url, media)
        val info = assertNotNullAndGet(p.info)
        assertEquals(1, info.items.size)
        assertEquals(MediaType.VIDEO, info.items[0].type)
        assertEquals("https://cdn/v720.mp4", info.items[0].url)
        assertEquals("https://cdn/i_big.jpg", info.items[0].thumb)
        assertEquals(listOf(720, 480), info.items[0].variants.map { it.height })
        assertEquals("Sunset reel", info.title)
        assertTrue(info.supportsQuality)
    }

    @Test fun videoWithoutFileIsNeverSavedAsPhoto() {
        // Old format: is_video with only a display image (what the embed sometimes gives).
        val old = JSONObject("""{"shortcode":"ABCDEFGHIJK","is_video":true,"display_url":"https://cdn/cover.jpg"}""")
        val p1 = InstagramExtractor.parse(url, old)
        assertNull(p1.info)
        assertTrue(p1.videoMissing)
        // New format: media_type 2 with no video_versions.
        val new = JSONObject("""{"code":"ABCDEFGHIJK","media_type":2,"image_versions2":{"candidates":[{"url":"https://cdn/c.jpg","width":1,"height":1}]}}""")
        assertTrue(InstagramExtractor.parse(url, new).videoMissing)
    }

    @Test fun carouselKeepsEveryItemInOrder() {
        val media = JSONObject(
            """{"code":"ABCDEFGHIJK","media_type":8,"carousel_media":[
                 {"media_type":1,"image_versions2":{"candidates":[{"url":"https://cdn/p1.jpg","width":1080,"height":1080}]}},
                 {"media_type":2,"video_versions":[{"url":"https://cdn/v.mp4","width":720,"height":720}],
                  "image_versions2":{"candidates":[{"url":"https://cdn/vc.jpg","width":720,"height":720}]}}]}"""
        )
        val info = assertNotNullAndGet(InstagramExtractor.parse(url, media).info)
        assertEquals(listOf(MediaType.IMAGE, MediaType.VIDEO), info.items.map { it.type })
        assertEquals("https://cdn/v.mp4", info.items[1].url)
    }

    @Test fun oldFormatVideoStillWorks() {
        val media = JSONObject(
            """{"shortcode":"ABCDEFGHIJK","is_video":true,"video_url":"https://cdn/old.mp4",
               "display_resources":[{"src":"https://cdn/s.jpg"},{"src":"https://cdn/l.jpg"}],
               "owner":{"username":"someone"}}"""
        )
        val info = assertNotNullAndGet(InstagramExtractor.parse(url, media).info)
        assertEquals("https://cdn/old.mp4", info.items[0].url)
        assertEquals("https://cdn/l.jpg", info.items[0].thumb)
        assertEquals("@someone", info.title)
    }

    @Test fun findsTheRightPostInsideWrappedJson() {
        val post = JSONObject("""{"code":"ABCDEFGHIJK","media_type":2,"video_versions":[{"url":"https://cdn/x.mp4","width":1,"height":1}]}""")
        val other = JSONObject("""{"code":"OTHERPOST00","media_type":1,"image_versions2":{"candidates":[]}}""")
        val data = JSONObject().put("xig_polaris_media", JSONObject().put("if_not_gated_logged_out", post))
        val bbox = JSONObject().put("__bbox", JSONObject().put("result", JSONObject().put("data", data)))
        val root = JSONObject()
            .put("related", other)
            .put("require", org.json.JSONArray().put(org.json.JSONArray().put("x").put(bbox)))
        val media = InstagramExtractor.findMedia(root, "ABCDEFGHIJK")
        assertEquals("ABCDEFGHIJK", media?.optString("code"))
        val page = """<html><script type="application/json" data-sjs>${root}</script></html>"""
        assertEquals("ABCDEFGHIJK", InstagramExtractor.findMediaInPage(page, "ABCDEFGHIJK")?.optString("code"))
    }

    @Test fun stripsTheJsonGuard() {
        assertEquals(1, InstagramExtractor.parseJsonResponse("for (;;);{\"a\":1}")?.optInt("a"))
    }


    @Test fun carouselOfPreviewsIsRejectedSoAnotherSourceIsTried() {
        // What the embed page now gives: carousel children with only 150px previews.
        val media = JSONObject(
            """{"shortcode":"ABCDEFGHIJK","edge_sidecar_to_children":{"edges":[
                 {"node":{"is_video":false,"dimensions":{"width":1080,"height":1350},
                  "display_url":"https://scontent.cdninstagram.com/v/t51/123_n.jpg?stp=dst-jpg_e35_s150x150_tt6&_nc_ht=x"}},
                 {"node":{"is_video":false,"display_resources":[{"src":"https://cdn/a.jpg","config_width":150,"config_height":150}]}}]}}"""
        )
        val p = InstagramExtractor.parse(url, media)
        assertNull(p.info)
        assertTrue(p.thumbnailsOnly)
    }

    @Test fun recognisesThumbnailAddresses() {
        assertTrue(InstagramExtractor.isThumbnailUrl("https://x/v/t51/1_n.jpg?stp=c0.135.1080.1080a_dst-jpg_e35_s150x150_tt6&_nc_ht=1"))
        assertTrue(InstagramExtractor.isThumbnailUrl("https://x/v/t51/s150x150/1_n.jpg"))
        assertFalse(InstagramExtractor.isThumbnailUrl("https://x/v/t51/1_n.jpg?stp=dst-jpg_e35_p1080x1080_tt6&_nc_ht=1"))
        assertFalse(InstagramExtractor.isThumbnailUrl("https://x/v/t51/1_n.jpg?stp=dst-jpg_e35_tt6"))
    }

    @Test fun fullSizePhotoIsAccepted() {
        val media = JSONObject("""{"code":"ABCDEFGHIJK","media_type":1,"image_versions2":{"candidates":[
            {"url":"https://cdn/full.jpg","width":1440,"height":1800},{"url":"https://cdn/small.jpg","width":320,"height":400}]}}""")
        val info = InstagramExtractor.parse(url, media).info
        assertEquals("https://cdn/full.jpg", info?.items?.single()?.url)
    }

    private fun <T> assertNotNullAndGet(v: T?): T { assertNotNull(v); return v!! }
}
