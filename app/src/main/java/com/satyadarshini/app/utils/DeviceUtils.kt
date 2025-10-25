package com.satyadarshini.app.utils

import android.os.Build
import android.util.Log

/**
 * Utility class for device-specific optimizations
 */
object DeviceUtils {
    private const val TAG = "DeviceUtils"
    
    // Debug flag to simulate OnePlus behavior on any device
    private var SIMULATE_ONEPLUS = false
    
    /**
     * Check if current device is OnePlus (or simulating OnePlus)
     */
    fun isOnePlusDevice(): Boolean {
        val realOnePlus = Build.MANUFACTURER.equals("OnePlus", ignoreCase = true)
        val simulated = SIMULATE_ONEPLUS
        
        if (simulated && !realOnePlus) {
            Log.w(TAG, "Simulating OnePlus behavior on ${Build.MANUFACTURER} ${Build.MODEL}")
        }
        
        return realOnePlus || simulated
    }
    
    /**
     * Enable OnePlus simulation for testing (call this from debug menu)
     */
    fun enableOnePlusSimulation() {
        SIMULATE_ONEPLUS = true
        Log.w(TAG, "OnePlus simulation ENABLED - device will behave like OnePlus 10T")
    }
    
    /**
     * Disable OnePlus simulation
     */
    fun disableOnePlusSimulation() {
        SIMULATE_ONEPLUS = false
        Log.i(TAG, "OnePlus simulation DISABLED - device will use normal behavior")
    }
    

    
    /**
     * Check if cache clearing should be disabled for this device
     * OnePlus devices have timing issues with aggressive cache clearing
     */
    fun shouldDisableCacheClearing(): Boolean {
        val disable = isOnePlusDevice()
        if (disable) {
            Log.w(TAG, "Cache clearing disabled for ${Build.MANUFACTURER} ${Build.MODEL}")
        }
        return disable
    }
    
    /**
     * Get device-specific JPEG quality for image compression
     */
    fun getOptimalJpegQuality(): Int {
        return when {
            isOnePlusDevice() -> 75 // Lower quality for OnePlus to reduce size
            else -> 90 // Standard quality for other devices
        }
    }
    
    /**
     * Check if image should be scaled down for this device
     */
    fun shouldScaleDownImage(width: Int, height: Int): Boolean {
        // OnePlus often produces very large screenshots
        return isOnePlusDevice() && (width > 1440 || height > 3200)
    }
}