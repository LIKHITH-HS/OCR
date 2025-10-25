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

class AdsVerificationService(
    private val context: Context,
    private val showResultsDialog: (VerificationType, String, String, String) -> Unit,
    private val showProgressDialog: (VerificationType, String) -> Unit,
    private val hideProgressDialog: () -> Unit
) {
    companion object {
        private const val TAG = "AdsVerificationService"
    }
    
    fun processAdsVerification(base64Image: String) {
        showProgressDialog(VerificationType.ADVERTISEMENT, "🔄 Extracting text from image...")
        
        // Create repository instance (cache clearing removed to prevent OnePlus timing issues)
        val repository = BackendRepository()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Log.d(TAG, "Starting ADS verification process")
                Log.d(TAG, "Image data size: ${base64Image.length} characters")
                
                // Process image with OCR first
                val ocrResult = repository.processScreenshot(base64Image, "ad")
                Log.d(TAG, "OCR API call completed for ADS, success: ${ocrResult.isSuccess}")
                
                withContext(Dispatchers.Main) {
                    if (ocrResult.isSuccess) {
                        val ocrResponse = ocrResult.getOrNull()!!
                        val extractedText = ocrResponse.extracted_text
                        
                        Log.d(TAG, "SUCCESS - ADS OCR extracted_text: $extractedText")
                        
                        if (!extractedText.isNullOrBlank()) {
                            // Update progress message
                            hideProgressDialog()
                            showProgressDialog(VerificationType.ADVERTISEMENT, "🔍 Analyzing advertisement content...")
                            
                            // Now verify the extracted advertisement text with backend
                            CoroutineScope(Dispatchers.IO).launch {
                                try {
                                    Log.d(TAG, "Verifying advertisement text: ${extractedText.take(50)}...")
                                    val adResult = repository.verifyAdvertisement(extractedText.trim())
                                    
                                    withContext(Dispatchers.Main) {
                                        if (adResult.isSuccess) {
                                            val response = adResult.getOrNull()!!
                                            Log.d(TAG, "SUCCESS - ADS verification result: trustworthy=${response.result.is_trustworthy}")
                                            
                                            // Extract cache information from backend response
                                            val cacheSource = response.source
                                            val cacheHits = response.result.cached_hit
                                            
                                            // Parse response with cache information
                                            val parsedResult = com.satyadarshini.app.ui.results.ResponseParser.parseVerificationResponse(
                                                response.result.response,
                                                extractedText,
                                                VerificationType.ADVERTISEMENT,
                                                cacheSource,
                                                cacheHits
                                            )
                                            
                                            // Show parsed result with cache info
                                            com.satyadarshini.app.ui.results.ModernResultsDialog(context).show(parsedResult) {
                                                // onDismiss callback
                                            }
                                            
                                            hideProgressDialog()
                            Log.d(TAG, "SUCCESS - Displayed ADS verification dialog")
                                        } else {
                                            val error = adResult.exceptionOrNull()?.message ?: "Unknown error"
                                            Log.e(TAG, "FAILED - ADS verification failed: $error")
                                            hideProgressDialog()
                                            Toast.makeText(context, "❌ Ad verification failed: $error", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                } catch (e: Exception) {
                                    Log.e(TAG, "EXCEPTION - ADS verification error: ${e.message}")
                                    withContext(Dispatchers.Main) {
                                        hideProgressDialog()
                                        Toast.makeText(context, "❌ Ad verification error: ${e.message}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        } else {
                            Log.d(TAG, "ERROR - No advertisement text found in extracted text")
                            hideProgressDialog()
                            Toast.makeText(context, "❌ No advertisement text found in image", Toast.LENGTH_LONG).show()
                        }
                    } else {
                        val error = ocrResult.exceptionOrNull()?.message ?: "OCR processing failed"
                        Log.e(TAG, "FAILED - ADS OCR processing failed: $error")
                        hideProgressDialog()
                        Toast.makeText(context, "❌ OCR failed: $error", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "EXCEPTION - ADS backend error: ${e.message}")
                withContext(Dispatchers.Main) {
                    hideProgressDialog()
                    Toast.makeText(context, "❌ Network Error: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    
    fun processAdsVerificationManual(adText: String) {
        showProgressDialog(VerificationType.ADVERTISEMENT, "🔍 Analyzing advertisement content...")
        
        Log.d(TAG, "Starting manual ADS verification")
        Log.d(TAG, "Ad text: ${adText.take(50)}...")
        
        // Create repository instance (cache clearing removed to prevent timing issues)
        val repository = BackendRepository()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Verify advertisement text directly with backend
                val adResult = repository.verifyAdvertisement(adText.trim())
                
                withContext(Dispatchers.Main) {
                    if (adResult.isSuccess) {
                        val response = adResult.getOrNull()!!
                        Log.d(TAG, "SUCCESS - Manual ADS verification result: trustworthy=${response.result.is_trustworthy}")
                        
                        // Extract cache information from backend response
                        val cacheSource = response.source
                        val cacheHits = response.result.cached_hit
                        
                        // Parse response with cache information
                        val parsedResult = com.satyadarshini.app.ui.results.ResponseParser.parseVerificationResponse(
                            response.result.response,
                            adText,
                            VerificationType.ADVERTISEMENT,
                            cacheSource,
                            cacheHits
                        )
                        
                        // Show parsed result with cache info
                        com.satyadarshini.app.ui.results.ModernResultsDialog(context).show(parsedResult) {
                            // onDismiss callback
                        }
                        
                        hideProgressDialog()
                        Log.d(TAG, "SUCCESS - Displayed manual ADS verification dialog")
                    } else {
                        val error = adResult.exceptionOrNull()?.message ?: "Unknown error"
                        Log.e(TAG, "FAILED - Manual ADS verification failed: $error")
                        hideProgressDialog()
                        Toast.makeText(context, "❌ Ad verification failed: $error", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "EXCEPTION - Manual ADS verification error: ${e.message}")
                withContext(Dispatchers.Main) {
                    hideProgressDialog()
                    Toast.makeText(context, "❌ Network Error: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}