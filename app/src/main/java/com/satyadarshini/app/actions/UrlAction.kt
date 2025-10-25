package com.satyadarshini.app.actions

import android.content.Context
import android.util.Log
import android.widget.Toast
import com.satyadarshini.app.ocr.OcrManager
import com.satyadarshini.app.ocr.VerificationType
import com.satyadarshini.app.ui.crop.FloatingCropDialog
import com.satyadarshini.app.network.BackendRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class UrlAction(private val onResult: (Boolean, String) -> Unit) : OverlayAction {
    
    private val repository = BackendRepository()
    
    override fun perform(context: Context) {
        Log.d("UrlAction", "Starting URL OCR workflow")
        
        Toast.makeText(context, "📸 Taking screenshot for URL verification...", Toast.LENGTH_SHORT).show()
        
        val ocrManager = OcrManager(context)
        ocrManager.start(VerificationType.URL, object : OcrManager.Callback {
            override fun onSuccess(base64Image: String, type: VerificationType) {
                Log.d("UrlAction", "Screenshot captured, showing crop dialog")
                
                // Show floating crop dialog like old app
                val dialog = FloatingCropDialog(context)
                dialog.show(
                    base64Image = base64Image,
                    type = type,
                    onProcessClick = { croppedBase64, processedType ->
                        Log.d("UrlAction", "Processing cropped image for URL with backend")
                        processWithBackend(context, croppedBase64, processedType)
                    },
                    onDismiss = {
                        Log.d("UrlAction", "OCR dialog cancelled")
                        onResult(false, "OCR cancelled")
                    }
                )
            }
            
            override fun onError(message: String, type: VerificationType) {
                Log.e("UrlAction", "Screenshot error: $message")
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
        Toast.makeText(context, "🔄 Processing URL with backend...", Toast.LENGTH_SHORT).show()
        
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // First, extract text using OCR
                val ocrResult = repository.processScreenshot(base64Image, "link")
                
                if (ocrResult.isSuccess) {
                    val ocrResponse = ocrResult.getOrNull()
                    val extractedText = ocrResponse?.extracted_text
                    
                    if (!extractedText.isNullOrBlank()) {
                        // Now verify the extracted URL
                        val urlResult = repository.checkUrl(extractedText.trim())
                        
                        withContext(Dispatchers.Main) {
                            if (urlResult.isSuccess) {
                                val response = urlResult.getOrNull()!!
                                val safetyStatus = when (response.ui_status) {
                                    "safe" -> "✅ SAFE"
                                    "unsafe" -> "🚫 UNSAFE"
                                    "caution" -> "⚠️ CAUTION"
                                    else -> "❓ UNKNOWN"
                                }
                                val message = "$safetyStatus URL: $extractedText\n${response.details}"
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                                onResult(true, "URL verified: $extractedText - ${response.ui_status}")
                            } else {
                                val error = urlResult.exceptionOrNull()?.message ?: "Unknown error"
                                Toast.makeText(context, "❌ URL verification failed: $error", Toast.LENGTH_LONG).show()
                                onResult(false, "URL verification failed: $error")
                            }
                        }
                    } else {
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, "❌ No URL found in image", Toast.LENGTH_LONG).show()
                            onResult(false, "No URL detected in image")
                        }
                    }
                } else {
                    val error = ocrResult.exceptionOrNull()?.message ?: "OCR processing failed"
                    withContext(Dispatchers.Main) {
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
