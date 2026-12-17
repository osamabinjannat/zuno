package com.zuno.app

import com.zuno.app.data.Platform
import com.zuno.app.data.Updater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {

    @Test fun versionComparison() {
        assertTrue(Updater.isNewer("1.0.2", "1.0.1"))
        assertTrue(Updater.isNewer("1.1", "1.0.9"))
        assertTrue(Updater.isNewer("2.0.0", "1.9.9"))
        assertFalse(Updater.isNewer("1.0.1", "1.0.1"))
        assertFalse(Updater.isNewer("1.0.0", "1.0.1"))
        assertFalse(Updater.isNewer("1.0", "1.0.0"))
        assertTrue(Updater.isNewer("1.0.10", "1.0.9"))
    }

    @Test fun findsLinksInSharedText() {
        assertEquals("https://www.instagram.com/reel/ABC123xyz/", Platform.extractUrl("Look at this https://www.instagram.com/reel/ABC123xyz/ !"))
        assertEquals(
            listOf("https://x.com/a/status/1", "https://vm.tiktok.com/ZM123/"),
            Platform.extractUrls("one https://x.com/a/status/1, two https://vm.tiktok.com/ZM123/ and again https://x.com/a/status/1"),
        )
    }

    @Test fun acceptsLinksWithoutScheme() {
        assertEquals("https://instagram.com/p/ABCDE12/", Platform.extractUrl("instagram.com/p/ABCDE12/"))
        assertEquals("https://x.com/user/status/123", Platform.extractUrl("see x.com/user/status/123."))
        assertEquals(null, Platform.extractUrl("just some words"))
    }

    @Test fun detectsPlatforms() {
        assertEquals(Platform.INSTAGRAM, Platform.detect("https://www.instagram.com/p/ABCDE12/"))
        assertEquals(Platform.TIKTOK, Platform.detect("https://vm.tiktok.com/ZM123/"))
        assertEquals(Platform.X, Platform.detect("https://twitter.com/a/status/1"))
        assertEquals(Platform.X, Platform.detect("https://x.com/a/status/1?s=20&t={abc}"))
        assertEquals(Platform.WHATSAPP, Platform.detect("https://wa.me/123"))
        assertEquals(Platform.DIRECT, Platform.detect("https://cdn.example.com/file.mp4"))
        assertEquals(Platform.UNKNOWN, Platform.detect("https://example.com/page"))
        assertEquals(Platform.UNKNOWN, Platform.detect("not a url"))
    }

    @Test fun detectsNewPlatforms() {
        assertEquals(Platform.YOUTUBE, Platform.detect("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals(Platform.YOUTUBE, Platform.detect("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals(Platform.YOUTUBE, Platform.detect("https://m.youtube.com/shorts/abcdefghijk"))
        assertEquals(Platform.YOUTUBE, Platform.detect("https://music.youtube.com/watch?v=abc"))
        assertEquals(Platform.PINTEREST, Platform.detect("https://www.pinterest.com/pin/1089308228660537936/"))
        assertEquals(Platform.PINTEREST, Platform.detect("https://pin.it/abc123"))
        assertEquals(Platform.PINTEREST, Platform.detect("https://uk.pinterest.com/pin/123456789/"))
        assertEquals(Platform.PINTEREST, Platform.detect("https://www.pinterest.co.uk/pin/123456789/"))
        assertEquals(Platform.BLUESKY, Platform.detect("https://bsky.app/profile/bsky.app/post/3n4dlnvtgi22g"))
        assertEquals(Platform.REDDIT, Platform.detect("https://www.reddit.com/r/videos/comments/abc/x/"))
        assertEquals(Platform.REDDIT, Platform.detect("https://redd.it/abc"))
        assertEquals(Platform.FACEBOOK, Platform.detect("https://www.facebook.com/facebook/videos/10153231379946729/"))
        assertEquals(Platform.FACEBOOK, Platform.detect("https://fb.watch/abc123/"))
        assertEquals(Platform.FACEBOOK, Platform.detect("https://m.facebook.com/reel/123456789"))
        assertEquals(Platform.SNAPCHAT, Platform.detect("https://www.snapchat.com/spotlight/W7_EDlXWTBiXAEEni"))
        assertEquals(Platform.UNKNOWN, Platform.detect("https://notyoutube.com/watch"))
    }

    @Test fun findsNewPlatformLinksWithoutScheme() {
        assertEquals(listOf("https://youtu.be/dQw4w9WgXcQ", "https://bsky.app/profile/a.b/post/xyz"),
            Platform.extractUrls("watch youtu.be/dQw4w9WgXcQ and bsky.app/profile/a.b/post/xyz"))
    }

    @Test fun sameSourceLinksMatch() {
        fun same(a: String, b: String) = assertEquals(Platform.sourceKey(a), Platform.sourceKey(b))
        fun differ(a: String, b: String) = assertFalse(Platform.sourceKey(a) == Platform.sourceKey(b))
        same("https://www.instagram.com/reel/DhAICWsIfma/?knvt=ZG9t", "https://instagram.com/p/DhAICWsIfma")
        same("https://www.instagram.com/someone/reel/DhAICWsIfma/", "instagram.com/reels/DhAICWsIfma/?igsh=x")
        same("https://twitter.com/user/status/123?s=20", "https://x.com/other/status/123")
        same("https://m.facebook.com/watch/?v=42&ref=share", "https://www.facebook.com/watch?v=42")
        differ("https://www.instagram.com/p/AAAAAAAAAAA/", "https://www.instagram.com/p/BBBBBBBBBBB/")
        differ("https://www.facebook.com/watch/?v=1", "https://www.facebook.com/watch/?v=2")
    }
}
