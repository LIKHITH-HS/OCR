package com.satyadarshini.app.utils

import android.util.Log
import com.satyadarshini.app.network.BackendRepository

/**
 * Utility class to manage caching across the application
 */
object CacheManager {
    private const val TAG = "CacheManager"
    
    /**
     * Clear all application caches to ensure fresh data
     */
    fun clearAllCaches() {
        try {
            Log.d(TAG, "Clearing all application caches")
            
            // Clear backend repository cache
            BackendRepository.clearCache()
            
            // Force garbage collection to free up memory
            System.gc()
            
            Log.d(TAG, "All caches cleared successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing caches", e)
        }
    }
    
    /**
     * Clear caches before OCR operation
     */
    fun clearOcrCaches() {
        try {
            Log.d(TAG, "Clearing OCR-related caches")
            
            // Clear backend repository cache
            BackendRepository.clearCache()
            
            Log.d(TAG, "OCR caches cleared successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing OCR caches", e)
        }
    }
}