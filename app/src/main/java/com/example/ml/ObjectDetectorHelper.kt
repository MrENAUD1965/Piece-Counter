package com.example.ml

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import android.media.Image
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import com.example.data.DetectedPiece
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.DetectedObject
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.ObjectDetector
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/**
 * High-performance real-time object detection and piece counting engine.
 * Integrates ML Kit on-device object detection with high-speed luminance contour
 * analysis for small parts, hardware pieces, pills, and coins.
 */
class ObjectDetectorHelper(
    private val onResultsReady: (DetectionResult) -> Unit,
    private val onError: (Exception) -> Unit
) {
    data class DetectionResult(
        val pieces: List<DetectedPiece>,
        val imageWidth: Int,
        val imageHeight: Int,
        val rotationDegrees: Int,
        val inferenceTimeMs: Long,
        val fps: Int,
        val snapshotBitmap: Bitmap? = null
    )

    private var detector: ObjectDetector
    private val isBusy = AtomicBoolean(false)

    // Performance tracking
    private var lastFrameTime = System.currentTimeMillis()
    private var frameCount = 0
    private var currentFps = 30
    private var fpsTimer = System.currentTimeMillis()

    // Configuration
    var minConfidence: Float = 0.40f
    var activeCategoryFilter: String = "All Objects"
    var detectionMode: DetectionMode = DetectionMode.SMART_ML

    enum class DetectionMode(val displayName: String, val description: String) {
        SMART_ML("Smart ML Detection", "Identifies diverse real-world objects and goods using Google ML Kit"),
        PIPES_WOOD_STACKS("Pipes & Wood Stacks", "End cross-section circle detector for PVC, steel pipes, conduits, logs, and wood stacks"),
        SMALL_PARTS("Small Parts / Tray", "Precision contrast engine for hardware, screws, pills, coins, and beads"),
        HYBRID("Hybrid All-Piece", "Combines ML object recognition with high-density piece locators")
    }

    init {
        val options = ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .enableMultipleObjects()
            .enableClassification()
            .build()
        detector = ObjectDetection.getClient(options)
    }

    @OptIn(ExperimentalGetImage::class)
    fun processImageProxy(imageProxy: ImageProxy, shouldCaptureSnapshot: Boolean = false) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        // Real-time performance optimization: skip frame if engine is currently busy
        if (!isBusy.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }

        val startTime = System.currentTimeMillis()
        val rotation = imageProxy.imageInfo.rotationDegrees
        val width = imageProxy.width
        val height = imageProxy.height

        // Optional capture snapshot bitmap for freeze/review mode
        val capturedBitmap: Bitmap? = if (shouldCaptureSnapshot) {
            try {
                mediaImageToBitmap(mediaImage, rotation)
            } catch (_: Exception) {
                null
            }
        } else null

        when (detectionMode) {
            DetectionMode.SMART_ML -> {
                runMlKitDetection(imageProxy, mediaImage, rotation, width, height, startTime, capturedBitmap)
            }
            DetectionMode.PIPES_WOOD_STACKS -> {
                runPipeAndWoodDetection(imageProxy, mediaImage, rotation, width, height, startTime, capturedBitmap)
            }
            DetectionMode.SMALL_PARTS -> {
                runSmallPartsDetection(imageProxy, mediaImage, rotation, width, height, startTime, capturedBitmap)
            }
            DetectionMode.HYBRID -> {
                runHybridDetection(imageProxy, mediaImage, rotation, width, height, startTime, capturedBitmap)
            }
        }
    }

    private fun runMlKitDetection(
        imageProxy: ImageProxy,
        mediaImage: Image,
        rotation: Int,
        width: Int,
        height: Int,
        startTime: Long,
        capturedBitmap: Bitmap?
    ) {
        val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
        detector.process(inputImage)
            .addOnSuccessListener { detectedObjects ->
                val inferenceTime = System.currentTimeMillis() - startTime
                updateFps()

                val pieces = parseMlKitObjects(detectedObjects, width, height, rotation)
                val filteredPieces = filterPiecesByCategory(pieces, activeCategoryFilter, minConfidence)

                onResultsReady(
                    DetectionResult(
                        pieces = filteredPieces,
                        imageWidth = width,
                        imageHeight = height,
                        rotationDegrees = rotation,
                        inferenceTimeMs = inferenceTime,
                        fps = currentFps,
                        snapshotBitmap = capturedBitmap
                    )
                )
            }
            .addOnFailureListener { exception ->
                onError(exception)
            }
            .addOnCompleteListener {
                isBusy.set(false)
                imageProxy.close()
            }
    }

    private fun runSmallPartsDetection(
        imageProxy: ImageProxy,
        mediaImage: Image,
        rotation: Int,
        width: Int,
        height: Int,
        startTime: Long,
        capturedBitmap: Bitmap?
    ) {
        try {
            val pieces = analyzeSmallPartsFromYPlane(mediaImage, width, height, rotation)
            val inferenceTime = System.currentTimeMillis() - startTime
            updateFps()

            val filtered = filterPiecesByCategory(pieces, activeCategoryFilter, minConfidence)
            onResultsReady(
                DetectionResult(
                    pieces = filtered,
                    imageWidth = width,
                    imageHeight = height,
                    rotationDegrees = rotation,
                    inferenceTimeMs = inferenceTime,
                    fps = currentFps,
                    snapshotBitmap = capturedBitmap
                )
            )
        } catch (e: Exception) {
            onError(e)
        } finally {
            isBusy.set(false)
            imageProxy.close()
        }
    }

    private fun runHybridDetection(
        imageProxy: ImageProxy,
        mediaImage: Image,
        rotation: Int,
        width: Int,
        height: Int,
        startTime: Long,
        capturedBitmap: Bitmap?
    ) {
        val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
        detector.process(inputImage)
            .addOnSuccessListener { mlObjects ->
                val mlPieces = parseMlKitObjects(mlObjects, width, height, rotation)
                val smallPieces = try {
                    analyzeSmallPartsFromYPlane(mediaImage, width, height, rotation)
                } catch (_: Exception) {
                    emptyList()
                }

                // Merge detections avoiding duplicates
                val combined = mergePieces(mlPieces, smallPieces)
                val inferenceTime = System.currentTimeMillis() - startTime
                updateFps()

                val filtered = filterPiecesByCategory(combined, activeCategoryFilter, minConfidence)
                onResultsReady(
                    DetectionResult(
                        pieces = filtered,
                        imageWidth = width,
                        imageHeight = height,
                        rotationDegrees = rotation,
                        inferenceTimeMs = inferenceTime,
                        fps = currentFps,
                        snapshotBitmap = capturedBitmap
                    )
                )
            }
            .addOnFailureListener { exception ->
                onError(exception)
            }
            .addOnCompleteListener {
                isBusy.set(false)
                imageProxy.close()
            }
    }

    private fun runPipeAndWoodDetection(
        imageProxy: ImageProxy,
        mediaImage: Image,
        rotation: Int,
        width: Int,
        height: Int,
        startTime: Long,
        capturedBitmap: Bitmap?
    ) {
        try {
            val pieces = analyzePipeAndWoodEndsFromYPlane(mediaImage, width, height, rotation)
            val inferenceTime = System.currentTimeMillis() - startTime
            updateFps()

            val filtered = filterPiecesByCategory(pieces, activeCategoryFilter, minConfidence)
            onResultsReady(
                DetectionResult(
                    pieces = filtered,
                    imageWidth = width,
                    imageHeight = height,
                    rotationDegrees = rotation,
                    inferenceTimeMs = inferenceTime,
                    fps = currentFps,
                    snapshotBitmap = capturedBitmap
                )
            )
        } catch (e: Exception) {
            onError(e)
        } finally {
            isBusy.set(false)
            imageProxy.close()
        }
    }

    /**
     * Precision circular end detection for pipes, conduits, tubes, and wood log stacks.
     * Analyzes radial edge symmetry and concentric circular gradients on the camera luminance buffer.
     */
    private fun analyzePipeAndWoodEndsFromYPlane(
        image: Image,
        width: Int,
        height: Int,
        rotation: Int
    ): List<DetectedPiece> {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride

        val isRotated = rotation == 90 || rotation == 270
        val effWidth = if (isRotated) height else width
        val effHeight = if (isRotated) width else height

        // Downsample grid for 30 FPS responsiveness (step = 8 pixels)
        val step = 8
        val cols = width / step
        val rows = height / step
        val grid = Array(rows) { IntArray(cols) }

        for (r in 0 until rows) {
            val y = r * step
            for (c in 0 until cols) {
                val x = c * step
                val index = y * rowStride + x * pixelStride
                if (index < buffer.limit()) {
                    grid[r][c] = buffer.get(index).toInt() and 0xFF
                }
            }
        }

        // Candidate radii in grid units (corresponding to 16px to 96px on sensor)
        val candidateRadii = listOf(2, 3, 4, 6, 8, 12)
        // 8 angles for radial symmetry sampling
        val angles = listOf(
            Pair(1.0f, 0.0f), Pair(0.707f, 0.707f), Pair(0.0f, 1.0f), Pair(-0.707f, 0.707f),
            Pair(-1.0f, 0.0f), Pair(-0.707f, -0.707f), Pair(0.0f, -1.0f), Pair(0.707f, -0.707f)
        )

        data class CircleCandidate(val r: Int, val c: Int, val radius: Int, val score: Float)
        val candidates = mutableListOf<CircleCandidate>()

        val isWoodMode = activeCategoryFilter.contains("wood", ignoreCase = true) ||
                activeCategoryFilter.contains("log", ignoreCase = true)

        // Stride search across grid
        val searchStep = 2
        for (rad in candidateRadii) {
            val margin = rad + 2
            for (r in margin until rows - margin step searchStep) {
                for (c in margin until cols - margin step searchStep) {
                    val centerVal = grid[r][c]
                    var edgeCount = 0
                    var totalGrad = 0f

                    for ((cosA, sinA) in angles) {
                        val rimR = (r + sinA * rad).toInt().coerceIn(0, rows - 1)
                        val rimC = (c + cosA * rad).toInt().coerceIn(0, cols - 1)
                        val rimVal = grid[rimR][rimC]

                        val outerR = (r + sinA * (rad + 1.8f)).toInt().coerceIn(0, rows - 1)
                        val outerC = (c + cosA * (rad + 1.8f)).toInt().coerceIn(0, cols - 1)
                        val outerVal = grid[outerR][outerC]

                        // Pipe: hollow center or outer rim contrast; Wood: log end face vs bark/gap
                        val grad = if (isWoodMode) {
                            abs(rimVal - outerVal).toFloat()
                        } else {
                            maxOf(abs(centerVal - rimVal), abs(rimVal - outerVal)).toFloat()
                        }

                        if (grad > 18f) {
                            edgeCount++
                            totalGrad += grad
                        }
                    }

                    // Circular cross-section requires consistent radial contrast in at least 5 of 8 directions
                    if (edgeCount >= 5) {
                        val symmetryScore = totalGrad * (edgeCount / 8f)
                        candidates.add(CircleCandidate(r, c, rad, symmetryScore))
                    }
                }
            }
        }

        // Non-Maximum Suppression (NMS) to eliminate duplicate overlapping circles
        candidates.sortByDescending { it.score }
        val accepted = mutableListOf<CircleCandidate>()

        for (cand in candidates) {
            val distTooClose = accepted.any { existing ->
                val dr = (cand.r - existing.r).toFloat()
                val dc = (cand.c - existing.c).toFloat()
                val dist = kotlin.math.sqrt(dr * dr + dc * dc)
                val minR = minOf(cand.radius, existing.radius).toFloat()
                dist < (minR * 1.25f)
            }
            if (!distTooClose) {
                accepted.add(cand)
            }
        }

        val baseLabel = if (isWoodMode) "Wood End" else "Pipe End"
        val baseColor = if (isWoodMode) "#FF9100" else "#00E5FF"

        return accepted.mapIndexed { idx, circ ->
            val boxRadiusPx = circ.radius * step
            val centerXPx = circ.c * step
            val centerYPx = circ.r * step

            val rawRect = Rect(
                centerXPx - boxRadiusPx,
                centerYPx - boxRadiusPx,
                centerXPx + boxRadiusPx,
                centerYPx + boxRadiusPx
            )

            val rotatedBox = rotateRect(rawRect, width, height, rotation)

            DetectedPiece(
                id = idx + 2000,
                label = "$baseLabel #${idx + 1}",
                confidence = (circ.score / 250f).coerceIn(0.70f, 0.98f),
                left = rotatedBox.left.toFloat().coerceIn(0f, effWidth.toFloat()),
                top = rotatedBox.top.toFloat().coerceIn(0f, effHeight.toFloat()),
                right = rotatedBox.right.toFloat().coerceIn(0f, effWidth.toFloat()),
                bottom = rotatedBox.bottom.toFloat().coerceIn(0f, effHeight.toFloat()),
                trackingId = idx + 1,
                colorHex = baseColor,
                isCircular = true
            )
        }
    }

    private fun parseMlKitObjects(
        detectedObjects: List<DetectedObject>,
        imgWidth: Int,
        imgHeight: Int,
        rotation: Int
    ): List<DetectedPiece> {
        val isRotated = rotation == 90 || rotation == 270
        val effWidth = if (isRotated) imgHeight else imgWidth
        val effHeight = if (isRotated) imgWidth else imgHeight

        return detectedObjects.mapIndexed { index, obj ->
            val boundingBox = obj.boundingBox
            val topLabel = obj.labels.maxByOrNull { it.confidence }
            val labelText = topLabel?.text ?: determineLabelFromCategory(topLabel?.index)
            val confidence = topLabel?.confidence ?: 0.75f
            val trackingId = obj.trackingId ?: (index + 1)

            // Clamp bounding box to effective image dimensions
            val left = boundingBox.left.coerceIn(0, effWidth).toFloat()
            val top = boundingBox.top.coerceIn(0, effHeight).toFloat()
            val right = boundingBox.right.coerceIn(0, effWidth).toFloat()
            val bottom = boundingBox.bottom.coerceIn(0, effHeight).toFloat()

            val color = pickColorForLabel(labelText)

            DetectedPiece(
                id = trackingId,
                label = labelText,
                confidence = confidence,
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                trackingId = trackingId,
                colorHex = color
            )
        }
    }

    /**
     * Fast luminance plane blob analyzer optimized for counting hardware, screws, pills, coins on trays.
     * Uses sub-sampled adaptive thresholding across 16x16 or 32x32 blocks to detect isolated piece peaks.
     */
    private fun analyzeSmallPartsFromYPlane(
        image: Image,
        width: Int,
        height: Int,
        rotation: Int
    ): List<DetectedPiece> {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride

        val isRotated = rotation == 90 || rotation == 270
        val effWidth = if (isRotated) height else width
        val effHeight = if (isRotated) width else height

        // Downsample grid for 30 FPS responsiveness
        val step = 12
        val cols = width / step
        val rows = height / step
        val grid = Array(rows) { IntArray(cols) }

        var totalLum = 0L
        var sampleCount = 0
        for (r in 0 until rows) {
            val y = r * step
            for (c in 0 until cols) {
                val x = c * step
                val index = y * rowStride + x * pixelStride
                if (index < buffer.limit()) {
                    val lum = buffer.get(index).toInt() and 0xFF
                    grid[r][c] = lum
                    totalLum += lum
                    sampleCount++
                }
            }
        }

        if (sampleCount == 0) return emptyList()
        val avgLum = (totalLum / sampleCount).toInt()

        // Detect high contrast anomalies (foreground objects darker or lighter than tray background)
        val candidateBoxes = mutableListOf<Rect>()
        val visited = Array(rows) { BooleanArray(cols) }

        for (r in 1 until rows - 1) {
            for (c in 1 until cols - 1) {
                if (visited[r][c]) continue
                val diff = abs(grid[r][c] - avgLum)
                if (diff > 28) {
                    // Flood fill local connected blob
                    var minC = c
                    var maxC = c
                    var minR = r
                    var maxR = r
                    var blobCount = 0

                    val queue = ArrayDeque<Pair<Int, Int>>()
                    queue.add(Pair(r, c))
                    visited[r][c] = true

                    while (queue.isNotEmpty() && blobCount < 80) {
                        val (cr, cc) = queue.removeFirst()
                        blobCount++
                        if (cc < minC) minC = cc
                        if (cc > maxC) maxC = cc
                        if (cr < minR) minR = cr
                        if (cr > maxR) maxR = cr

                        // Check 4 neighbors
                        val neighbors = listOf(
                            Pair(cr - 1, cc), Pair(cr + 1, cc),
                            Pair(cr, cc - 1), Pair(cr, cc + 1)
                        )
                        for ((nr, nc) in neighbors) {
                            if (nr in 0 until rows && nc in 0 until cols && !visited[nr][nc]) {
                                if (abs(grid[nr][nc] - avgLum) > 24) {
                                    visited[nr][nc] = true
                                    queue.add(Pair(nr, nc))
                                }
                            }
                        }
                    }

                    // Filter noise (too small) or giant background blobs (too big)
                    val blobW = (maxC - minC + 1) * step
                    val blobH = (maxR - minR + 1) * step
                    if (blobCount in 2..70 && blobW in 16..(width / 3) && blobH in 16..(height / 3)) {
                        candidateBoxes.add(
                            Rect(
                                minC * step,
                                minR * step,
                                (maxC + 1) * step,
                                (maxR + 1) * step
                            )
                        )
                    }
                }
            }
        }

        // Map candidate boxes taking rotation into account
        return candidateBoxes.mapIndexed { idx, box ->
            val rotatedBox = rotateRect(box, width, height, rotation)
            DetectedPiece(
                id = idx + 1000,
                label = "Piece #${idx + 1}",
                confidence = 0.85f,
                left = rotatedBox.left.toFloat().coerceIn(0f, effWidth.toFloat()),
                top = rotatedBox.top.toFloat().coerceIn(0f, effHeight.toFloat()),
                right = rotatedBox.right.toFloat().coerceIn(0f, effWidth.toFloat()),
                bottom = rotatedBox.bottom.toFloat().coerceIn(0f, effHeight.toFloat()),
                trackingId = idx + 1,
                colorHex = "#00E5FF"
            )
        }
    }

    private fun rotateRect(rect: Rect, origW: Int, origH: Int, rotation: Int): Rect {
        return when (rotation) {
            90 -> Rect(
                rect.top,
                origW - rect.right,
                rect.bottom,
                origW - rect.left
            )
            180 -> Rect(
                origW - rect.right,
                origH - rect.bottom,
                origW - rect.left,
                origH - rect.top
            )
            270 -> Rect(
                origH - rect.bottom,
                rect.left,
                origH - rect.top,
                rect.right
            )
            else -> rect
        }
    }

    private fun mergePieces(mlPieces: List<DetectedPiece>, smallPieces: List<DetectedPiece>): List<DetectedPiece> {
        val merged = mlPieces.toMutableList()
        for (small in smallPieces) {
            val overlaps = mlPieces.any { ml ->
                val overlapX = maxOf(0f, minOf(ml.right, small.right) - maxOf(ml.left, small.left))
                val overlapY = maxOf(0f, minOf(ml.bottom, small.bottom) - maxOf(ml.top, small.top))
                val overlapArea = overlapX * overlapY
                val smallArea = (small.right - small.left) * (small.bottom - small.top)
                overlapArea > (0.35f * smallArea)
            }
            if (!overlaps) {
                merged.add(small)
            }
        }
        return merged
    }

    private fun filterPiecesByCategory(
        pieces: List<DetectedPiece>,
        categoryFilter: String,
        confidence: Float
    ): List<DetectedPiece> {
        return pieces.filter { piece ->
            if (piece.confidence < confidence) return@filter false

            when (categoryFilter) {
                "All Objects" -> true
                "Hardware & Fasteners" -> piece.label.contains("hardware", ignoreCase = true) ||
                        piece.label.contains("screw", ignoreCase = true) ||
                        piece.label.contains("bolt", ignoreCase = true) ||
                        piece.label.contains("nut", ignoreCase = true) ||
                        piece.label.contains("piece", ignoreCase = true) ||
                        piece.label.contains("good", ignoreCase = true)
                "Pills & Medicine" -> piece.label.contains("pill", ignoreCase = true) ||
                        piece.label.contains("medicine", ignoreCase = true) ||
                        piece.label.contains("capsule", ignoreCase = true) ||
                        piece.label.contains("piece", ignoreCase = true)
                "Coins & Tokens" -> piece.label.contains("coin", ignoreCase = true) ||
                        piece.label.contains("token", ignoreCase = true) ||
                        piece.label.contains("piece", ignoreCase = true)
                "Electronics & Components" -> piece.label.contains("electronic", ignoreCase = true) ||
                        piece.label.contains("chip", ignoreCase = true) ||
                        piece.label.contains("good", ignoreCase = true) ||
                        piece.label.contains("piece", ignoreCase = true)
                "Office & Stationery" -> piece.label.contains("office", ignoreCase = true) ||
                        piece.label.contains("pen", ignoreCase = true) ||
                        piece.label.contains("pin", ignoreCase = true) ||
                        piece.label.contains("paper", ignoreCase = true) ||
                        piece.label.contains("piece", ignoreCase = true)
                "Pipes & Conduits" -> piece.label.contains("pipe", ignoreCase = true) ||
                        piece.label.contains("conduit", ignoreCase = true) ||
                        piece.label.contains("tube", ignoreCase = true) ||
                        piece.isCircular ||
                        piece.label.contains("piece", ignoreCase = true)
                "Wood Logs & Stacks" -> piece.label.contains("wood", ignoreCase = true) ||
                        piece.label.contains("log", ignoreCase = true) ||
                        piece.label.contains("timber", ignoreCase = true) ||
                        piece.label.contains("stack", ignoreCase = true) ||
                        piece.isCircular ||
                        piece.label.contains("piece", ignoreCase = true)
                "Produce & Food" -> piece.label.contains("food", ignoreCase = true) ||
                        piece.label.contains("fruit", ignoreCase = true) ||
                        piece.label.contains("piece", ignoreCase = true)
                else -> true
            }
        }
    }

    private fun determineLabelFromCategory(categoryIndex: Int?): String {
        return when (categoryIndex) {
            1 -> "Hardware / Piece"
            2 -> "Item Piece"
            3 -> "Food Item"
            4 -> "Feature"
            5 -> "Organic Piece"
            else -> "Piece"
        }
    }

    private fun pickColorForLabel(label: String): String {
        val lower = label.lowercase()
        return when {
            lower.contains("wood") || lower.contains("log") || lower.contains("timber") || lower.contains("lumber") -> "#FF9100" // Warm Amber Wood
            lower.contains("pipe") || lower.contains("conduit") || lower.contains("tube") -> "#00E5FF" // Neon Cyan
            lower.contains("hardware") || lower.contains("screw") || lower.contains("bolt") || lower.contains("metal") -> "#FFD600" // Amber Gold
            lower.contains("pill") || lower.contains("medicine") || lower.contains("capsule") -> "#00E676" // Emerald Green
            lower.contains("coin") || lower.contains("token") -> "#FFAB00" // Warm Amber
            lower.contains("electronic") || lower.contains("chip") -> "#FF4081" // Vivid Pink
            lower.contains("food") || lower.contains("fruit") -> "#FF6E40" // Vibrant Orange
            lower.contains("office") -> "#7C4DFF" // Electric Violet
            else -> "#00E5FF" // Neon Cyan
        }
    }

    private fun updateFps() {
        frameCount++
        val now = System.currentTimeMillis()
        if (now - fpsTimer >= 1000) {
            currentFps = frameCount
            frameCount = 0
            fpsTimer = now
        }
    }

    private fun mediaImageToBitmap(image: Image, rotation: Int): Bitmap? {
        val yPlane = image.planes[0].buffer
        val uPlane = image.planes[1].buffer
        val vPlane = image.planes[2].buffer

        val ySize = yPlane.remaining()
        val uSize = uPlane.remaining()
        val vSize = vPlane.remaining()

        val nv21 = ByteArray(ySize + uSize + vSize)
        yPlane.get(nv21, 0, ySize)
        vPlane.get(nv21, ySize, vSize)
        uPlane.get(nv21, ySize + vSize, uSize)

        val yuvImage = android.graphics.YuvImage(
            nv21,
            android.graphics.ImageFormat.NV21,
            image.width,
            image.height,
            null
        )

        val out = java.io.ByteArrayOutputStream()
        yuvImage.compressToJpeg(Rect(0, 0, image.width, image.height), 85, out)
        val jpegBytes = out.toByteArray()
        val rawBitmap = android.graphics.BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size) ?: return null

        return if (rotation != 0) {
            val matrix = Matrix()
            matrix.postRotate(rotation.toFloat())
            Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
        } else {
            rawBitmap
        }
    }

    fun close() {
        try {
            detector.close()
        } catch (_: Exception) {}
    }
}
