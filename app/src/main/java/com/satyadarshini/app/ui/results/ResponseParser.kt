package com.satyadarshini.app.ui.results

import com.satyadarshini.app.ocr.VerificationType
import java.util.regex.Pattern

/**
 * Utility class to parse AI verification responses into structured data
 */
object ResponseParser {
    
    /**
     * Parse the AI response into structured components for the modern UI
     */
    fun parseVerificationResponse(
        aiResponse: String,
        extractedText: String,
        verificationType: VerificationType,
        cacheSource: String? = null,
        cacheHits: Int? = null
    ): ModernResultsDialog.VerificationResult {
        
        // URL verification uses Google Safe Browsing API - different handling
        if (verificationType == VerificationType.URL) {
            return parseUrlVerificationResponse(aiResponse, extractedText)
        }
        
        // For other types (News, Ads, Company) - use Perplexity AI parsing
        val verdict = extractVerdict(aiResponse, verificationType)
        val becauseText = extractBecauseSection(aiResponse)
        val sources = extractSources(aiResponse)
        val heading = extractHeading(aiResponse, verificationType)
        
        return ModernResultsDialog.VerificationResult(
            extractedText = extractedText,
            verdict = verdict,
            becauseText = becauseText,
            sources = sources,
            verificationType = verificationType,
            cacheSource = cacheSource,
            cacheHits = cacheHits,
            heading = heading
        )
    }
    
    /**
     * Extract just the heading value for display in dialog header
     * DISABLED: Returns empty string to disable heading verdict parsing
     */
    fun extractHeading(response: String, verificationType: VerificationType): String {
        // Heading parsing disabled - return empty string
        return ""
    }
    
    /**
     * Parse URL verification response from HTTPStatus.io API
     */
    private fun parseUrlVerificationResponse(
        apiResponse: String,
        extractedText: String
    ): ModernResultsDialog.VerificationResult {
        
        // Use the common extractHeading method to get the proper heading
        val heading = extractHeading(apiResponse, VerificationType.URL)
        
        // Extract clean content (no labels, just the message and recommendation)
        val lines = apiResponse.lines()
        val verdictContent = buildString {
            lines.forEach { line ->
                val trimmedLine = line.trim()
                // Skip the STATUS line completely - more comprehensive filtering
                if (trimmedLine.isNotEmpty() && 
                    !trimmedLine.startsWith("STATUS:", ignoreCase = true) &&
                    !trimmedLine.contains("STATUS:", ignoreCase = true)) {
                    appendLine(trimmedLine)
                }
            }
        }.trim()
        
        // For URL verification, show HTTPStatus.io analysis info
        val becauseText = "This URL was analyzed using HTTPStatus.io API to check accessibility, SSL certificates, response times, and redirect chains. Pattern analysis was also performed to detect suspicious URL characteristics."
        
        // Extract sources for URL verification (HTTPStatus.io API)
        val sources = extractHttpStatusSources(apiResponse)
        
        return ModernResultsDialog.VerificationResult(
            extractedText = extractedText,
            verdict = verdictContent, // HTTPStatus.io response details
            becauseText = becauseText, // Analysis explanation
            sources = sources, // HTTPStatus.io API
            verificationType = VerificationType.URL,
            heading = heading
        )
    }
    

    
    /**
     * Extract sources specifically for HTTPStatus.io URL verification
     */
    private fun extractHttpStatusSources(response: String): List<ModernResultsDialog.Source> {
        val sources = mutableListOf<ModernResultsDialog.Source>()
        
        // Add HTTPStatus.io as primary source
        sources.add(ModernResultsDialog.Source(
            name = "HTTPStatus.io API",
            url = "https://httpstatus.io"
        ))
        
        // Add pattern analysis as secondary source
        sources.add(ModernResultsDialog.Source(
            name = "Pattern Analysis",
            url = ""
        ))
        
        // Check if there's redirect chain information
        val redirectChainLine = response.lines().find { it.startsWith("REDIRECT_CHAIN:", ignoreCase = true) }
        if (redirectChainLine != null) {
            sources.add(ModernResultsDialog.Source(
                name = "Redirect Chain Analysis",
                url = ""
            ))
        }
        
        return sources
    }
    
    /**
     * Extract sources specifically for legacy URL verification (kept for compatibility)
     */
    private fun extractUrlSources(response: String): List<ModernResultsDialog.Source> {
        val sources = mutableListOf<ModernResultsDialog.Source>()
        
        // Check for Check ID (new format)
        val checkIdPattern = Pattern.compile("Check ID:\\s*(\\d+)", Pattern.CASE_INSENSITIVE)
        val idMatcher = checkIdPattern.matcher(response)
        
        if (idMatcher.find()) {
            val checkId = idMatcher.group(1)?.trim() ?: ""
            if (checkId.isNotEmpty()) {
                sources.add(ModernResultsDialog.Source(
                    name = "Verification ID: $checkId",
                    url = ""
                ))
            }
        }
        
        // Check for old format Check ID
        val oldCheckIdPattern = Pattern.compile("\\*\\*Check ID:\\*\\*\\s*(\\d+)", Pattern.CASE_INSENSITIVE)
        val oldIdMatcher = oldCheckIdPattern.matcher(response)
        
        if (oldIdMatcher.find() && sources.isEmpty()) {
            val checkId = oldIdMatcher.group(1)?.trim() ?: ""
            if (checkId.isNotEmpty()) {
                sources.add(ModernResultsDialog.Source(
                    name = "Verification ID: $checkId",
                    url = ""
                ))
            }
        }
        
        // Add Google Safe Browsing as source
        sources.add(ModernResultsDialog.Source(
            name = "Google Safe Browsing API",
            url = ""
        ))
        
        return sources
    }
    
    private fun extractVerdict(response: String, verificationType: VerificationType): String {
        // DISABLED: Heading verdict parsing disabled, return plain AI response
        // Extract content before "Sources:" section to show as plain response
        val sourcesPattern = Pattern.compile("Sources:\\s*([\\s\\S]*?)$", Pattern.CASE_INSENSITIVE)
        val matcher = sourcesPattern.matcher(response)
        
        if (matcher.find()) {
            // Return everything before the Sources section
            val beforeSources = response.substring(0, matcher.start()).trim()
            return if (beforeSources.isNotEmpty()) beforeSources else response.trim()
        }
        
        // If no Sources section found, return the entire response
        return response.trim()
    }
    
    /**
     * Normalize verdict text to standardized UI labels based on verification type
     * Maps your AI's specific output format to clean UI labels
     */
    private fun normalizeVerdict(rawVerdict: String, verificationType: VerificationType): String {
        val verdict = rawVerdict.lowercase().trim()
        
        // Remove common prefixes and icons
        val cleanVerdict = verdict
            .replace(Regex("^[✅🚫⚠️❓]\\s*"), "")
            .replace(Regex("^(verdict:|status:|heading:)\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
        
        return when (verificationType) {
            VerificationType.URL -> {
                when {
                    cleanVerdict.contains("safe") || cleanVerdict.contains("secure") || cleanVerdict.contains("legitimate") -> "Safe"
                    cleanVerdict.contains("malicious") || cleanVerdict.contains("dangerous") || cleanVerdict.contains("harmful") -> "Malicious"
                    cleanVerdict.contains("phishing") || cleanVerdict.contains("phish") -> "Phishing"
                    cleanVerdict.contains("suspicious") || cleanVerdict.contains("caution") || cleanVerdict.contains("risky") -> "Suspicious"
                    else -> "Safe" // Default for URL
                }
            }
            
            VerificationType.NEWS -> {
                when {
                    // Your AI's exact format: True / Fake Claim / Misleading / Partially True
                    cleanVerdict == "true" -> "True"
                    cleanVerdict == "fake claim" -> "Fake Claim"
                    cleanVerdict == "misleading" -> "Misleading"
                    cleanVerdict == "partially true" -> "Partially True"
                    // Fallback patterns for variations
                    cleanVerdict.contains("true") || cleanVerdict.contains("accurate") || cleanVerdict.contains("verified") || cleanVerdict.contains("real") -> "True"
                    cleanVerdict.contains("fake") || cleanVerdict.contains("false") || cleanVerdict.contains("fabricated") -> "Fake Claim"
                    cleanVerdict.contains("misleading") || cleanVerdict.contains("deceptive") -> "Misleading"
                    cleanVerdict.contains("partial") || cleanVerdict.contains("mixed") -> "Partially True"
                    else -> "True" // Default for news
                }
            }
            
            VerificationType.ADVERTISEMENT -> {
                when {
                    // Your AI's exact format: Authentic / Fake / Misleading / Partially True
                    cleanVerdict == "authentic" -> "Authentic"
                    cleanVerdict == "fake" -> "Fake"
                    cleanVerdict == "misleading" -> "Misleading"
                    cleanVerdict == "partially true" -> "Partially True"
                    // Fallback patterns for variations
                    cleanVerdict.contains("authentic") || cleanVerdict.contains("trustworthy") || cleanVerdict.contains("legitimate") || cleanVerdict.contains("true") -> "Authentic"
                    cleanVerdict.contains("fake") || cleanVerdict.contains("false") || cleanVerdict.contains("fabricated") -> "Fake"
                    cleanVerdict.contains("misleading") || cleanVerdict.contains("deceptive") -> "Misleading"
                    cleanVerdict.contains("partial") || cleanVerdict.contains("mixed") -> "Partially True"
                    else -> "Authentic" // Default for ads
                }
            }
            
            VerificationType.COMPANY -> {
                when {
                    // Your AI's exact format: Verified / Fraudulent / Suspicious / Unverified
                    cleanVerdict == "verified" -> "Verified"
                    cleanVerdict == "fraudulent" -> "Fraudulent"
                    cleanVerdict == "suspicious" -> "Suspicious"
                    cleanVerdict == "unverified" -> "Unverified"
                    // Fallback patterns for variations
                    cleanVerdict.contains("verified") || cleanVerdict.contains("registered") || cleanVerdict.contains("legitimate") || cleanVerdict.contains("authentic") -> "Verified"
                    cleanVerdict.contains("fraudulent") || cleanVerdict.contains("scam") || cleanVerdict.contains("fake") -> "Fraudulent"
                    cleanVerdict.contains("suspicious") || cleanVerdict.contains("questionable") || cleanVerdict.contains("risky") -> "Suspicious"
                    cleanVerdict.contains("unverified") || cleanVerdict.contains("unknown") || cleanVerdict.contains("not registered") -> "Unverified"
                    else -> "Unverified" // Default for company
                }
            }
        }
    }
    
    private fun extractBecauseSection(response: String): String {
        // DISABLED: Because section parsing disabled, return empty string
        return ""
    }
    
    private fun extractSources(response: String): List<ModernResultsDialog.Source> {
        val sources = mutableListOf<ModernResultsDialog.Source>()
        
        // Look for "Sources:" section
        val sourcesPattern = Pattern.compile("Sources:\\s*([\\s\\S]*?)$", Pattern.CASE_INSENSITIVE)
        val matcher = sourcesPattern.matcher(response)
        
        if (matcher.find()) {
            val sourcesText = matcher.group(1) ?: ""
            
            // Try multiple source formats
            
            // Format 1: "1. Name – URL" or "1. Name - URL"
            val sourcePattern1 = Pattern.compile("(\\d+)\\.[\\s]*([^–\\n-]+)\\s*[–-]\\s*([^\\n]+)", Pattern.CASE_INSENSITIVE)
            val sourceMatcher1 = sourcePattern1.matcher(sourcesText)
            
            while (sourceMatcher1.find()) {
                val name = sourceMatcher1.group(2)?.trim() ?: ""
                val url = sourceMatcher1.group(3)?.trim() ?: ""
                
                if (name.isNotEmpty() && url.isNotEmpty()) {
                    val cleanUrl = url.replace("[", "").replace("]", "").trim()
                    sources.add(ModernResultsDialog.Source(
                        name = name,
                        url = if (cleanUrl.startsWith("http")) cleanUrl else "https://$cleanUrl"
                    ))
                }
            }
            
            // Format 2: "1. Name: URL" (if first format didn't work)
            if (sources.isEmpty()) {
                val sourcePattern2 = Pattern.compile("(\\d+)\\.[\\s]*([^:\\n]+):\\s*([^\\n]+)", Pattern.CASE_INSENSITIVE)
                val sourceMatcher2 = sourcePattern2.matcher(sourcesText)
                
                while (sourceMatcher2.find()) {
                    val name = sourceMatcher2.group(2)?.trim() ?: ""
                    val url = sourceMatcher2.group(3)?.trim() ?: ""
                    
                    if (name.isNotEmpty() && url.isNotEmpty()) {
                        val cleanUrl = url.replace("[", "").replace("]", "").trim()
                        sources.add(ModernResultsDialog.Source(
                            name = name,
                            url = if (cleanUrl.startsWith("http")) cleanUrl else "https://$cleanUrl"
                        ))
                    }
                }
            }
            
            // Format 3: Simple numbered list "1. Source Name" (no URL)
            if (sources.isEmpty()) {
                val sourcePattern3 = Pattern.compile("(\\d+)\\.[\\s]*([^\\n]+)", Pattern.CASE_INSENSITIVE)
                val sourceMatcher3 = sourcePattern3.matcher(sourcesText)
                
                while (sourceMatcher3.find()) {
                    val name = sourceMatcher3.group(2)?.trim() ?: ""
                    
                    if (name.isNotEmpty()) {
                        sources.add(ModernResultsDialog.Source(
                            name = name,
                            url = "" // No URL available
                        ))
                    }
                }
            }
        }
        
        // For URL verification, there might not be traditional sources
        // Instead, look for recommendation or additional info that could be treated as sources
        if (sources.isEmpty()) {
            // Check if there's a recommendation that could be shown as additional info
            val recommendationPattern = Pattern.compile("\\*\\*Recommendation:\\*\\*\\s*([^\\n]+)", Pattern.CASE_INSENSITIVE)
            val recMatcher = recommendationPattern.matcher(response)
            
            if (recMatcher.find()) {
                val recommendation = recMatcher.group(1)?.trim() ?: ""
                if (recommendation.isNotEmpty()) {
                    sources.add(ModernResultsDialog.Source(
                        name = "Security Recommendation",
                        url = "" // No URL for recommendations
                    ))
                }
            }
            
            // Check for Check ID
            val checkIdPattern = Pattern.compile("\\*\\*Check ID:\\*\\*\\s*(\\d+)", Pattern.CASE_INSENSITIVE)
            val idMatcher = checkIdPattern.matcher(response)
            
            if (idMatcher.find()) {
                val checkId = idMatcher.group(1)?.trim() ?: ""
                if (checkId.isNotEmpty()) {
                    sources.add(ModernResultsDialog.Source(
                        name = "Verification ID: $checkId",
                        url = "" // No URL for check IDs
                    ))
                }
            }
        }
        
        return sources
    }
    
    /**
     * Create a fallback result for error cases
     */
    fun createErrorResult(
        extractedText: String,
        errorMessage: String,
        verificationType: VerificationType
    ): ModernResultsDialog.VerificationResult {
        return ModernResultsDialog.VerificationResult(
            extractedText = extractedText,
            verdict = "Verification Error",
            becauseText = errorMessage,
            sources = emptyList(),
            verificationType = verificationType
        )
    }
    
    /**
     * Create a fallback result when API is unavailable
     */
    fun createFallbackResult(
        extractedText: String,
        verificationType: VerificationType
    ): ModernResultsDialog.VerificationResult {
        return ModernResultsDialog.VerificationResult(
            extractedText = extractedText,
            verdict = "Unable to Verify",
            becauseText = "Verification service is currently unavailable. Please try again later.",
            sources = emptyList(),
            verificationType = verificationType
        )
    }
}
