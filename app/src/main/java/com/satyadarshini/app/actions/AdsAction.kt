package com.satyadarshini.app.actions

import android.content.Context
import android.util.Log
import android.widget.Toast
import com.satyadarshini.app.ocr.OcrManager
import com.satyadarshini.app.ocr.VerificationType
import com.satyadarshini.app.ui.ocr.OcrResultDialog
import com.satyadarshini.app.utils.ImageStorageHelper

class AdsAction(private val onResult: (Boolean, String) -> Unit) : OverlayAction {
    override fun perform(context: Context) {
        val mgr = OcrManager(context)
        mgr.start(VerificationType.ADVERTISEMENT, object : OcrManager.Callback {
            override fun onSuccess(base64Image: String, type: VerificationType) {
                Log.d("AdsAction", "Captured base64 length=${base64Image.length}")
                
                // Show OCR result dialog
                val dialog = OcrResultDialog(context)
                dialog.show(
                    base64Image = base64Image,
                    type = type,
                    onProcessClick = { image, verificationType ->
                        // Process with backend OCR
                        processWithBackend(context, image, verificationType)
                        onResult(true, "Processing ${verificationType.name} with backend...")
                    },
                    onDismiss = {
                        // Clean up temporary files
                        ImageStorageHelper.cleanupTemporaryImages(context, 5)
                        onResult(false, "OCR cancelled by user")
                    }
                )
            }

            override fun onError(message: String, type: VerificationType) {
                onResult(false, message)
            }
        })
    }
    
    private fun processWithBackend(context: Context, base64Image: String, type: VerificationType) {
        // TODO: Implement backend processing
        Toast.makeText(context, "🔄 Processing ${type.name} with backend...", Toast.LENGTH_SHORT).show()
        Log.d("AdsAction", "Backend processing for ${type.name} - image length: ${base64Image.length}")
        
        // Clean up after processing
        ImageStorageHelper.cleanupTemporaryImages(context, 1)
    }
}
