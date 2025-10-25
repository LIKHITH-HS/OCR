package com.satyadarshini.app.services

import android.content.Context
import android.util.Log
import android.widget.Toast
import com.satyadarshini.app.network.BackendRepository
import com.satyadarshini.app.ocr.VerificationType
import com.satyadarshini.app.utils.UrlUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class UrlVerificationService(
    private val context: Context,
    private val showResultsDialog: (VerificationType, String, String, String) -> Unit,
    private val showProgressDialog: (VerificationType, String) -> Unit,
    private val hideProgressDialog: () -> Unit
) {
    companion object {
        private const val TAG = "UrlVerificationService"
    }
    
    private val directUrlService = DirectUrlVerificationService(
        context = context,
        showProgressDialog = showProgressDialog,
        hideProgressDialog = hideProgressDialog
    )
    
    fun processUrlVerification(base64Image: String) {
        showProgressDialog(VerificationType.URL, "🔄 Extracting text from image...")
        
        // Create repository instance (cache clearing removed to prevent OnePlus timing issues)
        val repository = BackendRepository()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Log.d(TAG, "Starting URL verification process")
                Log.d(TAG, "Image data size: ${base64Image.length} characters")
                
                // Process image with OCR first
                val ocrResult = repository.processScreenshot(base64Image, "link")
                Log.d(TAG, "OCR API call completed for URL, success: ${ocrResult.isSuccess}")
                
                withContext(Dispatchers.Main) {
                    if (ocrResult.isSuccess) {
                        val ocrResponse = ocrResult.getOrNull()!!
                        val extractedText = ocrResponse.extracted_text
                        
                        Log.d(TAG, "SUCCESS - URL OCR extracted_text: $extractedText")
                        
                        if (!extractedText.isNullOrBlank()) {
                            hideProgressDialog()
                            
                            // Extract URL from text and verify directly
                            val url = UrlUtils.extractUrl(extractedText.trim())
                            if (url != null) {
                                Log.d(TAG, "Extracted URL: $url")
                                directUrlService.verifyUrl(url)
                            } else {
                                Log.d(TAG, "No valid URL found in extracted text")
                                Toast.makeText(context, "❌ No valid URL found in image", Toast.LENGTH_LONG).show()
                            }
                        } else {
                            Log.d(TAG, "ERROR - No URL found in extracted text")
                            hideProgressDialog()
                            Toast.makeText(context, "❌ No URL found in image", Toast.LENGTH_LONG).show()
                        }
                    } else {
                        val error = ocrResult.exceptionOrNull()?.message ?: "OCR processing failed"
                        Log.e(TAG, "FAILED - URL OCR processing failed: $error")
                        hideProgressDialog()
                        Toast.makeText(context, "❌ OCR failed: $error", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "EXCEPTION - URL backend error: ${e.message}")
                withContext(Dispatchers.Main) {
                    hideProgressDialog()
                    Toast.makeText(context, "❌ Network Error: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    
    fun processUrlVerificationManual(urlText: String) {
        Log.d(TAG, "Starting manual URL verification")
        Log.d(TAG, "URL: $urlText")
        
        // Use direct URL verification service
        directUrlService.verifyUrl(urlText.trim())
    }
    

}