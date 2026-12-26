package com.example.ml

import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size

/**
 * Handles mapping of bounding boxes from camera frame coordinate space
 * to the Compose Canvas display coordinate space.
 */
class CoordinateTransformer(
    private val imageWidth: Int,
    private val imageHeight: Int,
    private val isRotated: Boolean, // True for 90 or 270 deg
    private val viewWidth: Float,
    private val viewHeight: Float,
    private val isFrontCamera: Boolean = false
) {
    private val effectiveImageWidth: Float = if (isRotated) imageHeight.toFloat() else imageWidth.toFloat()
    private val effectiveImageHeight: Float = if (isRotated) imageWidth.toFloat() else imageHeight.toFloat()

    private val scale: Float = maxOf(
        viewWidth / effectiveImageWidth,
        viewHeight / effectiveImageHeight
    )

    private val offsetX: Float = (viewWidth - (effectiveImageWidth * scale)) / 2f
    private val offsetY: Float = (viewHeight - (effectiveImageHeight * scale)) / 2f

    fun transform(rect: Rect): RectF {
        val left = rect.left.toFloat() * scale + offsetX
        val top = rect.top.toFloat() * scale + offsetY
        val right = rect.right.toFloat() * scale + offsetX
        val bottom = rect.bottom.toFloat() * scale + offsetY

        return if (isFrontCamera) {
            // Mirror horizontally if front camera
            RectF(viewWidth - right, top, viewWidth - left, bottom)
        } else {
            RectF(left, top, right, bottom)
        }
    }

    fun invert(touchOffset: Offset): Offset {
        val x = (touchOffset.x - offsetX) / scale
        val y = (touchOffset.y - offsetY) / scale
        return Offset(x, y)
    }

    fun getCanvasSize(): Size = Size(viewWidth, viewHeight)
}
