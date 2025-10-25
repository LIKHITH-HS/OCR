package com.satyadarshini.app.utils

import android.content.Context
import android.content.Intent
import android.content.ComponentName
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.satyadarshini.app.services.OverlayAccessibilityService

object PermissionHelper {
    
    /**
     * Check if overlay permission is granted
     */
    fun hasOverlayPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }
    
    /**
     * Request overlay permission
     */
    fun requestOverlayPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            ContextCompat.startActivity(context, intent, null)
        }
    }
    
    /**
     * Check if accessibility service is enabled
     */
    fun hasAccessibilityPermission(context: Context): Boolean {
        val accessibilityEnabled = Settings.Secure.getInt(
            context.contentResolver,
            Settings.Secure.ACCESSIBILITY_ENABLED,
            0
        )
        
        android.util.Log.d("PermissionHelper", "Accessibility enabled: $accessibilityEnabled")
        
        if (accessibilityEnabled == 1) {
            val services = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            )
            android.util.Log.d("PermissionHelper", "Enabled services: $services")
            
            if (services.isNullOrEmpty()) return false

            // Build the exact flattened component name for this build variant
            val component = ComponentName(context, OverlayAccessibilityService::class.java)
            val flattened = component.flattenToString()
            android.util.Log.d("PermissionHelper", "Looking for component: $flattened")

            val found = services.split(":").any { enabled ->
                android.util.Log.d("PermissionHelper", "Checking service: $enabled")
                enabled.equals(flattened, ignoreCase = true) ||
                // Fallback: some OEMs store only class name
                enabled.contains(OverlayAccessibilityService::class.java.simpleName, ignoreCase = true)
            }
            
            android.util.Log.d("PermissionHelper", "Service found: $found")
            
            // Also check if service instance is connected
            val instanceConnected = OverlayAccessibilityService.isServiceEnabled()
            android.util.Log.d("PermissionHelper", "Service instance connected: $instanceConnected")
            
            return found || instanceConnected
        }
        
        return false
    }
    
    /**
     * Request accessibility service permission
     */
    fun requestAccessibilityPermission(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        ContextCompat.startActivity(context, intent, null)
    }
}
