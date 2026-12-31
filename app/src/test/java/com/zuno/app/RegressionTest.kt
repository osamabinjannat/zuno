package com.zuno.app

import com.zuno.app.data.BlueskyExtractor
import com.zuno.app.data.ExtractException
import com.zuno.app.data.Extractor
import com.zuno.app.data.InstagramExtractor
import com.zuno.app.data.MemoryCookieJar
import com.zuno.app.data.Platform
import com.zuno.app.data.TikTokExtractor
import com.zuno.app.data.XExtractor
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.net.UnknownHostException

class RegressionTest {
    /** A client that behaves like a phone with no internet. */
    private val offline = OkHttpClient.Builder().dns(object : Dns {
        override fun lookup(hostname: String) = throw UnknownHostException(hostname)
    }).build()

    @Test fun offlineShortLinkIsANetworkError() {
        assertThrows(UnknownHostException::class.java) {
            TikTokExtractor(offline, MemoryCookieJar()).resolve("https://vm.tiktok.com/ZMabc123/")
        }
    }

    @Test fun offlineInstagramIsANetworkError() {
        assertThrows(UnknownHostException::class.java) {
            InstagramExtractor(offline, MemoryCookieJar()).resolve("https://www.instagram.com/p/ABCDEFGHIJK/")
        }
    }

    @Test fun blueskyGalleryKeepsEveryPhoto() {
        val view = JSONObject("""{"${'$'}type":"app.bsky.embed.gallery#view","items":[
            {"thumbnail":"https://c/t1","fullsize":"https://c/f1"},{"thumbnail":"https://c/t2","fullsize":"https://c/f2"}]}""")
        val items = BlueskyExtractor(offline).media(view, null, "did:plc:x")
        assertEquals(listOf("https://c/f1", "https://c/f2"), items.map { it.url })
        assertEquals("https://c/t1", items[0].thumb)
    }

    @Test fun xRefusalOpensTheEmbedPage() {
        val refusing = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(403).message("Forbidden")
                .body("{}".toResponseBody()).build()
        }.build()
        val e = assertThrows(ExtractException::class.java) { XExtractor(refusing).resolve("https://x.com/a/status/665052190608723968") }
        assertEquals("https://platform.twitter.com/embed/Tweet.html?id=665052190608723968&dnt=true", e.browserUrl)
    }

    @Test fun emojiEntitiesDecode() {
        val smile = String(Character.toChars(0x1F600))
        assertEquals("Hi $smile$smile & 'you'", Extractor.decodeEntities("Hi &#128512;&#x1f600; &amp; &#39;you&#39;"))
        assertEquals("&#99999999999;", Extractor.decodeEntities("&#99999999999;"))
    }

    @Test fun sameTikTokMatchesAcrossLinkStyles() {
        val key = Platform.sourceKey("https://www.tiktok.com/@someone/video/6718335390845095173?is_from_webapp=1")
        assertEquals(key, Platform.sourceKey("https://m.tiktok.com/v/6718335390845095173.html"))
        assertEquals(key, Platform.sourceKey("https://www.tiktok.com/@i/photo/6718335390845095173"))
        assertNotEquals(key, Platform.sourceKey("https://www.tiktok.com/@someone/video/6718335390845095174"))
    }
}
