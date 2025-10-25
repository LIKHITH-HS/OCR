package com.satyadarshini.app.utils

import android.content.Context
import android.os.Build
import android.util.Log
import android.widget.Toast
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

/**
 * Automatic error reporting for OnePlus and other device issues
 */
object ErrorReporter {
    private const val TAG = "ErrorReporter"
    private const val LOG_FILE = "ocr_errors.log"
    
    /**
     * Report OCR failure with device-specific information
     */
    fun reportOcrFailure(context: Context?, error: String, timing: Map<String, Long> = emptyMap()) {
        val deviceInfo = getDeviceInfo()
        val timingInfo = timing.entries.joinToString(", ") { "${it.key}: ${it.value}ms" }
        
        val errorReport = """
            |=== OCR ERROR REPORT ===
            |Time: ${getCurrentTimestamp()}
            |Device: ${deviceInfo.manufacturer} ${deviceInfo.model}
            |Android: ${deviceInfo.androidVersion}
            |Error: $error
            |Timing: $timingInfo
            |========================
        """.trimMargin()
        
        // Log to console
        Log.e(TAG, errorReport)
        
        // Save to file for later retrieval (only if context available)
        context?.let { saveErrorToFile(it, errorReport) }
        
        // Show user-friendly message based on device (only if context available)
        context?.let { showUserFriendlyError(it, deviceInfo, error) }
    }
    
    /**
     * Report successful OCR with performance metrics
     */
    fun reportOcrSuccess(context: Context?, timing: Map<String, Long>) {
        val deviceInfo = getDeviceInfo()
        val timingInfo = timing.entries.joinToString(", ") { "${it.key}: ${it.value}ms" }
        
        val successReport = """
            |=== OCR SUCCESS REPORT ===
            |Time: ${getCurrentTimestamp()}
            |Device: ${deviceInfo.manufacturer} ${deviceInfo.model}
            |Timing: $timingInfo
            |==========================
        """.trimMargin()
        
        Log.i(TAG, successReport)
        context?.let { saveErrorToFile(it, successReport) }
    }
    
    private fun getDeviceInfo(): DeviceInfo {
        return DeviceInfo(
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            androidVersion = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        )
    }
    
    private fun getCurrentTimestamp(): String {
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
    }
    
    private fun saveErrorToFile(context: Context, report: String) {
        try {
            val file = File(context.filesDir, LOG_FILE)
            file.appendText("$report\n\n")
            Log.d(TAG, "Error report saved to: ${file.absolutePath}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save error report: ${e.message}")
        }
    }
    
    private fun showUserFriendlyError(context: Context, deviceInfo: DeviceInfo, error: String) {
        val message = when {
            deviceInfo.manufacturer.equals("OnePlus", ignoreCase = true) -> {
                when {
                    error.contains("timeout") -> "OnePlus screenshot taking longer than usual. Please try again."
                    error.contains("500") -> "OnePlus image processing issue. Try capturing a smaller area."
                    error.contains("large") -> "Image too large for OnePlus. Try capturing less content."
                    else -> "OnePlus-specific issue detected. Please try again or contact support."
                }
            }
            error.contains("timeout") -> "Screenshot capture timed out. Please try again."
            error.contains("500") -> "Server processing error. Please try again."
            error.contains("network") -> "Network connection issue. Check your internet."
            else -> "OCR processing failed. Please try again."
        }
        
        Toast.makeText(context, "❌ $message", Toast.LENGTH_LONG).show()
    }
    
    /**
     * Get error log file for sharing with developer
     */
    fun getErrorLogFile(context: Context): File? {
        val file = File(context.filesDir, LOG_FILE)
        return if (file.exists()) file else null
    }
    
    /**
     * Clear error logs
     */
    fun clearErrorLogs(context: Context) {
        try {
            val file = File(context.filesDir, LOG_FILE)
            if (file.exists()) {
                file.delete()
                Log.d(TAG, "Error logs cleared")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear error logs: ${e.message}")
        }
    }
    
    data class DeviceInfo(
        val manufacturer: String,
        val model: String,
        val androidVersion: String
    )
}