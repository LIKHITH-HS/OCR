package com.satyadarshini.app.services

import android.content.Context
import android.util.Log
import com.satyadarshini.app.ocr.VerificationType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Test class for URL verification functionality
 * Use this to test the HTTPStatus.io API integration
 */
class UrlVerificationTest(private val context: Context) {
    
    companion object {
        private const val TAG = "UrlVerificationTest"
    }
    
    fun testUrlVerification() {
        Log.d(TAG, "Starting URL verification tests...")
        
        val testUrls = listOf(
            "https://google.com",           // Should be Safe (redirects to www.google.com)
            "https://github.com",           // Should be Safe  
            "http://example.com",           // Should be Caution (no SSL initially)
            "https://bit.ly/test",          // Should be Suspicious (shortener)
            "https://nonexistent-domain-12345.xyz", // Should be Inaccessible
            "192.168.1.1",                 // Should be Suspicious (IP)
            "https://httpstatus.io"         // Should be Safe (the service itself)
        )
        
        val directUrlService = DirectUrlVerificationService(
            context = context,
            showProgressDialog = { type, message -> 
                Log.d(TAG, "Progress: $message")
            },
            hideProgressDialog = { 
                Log.d(TAG, "Progress hidden")
            }
        )
        
        CoroutineScope(Dispatchers.Main).launch {
            testUrls.forEach { url ->
                Log.d(TAG, "Testing URL: $url")
                try {
                    directUrlService.verifyUrl(url)
                    // Add delay between requests to avoid rate limiting
                    kotlinx.coroutines.delay(2000)
                } catch (e: Exception) {
                    Log.e(TAG, "Error testing URL $url: ${e.message}")
                }
            }
        }
    }
    
    fun testSingleUrl(url: String) {
        Log.d(TAG, "Testing single URL: $url")
        
        val directUrlService = DirectUrlVerificationService(
            context = context,
            showProgressDialog = { type, message -> 
                Log.d(TAG, "Progress: $message")
            },
            hideProgressDialog = { 
                Log.d(TAG, "Progress hidden")
            }
        )
        
        directUrlService.verifyUrl(url)
    }
}