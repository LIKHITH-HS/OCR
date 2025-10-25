package com.satyadarshini.app.actions

import android.content.Context
import android.util.Log
import android.widget.Toast
import com.satyadarshini.app.ocr.OcrManager
import com.satyadarshini.app.ocr.VerificationType
import com.satyadarshini.app.ui.crop.FloatingCropDialog

class CompanyAction(private val onResult: (Boolean, String) -> Unit) : OverlayAction {
    
    override fun perform(context: Context) {
        Log.d("CompanyAction", "Starting COMPANY OCR workflow")
        
        Toast.makeText(context, "📸 Taking screenshot for COMPANY verification...", Toast.LENGTH_SHORT).show()
        
        val ocrManager = OcrManager(context)
        ocrManager.start(VerificationType.COMPANY, object : OcrManager.Callback {
            override fun onSuccess(base64Image: String, type: VerificationType) {
                Log.d("CompanyAction", "Screenshot captured, showing crop dialog")
                
                // Show floating crop dialog like old app
                val dialog = FloatingCropDialog(context)
                dialog.show(
                    base64Image = base64Image,
                    type = type,
                    onProcessClick = { croppedBase64, processedType ->
                        Log.d("CompanyAction", "Processing cropped image for COMPANY")
                        // TODO: Send to backend OCR API
                        Toast.makeText(context, "🔄 Processing COMPANY text...", Toast.LENGTH_SHORT).show()
                        
                        // Mock successful result for now
                        val mockResult = "Sample Company Inc. - extracted from cropped image"
                        Toast.makeText(context, "✅ COMPANY: ${mockResult.take(50)}...", Toast.LENGTH_LONG).show()
                        onResult(true, "Company text extracted: $mockResult")
                    },
                    onDismiss = {
                        Log.d("CompanyAction", "OCR dialog cancelled")
                        onResult(false, "OCR cancelled")
                    }
                )
            }
            
            override fun onError(message: String, type: VerificationType) {
                Log.e("CompanyAction", "Screenshot error: $message")
                Toast.makeText(context, "❌ $message", Toast.LENGTH_LONG).show()
                onResult(false, message)
            }
        })
    }
}
