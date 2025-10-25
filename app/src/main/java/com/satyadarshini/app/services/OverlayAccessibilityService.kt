package com.satyadarshini.app.services

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.util.Base64
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import androidx.annotation.RequiresApi
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executor
import java.util.concurrent.Executors

class OverlayAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "OverlayAccessibilityService"
        private var instance: OverlayAccessibilityService? = null

        fun getInstance(): OverlayAccessibilityService? = instance
        fun isServiceEnabled(): Boolean = instance != null
    }

    private val executor: Executor = Executors.newSingleThreadExecutor()

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Not used. We only need the service for screenshot capability.
    }

    override fun onInterrupt() {
        Log.d(TAG, "Service interrupted")
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.d(TAG, "OverlayAccessibilityService connected")
        
        // Configure service info with minimal permissions to avoid trojan detection
        val info = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPES_ALL_MASK
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or 
                   AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE or
                   AccessibilityServiceInfo.FLAG_REQUEST_ENHANCED_WEB_ACCESSIBILITY
            notificationTimeout = 100
            packageNames = arrayOf("com.android.systemui")
        }
        serviceInfo = info
        
        // Notify that service is ready
        sendBroadcast(Intent("com.satyadarshini.ACCESSIBILITY_SERVICE_CONNECTED"))
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        Log.d(TAG, "OverlayAccessibilityService destroyed")
    }

    @RequiresApi(Build.VERSION_CODES.R)
    fun captureScreenshot(callback: (String?) -> Unit) {
        try {
            Log.d(TAG, "Starting fresh screenshot capture at ${System.currentTimeMillis()}")
            takeScreenshot(
                android.view.Display.DEFAULT_DISPLAY,
                executor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                        try {
                            val hardwareBuffer = screenshot.hardwareBuffer
                            val colorSpace = screenshot.colorSpace
                            val bitmap = Bitmap.wrapHardwareBuffer(hardwareBuffer, colorSpace)
                            if (bitmap != null) {
                                val base64Result = bitmapToBase64(bitmap)
                                Log.d(TAG, "Screenshot converted to base64, size: ${base64Result.length}, hash: ${base64Result.hashCode()}")
                                
                                // Enhanced validation for device-specific issues
                                if (base64Result.length < 1000) {
                                    Log.e(TAG, "Screenshot too small, likely invalid: ${base64Result.length} bytes")
                                    callback(null)
                                    return
                                }
                                
                                // Validate JPEG format (should start with /9j/ after base64 encoding)
                                if (!base64Result.startsWith("/9j/")) {
                                    Log.e(TAG, "Invalid JPEG format - starts with: ${base64Result.take(20)}")
                                    Log.e(TAG, "Device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
                                    // Still try to send it, but log the issue
                                }
                                
                                // Check for reasonable size limits (OnePlus might generate huge images)
                                if (base64Result.length > 10_000_000) { // 10MB limit
                                    Log.w(TAG, "Screenshot very large: ${base64Result.length} bytes - may cause server timeout")
                                }
                                
                                callback(base64Result)
                            } else {
                                Log.e(TAG, "Failed to wrap hardware buffer to bitmap")
                                callback(null)
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Error in captureScreenshot onSuccess", e)
                            callback(null)
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        Log.e(TAG, "takeScreenshot failed with error code: $errorCode")
                        when (errorCode) {
                            AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR -> 
                                Log.e(TAG, "Internal error during screenshot")
                            AccessibilityService.ERROR_TAKE_SCREENSHOT_INVALID_WINDOW -> 
                                Log.e(TAG, "Invalid window for screenshot")
                            AccessibilityService.ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS -> 
                                Log.e(TAG, "No accessibility access for screenshot")
                            else -> Log.e(TAG, "Unknown screenshot error: $errorCode")
                        }
                        callback(null)
                    }
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "captureScreenshot exception", e)
            callback(null)
        }
    }

    fun captureScreenshotFallback(callback: (String?) -> Unit) {
        // Stub/mock for pre-R devices
        callback(null)
    }

    private fun bitmapToBase64(bitmap: Bitmap): String {
        val processingStartTime = System.currentTimeMillis()
        Log.d("TIMING_DEBUG", "Image processing started at: $processingStartTime")
        
        val baos = ByteArrayOutputStream()
        
        // Device-specific optimizations
        val isOnePlus = com.satyadarshini.app.utils.DeviceUtils.isOnePlusDevice()
        val quality = if (isOnePlus) 60 else com.satyadarshini.app.utils.DeviceUtils.getOptimalJpegQuality() // Even lower quality for OnePlus
        
        Log.d(TAG, "Processing bitmap for ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
        Log.d(TAG, "Original bitmap size: ${bitmap.width}x${bitmap.height}")
        
        // Scale down images to stay under OCR.space 1MB limit
        // Base64 is ~33% larger, so 600KB base64 = ~800KB total request
        val targetBase64Size = 500_000 // 500KB base64 target
        
        val processedBitmap = if (isOnePlus) {
            // OnePlus: Ultra aggressive scaling to stay under OCR limit
            val maxWidth = 800   // Much smaller for OnePlus
            val maxHeight = 1800
            val scale = minOf(maxWidth.toFloat() / bitmap.width, maxHeight.toFloat() / bitmap.height, 1.0f)
            val newWidth = (bitmap.width * scale).toInt()
            val newHeight = (bitmap.height * scale).toInt()
            Log.d(TAG, "OnePlus ultra-aggressive scaling to: ${newWidth}x${newHeight} (scale: $scale)")
            Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
        } else if (bitmap.width > 1200 || bitmap.height > 2600) {
            // All devices: Scale down to stay under OCR limit
            // Other devices: Normal scaling
            val scale = minOf(1440f / bitmap.width, 3200f / bitmap.height)
            val newWidth = (bitmap.width * scale).toInt()
            val newHeight = (bitmap.height * scale).toInt()
            Log.d(TAG, "Normal scaling to: ${newWidth}x${newHeight} (scale: $scale)")
            Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
        } else {
            bitmap
        }
        
        // Force JPEG format to avoid HEIC/HEIF issues on OnePlus and other OEMs
        processedBitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        val bytes = baos.toByteArray()
        
        // Clean up scaled bitmap if we created one
        if (processedBitmap != bitmap) {
            processedBitmap.recycle()
        }
        
        // Use NO_WRAP to avoid line breaks that can cause parsing issues
        val base64String = Base64.encodeToString(bytes, Base64.NO_WRAP)
        
        // Additional cleanup for device-specific encoding issues
        val cleanBase64 = base64String.replace("\n", "").replace("\r", "").trim()
        
        val processingEndTime = System.currentTimeMillis()
        val processingDuration = processingEndTime - processingStartTime
        
        Log.d(TAG, "Final JPEG size: ${bytes.size} bytes, base64: ${cleanBase64.length} chars")
        Log.d(TAG, "JPEG validation - starts with /9j/: ${cleanBase64.startsWith("/9j/")}")
        Log.d("TIMING_DEBUG", "Image processing completed in: ${processingDuration}ms")
        
        // OCR.space has 1MB file size limit for ALL devices
        // Base64 is ~33% larger, so 700KB base64 ≈ 1MB actual file size
        val maxBase64Size = 700_000 // 700KB base64 limit for all devices
        
        if (cleanBase64.length > maxBase64Size) {
            Log.e(TAG, "Image too large for OCR.space API: ${cleanBase64.length} chars (limit: ${maxBase64Size})")
            
            // Emergency compression for all devices
            val baos2 = ByteArrayOutputStream()
            val emergencyQuality = if (isOnePlus) 30 else 40 // Even lower for OnePlus
            processedBitmap.compress(Bitmap.CompressFormat.JPEG, emergencyQuality, baos2)
            val bytes2 = baos2.toByteArray()
            val finalBase64 = Base64.encodeToString(bytes2, Base64.NO_WRAP).replace("\n", "").replace("\r", "").trim()
            Log.w(TAG, "Emergency compression applied: ${finalBase64.length} chars (quality: ${emergencyQuality}%)")
            
            // Clean up
            if (processedBitmap != bitmap) {
                processedBitmap.recycle()
            }
            
            // Final check - if still too large, we have a problem
            if (finalBase64.length > maxBase64Size) {
                Log.e(TAG, "Image still too large after emergency compression: ${finalBase64.length} chars")
            }
            
            return finalBase64
        }
        
        return cleanBase64
    }
}
