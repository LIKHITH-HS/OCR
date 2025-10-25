package com.satyadarshini.app.actions

import android.content.Context
import android.util.Log
import android.widget.Toast
import com.satyadarshini.app.ocr.OcrManager
import com.satyadarshini.app.ocr.VerificationType
import com.satyadarshini.app.ui.crop.FloatingCropDialog
import com.satyadarshini.app.network.BackendRepository
import com.satyadarshini.app.network.NewsVerificationResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NewsAction(private val onResult: (Boolean, String) -> Unit) : OverlayAction {
    
    private val repository = BackendRepository()
    
    override fun perform(context: Context) {
        Log.d("NewsAction", "Starting NEWS OCR workflow")
        
        Toast.makeText(context, "📸 Taking screenshot for NEWS verification...", Toast.LENGTH_SHORT).show()
        
        val ocrManager = OcrManager(context)
        ocrManager.start(VerificationType.NEWS, object : OcrManager.Callback {
            override fun onSuccess(base64Image: String, type: VerificationType) {
                Log.d("NewsAction", "Screenshot captured successfully, base64 length: ${base64Image.length}")
                
                // Check overlay permission before showing dialog
                val hasOverlayPermission = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                    android.provider.Settings.canDrawOverlays(context)
                } else {
                    true
                }
                
                Log.d("NewsAction", "Overlay permission granted: $hasOverlayPermission")
                
                if (!hasOverlayPermission) {
                    Toast.makeText(context, "⚠️ Please grant overlay permission to show crop dialog", Toast.LENGTH_LONG).show()
                    // Process the full image without cropping using backend OCR
                    Log.d("NewsAction", "Processing full image without crop dialog")
                    processWithBackend(context, base64Image, type)
                    return
                }
                
                // Show floating crop dialog like old app
                Log.d("NewsAction", "Creating and showing FloatingCropDialog...")
                val dialog = FloatingCropDialog(context)
                dialog.show(
                    base64Image = base64Image,
                    type = type,
                    onProcessClick = { croppedBase64, processedType ->
                        Log.d("NewsAction", "Processing cropped image for NEWS with backend")
                        processWithBackend(context, croppedBase64, processedType)
                    },
                    onDismiss = {
                        Log.d("NewsAction", "OCR dialog cancelled")
                        onResult(false, "OCR cancelled")
                    }
                )
            }
            
            override fun onError(message: String, type: VerificationType) {
                Log.e("NewsAction", "Screenshot error: $message")
                Toast.makeText(context, "❌ $message", Toast.LENGTH_LONG).show()
                onResult(false, message)
            }
        })
    }
    
    private fun processWithBackend(
        context: Context, 
        base64Image: String, 
        type: VerificationType
    ) {
        Toast.makeText(context, "🔄 Processing news with backend...", Toast.LENGTH_SHORT).show()
        
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Process image with OCR and get verification result directly
                val ocrResult = repository.processScreenshot(base64Image, "news")
                
                withContext(Dispatchers.Main) {
                    if (ocrResult.isSuccess) {
                        val ocrResponse = ocrResult.getOrNull()!!
                        val extractedText = ocrResponse.extracted_text
                        val verificationResult = ocrResponse.verification_result
                        
                        if (!extractedText.isNullOrBlank() && verificationResult != null) {
                            val newsResult = verificationResult.result as? NewsVerificationResult
                            val verificationStatus = when (newsResult?.is_real) {
                                true -> "✅ VERIFIED"
                                false -> "⚠️ UNVERIFIED" 
                                null -> "❓ UNCERTAIN"
                                else -> "❓ UNCERTAIN"
                            }
                            val message = "$verificationStatus NEWS\nExtracted: ${extractedText.take(50)}...\n${newsResult?.response ?: "No response"}"
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            onResult(true, "News verified: ${newsResult?.response?.take(100) ?: "No response"}...")
                        } else {
                            Toast.makeText(context, "❌ No news text found in image", Toast.LENGTH_LONG).show()
                            onResult(false, "No news text detected in image")
                        }
                    } else {
                        val error = ocrResult.exceptionOrNull()?.message ?: "OCR processing failed"
                        Toast.makeText(context, "❌ OCR failed: $error", Toast.LENGTH_LONG).show()
                        onResult(false, "OCR processing failed: $error")
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "❌ Error: ${e.message}", Toast.LENGTH_LONG).show()
                    onResult(false, "Backend error: ${e.message}")
                }
            }
        }
    }
}
