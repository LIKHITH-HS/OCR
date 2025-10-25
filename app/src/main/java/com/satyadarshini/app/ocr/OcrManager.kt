package com.satyadarshini.app.ocr

import android.content.Context
import android.os.Build
import android.util.Log
import android.widget.Toast
import com.satyadarshini.app.services.OverlayAccessibilityService
import kotlinx.coroutines.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class OcrManager(private val context: Context) {
    interface Callback {
        fun onSuccess(base64Image: String, type: VerificationType)
        fun onError(message: String, type: VerificationType)
    }

    fun start(type: VerificationType, cb: Callback) {
        Log.d("OcrManager", "Starting OCR for type: $type")
        
        // Check if accessibility service is enabled first
        if (!isAccessibilityServiceEnabled()) {
            Log.w("OcrManager", "Accessibility service not enabled")
            cb.onError("Accessibility service not enabled. Please enable it in Settings > Accessibility.", type)
            return
        }

        // Show user feedback
        Toast.makeText(context, "📸 Taking screenshot for OCR...", Toast.LENGTH_SHORT).show()

        // Start async screenshot capture
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val screenshotStartTime = System.currentTimeMillis()
                Log.d("TIMING_DEBUG", "Screenshot capture started at: $screenshotStartTime")
                
                val screenshotData = captureScreenshot()
                
                val screenshotEndTime = System.currentTimeMillis()
                val screenshotDuration = screenshotEndTime - screenshotStartTime
                Log.d("TIMING_DEBUG", "Screenshot capture completed in: ${screenshotDuration}ms")
                
                withContext(Dispatchers.Main) {
                    if (screenshotData != null && screenshotData.isNotEmpty()) {
                        Log.d("OcrManager", "Screenshot captured successfully, length: ${screenshotData.length}")
                        Log.d("OcrManager", "Screenshot hash: ${screenshotData.hashCode()}")
                        
                        // Clear cache AFTER successful screenshot capture (not before)
                        // This prevents interference with OnePlus fast capture process
                        clearCache()
                        Log.d("OcrManager", "Cache cleared after successful screenshot capture")
                        
                        // Debug logging for device-specific issues
                        Log.d("OCR_DEBUG", "Base64 length: ${screenshotData.length}")
                        Log.d("OCR_DEBUG", "Base64 start: ${screenshotData.take(50)}")
                        Log.d("OCR_DEBUG", "Device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
                        
                        // Check image format
                        when {
                            screenshotData.startsWith("/9j/") -> Log.d("OCR_DEBUG", "Format: JPEG")
                            screenshotData.startsWith("iVBORw0KGgo") -> Log.d("OCR_DEBUG", "Format: PNG")
                            screenshotData.startsWith("AAAAIGZ0eXB") -> Log.e("OCR_DEBUG", "Format: HEIC/HEIF - May cause backend issues!")
                            else -> Log.w("OCR_DEBUG", "Format: Unknown - First chars: ${screenshotData.take(20)}")
                        }
                        
                        // Report successful screenshot capture with timing
                        val timing = mapOf(
                            "screenshot_capture" to screenshotDuration,
                            "total_so_far" to screenshotDuration
                        )
                        com.satyadarshini.app.utils.ErrorReporter.reportOcrSuccess(context, timing)
                        
                        cb.onSuccess(screenshotData, type)
                    } else {
                        Log.e("OcrManager", "Screenshot capture failed - accessibility service may not be working properly")
                        
                        // Report screenshot failure with timing
                        val timing = mapOf("screenshot_timeout" to screenshotDuration)
                        com.satyadarshini.app.utils.ErrorReporter.reportOcrFailure(
                            context, 
                            "Screenshot capture timeout after ${screenshotDuration}ms", 
                            timing
                        )
                        
                        cb.onError("Screenshot capture failed. Please check if accessibility service is enabled and working properly.", type)
                    }
                }
            } catch (e: Exception) {
                Log.e("OcrManager", "Error in screenshot capture", e)
                withContext(Dispatchers.Main) {
                    cb.onError("Screenshot error: ${e.message}", type)
                }
            }
        }
    }
    
    private fun clearCache() {
        // Check if cache clearing should be disabled for this device
        if (com.satyadarshini.app.utils.DeviceUtils.shouldDisableCacheClearing()) {
            Log.w("OcrManager", "Cache clearing disabled for this device to prevent timing issues")
            return
        }
        
        // Use CacheManager to clear all caches for compatible devices
        com.satyadarshini.app.utils.CacheManager.clearOcrCaches()
        Log.d("OcrManager", "Cache cleared after successful screenshot capture")
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        return try {
            val service = OverlayAccessibilityService.getInstance()
            service != null
        } catch (e: Exception) {
            Log.e("OcrManager", "Error checking service", e)
            false
        }
    }

    private suspend fun captureScreenshot(): String? {
        return withContext(Dispatchers.IO) {
            try {
                Log.d("OcrManager", "Starting screenshot capture...")
                
                val service = OverlayAccessibilityService.getInstance()
                if (service == null) {
                    Log.e("OcrManager", "Accessibility service instance is null - cannot capture screenshot")
                    return@withContext null
                }

                var result: String? = null
                val latch = CountDownLatch(1)
                
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Log.d("OcrManager", "Using Android R+ screenshot API")
                    service.captureScreenshot { screenshotData ->
                        Log.d("OcrManager", "Screenshot callback: ${if (screenshotData != null) "SUCCESS (${screenshotData.length})" else "NULL"}")
                        result = screenshotData
                        latch.countDown()
                    }
                } else {
                    Log.d("OcrManager", "Using fallback for older Android")
                    service.captureScreenshotFallback { screenshotData ->
                        Log.d("OcrManager", "Fallback callback: ${if (screenshotData != null) "SUCCESS" else "NULL"}")
                        result = screenshotData
                        latch.countDown()
                    }
                }
                
                // Wait for screenshot capture (max 20 seconds - increased for OnePlus devices)
                val completed = latch.await(20, TimeUnit.SECONDS)
                
                if (!completed) {
                    Log.e("OcrManager", "Screenshot capture timed out after 20 seconds")
                    Log.e("TIMING_DEBUG", "Screenshot timeout - device may be slow or accessibility service issues")
                    return@withContext null
                }
                
                if (result == null) {
                    Log.e("OcrManager", "Screenshot capture returned null")
                }
                
                return@withContext result
                
            } catch (e: Exception) {
                Log.e("OcrManager", "Exception during screenshot capture", e)
                return@withContext null
            }
        }
    }

    private fun createMockScreenshotData(): String? {
        Log.e("OcrManager", "Screenshot capture failed - cannot proceed with OCR")
        // Return null instead of mock data to prevent cached responses
        return null
    }
}
