package com.satyadarshini.app.ui.results

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import com.satyadarshini.app.ocr.VerificationType

class ModernResultsDialog(private val context: Context) {
    
    companion object {
        private const val TAG = "ModernResultsDialog"
    }
    
    private var windowManager: WindowManager? = null
    private var dialogView: View? = null
    private var isShowing = false
    
    data class VerificationResult(
        val extractedText: String,
        val verdict: String,
        val becauseText: String,
        val sources: List<Source>,
        val verificationType: VerificationType,
        val cacheSource: String? = null,  // Add cache source info
        val cacheHits: Int? = null,       // Add cache hit count
        val heading: String? = null       // Add separate heading field
    )
    
    data class Source(
        val name: String,
        val url: String
    )
    
    init {
        windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }
    
    fun show(result: VerificationResult, onDismiss: () -> Unit) {
        try {
            Log.d(TAG, "Showing modern results dialog for ${result.verificationType}")
            Log.d(TAG, "Verdict: ${result.verdict}")
            Log.d(TAG, "BecauseText length: ${result.becauseText.length}")
            Log.d(TAG, "BecauseText preview: ${result.becauseText.take(100)}")
            Log.d(TAG, "Sources count: ${result.sources.size}")
            Log.d(TAG, "Cache source: ${result.cacheSource}")
            
            // Check overlay permission first
            if (!hasOverlayPermission()) {
                Log.w(TAG, "No overlay permission - showing fallback toast")
                showFallbackToast(result)
                onDismiss()
                return
            }
            
            if (isShowing) {
                hide()
            }
            
            dialogView = createModernDialogView(result, onDismiss)
            
            val screenWidth = context.resources.displayMetrics.widthPixels
            val screenHeight = context.resources.displayMetrics.heightPixels
            
            // Use smaller size for URL verification since it has less content
            val (dialogWidth, dialogHeight) = if (result.verificationType == VerificationType.URL) {
                Pair((screenWidth * 0.75).toInt(), (screenHeight * 0.45).toInt()) // Smaller for URL
            } else {
                Pair((screenWidth * 0.85).toInt(), (screenHeight * 0.75).toInt()) // Normal size for others
            }
            
            val params = WindowManager.LayoutParams(
                dialogWidth,
                dialogHeight,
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
            
            windowManager?.addView(dialogView, params)
            isShowing = true
            
            Log.d(TAG, "Modern results dialog shown successfully")
            
        } catch (e: Exception) {
            Log.e(TAG, "Error showing modern results dialog", e)
            showFallbackToast(result)
            onDismiss()
        }
    }
    
    fun hide() {
        if (!isShowing) return
        
        try {
            dialogView?.let { view ->
                windowManager?.removeView(view)
                dialogView = null
                isShowing = false
                Log.d(TAG, "Modern results dialog hidden")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error hiding modern results dialog", e)
        }
    }
    
    private fun createModernDialogView(result: VerificationResult, onDismiss: () -> Unit): View {
        return android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF1A1A1A.toInt())
                cornerRadius = 20f
                setStroke(2, getTypeColor(result.verificationType))
            }
            
            // Header with verdict - use the separate heading field
            addView(android.widget.TextView(context).apply {
                val heading = result.heading ?: "Analysis Result"
                
                text = "${getVerdictIcon(heading)} $heading"
                textSize = 20f
                setTextColor(getHeaderColor(heading))
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, 20)
                setTypeface(null, android.graphics.Typeface.BOLD)
            })
            
            // Cache information - removed cache display
            
            // Cache hits
            result.cacheHits?.let { hits ->
                if (hits > 1) {
                    addView(android.widget.TextView(context).apply {
                        text = "👥 Used $hits times by users"
                        textSize = 12f
                        setTextColor(0xFF64B5F6.toInt())
                        gravity = Gravity.CENTER
                        setPadding(0, 0, 0, 16)
                    })
                }
            }
            
            // Scrollable content
            addView(android.widget.ScrollView(context).apply {
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
                
                addView(android.widget.LinearLayout(context).apply {
                    orientation = android.widget.LinearLayout.VERTICAL
                    
                    // Input Text Section
                    if (result.extractedText.isNotBlank()) {
                        addView(createSection("Input Text:", result.extractedText))
                    }
                    
                    // Verdict Section - detailed verdict explanation (without label)
                    if (result.verdict.isNotEmpty() && result.verdict != "True" && result.verdict != "Fake Claim" && result.verdict != "Authentic" && result.verdict != "Verified") {
                        addView(createSectionWithoutLabel(result.verdict))
                    }
                    
                    // Analysis Section (Because) - DISABLED
                    // Because section parsing has been disabled per user request
                    
                    // Sources Section - skip for URL verification
                    if (result.verificationType != VerificationType.URL && result.sources.isNotEmpty()) {
                        addView(createSourcesSection(result.sources))
                    }
                })
            })
            
            // Close button
            addView(android.widget.Button(context).apply {
                text = "Close"
                textSize = 16f
                setTextColor(0xFFFFFFFF.toInt())
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(getTypeColor(result.verificationType))
                    cornerRadius = 12f
                }
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = 20
                }
                setOnClickListener {
                    hide()
                    onDismiss()
                }
            })
        }
    }
    
    private fun createSectionWithoutLabel(content: String): View {
        return android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 16
            }
            
            // Content only (no title)
            addView(android.widget.TextView(context).apply {
                text = content
                textSize = 13f
                setTextColor(0xFFE0E0E0.toInt())
                setPadding(16, 16, 16, 16)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xFF2A2A2A.toInt())
                    cornerRadius = 8f
                }
            })
        }
    }
    
    private fun createSection(title: String, content: String): View {
        return android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 16
            }
            
            // Title
            addView(android.widget.TextView(context).apply {
                text = title
                textSize = 14f
                setTextColor(0xFFCCCCCC.toInt())
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(0, 0, 0, 8)
            })
            
            // Content
            addView(android.widget.TextView(context).apply {
                text = content
                textSize = 13f
                setTextColor(0xFFE0E0E0.toInt())
                setPadding(16, 16, 16, 16)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xFF2A2A2A.toInt())
                    cornerRadius = 8f
                }
            })
        }
    }
    
    private fun createExpandableSection(title: String, content: String): View {
        return android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 16
            }
            
            var isExpanded = false
            
            // Content view (initially hidden)
            val contentView = android.widget.TextView(context).apply {
                text = content
                textSize = 13f
                setTextColor(0xFFE0E0E0.toInt())
                setPadding(16, 16, 16, 16)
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
            
            // Header button
            val headerButton = android.widget.TextView(context).apply {
                text = "$title (Tap to expand)"
                textSize = 14f
                setTextColor(0xFF81C784.toInt())
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(16, 16, 16, 16)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xFF2A2A2A.toInt())
                    cornerRadius = 8f
                    setStroke(1, 0xFF81C784.toInt())
                }
                
                setOnClickListener {
                    isExpanded = !isExpanded
                    text = if (isExpanded) "$title (Tap to collapse)" else "$title (Tap to expand)"
                    contentView.visibility = if (isExpanded) View.VISIBLE else View.GONE
                }
            }
            
            addView(headerButton)
            addView(contentView)
        }
    }
    
    private fun createSourcesSection(sources: List<Source>): View {
        return android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 16
            }
            
            var isExpanded = false
            
            // Sources container (initially hidden)
            val sourcesContainer = android.widget.LinearLayout(context).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                visibility = View.GONE
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = 8
                }
                
                sources.forEach { source ->
                    addView(createSourceLink(source))
                }
            }
            
            // Header button
            val headerButton = android.widget.TextView(context).apply {
                text = "Sources (${sources.size}) - Tap to expand"
                textSize = 14f
                setTextColor(0xFF64B5F6.toInt())
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(16, 16, 16, 16)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xFF2A2A2A.toInt())
                    cornerRadius = 8f
                    setStroke(1, 0xFF64B5F6.toInt())
                }
                
                setOnClickListener {
                    isExpanded = !isExpanded
                    text = if (isExpanded) "Sources (${sources.size}) - Tap to collapse" else "Sources (${sources.size}) - Tap to expand"
                    sourcesContainer.visibility = if (isExpanded) View.VISIBLE else View.GONE
                }
            }
            
            addView(headerButton)
            addView(sourcesContainer)
        }
    }
    
    private fun createSourceLink(source: Source): View {
        return android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            setPadding(16, 12, 16, 12)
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
            addView(android.widget.TextView(context).apply {
                text = source.name
                textSize = 13f
                setTextColor(0xFFE0E0E0.toInt())
                setTypeface(null, android.graphics.Typeface.BOLD)
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    0,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
            })
            
            // Open link button (only if URL is not empty)
            if (source.url.isNotEmpty()) {
                addView(android.widget.TextView(context).apply {
                    text = "🔗 Open"
                    textSize = 12f
                    setTextColor(0xFF2196F3.toInt())
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setPadding(12, 8, 12, 8)
                    background = android.graphics.drawable.GradientDrawable().apply {
                        setColor(0xFF0D47A1.toInt())
                        cornerRadius = 4f
                    }
                    
                    setOnClickListener {
                        openUrl(source.url)
                    }
                })
            }
        }
    }
    
    private fun openUrl(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Error opening URL: $url", e)
            Toast.makeText(context, "Unable to open link", Toast.LENGTH_SHORT).show()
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
    
    private fun getHeaderColor(verdict: String): Int {
        return when {
            verdict.contains("True") || verdict.contains("Authentic") || verdict.contains("Verified") || verdict.contains("Safe") -> 0xFF4CAF50.toInt() // Green
            verdict.contains("Fake") || verdict.contains("Fraudulent") || verdict.contains("Malicious") -> 0xFFE53935.toInt() // Red
            verdict.contains("Misleading") || verdict.contains("Suspicious") || verdict.contains("Phishing") -> 0xFFFF9800.toInt() // Orange
            verdict.contains("Partially") || verdict.contains("Unverified") -> 0xFFFFC107.toInt() // Amber
            else -> 0xFF2196F3.toInt() // Blue (default)
        }
    }
    
    private fun getVerdictIcon(verdict: String): String {
        return when {
            verdict.contains("True") || verdict.contains("Authentic") || verdict.contains("Verified") || verdict.contains("Safe") -> "✅"
            verdict.contains("Fake") || verdict.contains("Fraudulent") || verdict.contains("Malicious") -> "❌"
            verdict.contains("Misleading") || verdict.contains("Suspicious") || verdict.contains("Phishing") -> "⚠️"
            verdict.contains("Partially") || verdict.contains("Unverified") -> "🔶"
            else -> "📊"
        }
    }
    
    private fun hasOverlayPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }
    
    private fun showFallbackToast(result: VerificationResult) {
        val message = buildString {
            append("${result.verificationType.name}: ${result.verdict}\n")
            
            result.cacheSource?.let { source ->
                when (source) {
                    "cache_exact" -> append("⚡ Cached Result (Exact Match)\n")
                    "cache_similar" -> append("⚡ Cached Result (Similar Content)\n")
                    "perplexity_api" -> append("🔄 Fresh Analysis\n")
                    else -> append("📊 Source: $source\n")
                }
            }
            
            result.cacheHits?.let { hits ->
                if (hits > 1) {
                    append("👥 Used $hits times by users\n")
                }
            }
            
            append("Text: ${result.extractedText.take(100)}")
            if (result.extractedText.length > 100) {
                append("...")
            }
            if (result.becauseText.isNotEmpty()) {
                append("\nAnalysis: ${result.becauseText.take(50)}")
                if (result.becauseText.length > 50) {
                    append("...")
                }
            }
        }
        
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
}