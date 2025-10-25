package com.satyadarshini.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import android.widget.Toast
import com.satyadarshini.app.services.OverlayAccessibilityService
import com.satyadarshini.app.ui.ocr.OcrResultDialog
import com.satyadarshini.app.utils.ImageStorageHelper
import kotlinx.coroutines.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Manages the complete OCR integration workflow
 * Coordinates screenshot capture, image preview/crop, and OCR processing
 */
class OcrIntegrationManager(private val context: Context) {
    
    companion object {
        private const val TAG = "OcrIntegrationManager"
    }
    
    /**
     * Interface for OCR integration results
     */
    interface OcrIntegrationCallback {
        fun onTextExtracted(text: String, verificationType: VerificationType, source: TextSource)
        fun onOcrError(error: String, verificationType: VerificationType)
        fun onOcrCancelled(verificationType: VerificationType)
        fun onScreenshotCaptured(bitmap: Bitmap)
    }
    
    /**
     * Source of extracted text
     */
    enum class TextSource {
        OCR_AUTOMATIC,
        OCR_MANUAL_CORRECTED,
        MANUAL_INPUT
    }
    
    private var callback: OcrIntegrationCallback? = null
    private val integrationScope = CoroutineScope(Dispatchers.Main + Job())
    private var currentVerificationType: VerificationType? = null
    private var lastCapturedBitmap: Bitmap? = null
    private var ocrResultDialog: OcrResultDialog? = null
    
    /**
     * Initialize the OCR integration manager
     */
    fun initialize(callback: OcrIntegrationCallback) {
        this.callback = callback
        this.ocrResultDialog = OcrResultDialog(context)
    }
    
    /**
     * Start OCR workflow with screenshot capture
     */
    fun startOcrWorkflow(verificationType: VerificationType) {
        Log.d(TAG, "Starting OCR workflow for $verificationType")
        
        currentVerificationType = verificationType
        
        // Check if accessibility service is enabled first
        if (!isAccessibilityServiceEnabled()) {
            Log.w(TAG, "Accessibility service not enabled")
            callback?.onOcrError("Accessibility service not enabled. Please enable it in Settings > Accessibility.", verificationType)
            return
        }
        
        // Show user feedback
        Toast.makeText(context, "📸 Taking screenshot for OCR...", Toast.LENGTH_SHORT).show()
        
        integrationScope.launch {
            try {
                val screenshotData = captureScreenshot()
                
                if (screenshotData != null && screenshotData.isNotEmpty()) {
                    Log.d(TAG, "Screenshot captured successfully, showing preview dialog")
                    handleScreenshotReady(screenshotData, verificationType)
                } else {
                    Log.w(TAG, "Screenshot capture failed or returned empty")
                    callback?.onOcrError("Failed to capture screenshot. Please try again.", verificationType)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in OCR workflow", e)
                callback?.onOcrError("OCR workflow error: ${e.message}", verificationType)
            }
        }
    }
    
    /**
     * Handle screenshot ready event - show crop dialog
     */
    private fun handleScreenshotReady(base64Image: String, verificationType: VerificationType) {
        Log.d(TAG, "Screenshot ready, showing crop dialog")
        
        // Decode image for callback
        val bitmap = decodeBase64ToBitmap(base64Image)
        if (bitmap != null) {
            lastCapturedBitmap = bitmap
            callback?.onScreenshotCaptured(bitmap)
        }
        
        // Show crop dialog
        ocrResultDialog?.show(
            base64Image = base64Image,
            type = verificationType,
            onProcessClick = { croppedBase64, type ->
                Log.d(TAG, "Processing cropped image for OCR")
                processImageWithOcr(croppedBase64, type)
            },
            onDismiss = {
                Log.d(TAG, "OCR dialog dismissed")
                callback?.onOcrCancelled(verificationType)
            }
        )
    }
    
    /**
     * Process image with OCR (placeholder - will integrate with backend)
     */
    private fun processImageWithOcr(base64Image: String, verificationType: VerificationType) {
        Log.d(TAG, "Processing image with OCR for $verificationType")
        
        integrationScope.launch {
            try {
                // Store image temporarily
                val bitmap = decodeBase64ToBitmap(base64Image)
                if (bitmap != null) {
                    val imageFile = ImageStorageHelper.saveTemporaryImage(context, bitmap, verificationType.name)
                    Log.d(TAG, "Image stored temporarily: ${imageFile?.absolutePath}")
                }
                
                // TODO: Integrate with backend OCR processing
                // For now, simulate OCR processing
                delay(2000) // Simulate processing time
                
                // Mock OCR result
                val mockText = when (verificationType) {
                    VerificationType.NEWS -> "Breaking: Sample news headline extracted from image"
                    VerificationType.URL -> "https://example.com/sample-url"
                    VerificationType.ADVERTISEMENT -> "Special Offer! 50% Off Today Only"
                    VerificationType.COMPANY -> "Sample Company Inc."
                }
                
                Log.d(TAG, "OCR processing completed: $mockText")
                callback?.onTextExtracted(mockText, verificationType, TextSource.OCR_AUTOMATIC)
                
                // Clean up temporary image
                cleanupTemporaryImages()
                
            } catch (e: Exception) {
                Log.e(TAG, "Error processing image with OCR", e)
                callback?.onOcrError("OCR processing failed: ${e.message}", verificationType)
            }
        }
    }
    
    /**
     * Check if accessibility service is enabled
     */
    private fun isAccessibilityServiceEnabled(): Boolean {
        return try {
            val service = OverlayAccessibilityService.getInstance()
            service != null
        } catch (e: Exception) {
            Log.e(TAG, "Error checking accessibility service", e)
            false
        }
    }
    
    /**
     * Capture screenshot using accessibility service
     */
    private suspend fun captureScreenshot(): String? {
        return withContext(Dispatchers.IO) {
            try {
                Log.d(TAG, "Starting screenshot capture...")
                
                val service = OverlayAccessibilityService.getInstance()
                if (service == null) {
                    Log.e(TAG, "Accessibility service instance is null")
                    return@withContext null
                }
                
                var result: String? = null
                val latch = CountDownLatch(1)
                
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                    Log.d(TAG, "Using Android R+ screenshot API")
                    service.captureScreenshot { screenshotData ->
                        Log.d(TAG, "Screenshot callback: ${if (screenshotData != null) "SUCCESS (${screenshotData.length})" else "NULL"}")
                        result = screenshotData
                        latch.countDown()
                    }
                } else {
                    Log.d(TAG, "Using fallback for older Android")
                    service.captureScreenshotFallback { screenshotData ->
                        Log.d(TAG, "Fallback callback: ${if (screenshotData != null) "SUCCESS" else "NULL"}")
                        result = screenshotData
                        latch.countDown()
                    }
                }
                
                // Wait for screenshot capture (max 20 seconds - increased for OnePlus devices)
                val completed = latch.await(20, TimeUnit.SECONDS)
                
                if (!completed) {
                    Log.e(TAG, "Screenshot capture timed out")
                    return@withContext null
                }
                
                return@withContext result
                
            } catch (e: Exception) {
                Log.e(TAG, "Exception during screenshot capture", e)
                return@withContext null
            }
        }
    }
    
    /**
     * Decode base64 string to bitmap
     */
    private fun decodeBase64ToBitmap(base64String: String): Bitmap? {
        return try {
            val decodedBytes = Base64.decode(base64String, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
        } catch (e: Exception) {
            Log.e(TAG, "Error decoding base64 to bitmap", e)
            null
        }
    }
    
    /**
     * Clean up temporary images
     */
    private fun cleanupTemporaryImages() {
        try {
            ImageStorageHelper.cleanupTemporaryImages(context)
            Log.d(TAG, "Temporary images cleaned up")
        } catch (e: Exception) {
            Log.e(TAG, "Error cleaning up temporary images", e)
        }
    }
    
    /**
     * Check if currently processing
     */
    fun isProcessing(): Boolean {
        return currentVerificationType != null
    }
    
    /**
     * Clean up resources
     */
    fun cleanup() {
        Log.d(TAG, "Cleaning up OCR integration manager")
        
        integrationScope.coroutineContext[Job]?.cancel()
        ocrResultDialog?.hide()
        ocrResultDialog = null
        callback = null
        currentVerificationType = null
        lastCapturedBitmap = null
        
        cleanupTemporaryImages()
    }
}
