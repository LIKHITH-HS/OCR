package com.satyadarshini.app.utils

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

object ImageStorageHelper {
    
    private const val TAG = "ImageStorageHelper"
    private const val TEMP_DIR = "temp_ocr"
    private const val PERMANENT_DIR = "saved_screenshots"
    
    /**
     * Save image temporarily for OCR processing
     */
    fun saveTemporaryImage(context: Context, bitmap: Bitmap, prefix: String): File? {
        return try {
            val tempDir = File(context.cacheDir, TEMP_DIR)
            if (!tempDir.exists()) {
                tempDir.mkdirs()
            }
            
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val fileName = "${prefix}_${timestamp}.png"
            val file = File(tempDir, fileName)
            
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            
            Log.d(TAG, "Temporary image saved: ${file.absolutePath}")
            file
        } catch (e: Exception) {
            Log.e(TAG, "Error saving temporary image", e)
            null
        }
    }
    
    /**
     * Save image permanently to app's private storage
     */
    fun savePermanentImage(context: Context, bitmap: Bitmap, prefix: String): File? {
        return try {
            val permanentDir = File(context.filesDir, PERMANENT_DIR)
            if (!permanentDir.exists()) {
                permanentDir.mkdirs()
            }
            
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val fileName = "${prefix}_${timestamp}.png"
            val file = File(permanentDir, fileName)
            
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 90, out)
            }
            
            Log.d(TAG, "Permanent image saved: ${file.absolutePath}")
            file
        } catch (e: Exception) {
            Log.e(TAG, "Error saving permanent image", e)
            null
        }
    }
    
    /**
     * Clean up temporary images older than specified minutes
     */
    fun cleanupTemporaryImages(context: Context, olderThanMinutes: Int = 30) {
        try {
            val tempDir = File(context.cacheDir, TEMP_DIR)
            if (!tempDir.exists()) return
            
            val cutoffTime = System.currentTimeMillis() - (olderThanMinutes * 60 * 1000)
            var deletedCount = 0
            
            tempDir.listFiles()?.forEach { file ->
                if (file.lastModified() < cutoffTime) {
                    if (file.delete()) {
                        deletedCount++
                        Log.d(TAG, "Deleted old temp file: ${file.name}")
                    }
                }
            }
            
            Log.d(TAG, "Cleanup completed: $deletedCount files deleted")
        } catch (e: Exception) {
            Log.e(TAG, "Error during cleanup", e)
        }
    }
    
    /**
     * Delete specific temporary file
     */
    fun deleteTemporaryFile(file: File?): Boolean {
        return try {
            if (file?.exists() == true) {
                val deleted = file.delete()
                Log.d(TAG, "Temp file deleted: ${file.name} - $deleted")
                deleted
            } else {
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting temp file", e)
            false
        }
    }
    
    /**
     * Get list of saved screenshots
     */
    fun getSavedScreenshots(context: Context): List<File> {
        return try {
            val permanentDir = File(context.filesDir, PERMANENT_DIR)
            if (!permanentDir.exists()) return emptyList()
            
            permanentDir.listFiles()?.filter { it.isFile && it.name.endsWith(".png") }
                ?.sortedByDescending { it.lastModified() } ?: emptyList()
        } catch (e: Exception) {
            Log.e(TAG, "Error getting saved screenshots", e)
            emptyList()
        }
    }
    
    /**
     * Get temporary directory size in MB
     */
    fun getTempDirectorySize(context: Context): Double {
        return try {
            val tempDir = File(context.cacheDir, TEMP_DIR)
            if (!tempDir.exists()) return 0.0
            
            var totalSize = 0L
            tempDir.listFiles()?.forEach { file ->
                totalSize += file.length()
            }
            
            totalSize / (1024.0 * 1024.0) // Convert to MB
        } catch (e: Exception) {
            Log.e(TAG, "Error calculating temp directory size", e)
            0.0
        }
    }
}
