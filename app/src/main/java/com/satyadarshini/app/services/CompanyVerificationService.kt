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

class CompanyVerificationService(
    private val context: Context,
    private val showResultsDialog: (VerificationType, String, String, String) -> Unit,
    private val showProgressDialog: (VerificationType, String) -> Unit,
    private val hideProgressDialog: () -> Unit
) {
    companion object {
        private const val TAG = "CompanyVerificationService"
    }
    
    fun processCompanyVerification(base64Image: String) {
        showProgressDialog(VerificationType.COMPANY, "🔄 Extracting text from image...")
        
        // Create repository instance (cache clearing removed to prevent OnePlus timing issues)
        val repository = BackendRepository()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Log.d(TAG, "Starting COMPANY verification process")
                Log.d(TAG, "Image data size: ${base64Image.length} characters")
                
                // Show analyzing progress
                withContext(Dispatchers.Main) {
                    showProgressDialog(VerificationType.COMPANY, "🔍 Verifying company information...")
                }
                
                // Process image with OCR first
                val ocrResult = repository.processScreenshot(base64Image, "company")
                Log.d(TAG, "OCR API call completed for COMPANY, success: ${ocrResult.isSuccess}")
                
                withContext(Dispatchers.Main) {
                    if (ocrResult.isSuccess) {
                        val ocrResponse = ocrResult.getOrNull()!!
                        val extractedText = ocrResponse.extracted_text
                        
                        Log.d(TAG, "SUCCESS - COMPANY OCR extracted_text: $extractedText")
                        
                        if (!extractedText.isNullOrBlank()) {
                            // Now verify the extracted company text with backend
                            CoroutineScope(Dispatchers.IO).launch {
                                try {
                                    Log.d(TAG, "Verifying company name: ${extractedText.take(50)}...")
                                    val companyResult = repository.verifyCompany(extractedText.trim())
                                    
                                    withContext(Dispatchers.Main) {
                                        if (companyResult.isSuccess) {
                                            val response = companyResult.getOrNull()!!
                                            Log.d(TAG, "SUCCESS - COMPANY verification result: registered=${response.result.is_registered}, claims=${response.result.claims_verified}")
                                            
                                            // Extract cache information from backend response
                                            val cacheSource = response.source
                                            val cacheHits = response.result.cached_hit
                                            
                                            // Parse response with cache information
                                            val parsedResult = com.satyadarshini.app.ui.results.ResponseParser.parseVerificationResponse(
                                                response.result.response,
                                                extractedText,
                                                VerificationType.COMPANY,
                                                cacheSource,
                                                cacheHits
                                            )
                                            
                                            // Show parsed result with cache info
                                            com.satyadarshini.app.ui.results.ModernResultsDialog(context).show(parsedResult) {
                                                // onDismiss callback
                                            }
                                            
                                            hideProgressDialog()
                            Log.d(TAG, "SUCCESS - Displayed COMPANY verification dialog")
                                        } else {
                                            val error = companyResult.exceptionOrNull()?.message ?: "Unknown error"
                                            Log.e(TAG, "FAILED - COMPANY verification failed: $error")
                                            hideProgressDialog()
                                            Toast.makeText(context, "❌ Company verification failed: $error", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                } catch (e: Exception) {
                                    Log.e(TAG, "EXCEPTION - COMPANY verification error: ${e.message}")
                                    withContext(Dispatchers.Main) {
                                        hideProgressDialog()
                                        Toast.makeText(context, "❌ Company verification error: ${e.message}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        } else {
                            Log.d(TAG, "ERROR - No company name found in extracted text")
                            hideProgressDialog()
                            Toast.makeText(context, "❌ No company name found in image", Toast.LENGTH_LONG).show()
                        }
                    } else {
                        val error = ocrResult.exceptionOrNull()?.message ?: "OCR processing failed"
                        Log.e(TAG, "FAILED - COMPANY OCR processing failed: $error")
                        hideProgressDialog()
                        Toast.makeText(context, "❌ OCR failed: $error", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "EXCEPTION - COMPANY backend error: ${e.message}")
                withContext(Dispatchers.Main) {
                    hideProgressDialog()
                    Toast.makeText(context, "❌ Network Error: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    
    fun processCompanyVerificationManual(companyName: String) {
        showProgressDialog(VerificationType.COMPANY, "🔍 Verifying company information...")
        
        Log.d(TAG, "Starting manual COMPANY verification")
        Log.d(TAG, "Company name: $companyName")
        
        // Clear cache and create fresh repository instance
        com.satyadarshini.app.utils.CacheManager.clearOcrCaches()
        val repository = BackendRepository()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Verify company name directly with backend
                val companyResult = repository.verifyCompany(companyName.trim())
                
                withContext(Dispatchers.Main) {
                    if (companyResult.isSuccess) {
                        val response = companyResult.getOrNull()!!
                        Log.d(TAG, "SUCCESS - Manual COMPANY verification result: registered=${response.result.is_registered}, claims=${response.result.claims_verified}")
                        
                        // Extract cache information from backend response
                        val cacheSource = response.source
                        val cacheHits = response.result.cached_hit
                        
                        // Parse response with cache information
                        val parsedResult = com.satyadarshini.app.ui.results.ResponseParser.parseVerificationResponse(
                            response.result.response,
                            companyName,
                            VerificationType.COMPANY,
                            cacheSource,
                            cacheHits
                        )
                        
                        // Show parsed result with cache info
                        com.satyadarshini.app.ui.results.ModernResultsDialog(context).show(parsedResult) {
                            // onDismiss callback
                        }
                        
                        hideProgressDialog()
                        Log.d(TAG, "SUCCESS - Displayed manual COMPANY verification dialog")
                    } else {
                        val error = companyResult.exceptionOrNull()?.message ?: "Unknown error"
                        Log.e(TAG, "FAILED - Manual COMPANY verification failed: $error")
                        hideProgressDialog()
                        Toast.makeText(context, "❌ Company verification failed: $error", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "EXCEPTION - Manual COMPANY verification error: ${e.message}")
                withContext(Dispatchers.Main) {
                    hideProgressDialog()
                    Toast.makeText(context, "❌ Network Error: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}