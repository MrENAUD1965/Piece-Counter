package com.example.data

import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

class CountRepository(private val dao: CountRecordDao) {

    val allRecords: Flow<List<CountRecord>> = dao.getAllRecords()
    val totalPiecesCounted: Flow<Int?> = dao.getTotalPiecesCounted()
    val totalSessionsCount: Flow<Int> = dao.getTotalSessionsCount()

    fun getRecordsByCategory(category: String): Flow<List<CountRecord>> {
        return if (category == "All Objects" || category.isEmpty()) {
            dao.getAllRecords()
        } else {
            dao.getRecordsByCategory(category)
        }
    }

    suspend fun getRecordById(id: Long): CountRecord? = dao.getRecordById(id)

    suspend fun insertRecord(record: CountRecord): Long = dao.insertRecord(record)

    suspend fun updateRecord(record: CountRecord) = dao.updateRecord(record)

    suspend fun deleteRecord(record: CountRecord) = dao.deleteRecord(record)

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    suspend fun clearAll() = dao.clearAllRecords()

    /**
     * Generates a CSV formatted string for a single count record.
     */
    fun exportSingleToCsv(record: CountRecord): String {
        val sb = StringBuilder()
        sb.append("ID,Title,Total Pieces,Category Filter,Detection Mode,Confidence,Date,Breakdown,Notes\n")
        sb.append(escapeCsv(record.id.toString())).append(",")
        sb.append(escapeCsv(record.title)).append(",")
        sb.append(record.totalCount).append(",")
        sb.append(escapeCsv(record.categoryFilter)).append(",")
        sb.append(escapeCsv(record.mode)).append(",")
        sb.append(String.format("%.2f", record.confidenceThreshold)).append(",")
        sb.append(escapeCsv(record.formattedDate)).append(",")
        sb.append(escapeCsv(record.breakdownSummary)).append(",")
        sb.append(escapeCsv(record.notes)).append("\n")

        // Also append detailed item breakdown if available
        try {
            val jsonArray = JSONArray(record.itemsJson)
            if (jsonArray.length() > 0) {
                sb.append("\nDetailed Pieces List\n")
                sb.append("Piece #,Label,Confidence,Left,Top,Right,Bottom\n")
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    sb.append(i + 1).append(",")
                    sb.append(escapeCsv(obj.optString("label", "Piece"))).append(",")
                    sb.append(String.format("%.2f", obj.optDouble("confidence", 0.0))).append(",")
                    sb.append(String.format("%.1f", obj.optDouble("left", 0.0))).append(",")
                    sb.append(String.format("%.1f", obj.optDouble("top", 0.0))).append(",")
                    sb.append(String.format("%.1f", obj.optDouble("right", 0.0))).append(",")
                    sb.append(String.format("%.1f", obj.optDouble("bottom", 0.0))).append("\n")
                }
            }
        } catch (_: Exception) {}

        return sb.toString()
    }

    /**
     * Generates a CSV formatted string for all count records.
     */
    fun exportAllToCsv(records: List<CountRecord>): String {
        val sb = StringBuilder()
        sb.append("ID,Title,Total Pieces,Category Filter,Detection Mode,Confidence,Date,Breakdown,Notes\n")
        for (record in records) {
            sb.append(escapeCsv(record.id.toString())).append(",")
            sb.append(escapeCsv(record.title)).append(",")
            sb.append(record.totalCount).append(",")
            sb.append(escapeCsv(record.categoryFilter)).append(",")
            sb.append(escapeCsv(record.mode)).append(",")
            sb.append(String.format("%.2f", record.confidenceThreshold)).append(",")
            sb.append(escapeCsv(record.formattedDate)).append(",")
            sb.append(escapeCsv(record.breakdownSummary)).append(",")
            sb.append(escapeCsv(record.notes)).append("\n")
        }
        return sb.toString()
    }

    /**
     * Generates a structured JSON string for one or all records.
     */
    fun exportToJson(records: List<CountRecord>): String {
        val jsonArray = JSONArray()
        for (record in records) {
            val obj = JSONObject()
            obj.put("id", record.id)
            obj.put("title", record.title)
            obj.put("totalCount", record.totalCount)
            obj.put("categoryFilter", record.categoryFilter)
            obj.put("mode", record.mode)
            obj.put("confidenceThreshold", record.confidenceThreshold.toDouble())
            obj.put("timestamp", record.timestamp)
            obj.put("formattedDate", record.formattedDate)
            obj.put("breakdownSummary", record.breakdownSummary)
            obj.put("notes", record.notes)
            try {
                obj.put("items", JSONArray(record.itemsJson))
            } catch (_: Exception) {
                obj.put("items", JSONArray())
            }
            jsonArray.put(obj)
        }
        return jsonArray.toString(2)
    }

    /**
     * Formats a clean text summary ready for sharing.
     */
    fun formatShareText(record: CountRecord): String {
        val sb = StringBuilder()
        sb.append("📊 PieceCount AI Summary\n")
        sb.append("━━━━━━━━━━━━━━━━━━━━\n")
        sb.append("🏷️ Title: ${record.title}\n")
        sb.append("🔢 Total Count: ${record.totalCount} pieces\n")
        sb.append("🎯 Category: ${record.categoryFilter}\n")
        sb.append("📅 Date: ${record.formattedDate}\n")
        if (record.breakdownSummary.isNotBlank()) {
            sb.append("📋 Breakdown: ${record.breakdownSummary}\n")
        }
        if (record.notes.isNotBlank()) {
            sb.append("📝 Notes: ${record.notes}\n")
        }
        sb.append("━━━━━━━━━━━━━━━━━━━━\n")
        sb.append("Generated with PieceCount AI for Android")
        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        var str = value.replace("\"", "\"\"")
        if (str.contains(",") || str.contains("\n") || str.contains("\"")) {
            str = "\"$str\""
        }
        return str
    }
}
