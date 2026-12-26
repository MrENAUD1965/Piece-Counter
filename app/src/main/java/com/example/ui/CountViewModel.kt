package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CountDatabase
import com.example.data.CountRecord
import com.example.data.CountRepository
import com.example.data.DetectedPiece
import com.example.ml.CoordinateTransformer
import com.example.ml.ObjectDetectorHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

enum class Screen {
    CAMERA,
    HISTORY
}

data class CameraUiState(
    val pieces: List<DetectedPiece> = emptyList(),
    val imageWidth: Int = 0,
    val imageHeight: Int = 0,
    val rotationDegrees: Int = 0,
    val fps: Int = 30,
    val latencyMs: Long = 0,
    val activeCategory: String = "All Objects",
    val detectionMode: ObjectDetectorHelper.DetectionMode = ObjectDetectorHelper.DetectionMode.SMART_ML,
    val confidenceThreshold: Float = 0.40f,
    val isTorchOn: Boolean = false,
    val useFrontCamera: Boolean = false,
    val isFrozen: Boolean = false,
    val selectedPiece: DetectedPiece? = null,
    val showSaveDialog: Boolean = false,
    val currentScreen: Screen = Screen.CAMERA
)

class CountViewModel(application: Application) : AndroidViewModel(application) {

    val repository: CountRepository

    init {
        val database = CountDatabase.getDatabase(application)
        repository = CountRepository(database.countRecordDao())
    }

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    val historyRecords: StateFlow<List<CountRecord>> = repository.allRecords
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val totalPiecesAllTime: StateFlow<Int> = repository.totalPiecesCounted
        .map { it ?: 0 }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    val totalSessions: StateFlow<Int> = repository.totalSessionsCount
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    val categories = listOf(
        "All Objects",
        "Pipes & Conduits",
        "Wood Logs & Stacks",
        "Hardware & Fasteners",
        "Pills & Medicine",
        "Coins & Tokens",
        "Electronics & Components",
        "Office & Stationery",
        "Produce & Food"
    )

    fun onDetectionResultsReady(result: ObjectDetectorHelper.DetectionResult) {
        if (_uiState.value.isFrozen) return // Keep frozen snapshot pieces

        _uiState.value = _uiState.value.copy(
            pieces = result.pieces,
            imageWidth = result.imageWidth,
            imageHeight = result.imageHeight,
            rotationDegrees = result.rotationDegrees,
            fps = result.fps,
            latencyMs = result.inferenceTimeMs
        )
    }

    fun toggleTorch() {
        _uiState.value = _uiState.value.copy(isTorchOn = !_uiState.value.isTorchOn)
    }

    fun switchCamera() {
        _uiState.value = _uiState.value.copy(useFrontCamera = !_uiState.value.useFrontCamera)
    }

    fun toggleFreeze() {
        _uiState.value = _uiState.value.copy(isFrozen = !_uiState.value.isFrozen)
    }

    fun setCategory(category: String) {
        val newMode = when {
            category == "Pipes & Conduits" || category == "Wood Logs & Stacks" -> {
                ObjectDetectorHelper.DetectionMode.PIPES_WOOD_STACKS
            }
            category == "Hardware & Fasteners" || category == "Pills & Medicine" -> {
                if (_uiState.value.detectionMode == ObjectDetectorHelper.DetectionMode.PIPES_WOOD_STACKS) {
                    ObjectDetectorHelper.DetectionMode.SMALL_PARTS
                } else _uiState.value.detectionMode
            }
            else -> _uiState.value.detectionMode
        }
        _uiState.value = _uiState.value.copy(activeCategory = category, detectionMode = newMode)
    }

    fun setDetectionMode(mode: ObjectDetectorHelper.DetectionMode) {
        _uiState.value = _uiState.value.copy(detectionMode = mode)
    }

    fun setConfidenceThreshold(threshold: Float) {
        _uiState.value = _uiState.value.copy(confidenceThreshold = threshold)
    }

    fun selectPiece(piece: DetectedPiece?) {
        _uiState.value = _uiState.value.copy(selectedPiece = piece)
    }

    fun renamePiece(piece: DetectedPiece, newName: String) {
        val updated = _uiState.value.pieces.map {
            if (it.id == piece.id) it.copy(label = newName) else it
        }
        _uiState.value = _uiState.value.copy(pieces = updated)
    }

    fun removePiece(piece: DetectedPiece) {
        val updated = _uiState.value.pieces.filter { it.id != piece.id }
        _uiState.value = _uiState.value.copy(pieces = updated, selectedPiece = null)
    }

    fun addManualPieceAt(touchOffset: androidx.compose.ui.geometry.Offset, transformer: CoordinateTransformer) {
        val inverted = transformer.invert(touchOffset)
        val boxRadius = 40f
        val isCircularMode = _uiState.value.detectionMode == ObjectDetectorHelper.DetectionMode.PIPES_WOOD_STACKS ||
                _uiState.value.activeCategory.contains("pipe", ignoreCase = true) ||
                _uiState.value.activeCategory.contains("wood", ignoreCase = true)
        val isWood = _uiState.value.activeCategory.contains("wood", ignoreCase = true)
        val label = if (isCircularMode) {
            if (isWood) "Wood End" else "Pipe End"
        } else "Custom Piece"
        val color = if (isWood) "#FF9100" else "#00E5FF"

        val newPiece = DetectedPiece(
            id = (System.currentTimeMillis() % 100000).toInt(),
            label = label,
            confidence = 1.0f,
            left = (inverted.x - boxRadius).coerceAtLeast(0f),
            top = (inverted.y - boxRadius).coerceAtLeast(0f),
            right = inverted.x + boxRadius,
            bottom = inverted.y + boxRadius,
            trackingId = _uiState.value.pieces.size + 1,
            colorHex = color,
            isCircular = isCircularMode
        )
        _uiState.value = _uiState.value.copy(pieces = _uiState.value.pieces + newPiece)
    }

    fun openSaveDialog() {
        _uiState.value = _uiState.value.copy(showSaveDialog = true)
    }

    fun dismissSaveDialog() {
        _uiState.value = _uiState.value.copy(showSaveDialog = false)
    }

    fun saveCurrentCount(title: String, notes: String, breakdown: String) {
        viewModelScope.launch {
            val currentState = _uiState.value
            val piecesJson = serializePieces(currentState.pieces)
            val record = CountRecord(
                title = title,
                totalCount = currentState.pieces.size,
                categoryFilter = currentState.activeCategory,
                mode = currentState.detectionMode.displayName,
                confidenceThreshold = currentState.confidenceThreshold,
                breakdownSummary = breakdown,
                itemsJson = piecesJson,
                notes = notes
            )
            repository.insertRecord(record)
            _uiState.value = _uiState.value.copy(showSaveDialog = false)
        }
    }

    fun deleteRecord(record: CountRecord) {
        viewModelScope.launch {
            repository.deleteRecord(record)
        }
    }

    fun clearAllRecords() {
        viewModelScope.launch {
            repository.clearAll()
        }
    }

    fun navigateTo(screen: Screen) {
        _uiState.value = _uiState.value.copy(currentScreen = screen)
    }

    private fun serializePieces(pieces: List<DetectedPiece>): String {
        val array = JSONArray()
        pieces.forEach { piece ->
            val obj = JSONObject()
            obj.put("id", piece.id)
            obj.put("label", piece.label)
            obj.put("confidence", piece.confidence.toDouble())
            obj.put("left", piece.left.toDouble())
            obj.put("top", piece.top.toDouble())
            obj.put("right", piece.right.toDouble())
            obj.put("bottom", piece.bottom.toDouble())
            obj.put("trackingId", piece.trackingId)
            obj.put("colorHex", piece.colorHex)
            obj.put("isCircular", piece.isCircular)
            array.put(obj)
        }
        return array.toString()
    }
}
