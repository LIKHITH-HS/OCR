package com.satyadarshini.app.ui.crop

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Custom view for cropping screenshots
 */
class CropImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var bitmap: Bitmap? = null
    private var cropRect = RectF()
    private var imageRect = RectF()
    
    private val cropPaint = Paint().apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    
    private val overlayPaint = Paint().apply {
        color = Color.BLACK
        alpha = 128 // Semi-transparent
    }
    
    private val cornerPaint = Paint().apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    
    private val cornerStrokePaint = Paint().apply {
        color = Color.BLUE
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    
    private val textPaint = Paint().apply {
        color = Color.WHITE
        textSize = 32f
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
    }
    
    private var isDragging = false
    private var dragCorner = Corner.NONE
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    
    private val cornerSize = 30f
    private val minCropSize = 50f
    
    enum class Corner {
        NONE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, CENTER
    }
    
    fun setImageBitmap(bitmap: Bitmap) {
        this.bitmap = bitmap
        setupInitialCrop()
        invalidate()
    }
    
    private fun setupInitialCrop() {
        bitmap?.let { bmp ->
            // Calculate image display rect (centered and scaled)
            val viewWidth = width.toFloat()
            val viewHeight = height.toFloat()
            val bmpWidth = bmp.width.toFloat()
            val bmpHeight = bmp.height.toFloat()
            
            val scale = min(viewWidth / bmpWidth, viewHeight / bmpHeight)
            val scaledWidth = bmpWidth * scale
            val scaledHeight = bmpHeight * scale
            
            val left = (viewWidth - scaledWidth) / 2
            val top = (viewHeight - scaledHeight) / 2
            
            imageRect.set(left, top, left + scaledWidth, top + scaledHeight)
            
            // Set initial crop to center 60% of image
            val cropMargin = min(scaledWidth, scaledHeight) * 0.2f
            cropRect.set(
                imageRect.left + cropMargin,
                imageRect.top + cropMargin,
                imageRect.right - cropMargin,
                imageRect.bottom - cropMargin
            )
        }
    }
    
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (bitmap != null) {
            setupInitialCrop()
        }
    }
    
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        
        val bmp = bitmap ?: return
        
        // Draw the image
        canvas.drawBitmap(bmp, null, imageRect, null)
        
        // Draw overlay (darken areas outside crop)
        canvas.drawRect(imageRect.left, imageRect.top, imageRect.right, cropRect.top, overlayPaint)
        canvas.drawRect(imageRect.left, cropRect.bottom, imageRect.right, imageRect.bottom, overlayPaint)
        canvas.drawRect(imageRect.left, cropRect.top, cropRect.left, cropRect.bottom, overlayPaint)
        canvas.drawRect(cropRect.right, cropRect.top, imageRect.right, cropRect.bottom, overlayPaint)
        
        // Draw crop rectangle
        canvas.drawRect(cropRect, cropPaint)
        
        // Draw corner handles
        drawCornerHandle(canvas, cropRect.left, cropRect.top)
        drawCornerHandle(canvas, cropRect.right, cropRect.top)
        drawCornerHandle(canvas, cropRect.left, cropRect.bottom)
        drawCornerHandle(canvas, cropRect.right, cropRect.bottom)
        
        // Draw instruction text
        if (imageRect.top > 50f) {
            canvas.drawText(
                "Drag corners to select text area",
                width / 2f,
                imageRect.top - 20f,
                textPaint
            )
        }
        
        // Draw crop info
        val cropInfo = "Selection: ${cropRect.width().toInt()} × ${cropRect.height().toInt()}"
        canvas.drawText(
            cropInfo,
            width / 2f,
            imageRect.bottom + 40f,
            textPaint.apply { textSize = 24f }
        )
        
        // Reset text size
        textPaint.textSize = 32f
    }
    
    private fun drawCornerHandle(canvas: Canvas, x: Float, y: Float) {
        // Draw filled circle
        canvas.drawCircle(x, y, cornerSize / 2, cornerPaint)
        // Draw blue border
        canvas.drawCircle(x, y, cornerSize / 2, cornerStrokePaint)
        // Draw small center dot
        canvas.drawCircle(x, y, 4f, Paint().apply { color = Color.BLUE })
    }
    
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = event.x
                lastTouchY = event.y
                dragCorner = getCornerAt(event.x, event.y)
                isDragging = dragCorner != Corner.NONE
                return true
            }
            
            MotionEvent.ACTION_MOVE -> {
                if (isDragging) {
                    val deltaX = event.x - lastTouchX
                    val deltaY = event.y - lastTouchY
                    
                    updateCropRect(dragCorner, deltaX, deltaY)
                    
                    lastTouchX = event.x
                    lastTouchY = event.y
                    invalidate()
                }
                return true
            }
            
            MotionEvent.ACTION_UP -> {
                isDragging = false
                dragCorner = Corner.NONE
                return true
            }
        }
        return super.onTouchEvent(event)
    }
    
    private fun getCornerAt(x: Float, y: Float): Corner {
        val tolerance = cornerSize
        
        return when {
            abs(x - cropRect.left) < tolerance && abs(y - cropRect.top) < tolerance -> Corner.TOP_LEFT
            abs(x - cropRect.right) < tolerance && abs(y - cropRect.top) < tolerance -> Corner.TOP_RIGHT
            abs(x - cropRect.left) < tolerance && abs(y - cropRect.bottom) < tolerance -> Corner.BOTTOM_LEFT
            abs(x - cropRect.right) < tolerance && abs(y - cropRect.bottom) < tolerance -> Corner.BOTTOM_RIGHT
            cropRect.contains(x, y) -> Corner.CENTER
            else -> Corner.NONE
        }
    }
    
    private fun updateCropRect(corner: Corner, deltaX: Float, deltaY: Float) {
        val newRect = RectF(cropRect)
        
        when (corner) {
            Corner.TOP_LEFT -> {
                newRect.left += deltaX
                newRect.top += deltaY
            }
            Corner.TOP_RIGHT -> {
                newRect.right += deltaX
                newRect.top += deltaY
            }
            Corner.BOTTOM_LEFT -> {
                newRect.left += deltaX
                newRect.bottom += deltaY
            }
            Corner.BOTTOM_RIGHT -> {
                newRect.right += deltaX
                newRect.bottom += deltaY
            }
            Corner.CENTER -> {
                newRect.offset(deltaX, deltaY)
            }
            else -> return
        }
        
        // Constrain to image bounds
        newRect.left = max(newRect.left, imageRect.left)
        newRect.top = max(newRect.top, imageRect.top)
        newRect.right = min(newRect.right, imageRect.right)
        newRect.bottom = min(newRect.bottom, imageRect.bottom)
        
        // Ensure minimum size
        if (newRect.width() >= minCropSize && newRect.height() >= minCropSize) {
            cropRect.set(newRect)
        }
    }
    
    /**
     * Get the cropped bitmap based on current selection
     */
    fun getCroppedBitmap(): Bitmap? {
        val bmp = bitmap ?: return null
        
        // Calculate crop coordinates in original bitmap space
        val scaleX = bmp.width / imageRect.width()
        val scaleY = bmp.height / imageRect.height()
        
        val cropX = ((cropRect.left - imageRect.left) * scaleX).toInt()
        val cropY = ((cropRect.top - imageRect.top) * scaleY).toInt()
        val cropWidth = (cropRect.width() * scaleX).toInt()
        val cropHeight = (cropRect.height() * scaleY).toInt()
        
        // Ensure coordinates are within bounds
        val x = max(0, min(cropX, bmp.width - 1))
        val y = max(0, min(cropY, bmp.height - 1))
        val w = max(1, min(cropWidth, bmp.width - x))
        val h = max(1, min(cropHeight, bmp.height - y))
        
        return try {
            Bitmap.createBitmap(bmp, x, y, w, h)
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * Get crop selection info for debugging
     */
    fun getCropInfo(): String {
        return "Crop: ${cropRect.width().toInt()}x${cropRect.height().toInt()} at (${cropRect.left.toInt()}, ${cropRect.top.toInt()})"
    }
}
