package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Represents an individual detected piece or object in a count session.
 */
data class DetectedPiece(
    val id: Int,
    val label: String,
    val confidence: Float,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val trackingId: Int? = null,
    val colorHex: String = "#00E5FF",
    val isCircular: Boolean = false
)

/**
 * Room entity representing a saved piece count session.
 */
@Entity(tableName = "count_records")
data class CountRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val totalCount: Int,
    val categoryFilter: String = "All Objects",
    val mode: String = "Real-Time ML",
    val confidenceThreshold: Float = 0.5f,
    val timestamp: Long = System.currentTimeMillis(),
    val breakdownSummary: String = "", // e.g., "Hardware: 24, Fasteners: 18"
    val itemsJson: String = "[]",      // Serialized piece coordinates and labels
    val notes: String = "",
    val photoUri: String? = null
) {
    val formattedDate: String
        get() {
            val sdf = SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.getDefault())
            return sdf.format(Date(timestamp))
        }

    val formattedShortDate: String
        get() {
            val sdf = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault())
            return sdf.format(Date(timestamp))
        }
}
