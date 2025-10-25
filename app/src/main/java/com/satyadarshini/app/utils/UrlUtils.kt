package com.satyadarshini.app.utils

import java.net.URL
import java.util.regex.Pattern

object UrlUtils {
    
    private val URL_PATTERNS = listOf(
        // Full URLs with protocol
        Pattern.compile("https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+", Pattern.CASE_INSENSITIVE),
        // URLs starting with www
        Pattern.compile("www\\.[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+", Pattern.CASE_INSENSITIVE),
        // Domain names with TLD
        Pattern.compile("[\\w\\-._~]+\\.[a-zA-Z]{2,}[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]*", Pattern.CASE_INSENSITIVE)
    )
    
    /**
     * Extract the first URL found in the given text
     */
    fun extractUrl(text: String): String? {
        for (pattern in URL_PATTERNS) {
            val matcher = pattern.matcher(text)
            if (matcher.find()) {
                var url = matcher.group()
                // Add protocol if missing
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    url = "https://$url"
                }
                return url
            }
        }
        return null
    }
    
    /**
     * Extract all URLs found in the given text
     */
    fun extractAllUrls(text: String): List<String> {
        val urls = mutableListOf<String>()
        for (pattern in URL_PATTERNS) {
            val matcher = pattern.matcher(text)
            while (matcher.find()) {
                var url = matcher.group()
                // Add protocol if missing
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    url = "https://$url"
                }
                urls.add(url)
            }
        }
        return urls.distinct()
    }
    
    /**
     * Validate if a string is a valid URL
     */
    fun isValidUrl(urlString: String): Boolean {
        return try {
            val url = URL(urlString)
            url.protocol in listOf("http", "https") && url.host.isNotEmpty()
        } catch (e: Exception) {
            false
        }
    }
    
    /**
     * Clean and normalize a URL
     */
    fun cleanUrl(url: String): String {
        var cleaned = url.trim()
        if (!cleaned.startsWith("http://") && !cleaned.startsWith("https://")) {
            cleaned = "https://$cleaned"
        }
        return cleaned
    }
    
    /**
     * Get domain from URL
     */
    fun getDomain(urlString: String): String? {
        return try {
            val url = URL(urlString)
            url.host
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * Check if URL uses HTTPS
     */
    fun isHttps(urlString: String): Boolean {
        return try {
            val url = URL(urlString)
            url.protocol == "https"
        } catch (e: Exception) {
            false
        }
    }
}