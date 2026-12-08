package com.holoar.spatial.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlOmniboxParserTest {

    @Test
    fun `preserves explicit https and http urls`() {
        assertEquals("https://example.com/path", UrlOmniboxParser.normalizeInput("https://example.com/path"))
        assertEquals("http://localhost:8080/app", UrlOmniboxParser.normalizeInput("http://localhost:8080/app"))
    }

    @Test
    fun `upgrades bare domains to https`() {
        assertEquals("https://en.wikipedia.org/wiki/AR", UrlOmniboxParser.normalizeInput("en.wikipedia.org/wiki/AR"))
        assertEquals("https://google.com", UrlOmniboxParser.normalizeInput("  google.com  "))
    }

    @Test
    fun `uses http for localhost and ipv4 addresses`() {
        assertEquals("http://localhost:3000", UrlOmniboxParser.normalizeInput("localhost:3000"))
        assertEquals("http://192.168.1.42:8080", UrlOmniboxParser.normalizeInput("192.168.1.42:8080"))
    }

    @Test
    fun `routes search queries and unsafe schemes to google search`() {
        assertEquals(
            "https://www.google.com/search?q=arcore+depth+api",
            UrlOmniboxParser.normalizeInput("arcore depth api")
        )
        assertTrue(
            UrlOmniboxParser.normalizeInput("javascript://alert(1)")
                .startsWith("https://www.google.com/search?q=")
        )
    }

    @Test
    fun `https check and host extraction work accurately`() {
        assertTrue(UrlOmniboxParser.isSecureHttps("HTTPS://holoar.dev/docs"))
        assertFalse(UrlOmniboxParser.isSecureHttps("http://localhost:8080"))
        assertEquals("immersive-web.github.io", UrlOmniboxParser.extractDisplayHost("https://immersive-web.github.io/webxr-samples/"))
    }
}
