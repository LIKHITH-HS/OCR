package com.satyadarshini.app.utils

import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast

/**
 * Simple log sharing utility for clients
 */
object LogSharer {
    
    /**
     * Share error logs via email/messaging apps
     */
    fun shareErrorLogs(context: Context) {
        try {
            val logFile = ErrorReporter.getErrorLogFile(context)
            
            if (logFile == null || !logFile.exists()) {
                Toast.makeText(context, "No error logs found", Toast.LENGTH_SHORT).show()
                return
            }
            
            val logContent = logFile.readText()
            val deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})"
            
            val shareText = """
                OCR Error Report for $deviceInfo
                
                $logContent
                
                Please send this to the developer for assistance.
            """.trimIndent()
            
            val shareIntent = Intent().apply {
                action = Intent.ACTION_SEND
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareText)
                putExtra(Intent.EXTRA_SUBJECT, "OCR Error Report - $deviceInfo")
            }
            
            context.startActivity(Intent.createChooser(shareIntent, "Share Error Report"))
            
        } catch (e: Exception) {
            Toast.makeText(context, "Failed to share logs: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
    
    /**
     * Show simple instructions for sharing logs
     */
    fun showLogSharingInstructions(context: Context) {
        Toast.makeText(
            context, 
            "If OCR fails repeatedly, use 'Share Error Report' to send logs to developer", 
            Toast.LENGTH_LONG
        ).show()
    }
}