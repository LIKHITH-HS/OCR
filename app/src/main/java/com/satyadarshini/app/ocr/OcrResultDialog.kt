package com.satyadarshini.app.ui.ocr

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Base64
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*
import androidx.core.content.ContextCompat
import com.satyadarshini.app.ocr.VerificationType
import com.satyadarshini.app.ui.crop.CropImageView
import com.satyadarshini.app.utils.ImageStorageHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

class OcrResultDialog(private val context: Context) {
    
    companion object {
        private const val TAG = "OcrResultDialog"
    }
    
    private var windowManager: WindowManager? = null
    private var dialogView: View? = null
    private var isShowing = false
    
    init {
        windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }
    
    fun show(
        base64Image: String,
        type: VerificationType,
        onProcessClick: (String, VerificationType) -> Unit,
        onDismiss: () -> Unit
    ) {
        if (isShowing) {
            hide()
        }
        
        try {
            Log.d(TAG, "Creating OCR result dialog for type: $type")
            
            // Check overlay permission first
            if (!hasOverlayPermission()) {
                Log.w(TAG, "No overlay permission - requesting permission")
                Toast.makeText(context, "⚠️ Overlay permission required for dialog", Toast.LENGTH_LONG).show()
                requestOverlayPermission()
                return
            }
            
            // Decode image
            val bitmap = decodeBase64ToBitmap(base64Image)
            if (bitmap == null) {
                Toast.makeText(context, "❌ Failed to decode screenshot", Toast.LENGTH_SHORT).show()
                return
            }
            
            // Store image temporarily
            val imageFile = ImageStorageHelper.saveTemporaryImage(context, bitmap, type.name)
            Log.d(TAG, "Image stored temporarily: ${imageFile?.absolutePath}")
            
            dialogView = createDialogView(bitmap, type, base64Image, onProcessClick, onDismiss)
            
            val params = WindowManager.LayoutParams(
                (context.resources.displayMetrics.widthPixels * 0.95).toInt(),
                (context.resources.displayMetrics.heightPixels * 0.85).toInt(),
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                },
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or 
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                android.graphics.PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
                x = 0
                y = 0
            }
            
            Log.d(TAG, "Adding dialog view to window manager")
            windowManager?.addView(dialogView, params)
            isShowing = true
            
            Log.d(TAG, "OCR result dialog shown successfully")
            
        } catch (e: Exception) {
            Log.e(TAG, "Error showing OCR result dialog", e)
            showFallbackDialog(base64Image, type, onProcessClick, onDismiss)
        }
    }
    
    fun hide() {
        if (!isShowing) return
        
        try {
            dialogView?.let { view ->
                windowManager?.removeView(view)
                dialogView = null
                isShowing = false
                Log.d(TAG, "OCR result dialog hidden")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error hiding OCR result dialog", e)
        }
    }
    
    private fun createDialogView(
        bitmap: Bitmap,
        type: VerificationType,
        base64Image: String,
        onProcessClick: (String, VerificationType) -> Unit,
        onDismiss: () -> Unit
    ): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 20, 20, 20)
            
            // Background
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF2C2C2C.toInt())
                cornerRadius = 16f
                setStroke(2, getTypeColor(type))
            }
            
            // Title
            addView(TextView(context).apply {
                text = "Select Text Area - ${type.name}"
                textSize = 18f
                setTextColor(0xFFFFFFFF.toInt())
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, 16)
            })
            
            // Crop image view
            val cropView = CropImageView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
                setImageBitmap(bitmap)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xFF1A1A1A.toInt())
                    cornerRadius = 8f
                }
            }
            addView(cropView)
            
            // Info text
            addView(TextView(context).apply {
                text = "Drag corners to select text area for OCR processing"
                textSize = 12f
                setTextColor(0xFFCCCCCC.toInt())
                gravity = Gravity.CENTER
                setPadding(0, 16, 0, 16)
            })
            
            // Buttons
            addView(createCropButtonsLayout(cropView, type, onProcessClick, onDismiss))
        }
    }
    
    private fun createCropButtonsLayout(
        cropView: CropImageView,
        type: VerificationType,
        onProcessClick: (String, VerificationType) -> Unit,
        onDismiss: () -> Unit
    ): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 3f
            
            // Process button
            addView(Button(context).apply {
                text = "Process OCR"
                setBackgroundColor(getTypeColor(type))
                setTextColor(0xFFFFFFFF.toInt())
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply { marginEnd = 8 }
                setOnClickListener {
                    val croppedBitmap = cropView.getCroppedBitmap()
                    if (croppedBitmap != null) {
                        val croppedBase64 = bitmapToBase64(croppedBitmap)
                        hide()
                        onProcessClick(croppedBase64, type)
                        Log.d(TAG, "Processing cropped image: ${cropView.getCropInfo()}")
                    } else {
                        Toast.makeText(context, "❌ Failed to crop image", Toast.LENGTH_SHORT).show()
                    }
                }
            })
            
            // Save button
            addView(Button(context).apply {
                text = "Save Crop"
                setBackgroundColor(0xFF2196F3.toInt())
                setTextColor(0xFFFFFFFF.toInt())
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply { 
                    marginStart = 4
                    marginEnd = 4
                }
                setOnClickListener {
                    val croppedBitmap = cropView.getCroppedBitmap()
                    if (croppedBitmap != null) {
                        saveCroppedImagePermanently(croppedBitmap, type)
                    } else {
                        Toast.makeText(context, "❌ Failed to crop image", Toast.LENGTH_SHORT).show()
                    }
                }
            })
            
            // Cancel button
            addView(Button(context).apply {
                text = "Cancel"
                setBackgroundColor(0xFF757575.toInt())
                setTextColor(0xFFFFFFFF.toInt())
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply { marginStart = 8 }
                setOnClickListener {
                    hide()
                    onDismiss()
                }
            })
        }
    }
    
    private fun hasOverlayPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }
    
    private fun requestOverlayPermission() {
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
    
    private fun showFallbackDialog(
        base64Image: String,
        type: VerificationType,
        onProcessClick: (String, VerificationType) -> Unit,
        onDismiss: () -> Unit
    ) {
        Log.d(TAG, "Showing fallback dialog via toast")
        Toast.makeText(context, "📸 Screenshot captured for ${type.name}", Toast.LENGTH_LONG).show()
        
        // Auto-process the image since we can't show the dialog
        Toast.makeText(context, "🔄 Auto-processing image...", Toast.LENGTH_SHORT).show()
        onProcessClick(base64Image, type)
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
    
    private fun saveCroppedImagePermanently(bitmap: Bitmap, type: VerificationType) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val savedFile = ImageStorageHelper.savePermanentImage(context, bitmap, "${type.name}_cropped")
                CoroutineScope(Dispatchers.Main).launch {
                    Toast.makeText(context, "✅ Cropped image saved: ${savedFile?.name}", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error saving cropped image", e)
                CoroutineScope(Dispatchers.Main).launch {
                    Toast.makeText(context, "❌ Save error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    
    private fun saveImagePermanently(base64Image: String, type: VerificationType) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val bitmap = decodeBase64ToBitmap(base64Image)
                if (bitmap != null) {
                    val savedFile = ImageStorageHelper.savePermanentImage(context, bitmap, type.name)
                    CoroutineScope(Dispatchers.Main).launch {
                        Toast.makeText(context, "✅ Image saved: ${savedFile?.name}", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    CoroutineScope(Dispatchers.Main).launch {
                        Toast.makeText(context, "❌ Failed to save image", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error saving image permanently", e)
                CoroutineScope(Dispatchers.Main).launch {
                    Toast.makeText(context, "❌ Save error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
