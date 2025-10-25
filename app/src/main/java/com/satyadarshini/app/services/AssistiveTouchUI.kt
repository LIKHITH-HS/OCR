package com.satyadarshini.app.services

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.satyadarshini.app.ocr.VerificationType
import kotlin.math.cos
import kotlin.math.sin

/**
 * Apple-style AssistiveTouch UI component with polished animations and seamless integration
 */
class AssistiveTouchUI(private val context: Context) {
    
    companion object {
        private const val TAG = "AssistiveTouchUI"
        private const val BUTTON_SIZE = 160
        private const val MENU_SIZE = 420 // Increased from 320 for better content visibility
        private const val ANIMATION_DURATION = 200L // Reduced from 300L for snappier close
        private const val MENU_AUTO_CLOSE_DELAY = 10_000L // 10 seconds auto-close
    }
    
    // UI State
    private var isMenuShowing = false
    private var isAnimating = false
    
    // View references for animations
    private var floatingButtonView: View? = null
    private var menuView: View? = null
    
    // Auto-close timer
    private val autoCloseHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val autoCloseRunnable = Runnable {
        if (isMenuShowing) {
            Log.d(TAG, "Auto-closing menu after 10 seconds")
            hideMenuWithAnimation()
        }
    }
    
    // Callbacks
    var onButtonClick: ((VerificationType) -> Unit)? = null
    var onDoubleButtonClick: ((VerificationType) -> Unit)? = null
    var onHomeClick: (() -> Unit)? = null
    var onMenuVisibilityChange: ((Boolean) -> Unit)? = null
    var onShowMenu: ((View) -> Unit)? = null
    var onHideMenu: ((View?) -> Unit)? = null
    var shouldIgnoreButtonClick: (() -> Boolean)? = null
    
    /**
     * Creates the main floating button with Apple AssistiveTouch styling
     */
    fun createFloatingButton(): View {
        val button = FrameLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(BUTTON_SIZE, BUTTON_SIZE)
            
            // Main button container with perfect circle and glass effect
            background = createButtonBackground()
            elevation = 12f
            
            // Icon container
            val iconContainer = FrameLayout(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                ).apply {
                    setMargins(16, 16, 16, 16)
                }
                
                // Home icon with subtle styling
                addView(TextView(context).apply {
                    text = "🏠"
                    textSize = 32f
                    gravity = Gravity.CENTER
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                    
                    // Subtle text shadow for depth
                    setShadowLayer(4f, 0f, 2f, 0x40000000.toInt())
                })
            }
            addView(iconContainer)
            
            // Touch feedback
            setOnTouchListener { view, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        animateButtonPress(true)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        animateButtonPress(false)
                        if (event.action == MotionEvent.ACTION_UP) {
                            performClick()
                        }
                        true
                    }
                    else -> false
                }
            }
            
            setOnClickListener {
                Log.d(TAG, "AssistiveTouch button clicked!")
                if (isAnimating) return@setOnClickListener
                
                // Check if we should ignore this click (recent backdrop click)
                if (shouldIgnoreButtonClick?.invoke() == true) {
                    Log.d(TAG, "Ignoring button click due to recent backdrop click")
                    return@setOnClickListener
                }
                
                if (isMenuShowing) {
                    hideMenuWithAnimation()
                } else {
                    showMenuWithAnimation()
                }
            }
        }
        
        // Store reference for animations
        floatingButtonView = button
        return button
    }
    
    /**
     * Creates the menu with Apple-style layout and animations
     */
    fun createMenu(): View {
        val menu = FrameLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(MENU_SIZE, MENU_SIZE)
            
            // Menu background with blur effect and rounded corners
            background = createMenuBackground()
            elevation = 16f
            
            // Menu content container
            val menuContent = createMenuContent()
            addView(menuContent)
            
            // Initially hidden for animation
            alpha = 0f
            scaleX = 0.3f
            scaleY = 0.3f
        }
        
        // Store reference for animations
        menuView = menu
        return menu
    }
    
    private fun createButtonBackground(): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            
            // Glass-like gradient background
            colors = intArrayOf(
                0xFFFFFFFF.toInt(),  // White top
                0xFFF8F8F8.toInt(),  // Light gray middle
                0xFFEEEEEE.toInt()   // Slightly darker bottom
            )
            gradientType = GradientDrawable.LINEAR_GRADIENT
            orientation = GradientDrawable.Orientation.TOP_BOTTOM
            
            // Subtle border
            setStroke(2, 0x20000000.toInt())
        }
    }
    
    private fun createMenuBackground(): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 28f
            
            // Frosted glass effect
            colors = intArrayOf(
                0xF5FFFFFF.toInt(),  // Semi-transparent white
                0xF0F8F8F8.toInt()   // Slightly more transparent
            )
            gradientType = GradientDrawable.LINEAR_GRADIENT
            orientation = GradientDrawable.Orientation.TOP_BOTTOM
            
            // Elegant border
            setStroke(1, 0x30000000.toInt())
        }
    }
    
    private fun createMenuContent(): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 28, 28, 28) // Slightly reduced padding for better content fit
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            
            // Top row: NEWS, URL
            addView(createMenuRow(
                listOf(
                    MenuButton("📰", "NEWS", VerificationType.NEWS),
                    MenuButton("🌐", "URL", VerificationType.URL)
                )
            ))
            
            // Middle row: HOME (centered)
            addView(createCenterRow())
            
            // Bottom row: ADS, COMPANY
            addView(createMenuRow(
                listOf(
                    MenuButton("📊", "ADS", VerificationType.ADVERTISEMENT),
                    MenuButton("🏢", "COMPANY", VerificationType.COMPANY)
                )
            ))
        }
    }
    
    private fun createMenuRow(buttons: List<MenuButton>): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = buttons.size.toFloat()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = 4 // Reduced margin for better space usage
                bottomMargin = 4
            }
            
            buttons.forEach { button ->
                addView(createMenuButton(button))
            }
        }
    }
    
    private fun createCenterRow(): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            
            addView(createHomeButton())
        }
    }
    
    private fun createMenuButton(button: MenuButton): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                1f
            ).apply {
                setMargins(2, 2, 2, 2) // Minimal margins
            }
            
            // Remove background to prevent white cutoff
            background = null
            setPadding(4, 8, 4, 8) // Minimal padding
            
            // Icon
            addView(TextView(context).apply {
                text = button.icon
                textSize = 24f // Reduced further to leave more space for labels
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    0,
                    0.6f // Give 60% space to icon
                )
                
                // Icon shadow for depth
                setShadowLayer(2f, 0f, 1f, 0x30000000.toInt())
            })
            
            // Label
            addView(TextView(context).apply {
                text = button.label
                textSize = 10f // Smaller but visible text
                gravity = Gravity.CENTER
                setTextColor(0xFF333333.toInt())
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                letterSpacing = 0.01f
                maxLines = 1
                setSingleLine(true)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    0,
                    0.4f // Give 40% space to label
                )
            })
            
            // Touch feedback
            setOnTouchListener { view, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        resetAutoCloseTimer() // Reset timer on user interaction
                        animateMenuButtonPress(this, true)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        animateMenuButtonPress(this, false)
                        if (event.action == MotionEvent.ACTION_UP) {
                            performClick()
                        }
                        true
                    }
                    else -> false
                }
            }
            
            setOnClickListener {
                resetAutoCloseTimer() // Reset timer on button click
                // Handle single/double tap logic here
                onButtonClick?.invoke(button.type)
            }
        }
    }
    
    private fun createHomeButton(): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
            
            background = null // Remove background like other buttons
            setPadding(16, 8, 16, 8) // Consistent padding
            
            // Home icon (reduced size)
            addView(TextView(context).apply {
                text = "🏠"
                textSize = 26f // Reduced from 32f to match other icons better
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    0,
                    0.6f // Same proportion as other buttons
                )
                setShadowLayer(2f, 0f, 1f, 0x30000000.toInt())
            })
            
            // Label
            addView(TextView(context).apply {
                text = "Main"
                textSize = 10f // Match other button labels
                gravity = Gravity.CENTER
                setTextColor(0xFF333333.toInt())
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                letterSpacing = 0.01f
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    0,
                    0.4f // Same proportion as other buttons
                )
            })
            
            setOnTouchListener { view, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        resetAutoCloseTimer() // Reset timer on user interaction
                        animateMenuButtonPress(this, true)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        animateMenuButtonPress(this, false)
                        if (event.action == MotionEvent.ACTION_UP) {
                            performClick()
                        }
                        true
                    }
                    else -> false
                }
            }
            
            setOnClickListener {
                resetAutoCloseTimer() // Reset timer on home button click
                onHomeClick?.invoke()
            }
        }
    }
    
    private fun createMenuButtonBackground(): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 16f
            setColor(0x00FFFFFF.toInt()) // Transparent initially
        }
    }
    
    private fun animateButtonPress(pressed: Boolean) {
        floatingButtonView?.let { view ->
            val scaleValue = if (pressed) 0.92f else 1f
            val elevationValue = if (pressed) 8f else 12f
            
            ObjectAnimator.ofFloat(view, "scaleX", scaleValue).apply {
                duration = 100
                start()
            }
            ObjectAnimator.ofFloat(view, "scaleY", scaleValue).apply {
                duration = 100
                start()
            }
            ObjectAnimator.ofFloat(view, "elevation", elevationValue).apply {
                duration = 100
                start()
            }
        }
    }
    
    private fun animateMenuButtonPress(view: View, pressed: Boolean) {
        val scaleValue = if (pressed) 0.95f else 1f
        val alphaValue = if (pressed) 0.7f else 1f
        
        val scaleXAnimator = ObjectAnimator.ofFloat(view, "scaleX", scaleValue)
        val scaleYAnimator = ObjectAnimator.ofFloat(view, "scaleY", scaleValue)
        val alphaAnimator = ObjectAnimator.ofFloat(view, "alpha", alphaValue)
        
        AnimatorSet().apply {
            playTogether(scaleXAnimator, scaleYAnimator, alphaAnimator)
            duration = 80
            start()
        }
        
        // Highlight background
        if (pressed) {
            (view.background as? GradientDrawable)?.setColor(0x20007AFF.toInt())
        } else {
            (view.background as? GradientDrawable)?.setColor(0x00FFFFFF.toInt())
        }
    }
    
    private fun showMenuWithAnimation() {
        if (isAnimating || isMenuShowing) return
        
        isAnimating = true
        isMenuShowing = true
        onMenuVisibilityChange?.invoke(true)
        
        // Create menu and let OverlayService handle WindowManager operations
        val menu = createMenu()
        onShowMenu?.invoke(menu)
        
        // Animate menu appearance
        menu.let { menuView ->
            val scaleXAnimator = ObjectAnimator.ofFloat(menuView, "scaleX", 0.3f, 1f)
            val scaleYAnimator = ObjectAnimator.ofFloat(menuView, "scaleY", 0.3f, 1f)
            val alphaAnimator = ObjectAnimator.ofFloat(menuView, "alpha", 0f, 1f)
            
            AnimatorSet().apply {
                playTogether(scaleXAnimator, scaleYAnimator, alphaAnimator)
                duration = ANIMATION_DURATION
                interpolator = OvershootInterpolator(0.8f) // Reduced overshoot for gentler bounce
                start()
            }
        }
        
        // Hide floating button completely (Apple AssistiveTouch style)
        floatingButtonView?.let { button ->
            ObjectAnimator.ofFloat(button, "alpha", 1f, 0f).apply {
                duration = ANIMATION_DURATION
                start()
            }
            ObjectAnimator.ofFloat(button, "scaleX", 1f, 0.8f).apply {
                duration = ANIMATION_DURATION
                start()
            }
            ObjectAnimator.ofFloat(button, "scaleY", 1f, 0.8f).apply {
                duration = ANIMATION_DURATION
                start()
            }
        }
        
        // Start auto-close timer
        startAutoCloseTimer()
        
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            isAnimating = false
        }, ANIMATION_DURATION)
    }
    
    private fun hideMenuWithAnimation() {
        if (!isMenuShowing) return // Already hidden or hiding
        
        // Stop auto-close timer
        stopAutoCloseTimer()
        
        // Set state immediately to prevent multiple calls
        isMenuShowing = false
        onMenuVisibilityChange?.invoke(false)
        
        // Animate menu disappearance
        menuView?.let { menu ->
            val scaleXAnimator = ObjectAnimator.ofFloat(menu, "scaleX", 1f, 0.3f)
            val scaleYAnimator = ObjectAnimator.ofFloat(menu, "scaleY", 1f, 0.3f)
            val alphaAnimator = ObjectAnimator.ofFloat(menu, "alpha", 1f, 0f)
            
            AnimatorSet().apply {
                playTogether(scaleXAnimator, scaleYAnimator, alphaAnimator)
                duration = ANIMATION_DURATION
                interpolator = AccelerateDecelerateInterpolator()
                start()
            }
            
            // Remove menu after animation
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                onHideMenu?.invoke(menu)
                menuView = null
            }, ANIMATION_DURATION)
        }
        
        // Show floating button back (Apple AssistiveTouch style)
        floatingButtonView?.let { button ->
            ObjectAnimator.ofFloat(button, "alpha", 0f, 1f).apply {
                duration = ANIMATION_DURATION
                start()
            }
            ObjectAnimator.ofFloat(button, "scaleX", 0.8f, 1f).apply {
                duration = ANIMATION_DURATION
                start()
            }
            ObjectAnimator.ofFloat(button, "scaleY", 0.8f, 1f).apply {
                duration = ANIMATION_DURATION
                start()
            }
        }
        
        // Reset animation state after animation completes
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            isAnimating = false
        }, ANIMATION_DURATION)
    }
    
    fun hideMenu() {
        if (isMenuShowing) {
            hideMenuWithAnimation()
        }
    }
    
    fun isMenuVisible(): Boolean = isMenuShowing
    
    /**
     * Start the auto-close timer for the menu
     */
    private fun startAutoCloseTimer() {
        stopAutoCloseTimer() // Clear any existing timer
        autoCloseHandler.postDelayed(autoCloseRunnable, MENU_AUTO_CLOSE_DELAY)
        Log.d(TAG, "Started auto-close timer (10 seconds)")
    }
    
    /**
     * Stop the auto-close timer
     */
    private fun stopAutoCloseTimer() {
        autoCloseHandler.removeCallbacks(autoCloseRunnable)
    }
    
    /**
     * Reset the auto-close timer (call this when user interacts with menu)
     */
    fun resetAutoCloseTimer() {
        if (isMenuShowing) {
            startAutoCloseTimer()
            Log.d(TAG, "Reset auto-close timer")
        }
    }
    
    /**
     * Clean up resources
     */
    fun cleanup() {
        stopAutoCloseTimer()
        floatingButtonView = null
        menuView = null
    }
    
    // Data classes
    data class MenuButton(
        val icon: String,
        val label: String,
        val type: VerificationType
    )
}