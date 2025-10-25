package com.satyadarshini.app.config

/**
 * Configuration class for API settings
 */
object ApiConfig {
    
    // VirusTotal API Configuration (Primary)
    const val VIRUSTOTAL_BASE_URL = "https://www.virustotal.com/vtapi/v2/"
    const val VIRUSTOTAL_API_KEY = "e2b09afd04515830057af5b803c9a955bd2d5d5b348c25cdea3f6c2addd3eeb9"
    
    // Legacy APIs (kept for fallback)
    const val KASPERSKY_BASE_URL = "https://opentip.kaspersky.com/"
    const val KASPERSKY_API_KEY = "dEKt7nraRpC4yau2T43Bbw=="
    const val HTTPSTATUS_BASE_URL = "https://api.httpstatus.io/"
    const val HTTPSTATUS_API_KEY = "eyJ0eXAiOiJKV1QiLCJhbGciOiJIUzI1NiIsImtpZCI6IjEifQ.eyJpc3MiOiJuYWRsZXMiLCJpYXQiOiIxNzU5MzQ1NTM3IiwicHVycG9zZSI6ImFwaV9hdXRoZW50aWNhdGlvbiIsInN1YiI6Ijc4ZDg3MmFjMDlkNDQzNmNhZTcyY2QxMThiMzBlNjY5In0.iFhep4wXmkrcFEaM1_XduphyrkWS_0E19b9Lj1emJiA"
    
    // API Timeout Settings
    const val CONNECT_TIMEOUT_SECONDS = 15L
    const val READ_TIMEOUT_SECONDS = 30L
    const val WRITE_TIMEOUT_SECONDS = 15L
    
    // Rate Limiting
    const val API_CALL_DELAY_MS = 1000L // 1 second between calls to avoid rate limiting
    
    // Known Safe Domains
    val SAFE_DOMAINS = setOf(
        "google.com", "youtube.com", "facebook.com", "amazon.com", "wikipedia.org",
        "twitter.com", "instagram.com", "linkedin.com", "microsoft.com", "apple.com",
        "github.com", "stackoverflow.com", "netflix.com", "cnn.com", "bbc.com",
        "nytimes.com", "yahoo.com", "mozilla.org", "adobe.com", "nasa.gov",
        "reddit.com", "discord.com", "spotify.com", "dropbox.com", "zoom.us"
    )
    
    // Suspicious URL Patterns (regex strings)
    val SUSPICIOUS_PATTERNS = listOf(
        "bit\\.ly|goo\\.gl|t\\.co|tinyurl|is\\.gd", // URL shorteners
        "free.*download|free.*iphone|free.*money|win.*prize", // Suspicious marketing
        "bank.*verify|account.*verify|verify.*account", // Phishing patterns
        "password.*reset|login.*required|signin.*required", // Auth phishing
        "\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}", // Raw IP addresses
        "click.*here.*now|urgent.*action.*required", // Urgency tactics
        "congratulations.*winner|you.*have.*won" // Prize scams
    )
}