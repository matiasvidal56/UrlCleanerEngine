package com.mat.dev.urlcleaner.core

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UrlCleanerTest {

    @Before
    fun setup() {
        // Initialize the engine with the real assets from the project
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        UrlCleaner.init(appContext)
    }

    @Test
    fun testGlobalTrackerRemoval() {
        val rawUrl = "https://example.com/page?utm_source=google&fbclid=123&valid=true"
        val result = UrlCleaner.clean(rawUrl)

        // Should remove utm_source and fbclid, but keep 'valid'
        assertEquals("https://example.com/page?valid=true", result.url)
    }

    @Test
    fun testGlobalTrackerPrefixRemoval() {
        val rawUrl = "https://example.com/page?utm_id=123&utm_custom=value&valid=true"
        val result = UrlCleaner.clean(rawUrl)

        assertEquals("https://example.com/page?valid=true", result.url)
    }

    @Test
    fun testInstagramCleaningAndPackage() {
        val rawUrl = "https://www.instagram.com/reels/C12345/?igsh=abcde123&utm_source=share"
        val result = UrlCleaner.clean(rawUrl)

        // Verify URL is clean
        assertEquals("https://www.instagram.com/reels/C12345/", result.url)
        // Verify it identifies the Instagram package
        assertTrue(result.preferredPackages.contains("com.instagram.android"))
    }

    @Test
    fun testInstagramRotatingShareTokenAndAllowlist() {
        val rawUrl =
            "https://www.instagram.com/reel/C12345/?avpt=share-token&img_index=2&future_token=abc"
        val result = UrlCleaner.clean(rawUrl)

        // Known and unknown share tokens are removed on content paths.
        // img_index is functional because it selects a carousel item.
        assertEquals("https://www.instagram.com/reel/C12345/?img_index=2", result.url)
        assertTrue(result.preferredPackages.contains("com.instagram.android"))
    }

    @Test
    fun testInstagramProfileKeepsUnknownFunctionalParameter() {
        val rawUrl = "https://www.instagram.com/example/?igsi=share-token&hl=en"
        val result = UrlCleaner.clean(rawUrl)

        assertEquals("https://www.instagram.com/example/?hl=en", result.url)
    }

    @Test
    fun testThreadsCleaningAndPackage() {
        val rawUrl = "https://www.threads.com/@example/post/C12345?stkn=abc&xmt=def&future=ghi"
        val result = UrlCleaner.clean(rawUrl)

        assertEquals("https://www.threads.com/@example/post/C12345", result.url)
        assertTrue(result.preferredPackages.contains("com.instagram.barcelona"))
    }

    @Test
    fun testFacebookCleaningKeepsIdentityParameters() {
        val rawUrl =
            "https://www.facebook.com/permalink.php?story_fbid=123&id=456" +
                "&mibextid=abc&__cft__%5B0%5D=token&__tn__=-R&fb_source=share"
        val result = UrlCleaner.clean(rawUrl)

        assertEquals(
            "https://www.facebook.com/permalink.php?story_fbid=123&id=456",
            result.url
        )
        assertTrue(result.preferredPackages.contains("com.facebook.katana"))
    }

    @Test
    fun testMessengerPackage() {
        val rawUrl = "https://www.messenger.com/t/123?mibextid=abc"
        val result = UrlCleaner.clean(rawUrl)

        assertEquals("https://www.messenger.com/t/123", result.url)
        assertTrue(result.preferredPackages.contains("com.facebook.orca"))
    }

    @Test
    fun testLookalikeHostDoesNotMatchPlatform() {
        val rawUrl = "https://notinstagram.com/p/C12345/?igsh=abc"
        val result = UrlCleaner.clean(rawUrl)

        assertEquals(rawUrl, result.url)
        assertTrue(result.preferredPackages.isEmpty())
    }

    @Test
    fun testRepeatedParametersArePreserved() {
        val rawUrl = "https://example.com/page?tag=one&tag=two&utm_source=share"
        val result = UrlCleaner.clean(rawUrl)

        assertEquals("https://example.com/page?tag=one&tag=two", result.url)
    }

    @Test
    fun testYouTubeShortHost() {
        val rawUrl = "https://youtu.be/dQw4w9WgXcQ?si=unique_id&feature=shared"
        val result = UrlCleaner.clean(rawUrl)

        // Should clean the short URL
        assertEquals("https://youtu.be/dQw4w9WgXcQ", result.url)
        // Should identify YouTube package
        assertTrue(result.preferredPackages.contains("com.google.android.youtube"))
    }

    @Test
    fun testUnknownUrl() {
        val rawUrl = "https://mywebsite.com/data?id=99"
        val result = UrlCleaner.clean(rawUrl)

        // Should stay the same
        assertEquals(rawUrl, result.url)
        // Should have no preferred packages
        assertTrue(result.preferredPackages.isEmpty())
    }
}
