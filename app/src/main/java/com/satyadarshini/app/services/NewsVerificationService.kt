package com.satyadarshini.app.services

import android.content.Context
import android.util.Log
import android.widget.Toast
import com.satyadarshini.app.network.BackendRepository
import com.satyadarshini.app.ocr.VerificationType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NewsVerificationService(
    private val context: Context,
    private val showResultsDialog: (VerificationType, String, String, String) -> Unit,
    private val showProgressDialog: (VerificationType, String) -> Unit,
    private val hideProgressDialog: () -> Unit
) {
    companion object {
        private const val TAG = "NewsVerificationService"
    }
    
    fun processNewsVerification(base64Image: String) {
        // Show progress dialog instead of toast
        showProgressDialog(VerificationType.NEWS, "📸 Extracting text from image...")
        
        Log.d(TAG, "Starting processCroppedImage for NEWS")
        Log.d(TAG, "Base64 image length: ${base64Image.length}")
        
        // Create repository instance (cache clearing moved to prevent OnePlus timing issues)
        val repository = BackendRepository()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Log.d(TAG, "About to send NEWS OCR request to backend")
                Log.d(TAG, "Backend URL being used: https://backend-gamma-henna-83.vercel.app/")
                Log.d(TAG, "Image data size: ${base64Image.length} characters")
                
                // Process image with OCR first
                val ocrResult = repository.processScreenshot(base64Image, "news")
                Log.d(TAG, "OCR API call completed for NEWS, success: ${ocrResult.isSuccess}")
                
                withContext(Dispatchers.Main) {
                    if (ocrResult.isSuccess) {
                        val ocrResponse = ocrResult.getOrNull()!!
                        val extractedText = ocrResponse.extracted_text
                        
                        Log.d(TAG, "SUCCESS - NEWS OCR extracted_text: $extractedText")
                        
                        if (!extractedText.isNullOrBlank()) {
                            // Update progress message
                            hideProgressDialog()
                            showProgressDialog(VerificationType.NEWS, "🤖 AI analyzing news content...")
                            
                            // Now verify the extracted news text with backend
                            CoroutineScope(Dispatchers.IO).launch {
                                try {
                                    Log.d(TAG, "Verifying news text: ${extractedText.take(50)}...")
                                    val newsResult = repository.verifyNews(extractedText.trim())
                                    
                                    withContext(Dispatchers.Main) {
                                        if (newsResult.isSuccess) {
                                            val response = newsResult.getOrNull()!!
                                            Log.d(TAG, "SUCCESS - NEWS verification result: real=${response.result.is_real}")
                                            
                                            // Extract cache information from backend response
                                            val cacheSource = response.source
                                            val cacheHits = response.result.cached_hit
                                            
                                            // Parse response with cache information
                                            val parsedResult = com.satyadarshini.app.ui.results.ResponseParser.parseVerificationResponse(
                                                response.result.response,
                                                extractedText,
                                                VerificationType.NEWS,
                                                cacheSource,
                                                cacheHits
                                            )
                                            
                                            // Show parsed result with cache info
                                            com.satyadarshini.app.ui.results.ModernResultsDialog(context).show(parsedResult) {
                                                // onDismiss callback
                                            }
                                            
                                            hideProgressDialog()
                            Log.d(TAG, "SUCCESS - Displayed NEWS verification dialog")
                                        } else {
                                            val error = newsResult.exceptionOrNull()?.message ?: "Unknown error"
                                            Log.e(TAG, "FAILED - NEWS verification failed: $error")
                                            hideProgressDialog()
                                            Toast.makeText(context, "❌ News verification failed: $error", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                } catch (e: Exception) {
                                    Log.e(TAG, "EXCEPTION - NEWS verification error: ${e.message}")
                                    withContext(Dispatchers.Main) {
                                        hideProgressDialog()
                                        Toast.makeText(context, "❌ News verification error: ${e.message}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        } else {
                            Log.d(TAG, "ERROR - No news text found in extracted text")
                            hideProgressDialog()
                            Toast.makeText(context, "❌ No news text found in image", Toast.LENGTH_LONG).show()
                        }
                    } else {
                        val error = ocrResult.exceptionOrNull()?.message ?: "OCR processing failed"
                        Log.e(TAG, "FAILED - NEWS OCR processing failed: $error")
                        hideProgressDialog()
                        Toast.makeText(context, "❌ OCR failed: $error", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "EXCEPTION - Backend error caught: ${e.message}")
                Log.e(TAG, "EXCEPTION - Full stack trace:", e)
                withContext(Dispatchers.Main) {
                    hideProgressDialog()
                    Toast.makeText(context, "❌ Network Error: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    
    fun processNewsVerificationManual(newsText: String) {
        showProgressDialog(VerificationType.NEWS, "🤖 AI analyzing news content...")
        
        Log.d(TAG, "Starting manual NEWS verification")
        Log.d(TAG, "News text: ${newsText.take(50)}...")
        
        // Create repository instance (cache clearing moved to prevent timing issues)
        val repository = BackendRepository()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Verify news text directly with backend
                val newsResult = repository.verifyNews(newsText.trim())
                
                withContext(Dispatchers.Main) {
                    hideProgressDialog() // Hide progress before showing results
                    if (newsResult.isSuccess) {
                        val response = newsResult.getOrNull()!!
                        Log.d(TAG, "SUCCESS - Manual NEWS verification result: real=${response.result.is_real}")
                        
                        // Extract cache information from backend response
                        val cacheSource = response.source // "cache_exact", "cache_similar", "perplexity_api"
                        val cacheHits = response.result.cached_hit
                        
                        // Parse response with cache information
                        val parsedResult = com.satyadarshini.app.ui.results.ResponseParser.parseVerificationResponse(
                            response.result.response,
                            newsText,
                            VerificationType.NEWS,
                            cacheSource,
                            cacheHits
                        )
                        
                        // Show parsed result with cache info
                        com.satyadarshini.app.ui.results.ModernResultsDialog(context).show(parsedResult) {
                            // onDismiss callback
                        }
                        
                        Log.d(TAG, "SUCCESS - Displayed manual NEWS verification dialog")
                    } else {
                        val error = newsResult.exceptionOrNull()?.message ?: "Unknown error"
                        Log.e(TAG, "FAILED - Manual NEWS verification failed: $error")
                        Toast.makeText(context, "❌ News verification failed: $error", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "EXCEPTION - Manual NEWS verification error: ${e.message}")
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "❌ Network Error: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}