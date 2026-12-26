package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ml.CoordinateTransformer
import com.example.ml.ObjectDetectorHelper
import com.example.ui.CameraUiState
import com.example.ui.CountViewModel
import com.example.ui.Screen
import com.example.ui.components.BoundingBoxOverlay
import com.example.ui.components.CameraHud
import com.example.ui.components.CameraPreviewView
import com.example.ui.components.PieceDetailDialog
import com.example.ui.components.SaveCountDialog
import com.example.ui.screens.CountHistoryScreen
import com.example.ui.theme.DarkBgPrimary
import com.example.ui.theme.DarkBgSurface
import com.example.ui.theme.DarkBorder
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.PieceCountTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

class MainActivity : ComponentActivity() {

    private val viewModel: CountViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            PieceCountTheme {
                MainAppScreen(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun MainAppScreen(viewModel: CountViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val historyRecords by viewModel.historyRecords.collectAsStateWithLifecycle()
    val totalPiecesAllTime by viewModel.totalPiecesAllTime.collectAsStateWithLifecycle()
    val totalSessions by viewModel.totalSessions.collectAsStateWithLifecycle()

    // Camera permission check
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasCameraPermission = isGranted
        if (!isGranted) {
            Toast.makeText(context, "Camera permission is required to count pieces", Toast.LENGTH_LONG).show()
        }
    }

    // Storage file export launcher via SAF (zero storage permissions required)
    var pendingExportContent by remember { mutableStateOf<String?>(null) }
    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null && pendingExportContent != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(pendingExportContent!!.toByteArray())
                }
                Toast.makeText(context, "File exported successfully", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                pendingExportContent = null
            }
        }
    }

    fun handleRequestSaveFile(content: String, mimeType: String, suggestedName: String) {
        pendingExportContent = content
        createDocumentLauncher.launch(suggestedName)
    }

    var pendingPdfBytes by remember { mutableStateOf<ByteArray?>(null) }
    val createPdfDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null && pendingPdfBytes != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(pendingPdfBytes!!)
                }
                Toast.makeText(context, "PDF Report saved successfully to Drive / Downloads", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "PDF Export failed: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                pendingPdfBytes = null
            }
        }
    }

    fun handleRequestSavePdf(pdfBytes: ByteArray, suggestedName: String) {
        pendingPdfBytes = pdfBytes
        createPdfDocumentLauncher.launch(suggestedName)
    }

    // ML Engine instance
    val detectorHelper = remember {
        ObjectDetectorHelper(
            onResultsReady = { result ->
                viewModel.onDetectionResultsReady(result)
            },
            onError = { _ ->
                // Engine error handled gracefully
            }
        )
    }

    // Keep detector options in sync with ViewModel state
    LaunchedEffect(uiState.activeCategory, uiState.confidenceThreshold, uiState.detectionMode) {
        detectorHelper.activeCategoryFilter = uiState.activeCategory
        detectorHelper.minConfidence = uiState.confidenceThreshold
        detectorHelper.detectionMode = uiState.detectionMode
    }

    DisposableEffect(Unit) {
        onDispose {
            detectorHelper.close()
        }
    }

    AnimatedContent(
        targetState = uiState.currentScreen,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "screen_transition"
    ) { screen ->
        when (screen) {
            Screen.CAMERA -> {
                if (!hasCameraPermission) {
                    CameraPermissionRationale(
                        onRequestPermission = {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    )
                } else {
                    CameraCountScreen(
                        uiState = uiState,
                        detectorHelper = detectorHelper,
                        categories = viewModel.categories,
                        onCategorySelected = { viewModel.setCategory(it) },
                        onDetectionModeChanged = { viewModel.setDetectionMode(it) },
                        onConfidenceThresholdChanged = { viewModel.setConfidenceThreshold(it) },
                        onToggleTorch = { viewModel.toggleTorch() },
                        onSwitchCamera = { viewModel.switchCamera() },
                        onToggleFreeze = { viewModel.toggleFreeze() },
                        onOpenHistory = { viewModel.navigateTo(Screen.HISTORY) },
                        onSaveCount = { viewModel.openSaveDialog() },
                        onPieceTapped = { piece -> viewModel.selectPiece(piece) },
                        onCanvasTapped = { tapOffset, transformer ->
                            if (uiState.isFrozen) {
                                viewModel.addManualPieceAt(tapOffset, transformer)
                            }
                        },
                        onAddManualPiece = {
                            Toast.makeText(context, "Tap anywhere on screen to add a piece", Toast.LENGTH_SHORT).show()
                        }
                    )

                    // Save Count Dialog
                    if (uiState.showSaveDialog) {
                        SaveCountDialog(
                            totalCount = uiState.pieces.size,
                            categoryFilter = uiState.activeCategory,
                            detectionMode = uiState.detectionMode.displayName,
                            confidenceThreshold = uiState.confidenceThreshold,
                            pieces = uiState.pieces,
                            onDismiss = { viewModel.dismissSaveDialog() },
                            onSave = { title, notes, breakdown ->
                                viewModel.saveCurrentCount(title, notes, breakdown)
                                Toast.makeText(context, "Count saved to local database!", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }

                    // Piece Detail Dialog (inspect / rename / remove)
                    uiState.selectedPiece?.let { piece ->
                        PieceDetailDialog(
                            piece = piece,
                            onDismiss = { viewModel.selectPiece(null) },
                            onRename = { newName -> viewModel.renamePiece(piece, newName) },
                            onRemove = { viewModel.removePiece(piece) }
                        )
                    }
                }
            }

            Screen.HISTORY -> {
                CountHistoryScreen(
                    records = historyRecords,
                    totalPiecesAllTime = totalPiecesAllTime,
                    totalSessions = totalSessions,
                    repository = viewModel.repository,
                    onNavigateBack = { viewModel.navigateTo(Screen.CAMERA) },
                    onDeleteRecord = { record ->
                        viewModel.deleteRecord(record)
                        Toast.makeText(context, "Record deleted", Toast.LENGTH_SHORT).show()
                    },
                    onClearAll = {
                        viewModel.clearAllRecords()
                        Toast.makeText(context, "All history cleared", Toast.LENGTH_SHORT).show()
                    },
                    onRequestSaveFile = { content, mime, name ->
                        handleRequestSaveFile(content, mime, name)
                    },
                    onRequestSavePdf = { bytes, name ->
                        handleRequestSavePdf(bytes, name)
                    }
                )
            }
        }
    }
}

@Composable
fun CameraCountScreen(
    uiState: CameraUiState,
    detectorHelper: ObjectDetectorHelper,
    categories: List<String>,
    onCategorySelected: (String) -> Unit,
    onDetectionModeChanged: (ObjectDetectorHelper.DetectionMode) -> Unit,
    onConfidenceThresholdChanged: (Float) -> Unit,
    onToggleTorch: () -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleFreeze: () -> Unit,
    onOpenHistory: () -> Unit,
    onSaveCount: () -> Unit,
    onPieceTapped: (com.example.data.DetectedPiece) -> Unit,
    onCanvasTapped: (androidx.compose.ui.geometry.Offset, CoordinateTransformer) -> Unit,
    onAddManualPiece: () -> Unit,
    modifier: Modifier = Modifier
) {
    var captureSnapshotRequested by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. CameraX Hardware Preview View
        CameraPreviewView(
            detectorHelper = detectorHelper,
            isTorchOn = uiState.isTorchOn,
            useFrontCamera = uiState.useFrontCamera,
            isFrozen = uiState.isFrozen,
            requestSnapshot = captureSnapshotRequested,
            onSnapshotCaptured = { captureSnapshotRequested = false },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Real-Time HUD Bounding Box Overlay
        BoundingBoxOverlay(
            pieces = uiState.pieces,
            imageWidth = uiState.imageWidth,
            imageHeight = uiState.imageHeight,
            rotationDegrees = uiState.rotationDegrees,
            isFrontCamera = uiState.useFrontCamera,
            selectedPieceId = uiState.selectedPiece?.id,
            onPieceTapped = onPieceTapped,
            onCanvasTapped = { tapOffset ->
                if (uiState.imageWidth > 0 && uiState.imageHeight > 0) {
                    val transformer = CoordinateTransformer(
                        imageWidth = uiState.imageWidth,
                        imageHeight = uiState.imageHeight,
                        isRotated = uiState.rotationDegrees == 90 || uiState.rotationDegrees == 270,
                        viewWidth = 1080f,
                        viewHeight = 1920f,
                        isFrontCamera = uiState.useFrontCamera
                    )
                    onCanvasTapped(tapOffset, transformer)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // 3. Heads-Up Display (Counter, Filters, Shutter)
        CameraHud(
            pieceCount = uiState.pieces.size,
            fps = uiState.fps,
            latencyMs = uiState.latencyMs,
            activeCategory = uiState.activeCategory,
            onCategorySelected = onCategorySelected,
            categories = categories,
            detectionMode = uiState.detectionMode,
            onDetectionModeChanged = onDetectionModeChanged,
            confidenceThreshold = uiState.confidenceThreshold,
            onConfidenceThresholdChanged = onConfidenceThresholdChanged,
            isTorchOn = uiState.isTorchOn,
            onToggleTorch = onToggleTorch,
            onSwitchCamera = onSwitchCamera,
            isFrozen = uiState.isFrozen,
            onToggleFreeze = {
                if (!uiState.isFrozen) {
                    captureSnapshotRequested = true
                }
                onToggleFreeze()
            },
            onOpenHistory = onOpenHistory,
            onSaveCount = onSaveCount,
            onAddManualPiece = onAddManualPiece,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun CameraPermissionRationale(
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DarkBgPrimary)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .border(1.dp, DarkBorder, RoundedCornerShape(24.dp)),
            color = DarkBgSurface,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(NeonCyan.copy(alpha = 0.15f))
                        .border(2.dp, NeonCyan, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(40.dp)
                    )
                }

                Text(
                    text = "Camera Access Required",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )

                Text(
                    text = "PieceCount AI needs camera access to detect, count, and track pieces and hardware in real time with machine learning.",
                    fontSize = 14.sp,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                    lineHeight = 20.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = onRequestPermission,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonCyan,
                        contentColor = DarkBgPrimary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("enable_camera_button")
                ) {
                    Text(
                        text = "Enable Camera Access",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
