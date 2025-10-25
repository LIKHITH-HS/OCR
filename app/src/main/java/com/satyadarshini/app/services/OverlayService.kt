package com.satyadarshini.app.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.Toast
import com.satyadarshini.app.ocr.OcrManager
import com.satyadarshini.app.ocr.VerificationType
import com.satyadarshini.app.ui.crop.CropImageView
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.satyadarshini.app.MainActivity
import com.satyadarshini.app.R
import com.satyadarshini.app.utils.UrlUtils
import com.satyadarshini.app.utils.PermissionHelper
import com.satyadarshini.app.network.BackendRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.satyadarshini.app.network.BackendRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

class OverlayService : Service() {

    companion object {
        private const val TAG = "OverlayService"
        private const val NOTIFICATION_ID = 1
        private const val CHANNEL_ID = "overlay_service_channel"
        
        @Volatile
        private var isRunning = false
        
        fun startService(context: Context) {
            val intent = Intent(context, OverlayService::class.java).apply {
                action = "START_OVERLAY"
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
        
        fun stopService(context: Context) {
            try {
                val intent = Intent(context, OverlayService::class.java)
                context.stopService(intent)
                Log.d(TAG, "Stopping overlay service")
            } catch (e: Exception) {
                Log.e(TAG, "Error stopping service", e)
            }
        }
    }

    private fun setupDragAndIdle() {
        floatingView?.setOnTouchListener { v, event ->
            try {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        cancelIdle()
                        restoreActiveState()
                        isDragging = false
                        initialX = overlayParams?.x ?: 0
                        initialY = overlayParams?.y ?: 0
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - initialTouchX).toInt()
                        val dy = (event.rawY - initialTouchY).toInt()
                        if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                            isDragging = true
                        }
                        overlayParams?.let { p ->
                            p.x = (initialX + dx).coerceIn(edgeMargin, screenWidth - p.width - edgeMargin)
                            p.y = (initialY + dy).coerceIn(edgeMargin, screenHeight - p.height - edgeMargin)
                            windowManager?.updateViewLayout(floatingView, p)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        // If not dragged, treat as click
                        if (!isDragging) {
                            v.performClick()
                        }
                        scheduleIdle()
                        isDragging = false
                        true
                    }
                    else -> false
                }
            } catch (e: Exception) {
                Log.e(TAG, "Touch error", e)
                false
            }
        }
    }

    private fun scheduleIdle() {
        idleHandler.removeCallbacks(idleRunnable)
        idleHandler.postDelayed(idleRunnable, idleTimeoutMs)
    }

    private fun cancelIdle() {
        idleHandler.removeCallbacks(idleRunnable)
    }

    private fun restoreActiveState() {
        floatingView?.alpha = 1f
        floatingView?.scaleX = 1f
        floatingView?.scaleY = 1f
        if (isDocked) {
            overlayParams?.let { p ->
                // Bring fully on-screen near the edge it was docked to
                if (p.x < 0) {
                    p.x = edgeMargin
                } else if (p.x + p.width > screenWidth) {
                    p.x = screenWidth - p.width - edgeMargin
                }
                windowManager?.updateViewLayout(floatingView, p)
            }
            isDocked = false
        }
    }
    
    private var windowManager: WindowManager? = null
    private var floatingView: View? = null
    private var menuView: View? = null
    private var menuBackdropView: View? = null // Backdrop for tap-anywhere-to-close
    private var isMenuShowing = false
    private var backdropClickTime = 0L // Track backdrop clicks to prevent conflicts
    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var overlayParams: WindowManager.LayoutParams? = null
    private val idleHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val idleTimeoutMs = 30_000L
    private var isDragging = false
    private var isDocked = false
    private val touchSlop = 10
    private var screenWidth = 0
    private var screenHeight = 0
    private val edgeMargin = 12

    // AssistiveTouch UI component
    private lateinit var assistiveTouchUI: AssistiveTouchUI

    private val ocrManager by lazy { OcrManager(this) }
    private var cropDialogView: View? = null
    private var isCropDialogShowing = false
    private var manualInputView: View? = null
    private var isManualInputShowing = false
    private var resultsDialogView: View? = null
    private var isResultsDialogShowing = false
    private var progressDialogView: View? = null
    private var isProgressDialogShowing = false
    
    // Track menu state before screenshot
    private var wasMenuShowingBeforeScreenshot = false
    
    // Verification services - create fresh instances to avoid caching
    private fun getNewsVerificationService() = NewsVerificationService(this, ::showResultsDialog, ::showProgressDialog, ::hideProgressDialog)
    private fun getUrlVerificationService() = UrlVerificationService(this, ::showResultsDialog, ::showProgressDialog, ::hideProgressDialog)
    private fun getAdsVerificationService() = AdsVerificationService(this, ::showResultsDialog, ::showProgressDialog, ::hideProgressDialog)
    private fun getCompanyVerificationService() = CompanyVerificationService(this, ::showResultsDialog, ::showProgressDialog, ::hideProgressDialog)
    
    // Double-tap detection
    private var lastTapTime = 0L
    private var lastTapType: VerificationType? = null
    private val doubleTapTimeout = 300L

    // Menu auto-hide after inactivity (class scope)
    private val menuIdleHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val menuIdleTimeoutMs = 30_000L
    private val menuIdleRunnable = Runnable {
        try {
            if (isMenuShowing) {
                hideMenu()
            }
        } catch (e: Exception) {
            Log.e(TAG, "menuIdleRunnable error", e)
        }
    }

    private fun scheduleMenuAutoHide() {
        menuIdleHandler.removeCallbacks(menuIdleRunnable)
        menuIdleHandler.postDelayed(menuIdleRunnable, menuIdleTimeoutMs)
    }

    private fun cancelMenuAutoHide() {
        menuIdleHandler.removeCallbacks(menuIdleRunnable)
    }

    private val idleRunnable = Runnable {
        try {
            // Dim the bubble and snap to nearest horizontal edge
            floatingView?.alpha = 0.4f
            floatingView?.scaleX = 0.7f
            floatingView?.scaleY = 0.7f
            overlayParams?.let { p ->
                val onLeft = (p.x + p.width / 2) < (screenWidth / 2)
                val visible = (p.width * 0.22f).toInt().coerceAtLeast(24)
                val maxY = (screenHeight - p.height - edgeMargin)
                if (p.y > maxY) p.y = maxY
                if (p.y < edgeMargin) p.y = edgeMargin
                p.x = if (onLeft) {
                    -p.width + visible // keep small visible sliver
                } else {
                    screenWidth - visible
                }
                windowManager?.updateViewLayout(floatingView, p)
                isDocked = true
            }
        } catch (e: Exception) {
            Log.e(TAG, "idleRunnable error", e)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "onCreate")
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        
        // Initialize AssistiveTouchUI
        assistiveTouchUI = AssistiveTouchUI(this).apply {
            onButtonClick = { type -> 
                // Handle special case for COMPANY - single tap goes to manual input
                if (type == VerificationType.COMPANY) {
                    hideMenu()
                    showManualInput(type)
                } else {
                    // For other types, use double-tap logic
                    handleButtonTap(type)
                }
            }
            onHomeClick = { 
                assistiveTouchUI.hideMenu()
                openMainApp()
            }
            onMenuVisibilityChange = { isVisible -> 
                if (isVisible) {
                    scheduleMenuAutoHide()
                } else {
                    cancelMenuAutoHide()
                }
            }
            onShowMenu = { menu ->
                // Handle showing menu in WindowManager
                try {
                    isMenuShowing = true // Set state when menu is being shown
                    // First, create a backdrop view that captures taps anywhere to close menu
                    val backdropView = View(this@OverlayService).apply {
                        setBackgroundColor(0x00000000) // Transparent
                        setOnClickListener {
                            // Simple tap anywhere to close menu
                            if (isMenuShowing) {
                                backdropClickTime = System.currentTimeMillis() // Track click time
                                isMenuShowing = false
                                cancelMenuAutoHide()
                                assistiveTouchUI.hideMenu()
                            }
                        }
                    }
                    
                    val backdropParams = WindowManager.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT,
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        } else {
                            @Suppress("DEPRECATION")
                            WindowManager.LayoutParams.TYPE_PHONE
                        },
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                        PixelFormat.TRANSLUCENT
                    )
                    
                    // Add backdrop first
                    windowManager?.addView(backdropView, backdropParams)
                    menuBackdropView = backdropView
                    
                    val menuParams = WindowManager.LayoutParams(
                        420, // Updated menu size to match AssistiveTouchUI.MENU_SIZE
                        420,
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        } else {
                            @Suppress("DEPRECATION")
                            WindowManager.LayoutParams.TYPE_PHONE
                        },
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                        PixelFormat.TRANSLUCENT
                    ).apply {
                        gravity = Gravity.CENTER
                        // Center menu on screen like Apple's AssistiveTouch
                        x = 0
                        y = 0
                    }
                    
                    // Reset timer when the user interacts with the menu area
                    menu.setOnTouchListener { _, _ ->
                        scheduleMenuAutoHide()
                        false
                    }

                    windowManager?.addView(menu, menuParams)
                    menuView = menu
                    Log.d(TAG, "Menu shown via AssistiveTouchUI")
                    
                } catch (e: Exception) {
                    Log.e(TAG, "Error showing menu via callback", e)
                }
            }
            onHideMenu = { menu ->
                // Handle hiding menu from WindowManager
                try {
                    isMenuShowing = false // Clear state when menu is being hidden
                    
                    // Remove backdrop first
                    menuBackdropView?.let {
                        windowManager?.removeView(it)
                        menuBackdropView = null
                    }
                    
                    // Then remove menu
                    menu?.let {
                        windowManager?.removeView(it)
                        menuView = null
                        Log.d(TAG, "Menu hidden via AssistiveTouchUI")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error hiding menu via callback", e)
                }
            }
            shouldIgnoreButtonClick = {
                // Ignore button clicks for 200ms after backdrop click to prevent conflicts
                val timeSinceBackdropClick = System.currentTimeMillis() - backdropClickTime
                timeSinceBackdropClick < 200
            }
        }
        
        // Cache screen size
        try {
            val dm = resources.displayMetrics
            screenWidth = dm.widthPixels
            screenHeight = dm.heightPixels
        } catch (e: Exception) {
            Log.e(TAG, "Error reading display metrics", e)
        }
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "onStartCommand called with action: ${intent?.action}")
        
        try {
            startForegroundService()
            
            when (intent?.action) {
                "START_OVERLAY" -> {
                    Log.d(TAG, "ACTION_START_OVERLAY received")
                    if (checkOverlayPermission()) {
                        Log.d(TAG, "Permission granted, showing overlay")
                        showOverlay()
                    } else {
                        Log.d(TAG, "Permission not granted, requesting permission")
                        requestOverlayPermission()
                    }
                }
                "STOP_OVERLAY" -> {
                    Log.d(TAG, "ACTION_STOP_OVERLAY received")
                    removeFloatingView()
                    stopSelf()
                }
                else -> {
                    Log.d(TAG, "Default action, checking permission and showing overlay")
                    if (checkOverlayPermission()) {
                        showOverlay()
                    } else {
                        requestOverlayPermission()
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in onStartCommand", e)
        }
        
        return START_STICKY
    }

    private fun showOverlay() {
        if (isRunning) {
            Log.d(TAG, "Overlay already showing")
            return
        }

        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            createOverlayButton()
        }, 500)
    }
    
    private fun createOverlayButton() {
        try {
            Log.d(TAG, "Creating overlay button...")
            
            if (windowManager == null) {
                Log.e(TAG, "WindowManager is null, getting it again...")
                windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            }
            
            if (windowManager == null) {
                Log.e(TAG, "Still no WindowManager!")
                return
            }
            
            // Create polished AssistiveTouch button
            floatingView = assistiveTouchUI.createFloatingButton()

            Log.d(TAG, "Button created, creating window layout params...")
            
            val params = WindowManager.LayoutParams(
                160, // AssistiveTouchUI button size
                160,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                },
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = 50
                y = 200
            }

            Log.d(TAG, "Adding view to window manager...")
            
            overlayParams = params
            setupDragAndIdle()
            windowManager!!.addView(floatingView, overlayParams)
            scheduleIdle()
            isRunning = true
            
            Log.d(TAG, "Overlay shown successfully!")
            
        } catch (e: Exception) {
            Log.e(TAG, "Error creating overlay button", e)
            e.printStackTrace()
            isRunning = false
        }
    }

    private fun removeFloatingView() {
        try {
            hideMenu()
            hideProgressDialog() // Clean up progress dialog
            
            // Clean up backdrop if it exists
            menuBackdropView?.let {
                windowManager?.removeView(it)
                menuBackdropView = null
            }
            
            if (floatingView != null) {
                cancelIdle()
                windowManager?.removeView(floatingView)
                floatingView = null
                isRunning = false
                Log.d(TAG, "Floating view removed")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error removing floating view", e)
        }
    }

    private fun openMainApp() {
        try {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Error opening main app", e)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Overlay Service Channel",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Channel for overlay service notifications"
            }
            
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Satyadarshini Overlay Active")
            .setContentText("Tap to open app")
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    override fun onDestroy() {
        Log.d(TAG, "onDestroy")
        cancelIdle()
        assistiveTouchUI.cleanup() // Clean up AssistiveTouchUI resources
        removeFloatingView()
        super.onDestroy()
    }

    private fun startForegroundService() {
        try {
            val notification = createNotification()
            startForeground(NOTIFICATION_ID, notification)
            Log.d(TAG, "Foreground service started")
        } catch (e: Exception) {
            Log.e(TAG, "Error starting foreground service", e)
        }
    }

    private fun checkOverlayPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(this)
        } else {
            true
        }
    }

    private fun requestOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(intent)
        }
    }



    private fun showMenu() {
        // Menu visibility is now handled by AssistiveTouchUI internally
        // This method is kept for compatibility with other parts of the code
        Log.d(TAG, "Menu show request - handled by AssistiveTouchUI")
    }

    private fun hideMenu() {
        // Use AssistiveTouchUI's hideMenu function
        Log.d(TAG, "Menu hide request - calling AssistiveTouchUI.hideMenu()")
        
        if (isMenuShowing) {
            assistiveTouchUI.hideMenu()
            cancelMenuAutoHide()
            isMenuShowing = false
        }
    }



    private fun handleButtonTap(type: VerificationType) {
        val currentTime = System.currentTimeMillis()
        
        if (lastTapType == type && (currentTime - lastTapTime) < doubleTapTimeout) {
            // Double tap detected - show manual input
            Log.d(TAG, "Double tap detected for ${type.name} - showing manual input")
            hideMenu()
            showManualInput(type)
            lastTapTime = 0L // Reset to prevent triple tap
            lastTapType = null
        } else {
            // Single tap - delay to check for double tap
            Log.d(TAG, "Single tap for ${type.name} - waiting for potential double tap")
            lastTapTime = currentTime
            lastTapType = type
            
            // Schedule OCR start after double-tap timeout
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                // Only start OCR if no double tap occurred
                if (lastTapType == type && (System.currentTimeMillis() - lastTapTime) >= doubleTapTimeout) {
                    Log.d(TAG, "No double tap detected, starting OCR for ${type.name}")
                    hideMenu()
                    startOcr(type)
                    lastTapTime = 0L
                    lastTapType = null
                }
            }, doubleTapTimeout)
        }
    }

    private fun startOcr(type: VerificationType) {
        // Hide overlay elements during screenshot
        hideOverlayForScreenshot()
        
        // Add delay to ensure menu is fully hidden before screenshot
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            ocrManager.start(type, object : OcrManager.Callback {
                override fun onSuccess(base64Image: String, type: VerificationType) {
                    Log.d(TAG, "OCR screenshot captured for ${type.name}, showing crop dialog")
                    showCropDialog(base64Image, type)
                }

                override fun onError(message: String, type: VerificationType) {
                    Log.e(TAG, "OCR error for ${type.name}: $message")
                    // Restore overlay elements on error
                    showOverlayAfterScreenshot()
                }
            })
        }, 250) // 250ms delay to ensure menu animation completes (200ms + buffer)
    }

    private fun showCropDialog(base64Image: String, type: VerificationType) {
        if (isCropDialogShowing) {
            hideCropDialog()
        }

        try {
            Log.d(TAG, "Creating dialog for ${type.name}")
            
            // Decode image
            val bitmap = decodeBase64ToBitmap(base64Image)
            if (bitmap == null) {
                Toast.makeText(this, "❌ Failed to decode screenshot", Toast.LENGTH_SHORT).show()
                return
            }

            // For URL verification, try auto-detection first
            if (type == VerificationType.URL) {
                Log.d(TAG, "URL verification - attempting auto-detection")
                showUrlAutoDetectionDialog(bitmap, base64Image)
            } else {
                // For other types, show normal crop dialog
                cropDialogView = createCropDialogView(bitmap, type, base64Image)
                
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    } else {
                        @Suppress("DEPRECATION")
                        WindowManager.LayoutParams.TYPE_PHONE
                    },
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.CENTER
                }

                windowManager?.addView(cropDialogView, params)
                isCropDialogShowing = true
            }
            
            // Restore floating button after dialog is shown
            showOverlayAfterScreenshot()
            
            Log.d(TAG, "Dialog shown successfully for ${type.name}")
            
        } catch (e: Exception) {
            Log.e(TAG, "Error showing dialog", e)
            
            // Fallback: process without crop
            processCroppedImage(base64Image, type)
        }
    }

    private fun showUrlAutoDetectionDialog(bitmap: Bitmap, base64Image: String) {
        // Start OCR processing in background to detect URLs
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Log.d(TAG, "Starting auto URL detection...")
                
                // Process full image with OCR to detect URLs
                val repository = BackendRepository()
                val ocrResult = repository.processScreenshot(base64Image, "link")
                
                withContext(Dispatchers.Main) {
                    if (ocrResult.isSuccess) {
                        val ocrResponse = ocrResult.getOrNull()
                        val extractedText = ocrResponse?.extracted_text ?: ""
                        
                        // Try to extract URL from the text
                        val detectedUrl = UrlUtils.extractUrl(extractedText)
                        
                        if (detectedUrl != null) {
                            Log.d(TAG, "Auto-detected URL: $detectedUrl")
                            showUrlConfirmationDialog(bitmap, detectedUrl, base64Image)
                        } else {
                            Log.d(TAG, "No URL detected, showing crop dialog")
                            // No URL found, show crop dialog as fallback
                            cropDialogView = createCropDialogView(bitmap, VerificationType.URL, base64Image)
                            showCropDialogWindow()
                        }
                    } else {
                        Log.e(TAG, "OCR failed for auto-detection, showing crop dialog")
                        // OCR failed, show crop dialog as fallback
                        cropDialogView = createCropDialogView(bitmap, VerificationType.URL, base64Image)
                        showCropDialogWindow()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in auto URL detection", e)
                withContext(Dispatchers.Main) {
                    // Error occurred, show crop dialog as fallback
                    cropDialogView = createCropDialogView(bitmap, VerificationType.URL, base64Image)
                    showCropDialogWindow()
                }
            }
        }
    }
    
    private fun showUrlConfirmationDialog(bitmap: Bitmap, detectedUrl: String, base64Image: String) {
        cropDialogView = createUrlConfirmationView(bitmap, detectedUrl, base64Image)
        showCropDialogWindow()
    }
    
    private fun showCropDialogWindow() {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        windowManager?.addView(cropDialogView, params)
        isCropDialogShowing = true
    }

    private fun hideCropDialog() {
        if (!isCropDialogShowing) return
        
        try {
            cropDialogView?.let { view ->
                windowManager?.removeView(view)
                cropDialogView = null
                isCropDialogShowing = false
                Log.d(TAG, "Crop dialog hidden")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error hiding crop dialog", e)
        }
    }

    private fun createCropDialogView(bitmap: Bitmap, type: VerificationType, originalBase64: String): View {
        return android.widget.FrameLayout(this).apply {
            // Full screen background
            setBackgroundColor(0xE6000000.toInt()) // Semi-transparent black
            setPadding(16, 40, 16, 16) // Top padding for status bar
            
            // Main content container
            addView(android.widget.LinearLayout(this@OverlayService).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                layoutParams = android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                )
                
                // Title bar
                addView(android.widget.LinearLayout(this@OverlayService).apply {
                    orientation = android.widget.LinearLayout.HORIZONTAL
                    setPadding(16, 12, 16, 12)
                    background = android.graphics.drawable.GradientDrawable().apply {
                        setColor(0xFF2C2C2C.toInt())
                        cornerRadii = floatArrayOf(16f, 16f, 16f, 16f, 0f, 0f, 0f, 0f)
                        setStroke(2, getTypeColor(type))
                    }
                    
                    // Title
                    addView(android.widget.TextView(this@OverlayService).apply {
                        text = "Select Text Area - ${type.name}"
                        textSize = 16f
                        setTextColor(0xFFFFFFFF.toInt())
                        layoutParams = android.widget.LinearLayout.LayoutParams(
                            0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                        )
                    })
                    
                    // Close button
                    addView(android.widget.TextView(this@OverlayService).apply {
                        text = "✕"
                        textSize = 18f
                        setTextColor(0xFFFFFFFF.toInt())
                        setPadding(12, 8, 12, 8)
                        background = android.graphics.drawable.GradientDrawable().apply {
                            setColor(0xFF666666.toInt())
                            cornerRadius = 6f
                        }
                        setOnClickListener {
                            hideCropDialog()
                        }
                    })
                })
                
                // Crop view container
                addView(android.widget.FrameLayout(this@OverlayService).apply {
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                        0,
                        1f
                    )
                    background = android.graphics.drawable.GradientDrawable().apply {
                        setColor(0xFF1A1A1A.toInt())
                        setStroke(2, getTypeColor(type))
                    }
                    
                    // Crop view
                    val cropView = CropImageView(this@OverlayService).apply {
                        layoutParams = android.widget.FrameLayout.LayoutParams(
                            android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                            android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                        )
                        setImageBitmap(bitmap)
                    }
                    addView(cropView)
                    
                    // Add buttons overlay at bottom
                    addView(createCropButtonsLayout(cropView, type, originalBase64))
                })
            })
        }
    }

    private fun createUrlConfirmationView(bitmap: Bitmap, detectedUrl: String, originalBase64: String): View {
        return android.widget.FrameLayout(this).apply {
            // Full screen background
            setBackgroundColor(0xE6000000.toInt()) // Semi-transparent black
            setPadding(16, 40, 16, 16) // Top padding for status bar
            
            // Main content container
            addView(android.widget.LinearLayout(this@OverlayService).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                layoutParams = android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                )
                
                // Title bar
                addView(android.widget.LinearLayout(this@OverlayService).apply {
                    orientation = android.widget.LinearLayout.HORIZONTAL
                    setPadding(16, 12, 16, 12)
                    background = android.graphics.drawable.GradientDrawable().apply {
                        setColor(0xFF2C2C2C.toInt())
                        cornerRadii = floatArrayOf(16f, 16f, 16f, 16f, 0f, 0f, 0f, 0f)
                        setStroke(2, getTypeColor(VerificationType.URL))
                    }
                    
                    // Title
                    addView(android.widget.TextView(this@OverlayService).apply {
                        text = "🔍 URL Detected - Verify URL"
                        textSize = 16f
                        setTextColor(0xFFFFFFFF.toInt())
                        layoutParams = android.widget.LinearLayout.LayoutParams(
                            0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                        )
                    })
                    
                    // Close button
                    addView(android.widget.TextView(this@OverlayService).apply {
                        text = "✕"
                        textSize = 18f
                        setTextColor(0xFFFFFFFF.toInt())
                        setPadding(12, 8, 12, 8)
                        background = android.graphics.drawable.GradientDrawable().apply {
                            setColor(0xFF666666.toInt())
                            cornerRadius = 6f
                        }
                        setOnClickListener {
                            hideCropDialog()
                        }
                    })
                })
                
                // Content container
                addView(android.widget.LinearLayout(this@OverlayService).apply {
                    orientation = android.widget.LinearLayout.VERTICAL
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                        0,
                        1f
                    )
                    setPadding(20, 20, 20, 20)
                    background = android.graphics.drawable.GradientDrawable().apply {
                        setColor(0xFF1A1A1A.toInt())
                        setStroke(2, getTypeColor(VerificationType.URL))
                    }
                    
                    // Screenshot preview (smaller)
                    addView(android.widget.ImageView(this@OverlayService).apply {
                        setImageBitmap(bitmap)
                        scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                        layoutParams = android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                            300 // Fixed height for preview
                        ).apply {
                            bottomMargin = 20
                        }
                        background = android.graphics.drawable.GradientDrawable().apply {
                            setColor(0xFF000000.toInt())
                            cornerRadius = 8f
                        }
                    })
                    
                    // Detected URL section
                    addView(android.widget.TextView(this@OverlayService).apply {
                        text = "✅ Detected URL:"
                        textSize = 14f
                        setTextColor(0xFF4CAF50.toInt())
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setPadding(0, 0, 0, 8)
                    })
                    
                    addView(android.widget.TextView(this@OverlayService).apply {
                        text = detectedUrl
                        textSize = 16f
                        setTextColor(0xFFFFFFFF.toInt())
                        setPadding(16, 16, 16, 16)
                        background = android.graphics.drawable.GradientDrawable().apply {
                            setColor(0xFF2A2A2A.toInt())
                            cornerRadius = 8f
                            setStroke(1, 0xFF4CAF50.toInt())
                        }
                        layoutParams = android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            bottomMargin = 20
                        }
                    })
                    
                    // Instructions
                    addView(android.widget.TextView(this@OverlayService).apply {
                        text = "Click 'Verify URL' to check this URL for security threats, or 'Manual Crop' to select a different area."
                        textSize = 13f
                        setTextColor(0xFFCCCCCC.toInt())
                        layoutParams = android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            bottomMargin = 20
                        }
                    })
                    
                    // Buttons
                    addView(createUrlConfirmationButtons(detectedUrl, bitmap, originalBase64))
                })
            })
        }
    }
    
    private fun createUrlConfirmationButtons(detectedUrl: String, bitmap: Bitmap, originalBase64: String): View {
        return android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            
            // Verify URL button (primary)
            addView(android.widget.Button(this@OverlayService).apply {
                text = "🔍 Verify URL"
                textSize = 16f
                setTextColor(0xFFFFFFFF.toInt())
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(getTypeColor(VerificationType.URL))
                    cornerRadius = 12f
                }
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = 12
                }
                setOnClickListener {
                    hideCropDialog()
                    // Directly verify the detected URL
                    getUrlVerificationService().processUrlVerificationManual(detectedUrl)
                }
            })
            
            // Manual crop button (secondary)
            addView(android.widget.Button(this@OverlayService).apply {
                text = "✂️ Manual Crop"
                textSize = 14f
                setTextColor(0xFFFFFFFF.toInt())
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xFF666666.toInt())
                    cornerRadius = 12f
                }
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = 12
                }
                setOnClickListener {
                    // Hide current dialog and show crop dialog
                    hideCropDialog()
                    cropDialogView = createCropDialogView(bitmap, VerificationType.URL, originalBase64)
                    showCropDialogWindow()
                }
            })
            
            // Cancel button
            addView(android.widget.Button(this@OverlayService).apply {
                text = "Cancel"
                textSize = 14f
                setTextColor(0xFFCCCCCC.toInt())
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xFF333333.toInt())
                    cornerRadius = 12f
                }
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                )
                setOnClickListener {
                    hideCropDialog()
                }
            })
        }
    }

    private fun createCropButtonsLayout(cropView: CropImageView, type: VerificationType, originalBase64: String): View {
        return android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
            setPadding(16, 16, 16, 16)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xE6000000.toInt()) // Semi-transparent black
            }
            weightSum = 2f
            
            // Done button
            addView(android.widget.Button(this@OverlayService).apply {
                text = "Done"
                setBackgroundColor(getTypeColor(type))
                setTextColor(0xFFFFFFFF.toInt())
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply { marginEnd = 8 }
                setOnClickListener {
                    val croppedBitmap = cropView.getCroppedBitmap()
                    if (croppedBitmap != null) {
                        val croppedBase64 = bitmapToBase64(croppedBitmap)
                        hideCropDialog()
                        processCroppedImage(croppedBase64, type)
                    } else {
                        hideCropDialog()
                        processCroppedImage(originalBase64, type)
                    }
                }
            })
            
            // Cancel button
            addView(android.widget.Button(this@OverlayService).apply {
                text = "Cancel"
                setBackgroundColor(0xFF757575.toInt())
                setTextColor(0xFFFFFFFF.toInt())
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply { marginStart = 8 }
                setOnClickListener {
                    hideCropDialog()
                }
            })
        }
    }

    private fun processCroppedImage(base64Image: String, type: VerificationType) {
        Log.d(TAG, "Starting processCroppedImage for ${type.name}")
        Log.d(TAG, "Base64 image length: ${base64Image.length}")
        
        // Delegate to appropriate verification service
        when (type) {
            VerificationType.NEWS -> getNewsVerificationService().processNewsVerification(base64Image)
            VerificationType.URL -> getUrlVerificationService().processUrlVerification(base64Image)
            VerificationType.ADVERTISEMENT -> getAdsVerificationService().processAdsVerification(base64Image)
            VerificationType.COMPANY -> {
                // Company verification doesn't support OCR, show message
                hideProgressDialog()
                Toast.makeText(this, "Company verification requires manual input. Please use the manual input option.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun getTypeColor(type: VerificationType): Int {
        return when (type) {
            VerificationType.NEWS -> 0xFF4CAF50.toInt() // Green
            VerificationType.URL -> 0xFF2196F3.toInt()  // Blue
            VerificationType.ADVERTISEMENT -> 0xFFFF9800.toInt()  // Orange
            VerificationType.COMPANY -> 0xFF9C27B0.toInt() // Purple
        }
    }

    private fun decodeBase64ToBitmap(base64String: String): Bitmap? {
        return try {
            val decodedBytes = Base64.decode(base64String, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
        } catch (e: Exception) {
            Log.e(TAG, "Error decoding base64 to bitmap", e)
            null
        }
    }

    private fun bitmapToBase64(bitmap: Bitmap): String {
        val outputStream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
        val byteArray = outputStream.toByteArray()
        return Base64.encodeToString(byteArray, Base64.DEFAULT)
    }

    private fun showResultsDialog(
        type: VerificationType,
        status: String,
        extractedText: String,
        verificationResponse: String
    ) {
        if (isResultsDialogShowing) {
            hideResultsDialog()
        }

        try {
            Log.d(TAG, "Creating results dialog for ${type.name}")
            
            resultsDialogView = createResultsDialogView(type, status, extractedText, verificationResponse)
            
            val params = WindowManager.LayoutParams(
                (screenWidth * 0.7).toInt(), // Reduced from 0.9 to 0.7 for medium size
                (screenHeight * 0.6).toInt(), // Reduced from 0.8 to 0.6 for medium size
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                },
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
            }

            windowManager?.addView(resultsDialogView, params)
            isResultsDialogShowing = true
            
            Log.d(TAG, "Results dialog shown for ${type.name}")
            
        } catch (e: Exception) {
            Log.e(TAG, "Error showing results dialog", e)
            // Fallback to toast if dialog fails
            val message = "$status NEWS\nExtracted: ${extractedText.take(50)}...\n${verificationResponse.take(100)}..."
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun hideResultsDialog() {
        if (!isResultsDialogShowing) return
        
        try {
            resultsDialogView?.let { view ->
                windowManager?.removeView(view)
                resultsDialogView = null
                isResultsDialogShowing = false
                Log.d(TAG, "Results dialog hidden")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error hiding results dialog", e)
        }
    }

    private fun showProgressDialog(type: VerificationType, message: String) {
        if (isProgressDialogShowing) {
            hideProgressDialog()
        }

        try {
            Log.d(TAG, "Creating progress dialog for ${type.name}")
            
            progressDialogView = createProgressDialogView(type, message)
            
            val params = WindowManager.LayoutParams(
                (screenWidth * 0.6).toInt(), // Smaller than results dialog
                WindowManager.LayoutParams.WRAP_CONTENT,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                },
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
            }

            windowManager?.addView(progressDialogView, params)
            isProgressDialogShowing = true
            
            Log.d(TAG, "Progress dialog shown for ${type.name}")
            
        } catch (e: Exception) {
            Log.e(TAG, "Error showing progress dialog", e)
        }
    }

    private fun hideProgressDialog() {
        if (!isProgressDialogShowing) return
        
        try {
            progressDialogView?.let { view ->
                windowManager?.removeView(view)
                progressDialogView = null
                isProgressDialogShowing = false
                Log.d(TAG, "Progress dialog hidden")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error hiding progress dialog", e)
        }
    }

    private fun createProgressDialogView(type: VerificationType, message: String): View {
        return android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            gravity = Gravity.CENTER
            
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF1A1A1A.toInt())
                cornerRadius = 16f
                setStroke(1, getTypeColor(type))
            }
            
            // Progress icon/animation
            addView(android.widget.TextView(this@OverlayService).apply {
                text = "⏳"
                textSize = 32f
                gravity = Gravity.CENTER
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = 16
                }
            })
            
            // Progress message
            addView(android.widget.TextView(this@OverlayService).apply {
                text = message
                textSize = 14f
                setTextColor(0xFFFFFFFF.toInt())
                gravity = Gravity.CENTER
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = 16
                }
            })
            
            // Progress bar
            addView(android.widget.ProgressBar(this@OverlayService, null, android.R.attr.progressBarStyleHorizontal).apply {
                isIndeterminate = true
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    200, // Fixed width
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                )
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    progressDrawable?.colorFilter = android.graphics.BlendModeColorFilter(getTypeColor(type), android.graphics.BlendMode.SRC_IN)
                } else {
                    @Suppress("DEPRECATION")
                    progressDrawable?.setColorFilter(getTypeColor(type), android.graphics.PorterDuff.Mode.SRC_IN)
                }
            })
        }
    }

    private fun createResultsDialogView(
        type: VerificationType,
        @Suppress("UNUSED_PARAMETER") status: String,
        extractedText: String,
        verificationResponse: String
    ): View {
        return android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(20, 20, 20, 20)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF1A1A1A.toInt())
                cornerRadius = 20f
                setStroke(1, getTypeColor(type))
            }
            
            // Parse AI response
            val parsedResponse = parseAIResponse(verificationResponse)
            
            // Header with AI verdict (True Success / Fake Claim / etc.)
            addView(android.widget.TextView(this@OverlayService).apply {
                text = parsedResponse.header
                textSize = 18f
                setTextColor(getHeaderColor(parsedResponse.header))
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, 16)
                setTypeface(null, android.graphics.Typeface.BOLD)
            })
            
            // Content area in scrollable container
            addView(android.widget.ScrollView(this@OverlayService).apply {
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
                
                addView(android.widget.LinearLayout(this@OverlayService).apply {
                    orientation = android.widget.LinearLayout.VERTICAL
                    setPadding(0, 0, 0, 0)
                    
                    // Input Text Section
                    if (extractedText.isNotBlank()) {
                        addView(android.widget.TextView(this@OverlayService).apply {
                            text = "Input Text:"
                            textSize = 14f
                            setTextColor(0xFFCCCCCC.toInt())
                            setTypeface(null, android.graphics.Typeface.BOLD)
                            setPadding(0, 0, 0, 6)
                        })
                        
                        addView(android.widget.TextView(this@OverlayService).apply {
                            text = extractedText
                            textSize = 13f
                            setTextColor(0xFFE0E0E0.toInt())
                            setPadding(12, 12, 12, 12)
                            background = android.graphics.drawable.GradientDrawable().apply {
                                setColor(0xFF2A2A2A.toInt())
                                cornerRadius = 8f
                            }
                            layoutParams = android.widget.LinearLayout.LayoutParams(
                                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply {
                                bottomMargin = 16
                            }
                        })
                    }
                    
                    // Verdict Section
                    addView(android.widget.TextView(this@OverlayService).apply {
                        text = parsedResponse.verdict
                        textSize = 14f
                        setTextColor(0xFFE0E0E0.toInt())
                        setPadding(12, 12, 12, 12)
                        background = android.graphics.drawable.GradientDrawable().apply {
                            setColor(0xFF2A2A2A.toInt())
                            cornerRadius = 8f
                        }
                        layoutParams = android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            bottomMargin = 16
                        }
                    })
                    
                    // Expandable "Because" Section - DISABLED
                    // Because section parsing has been disabled per user request
                    
                    // Expandable "Sources" Section
                    if (parsedResponse.sources.isNotEmpty()) {
                        addView(createExpandableSourcesSection(parsedResponse.sources))
                    }
                })
            })
            
            // Close button
            addView(android.widget.Button(this@OverlayService).apply {
                text = "Close"
                textSize = 14f
                setTextColor(0xFFFFFFFF.toInt())
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(getTypeColor(type))
                    cornerRadius = 12f
                }
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = 16
                }
                setOnClickListener {
                    hideResultsDialog()
                }
            })
        }
    }

    private fun hideOverlayForScreenshot() {
        try {
            Log.d(TAG, "Hiding overlay elements for screenshot")
            
            // Store menu state and hide if showing
            wasMenuShowingBeforeScreenshot = isMenuShowing
            if (isMenuShowing) {
                assistiveTouchUI.hideMenu()
                Log.d(TAG, "Menu hidden for screenshot")
            }
            
            // Hide floating button temporarily
            floatingView?.visibility = View.GONE
            
        } catch (e: Exception) {
            Log.e(TAG, "Error hiding overlay for screenshot", e)
        }
    }

    private fun showOverlayAfterScreenshot() {
        try {
            Log.d(TAG, "Restoring overlay elements after screenshot")
            
            // Show floating button again
            floatingView?.visibility = View.VISIBLE
            
            // Don't restore menu automatically - let user open it manually if needed
            // This prevents the menu from popping back up after screenshot
            wasMenuShowingBeforeScreenshot = false
            
        } catch (e: Exception) {
            Log.e(TAG, "Error showing overlay after screenshot", e)
        }
    }

    private fun showManualInput(type: VerificationType) {
        if (isManualInputShowing) {
            hideManualInput()
        }

        try {
            Log.d(TAG, "Creating manual input dialog for ${type.name}")
            
            manualInputView = createManualInputView(type)
            
            val params = WindowManager.LayoutParams(
                (screenWidth * 0.85).toInt(),
                WindowManager.LayoutParams.WRAP_CONTENT,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                },
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
            }

            windowManager?.addView(manualInputView, params)
            isManualInputShowing = true
            
            Log.d(TAG, "Manual input dialog shown for ${type.name}")
            
        } catch (e: Exception) {
            Log.e(TAG, "Error showing manual input dialog", e)
            Toast.makeText(this, "❌ Input dialog error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun hideManualInput() {
        if (!isManualInputShowing) return
        
        try {
            manualInputView?.let { view ->
                windowManager?.removeView(view)
                manualInputView = null
                isManualInputShowing = false
                Log.d(TAG, "Manual input dialog hidden")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error hiding manual input dialog", e)
        }
    }

    private fun createManualInputView(type: VerificationType): View {
        return android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            
            // Background
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF2C2C2C.toInt()) // Dark gray
                cornerRadius = 16f
                setStroke(2, getTypeColor(type))
            }
            
            // Title
            addView(android.widget.TextView(this@OverlayService).apply {
                text = "Manual Input - ${type.name}"
                textSize = 18f
                setTextColor(0xFFFFFFFF.toInt())
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, 20)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            })
            
            // Input field
            val editText = android.widget.EditText(this@OverlayService).apply {
                hint = getInputHint(type)
                setHintTextColor(0xFF888888.toInt())
                setTextColor(0xFFFFFFFF.toInt())
                textSize = 16f
                setPadding(16, 16, 16, 16)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xFF1A1A1A.toInt())
                    cornerRadius = 8f
                    setStroke(1, 0xFF555555.toInt())
                }
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = 20
                }
                
                // Set input type based on verification type
                inputType = when (type) {
                    VerificationType.URL -> android.text.InputType.TYPE_TEXT_VARIATION_URI
                    else -> android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                }
            }
            addView(editText)
            
            // Buttons
            addView(createManualInputButtons(editText, type))
            
            // Auto-focus and show keyboard
            editText.requestFocus()
        }
    }

    private fun createManualInputButtons(editText: android.widget.EditText, type: VerificationType): View {
        return android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            weightSum = 2f
            
            // Submit button
            addView(android.widget.Button(this@OverlayService).apply {
                text = "Submit"
                setBackgroundColor(getTypeColor(type))
                setTextColor(0xFFFFFFFF.toInt())
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply { marginEnd = 8 }
                setOnClickListener {
                    val inputText = editText.text.toString().trim()
                    if (inputText.isNotEmpty()) {
                        hideManualInput()
                        processManualInput(inputText, type)
                    } else {
                        Toast.makeText(this@OverlayService, "❌ Please enter some text", Toast.LENGTH_SHORT).show()
                    }
                }
            })
            
            // Cancel button
            addView(android.widget.Button(this@OverlayService).apply {
                text = "Cancel"
                setBackgroundColor(0xFF757575.toInt())
                setTextColor(0xFFFFFFFF.toInt())
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply { marginStart = 8 }
                setOnClickListener {
                    hideManualInput()
                }
            })
        }
    }

    private fun getInputHint(type: VerificationType): String {
        return when (type) {
            VerificationType.NEWS -> "Enter news headline or content..."
            VerificationType.URL -> "Enter URL (e.g., https://example.com)..."
            VerificationType.ADVERTISEMENT -> "Enter advertisement text..."
            VerificationType.COMPANY -> "Enter company name..."
        }
    }

    private fun processManualInput(text: String, type: VerificationType) {
        Log.d(TAG, "Manual input for ${type.name}: $text")
        
        // Process with appropriate verification service
        when (type) {
            VerificationType.NEWS -> getNewsVerificationService().processNewsVerificationManual(text)
            VerificationType.URL -> getUrlVerificationService().processUrlVerificationManual(text)
            VerificationType.ADVERTISEMENT -> getAdsVerificationService().processAdsVerificationManual(text)
            VerificationType.COMPANY -> getCompanyVerificationService().processCompanyVerificationManual(text)
        }
    }

    // Data class for parsed AI response
    data class ParsedAIResponse(
        val header: String,
        val verdict: String,
        val explanation: String,
        val sources: List<SourceLink>
    )
    
    data class SourceLink(
        val name: String,
        val url: String
    )
    
    private fun parseAIResponse(response: String): ParsedAIResponse {
        try {
            val lines = response.split("\n").map { it.trim() }
            var header = "Analysis Result"
            @Suppress("RedundantExplicitType") var verdict = ""
            var explanation = ""
            val sources = mutableListOf<SourceLink>()
            
            var currentSection = ""
            
            // First, try to parse your AI's bracket format [heading: value]
            val bracketPattern = Regex("\\[heading:\\s*([^\\]]+)\\]", RegexOption.IGNORE_CASE)
            val bracketMatch = bracketPattern.find(response)
            
            if (bracketMatch != null) {
                val headingValue = bracketMatch.groupValues[1].trim().lowercase()
                header = when (headingValue) {
                    // News format: True / Fake Claim / Misleading / Partially True
                    "true" -> "✅ True"
                    "fake claim" -> "❌ Fake Claim"
                    "misleading" -> "⚠️ Misleading"
                    "partially true" -> "🔶 Partially True"
                    
                    // Ads format: Authentic / Fake / Misleading / Partially True
                    "authentic" -> "✅ Authentic"
                    "fake" -> "❌ Fake"
                    
                    // Company format: Verified / Fraudulent / Suspicious / Unverified
                    "verified" -> "✅ Verified"
                    "fraudulent" -> "❌ Fraudulent"
                    "suspicious" -> "⚠️ Suspicious"
                    "unverified" -> "❓ Unverified"
                    
                    else -> "📊 $headingValue"
                }
                
                // Extract explanation from [explanation: text] or [reason: text]
                val explanationPattern = Regex("\\[(explanation|reason|because):\\s*([^\\]]+)\\]", RegexOption.IGNORE_CASE)
                val explanationMatch = explanationPattern.find(response)
                if (explanationMatch != null) {
                    explanation = explanationMatch.groupValues[2].trim()
                }
                
                // If no bracket explanation, try to get text after heading
                if (explanation.isEmpty()) {
                    val afterHeadingPattern = Regex("\\[heading:[^\\]]+\\]\\s*([^\\[]*?)(?=\\[|$)", RegexOption.IGNORE_CASE)
                    val afterHeadingMatch = afterHeadingPattern.find(response)
                    if (afterHeadingMatch != null) {
                        explanation = afterHeadingMatch.groupValues[1].trim()
                    }
                }
                
                verdict = response.replace(bracketPattern, "").replace(explanationPattern, "").trim()
                if (verdict.isEmpty()) {
                    verdict = "Analysis completed using AI verification."
                }
                
                return ParsedAIResponse(header, verdict, explanation, sources)
            }
            
            // Fallback parsing for URL verification and legacy formats
            for (line in lines) {
                when {
                    // URL verification patterns (these don't use bracket format)
                    line.contains("URL_VERDICT: Safe", ignoreCase = true) -> {
                        header = "✅ Safe"
                        verdict = "This URL appears to be safe to visit."
                        explanation = response.replace(line, "").trim()
                        return ParsedAIResponse(header, verdict, explanation, sources)
                    }
                    line.contains("URL_VERDICT: Malicious", ignoreCase = true) -> {
                        header = "🚫 Malicious"
                        verdict = "This URL has been identified as malicious."
                        explanation = response.replace(line, "").trim()
                        return ParsedAIResponse(header, verdict, explanation, sources)
                    }
                    line.contains("URL_VERDICT: Phishing", ignoreCase = true) -> {
                        header = "🎣 Phishing"
                        verdict = "This URL appears to be a phishing attempt."
                        explanation = response.replace(line, "").trim()
                        return ParsedAIResponse(header, verdict, explanation, sources)
                    }
                    line.contains("URL_VERDICT: Suspicious", ignoreCase = true) -> {
                        header = "⚠️ Suspicious"
                        verdict = "This URL shows suspicious characteristics."
                        explanation = response.replace(line, "").trim()
                        return ParsedAIResponse(header, verdict, explanation, sources)
                    }
                    
                    // Parse traditional sources if present
                    line.startsWith("Sources:", ignoreCase = true) -> {
                        currentSection = "sources"
                    }
                    currentSection == "sources" && line.matches(Regex("\\d+\\.\\s+.+")) -> {
                        val sourceParts = line.substringAfter(". ").split(" – ", " - ")
                        if (sourceParts.size >= 2) {
                            val name = sourceParts[0].trim()
                            val url = sourceParts[1].trim().removeSurrounding("[", "]")
                            sources.add(SourceLink(name, url))
                        }
                    }
                }
            }
            
            // If we reach here, no specific format was detected
            verdict = response.take(300) + if (response.length > 300) "..." else ""
            explanation = "Raw AI response - format not recognized."
            
            return ParsedAIResponse(header, verdict, explanation, sources)
            
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing AI response", e)
            return ParsedAIResponse(
                "Analysis Result",
                response.take(200) + if (response.length > 200) "..." else "",
                "",
                emptyList()
            )
        }
    }
    
    private fun getHeaderColor(header: String): Int {
        return when {
            // Your AI's format - positive results
            header.contains("True") || header.contains("Authentic") || header.contains("Verified") || header.contains("Safe") -> 0xFF4CAF50.toInt() // Green
            
            // Your AI's format - negative results
            header.contains("Fake Claim") || header.contains("Fake") || header.contains("Fraudulent") || header.contains("Malicious") -> 0xFFE53935.toInt() // Red
            
            // Your AI's format - warning results
            header.contains("Misleading") || header.contains("Suspicious") || header.contains("Phishing") -> 0xFFFF9800.toInt() // Orange
            
            // Your AI's format - partial/uncertain results
            header.contains("Partially True") || header.contains("Unverified") -> 0xFFFFC107.toInt() // Amber
            
            // Legacy format support
            header.contains("True Success") -> 0xFF4CAF50.toInt() // Green
            
            // URL verification colors
            header.contains("Phishing") -> 0xFFE91E63.toInt() // Pink
            
            else -> 0xFF2196F3.toInt() // Blue (default)
        }
    }
    
    private fun createExpandableSection(title: String, content: String): View {
        return android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 16
            }
            
            var isExpanded = false
            
            // Content view (initially hidden) - declare first
            val contentView = android.widget.TextView(this@OverlayService).apply {
                text = content
                textSize = 13f
                setTextColor(0xFFE0E0E0.toInt())
                setPadding(12, 12, 12, 12)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xFF1E1E1E.toInt())
                    cornerRadius = 8f
                }
                visibility = View.GONE
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = 8
                }
            }
            
            // Header button - declare after contentView
            val headerButton = android.widget.TextView(this@OverlayService).apply {
                text = "$title (Click to expand)"
                textSize = 14f
                setTextColor(0xFF81C784.toInt()) // Light green
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(12, 12, 12, 12)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xFF2A2A2A.toInt())
                    cornerRadius = 8f
                    setStroke(1, 0xFF81C784.toInt())
                }
                
                setOnClickListener {
                    isExpanded = !isExpanded
                    text = if (isExpanded) "$title (Click to collapse)" else "$title (Click to expand)"
                    contentView.visibility = if (isExpanded) View.VISIBLE else View.GONE
                }
            }
            
            addView(headerButton)
            addView(contentView)
        }
    }
    
    private fun createExpandableSourcesSection(sources: List<SourceLink>): View {
        return android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 16
            }
            
            var isExpanded = false
            
            // Sources container (initially hidden) - declare first
            val sourcesContainer = android.widget.LinearLayout(this@OverlayService).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                visibility = View.GONE
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = 8
                }
                
                // Add each source as clickable link
                sources.forEach { source ->
                    addView(createClickableSourceLink(source))
                }
            }
            
            // Header button - declare after sourcesContainer
            val headerButton = android.widget.TextView(this@OverlayService).apply {
                text = "Sources: (Click to expand)"
                textSize = 14f
                setTextColor(0xFF64B5F6.toInt()) // Light blue
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(12, 12, 12, 12)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xFF2A2A2A.toInt())
                    cornerRadius = 8f
                    setStroke(1, 0xFF64B5F6.toInt())
                }
                
                setOnClickListener {
                    isExpanded = !isExpanded
                    text = if (isExpanded) "Sources: (Click to collapse)" else "Sources: (Click to expand)"
                    sourcesContainer.visibility = if (isExpanded) View.VISIBLE else View.GONE
                }
            }
            
            addView(headerButton)
            addView(sourcesContainer)
        }
    }
    
    private fun createClickableSourceLink(source: SourceLink): View {
        return android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            setPadding(12, 8, 12, 8)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF1E1E1E.toInt())
                cornerRadius = 6f
            }
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 8
            }
            
            // Source name
            addView(android.widget.TextView(this@OverlayService).apply {
                text = source.name.uppercase()
                textSize = 13f
                setTextColor(0xFFE0E0E0.toInt())
                setTypeface(null, android.graphics.Typeface.BOLD)
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    0,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
            })
            
            // Click button
            addView(android.widget.TextView(this@OverlayService).apply {
                text = "URL🔗"
                textSize = 12f
                setTextColor(0xFF2196F3.toInt())
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(16, 8, 16, 8)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xFF0D47A1.toInt())
                    cornerRadius = 4f
                }
                
                setOnClickListener {
                    openUrlInBrowser(source.url)
                }
            })
        }
    }
    
    private fun openUrlInBrowser(url: String) {
        try {
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).apply {
                flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Error opening URL: $url", e)
        }
    }

}
