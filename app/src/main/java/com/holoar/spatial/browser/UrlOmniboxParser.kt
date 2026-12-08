package com.holoar.spatial.browser

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Pure Kotlin URL / Search Omnibox parser & normalizer.
 */
object UrlOmniboxParser {

    private val SCHEME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*")
    private val IPV4_PORT_REGEX = Regex("^\\d{1,3}(\\.\\d{1,3}){3}(:\\d{1,5})?(/.*)?$")
    private val DOMAIN_REGEX = Regex("^[a-zA-Z0-9-]+(\\.[a-zA-Z0-9-]+)+(:\\d{1,5})?(/.*)?$")
    private val LOCALHOST_REGEX = Regex("^localhost(:\\d{1,5})?(/.*)?$", RegexOption.IGNORE_CASE)

    fun normalizeInput(rawInput: String, searchEngineBase: String = "https://www.google.com/search?q="): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return "https://www.google.com"

        if (trimmed.equals("about:blank", ignoreCase = true)) {
            return "about:blank"
        }

        if (SCHEME_REGEX.matches(trimmed)) {
            val lower = trimmed.lowercase()
            return if (lower.startsWith("http://") || lower.startsWith("https://")) {
                trimmed
            } else {
                // Reject non-web schemes by routing safely to web search
                buildSearchUrl(trimmed, searchEngineBase)
            }
        }

        val noSpaces = !trimmed.contains(' ')
        if (noSpaces && (LOCALHOST_REGEX.matches(trimmed) || IPV4_PORT_REGEX.matches(trimmed))) {
            return "http://$trimmed"
        }

        if (noSpaces && DOMAIN_REGEX.matches(trimmed)) {
            return "https://$trimmed"
        }

        return buildSearchUrl(trimmed, searchEngineBase)
    }

    fun isSecureHttps(url: String): Boolean = url.trim().lowercase().startsWith("https://")

    fun extractDisplayHost(url: String): String {
        val cleaned = url.trim()
            .removePrefix("https://")
            .removePrefix("http://")
        return cleaned.substringBefore('/').ifEmpty { url }
    }

    private fun buildSearchUrl(query: String, base: String): String {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        return "$base$encoded"
    }
}
