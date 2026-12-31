package com.zuno.app

import com.zuno.app.data.ExtractException
import com.zuno.app.data.MediaType
import com.zuno.app.data.MemoryCookieJar
import com.zuno.app.data.TikTokExtractor
import com.zuno.app.ui.screens.desktopSite
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TikTokParseTest {
    private val url = "https://www.tiktok.com/@someone/video/6718335390845095173"
    private fun parse(json: String) = TikTokExtractor.parse(url, JSONObject(json)) { mapOf("Referer" to "r") }
    private fun size(codec: String, w: Int, h: Int, rate: Int, name: String) =
        """{"CodecType":"$codec","Bitrate":$rate,"PlayAddr":{"Width":$w,"Height":$h,"UrlList":["https://www.tiktok.com/aweme/$name","https://v16.tiktok.com/$name"]}}"""

    @Test fun offersEachSizeOnceAndPrefersH264() {
        val info = parse(
            """{"statusCode":0,"itemInfo":{"itemStruct":{"desc":"A dog","video":{"playAddr":"https://v16.tiktok.com/play","cover":"https://c/c.jpg","bitrateInfo":[
               ${size("h265_hvc1", 576, 1024, 900, "h265small")},${size("h264", 576, 1024, 1300, "low")},
               ${size("h264", 576, 1024, 2200, "high")},${size("h265_hvc1", 720, 1280, 1100, "big")}]}}}}"""
        )
        val item = info.items.single()
        assertEquals("A dog", info.title)
        assertEquals(listOf("720p", "576p"), item.variants.map { it.label })
        assertEquals("https://v16.tiktok.com/big", item.url)
        assertEquals("https://v16.tiktok.com/high", item.variants[1].url)
        assertTrue(info.supportsQuality)
        assertEquals("r", item.headers["Referer"])
    }

    @Test fun fallsBackToPlayAddress() {
        val info = parse("""{"itemInfo":{"itemStruct":{"video":{"playAddr":"https://v16.tiktok.com/play"}}}}""")
        assertEquals("https://v16.tiktok.com/play", info.items.single().url)
        assertFalse(info.supportsQuality)
    }

    @Test fun readsSlideshowPhotos() {
        val info = parse("""{"itemInfo":{"itemStruct":{"desc":"Pics","imagePost":{"images":[
            {"imageURL":{"urlList":["https://p/1.webp?x","https://p/1.jpeg?x"]}},{"imageURL":{"urlList":["https://p/2.jpeg?x"]}}]}}}}""")
        assertEquals(listOf("https://p/1.jpeg?x", "https://p/2.jpeg?x"), info.items.map { it.url })
        assertTrue(info.items.all { it.type == MediaType.IMAGE })
    }

    @Test fun privatePostIsDefinitive() {
        assertTrue(assertThrows(ExtractException::class.java) { parse("""{"statusCode":10222}""") }.definitive)
        val hidden = assertThrows(ExtractException::class.java) { parse("""{"statusCode":10204,"statusMsg":"status_self_see"}""") }
        assertEquals("This TikTok is private.", hidden.message)
        val gone = assertThrows(ExtractException::class.java) { parse("""{"statusCode":10204,"statusMsg":"item doesn't exist"}""") }
        assertTrue(gone.message!!.contains("deleted"))
    }

    @Test fun browserCookiesReplaceOldOnesAndStayOnTikTok() {
        val jar = MemoryCookieJar()
        jar.importHeader("tiktok.com", "tt_chain_token=old")
        jar.importHeader("tiktok.com", "tt_chain_token=a==; ttwid=2")
        val sent = jar.headerFor("https://v16-webapp-prime.tiktok.com/video".toHttpUrl())!!.split("; ").toSet()
        assertEquals(setOf("tt_chain_token=a==", "ttwid=2"), sent)
        assertNull(jar.headerFor("https://example.com/".toHttpUrl()))
    }

    @Test fun desktopSiteUserAgent() {
        assertEquals(
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
            desktopSite("Mozilla/5.0 (Linux; Android 14; Pixel 8; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.0.0 Mobile Safari/537.36"),
        )
    }
}
