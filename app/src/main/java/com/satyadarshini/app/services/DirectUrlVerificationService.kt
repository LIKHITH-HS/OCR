package com.satyadarshini.app.services

import android.content.Context
import android.util.Log
import android.widget.Toast
import com.satyadarshini.app.config.ApiConfig
import com.satyadarshini.app.ocr.VerificationType
import com.satyadarshini.app.utils.UrlUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL
import java.util.regex.Pattern
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class DirectUrlVerificationService(
    private val context: Context,
    private val showProgressDialog: (VerificationType, String) -> Unit,
    private val hideProgressDialog: () -> Unit
) {
    companion object {
        private const val TAG = "DirectUrlVerification"
        
        // Compile patterns once for better performance
        private val SUSPICIOUS_PATTERNS = ApiConfig.SUSPICIOUS_PATTERNS.map { 
            Pattern.compile(it, Pattern.CASE_INSENSITIVE) 
        }
    }
    
    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(ApiConfig.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(ApiConfig.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(ApiConfig.WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()
    
    fun verifyUrl(url: String) {
        showProgressDialog(VerificationType.URL, "🔍 Checking URL status...")
        
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val cleanUrl = UrlUtils.cleanUrl(url)
                Log.d(TAG, "Verifying URL: $cleanUrl")
                
                // First do basic pattern analysis
                val patternAnalysis = analyzeUrlPatterns(cleanUrl)
                
                // Then check URL status with VirusTotal API
                Log.d(TAG, "Making API call to VirusTotal for: $cleanUrl")
                val apiResponse = checkUrlWithVirusTotalApi(cleanUrl)
                Log.d(TAG, "VirusTotal API response received")
                
                withContext(Dispatchers.Main) {
                    if (apiResponse != null) {
                        val result = createVerificationResultFromVirusTotal(cleanUrl, apiResponse, patternAnalysis)
                        showResult(result, cleanUrl)
                    } else {
                        Log.w(TAG, "VirusTotal API call failed, using fallback analysis")
                        showFallbackResult(cleanUrl, patternAnalysis)
                    }
                    hideProgressDialog()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error checking URL: ${e.message}")
                withContext(Dispatchers.Main) {
                    val cleanUrl = UrlUtils.cleanUrl(url)
                    val patternAnalysis = analyzeUrlPatterns(cleanUrl)
                    showFallbackResult(cleanUrl, patternAnalysis)
                    hideProgressDialog()
                }
            }
        }
    }
    
    private suspend fun checkUrlWithVirusTotalApi(url: String): VirusTotalApiResponse? {
        return try {
            Log.d(TAG, "Checking URL with VirusTotal API: $url")
            
            // VirusTotal uses GET request with URL parameters
            val encodedUrl = java.net.URLEncoder.encode(url, "UTF-8")
            val apiUrl = "https://www.virustotal.com/vtapi/v2/url/report?apikey=${ApiConfig.VIRUSTOTAL_API_KEY}&resource=$encodedUrl"
            
            val request = Request.Builder()
                .url(apiUrl)
                .get()
                .build()
            
            val response = okHttpClient.newCall(request).execute()
            
            if (response.isSuccessful) {
                val responseBody = response.body?.string()
                if (responseBody != null) {
                    Log.d(TAG, "VirusTotal API response received")
                    parseVirusTotalResponse(responseBody)
                } else {
                    Log.w(TAG, "Empty response body from VirusTotal API")
                    null
                }
            } else {
                val errorMessage = when (response.code) {
                    400 -> "VirusTotal API bad request - invalid URL format"
                    401 -> "VirusTotal API authentication failed - invalid API key"
                    403 -> "VirusTotal API access forbidden - check API key permissions"
                    429 -> "VirusTotal API rate limit exceeded - please try again later"
                    500 -> "VirusTotal API server error - service temporarily unavailable"
                    else -> "VirusTotal API request failed: ${response.code} - ${response.message}"
                }
                Log.w(TAG, errorMessage)
                
                try {
                    val errorBody = response.body?.string()
                    Log.w(TAG, "VirusTotal API Error Body: $errorBody")
                } catch (e: Exception) {
                    Log.w(TAG, "Could not read error body: ${e.message}")
                }
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception during VirusTotal API call: ${e.message}")
            null
        }
    }
    
    private fun parseVirusTotalResponse(jsonResponse: String): VirusTotalApiResponse? {
        return try {
            val response = com.google.gson.Gson().fromJson(jsonResponse, VirusTotalApiResponse::class.java)
            Log.d(TAG, "Parsed VirusTotal response: Positives=${response.positives}, Total=${response.total}")
            response
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing VirusTotal API response: ${e.message}")
            null
        }
    }
    
    private fun analyzeUrlPatterns(url: String): PatternAnalysis {
        try {
            val urlObj = URL(url)
            val domain = urlObj.host.lowercase()
            
            // Check if it's a known safe domain
            val isSafeDomain = ApiConfig.SAFE_DOMAINS.any { domain.endsWith(it) }
            
            // Check for suspicious patterns
            val suspiciousPatterns = SUSPICIOUS_PATTERNS.filter { it.matcher(url).find() }
            
            return PatternAnalysis(
                isSafeDomain = isSafeDomain,
                suspiciousPatterns = suspiciousPatterns.isNotEmpty(),
                domain = domain
            )
        } catch (e: Exception) {
            return PatternAnalysis(false, true, "invalid")
        }
    }
    
    private fun createVerificationResultFromVirusTotal(
        url: String, 
        apiResponse: VirusTotalApiResponse, 
        patternAnalysis: PatternAnalysis
    ): UrlVerificationResult {
        val positives = apiResponse.positives ?: 0
        val total = apiResponse.total ?: 0
        val responseCode = apiResponse.response_code ?: 0
        
        // Determine safety based on VirusTotal detection ratio
        val safety = when {
            responseCode == 0 -> {
                // URL not found in VirusTotal database
                when {
                    patternAnalysis.suspiciousPatterns -> UrlSafety.SUSPICIOUS
                    patternAnalysis.isSafeDomain -> UrlSafety.SAFE
                    else -> UrlSafety.UNKNOWN
                }
            }
            positives == 0 -> UrlSafety.SAFE
            positives >= 5 -> UrlSafety.MALICIOUS  // 5+ engines detected threats
            positives >= 2 -> UrlSafety.SUSPICIOUS // 2-4 engines detected threats
            else -> UrlSafety.SUSPICIOUS // 1 engine detected threat
        }
        
        // Check if URL uses HTTPS
        val hasSsl = url.startsWith("https://", ignoreCase = true)
        
        // Get detected threats from scans
        val detectedThreats = mutableListOf<String>()
        apiResponse.scans?.forEach { (engine, scan) ->
            if (scan.detected == true && !scan.result.isNullOrBlank()) {
                detectedThreats.add("${engine}: ${scan.result}")
            }
        }
        
        return UrlVerificationResult(
            url = url,
            safety = safety,
            statusCode = null, // VirusTotal doesn't provide HTTP status
            isAccessible = responseCode == 1, // 1 means URL was found and scanned
            hasRedirect = false, // Not provided by VirusTotal
            redirectUrl = null,
            hasSsl = hasSsl,
            sslExpires = null,
            responseTime = null,
            title = null,
            contentType = null,
            domain = patternAnalysis.domain,
            error = null,
            virusTotalPositives = positives,
            virusTotalTotal = total,
            virusTotalScanDate = apiResponse.scan_date,
            detectedThreats = detectedThreats,
            virusTotalPermalink = apiResponse.permalink
        )
    }
    

    
    private fun showFallbackResult(url: String, patternAnalysis: PatternAnalysis) {
        val safety = when {
            patternAnalysis.suspiciousPatterns -> UrlSafety.SUSPICIOUS
            patternAnalysis.isSafeDomain -> UrlSafety.SAFE
            else -> UrlSafety.UNKNOWN
        }
        
        val result = UrlVerificationResult(
            url = url,
            safety = safety,
            statusCode = null,
            isAccessible = null,
            hasRedirect = false,
            redirectUrl = null,
            hasSsl = null,
            sslExpires = null,
            responseTime = null,
            title = null,
            contentType = null,
            domain = patternAnalysis.domain,
            error = "Unable to check URL status"
        )
        
        showResult(result, url)
    }
    
    private fun showResult(result: UrlVerificationResult, originalUrl: String) {
        val formattedResponse = formatResult(result)
        
        // Always use ModernResultsDialog with proper ResponseParser logic
        // Parse response for dialog display
        val parsedResult = com.satyadarshini.app.ui.results.ResponseParser.parseVerificationResponse(
            formattedResponse,
            originalUrl,
            VerificationType.URL,
            null,
            null
        )
        
        // Show result dialog
        com.satyadarshini.app.ui.results.ModernResultsDialog(context).show(parsedResult) {
            // onDismiss callback
        }
        
        Log.d(TAG, "Displayed URL verification result for: $originalUrl")
    }
    
    private fun formatResult(result: UrlVerificationResult): String {
        return buildString {
            // Status for header (this will be parsed by ResponseParser)
            appendLine("STATUS: ${result.safety.displayName}")
            
            // Only show message and recommendation - no technical details
            appendLine("${getSafetyMessage(result.safety)}")
            appendLine("")
            appendLine("${getSafetyRecommendation(result.safety)}")
        }
    }
    
    private fun getSafetyMessage(safety: UrlSafety): String = when (safety) {
        UrlSafety.SAFE -> "✅ This URL has been verified as safe by VirusTotal security analysis"
        UrlSafety.MALICIOUS -> "🚫 This URL has been flagged as malicious by multiple security engines"
        UrlSafety.SUSPICIOUS -> "⚠️ This URL shows suspicious characteristics according to security analysis"
        UrlSafety.INACCESSIBLE -> "❓ This URL could not be accessed for verification"
        UrlSafety.UNKNOWN -> "❓ This URL is not in VirusTotal's database yet"
    }
    
    private fun getSafetyRecommendation(safety: UrlSafety): String = when (safety) {
        UrlSafety.SAFE -> "Safe to visit. No security engines detected threats."
        UrlSafety.MALICIOUS -> "DO NOT VISIT. Multiple security engines detected threats."
        UrlSafety.SUSPICIOUS -> "Exercise caution. Some security engines flagged potential risks."
        UrlSafety.INACCESSIBLE -> "Unable to verify. Check the URL and try again."
        UrlSafety.UNKNOWN -> "Not scanned yet. Verify the source before visiting."
    }
    
    private data class PatternAnalysis(
        val isSafeDomain: Boolean,
        val suspiciousPatterns: Boolean,
        val domain: String
    )
    
    private data class UrlVerificationResult(
        val url: String,
        val safety: UrlSafety,
        val statusCode: Int?,
        val isAccessible: Boolean?,
        val hasRedirect: Boolean,
        val redirectUrl: String?,
        val hasSsl: Boolean?,
        val sslExpires: String?,
        val responseTime: Int?,
        val title: String?,
        val contentType: String?,
        val domain: String,
        val error: String?,
        val numberOfRedirects: Int? = null,
        val redirectChain: List<String>? = null,
        val virusTotalPositives: Int? = null,
        val virusTotalTotal: Int? = null,
        val virusTotalScanDate: String? = null,
        val detectedThreats: List<String>? = null,
        val virusTotalPermalink: String? = null
    )
    
    // VirusTotal API Response Data Classes
    private data class VirusTotalApiResponse(
        val response_code: Int?,
        val verbose_msg: String?,
        val resource: String?,
        val scan_id: String?,
        val scan_date: String?,
        val permalink: String?,
        val positives: Int?,
        val total: Int?,
        val scans: Map<String, VirusTotalScan>?
    )
    
    private data class VirusTotalScan(
        val detected: Boolean?,
        val result: String?
    )
    
    private enum class UrlSafety(val displayName: String) {
        SAFE("Safe"),
        MALICIOUS("Malicious"),  // Changed from CAUTION
        SUSPICIOUS("Suspicious"),
        INACCESSIBLE("Inaccessible"),
        UNKNOWN("Unknown")
    }
}