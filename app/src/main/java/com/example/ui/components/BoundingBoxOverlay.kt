package com.example.ui.components

import android.graphics.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import com.example.data.DetectedPiece
import com.example.ml.CoordinateTransformer
import kotlin.math.min

@Composable
fun BoundingBoxOverlay(
    pieces: List<DetectedPiece>,
    imageWidth: Int,
    imageHeight: Int,
    rotationDegrees: Int,
    isFrontCamera: Boolean = false,
    selectedPieceId: Int? = null,
    onPieceTapped: ((DetectedPiece) -> Unit)? = null,
    onCanvasTapped: ((Offset) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    // Pulse animation for HUD reticles
    val pulseAnim = remember { Animatable(0.7f) }
    LaunchedEffect(Unit) {
        pulseAnim.animateTo(
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            )
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(pieces, imageWidth, imageHeight, rotationDegrees) {
                detectTapGestures { tapOffset ->
                    if (imageWidth <= 0 || imageHeight <= 0) return@detectTapGestures

                    val transformer = CoordinateTransformer(
                        imageWidth = imageWidth,
                        imageHeight = imageHeight,
                        isRotated = rotationDegrees == 90 || rotationDegrees == 270,
                        viewWidth = size.width.toFloat(),
                        viewHeight = size.height.toFloat(),
                        isFrontCamera = isFrontCamera
                    )

                    // Check if tapped on an existing piece box
                    val hit = pieces.lastOrNull { piece ->
                        val rect = Rect(
                            piece.left.toInt(),
                            piece.top.toInt(),
                            piece.right.toInt(),
                            piece.bottom.toInt()
                        )
                        val screenRect = transformer.transform(rect)
                        // Add touch padding around box
                        val touchPadding = 24f
                        tapOffset.x >= (screenRect.left - touchPadding) &&
                                tapOffset.x <= (screenRect.right + touchPadding) &&
                                tapOffset.y >= (screenRect.top - touchPadding) &&
                                tapOffset.y <= (screenRect.bottom + touchPadding)
                    }

                    if (hit != null && onPieceTapped != null) {
                        onPieceTapped(hit)
                    } else if (onCanvasTapped != null) {
                        onCanvasTapped(tapOffset)
                    }
                }
            }
    ) {
        if (imageWidth <= 0 || imageHeight <= 0) return@Canvas

        val isRotated = rotationDegrees == 90 || rotationDegrees == 270
        val transformer = CoordinateTransformer(
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            isRotated = isRotated,
            viewWidth = size.width,
            viewHeight = size.height,
            isFrontCamera = isFrontCamera
        )

        val pulseAlpha = pulseAnim.value

        pieces.forEachIndexed { index, piece ->
            val rect = Rect(
                piece.left.toInt(),
                piece.top.toInt(),
                piece.right.toInt(),
                piece.bottom.toInt()
            )
            val screenRect = transformer.transform(rect)
            val isSelected = piece.id == selectedPieceId

            val baseColor = try {
                Color(android.graphics.Color.parseColor(piece.colorHex))
            } catch (_: Exception) {
                Color(0xFF00E5FF)
            }

            val boxColor = if (isSelected) Color(0xFFFFD600) else baseColor

            if (piece.isCircular) {
                drawCircularReticle(
                    left = screenRect.left,
                    top = screenRect.top,
                    right = screenRect.right,
                    bottom = screenRect.bottom,
                    color = boxColor,
                    pulseAlpha = pulseAlpha,
                    label = "#${index + 1} ${piece.label}",
                    confidence = piece.confidence,
                    isSelected = isSelected
                )
            } else {
                drawBoundingBox(
                    left = screenRect.left,
                    top = screenRect.top,
                    right = screenRect.right,
                    bottom = screenRect.bottom,
                    color = boxColor,
                    pulseAlpha = pulseAlpha,
                    label = "#${index + 1} ${piece.label}",
                    confidence = piece.confidence,
                    isSelected = isSelected
                )
            }
        }
    }
}

private fun DrawScope.drawBoundingBox(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    color: Color,
    pulseAlpha: Float,
    label: String,
    confidence: Float,
    isSelected: Boolean
) {
    val width = right - left
    val height = bottom - top
    if (width <= 4 || height <= 4) return

    val cornerLen = min(width, height) * 0.30f
    val strokeWidth = if (isSelected) 3.5f else 2.5f

    // Subtle translucent inner fill
    drawRoundRect(
        color = color.copy(alpha = if (isSelected) 0.25f else 0.10f * pulseAlpha),
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = CornerRadius(6f, 6f),
        style = Fill
    )

    // Outer faint border
    drawRoundRect(
        color = color.copy(alpha = 0.35f),
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = CornerRadius(6f, 6f),
        style = Stroke(width = 1f)
    )

    // Corner HUD Brackets
    val cornerPath = Path().apply {
        // Top-Left corner
        moveTo(left, top + cornerLen)
        lineTo(left, top)
        lineTo(left + cornerLen, top)

        // Top-Right corner
        moveTo(right - cornerLen, top)
        lineTo(right, top)
        lineTo(right, top + cornerLen)

        // Bottom-Right corner
        moveTo(right, bottom - cornerLen)
        lineTo(right, bottom)
        lineTo(right - cornerLen, bottom)

        // Bottom-Left corner
        moveTo(left + cornerLen, bottom)
        lineTo(left, bottom)
        lineTo(left, bottom - cornerLen)
    }

    drawPath(
        path = cornerPath,
        color = color.copy(alpha = if (isSelected) 1.0f else pulseAlpha),
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    )

    // Center target dot
    drawCircle(
        color = color.copy(alpha = 0.9f),
        radius = 3f,
        center = Offset(left + width / 2f, top + height / 2f)
    )

    // Top Label Tag Pill
    val confPercent = (confidence * 100).toInt()
    val displayTag = "$label ($confPercent%)"
    drawLabelTag(
        left = left,
        top = top,
        tagText = displayTag,
        tagColor = color
    )
}

private fun DrawScope.drawCircularReticle(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    color: Color,
    pulseAlpha: Float,
    label: String,
    confidence: Float,
    isSelected: Boolean
) {
    val width = right - left
    val height = bottom - top
    if (width <= 4 || height <= 4) return

    val centerX = left + width / 2f
    val centerY = top + height / 2f
    val radius = minOf(width, height) / 2f
    val strokeWidth = if (isSelected) 3.5f else 2.5f

    // Translucent circular inner fill
    drawCircle(
        color = color.copy(alpha = if (isSelected) 0.28f else 0.12f * pulseAlpha),
        radius = radius,
        center = Offset(centerX, centerY),
        style = Fill
    )

    // Glowing outer circular boundary
    drawCircle(
        color = color.copy(alpha = if (isSelected) 1.0f else pulseAlpha),
        radius = radius,
        center = Offset(centerX, centerY),
        style = Stroke(width = strokeWidth)
    )

    // Inner pipe/log rim ring (concentric ring)
    if (radius > 12f) {
        drawCircle(
            color = color.copy(alpha = 0.40f * pulseAlpha),
            radius = radius * 0.65f,
            center = Offset(centerX, centerY),
            style = Stroke(width = 1.2f)
        )
    }

    // Center crosshairs
    val crossLen = radius * 0.45f
    drawLine(
        color = color.copy(alpha = 0.85f),
        start = Offset(centerX - crossLen, centerY),
        end = Offset(centerX + crossLen, centerY),
        strokeWidth = 1.5f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = color.copy(alpha = 0.85f),
        start = Offset(centerX, centerY - crossLen),
        end = Offset(centerX, centerY + crossLen),
        strokeWidth = 1.5f,
        cap = StrokeCap.Round
    )

    // Cardinal tick markers on rim (0, 90, 180, 270 deg)
    val tickLen = 6f
    drawLine(color = color, start = Offset(centerX + radius - tickLen, centerY), end = Offset(centerX + radius + tickLen, centerY), strokeWidth = 2f)
    drawLine(color = color, start = Offset(centerX - radius - tickLen, centerY), end = Offset(centerX - radius + tickLen, centerY), strokeWidth = 2f)
    drawLine(color = color, start = Offset(centerX, centerY - radius - tickLen), end = Offset(centerX, centerY - radius + tickLen), strokeWidth = 2f)
    drawLine(color = color, start = Offset(centerX, centerY + radius - tickLen), end = Offset(centerX, centerY + radius + tickLen), strokeWidth = 2f)

    // Top Label Tag Pill with diameter info
    val confPercent = (confidence * 100).toInt()
    val diameterPx = (radius * 2).toInt()
    val displayTag = "$label [Ø${diameterPx}px] ($confPercent%)"
    drawLabelTag(
        left = centerX - radius,
        top = centerY - radius,
        tagText = displayTag,
        tagColor = color
    )
}

private fun DrawScope.drawLabelTag(
    left: Float,
    top: Float,
    tagText: String,
    tagColor: Color
) {
    val paint = android.graphics.Paint().apply {
        isAntiAlias = true
        textSize = 28f
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD)
        color = android.graphics.Color.WHITE
    }

    val textWidth = paint.measureText(tagText)
    val textHeight = 28f
    val paddingX = 14f
    val paddingY = 8f
    val pillHeight = textHeight + paddingY * 2
    val pillWidth = textWidth + paddingX * 2

    val pillTop = (top - pillHeight - 4f).coerceAtLeast(8f)
    val pillLeft = left.coerceAtLeast(8f)

    // Draw dark background pill
    drawRoundRect(
        color = Color(0xEE101726),
        topLeft = Offset(pillLeft, pillTop),
        size = Size(pillWidth, pillHeight),
        cornerRadius = CornerRadius(8f, 8f),
        style = Fill
    )

    // Draw pill accent border
    drawRoundRect(
        color = tagColor,
        topLeft = Offset(pillLeft, pillTop),
        size = Size(pillWidth, pillHeight),
        cornerRadius = CornerRadius(8f, 8f),
        style = Stroke(width = 1.5f)
    )

    // Draw label text via nativeCanvas
    drawContext.canvas.nativeCanvas.drawText(
        tagText,
        pillLeft + paddingX,
        pillTop + pillHeight - paddingY - 4f,
        paint
    )
}
