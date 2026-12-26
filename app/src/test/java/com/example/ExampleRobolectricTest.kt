package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.CountRecord
import com.example.data.CountRecordDao
import com.example.data.CountRepository
import kotlinx.coroutines.flow.flowOf
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private class FakeDao : CountRecordDao {
        val records = mutableListOf<CountRecord>()
        override fun getAllRecords() = flowOf(records)
        override suspend fun getRecordById(id: Long) = records.find { it.id == id }
        override fun getRecordsByCategory(category: String) = flowOf(records.filter { it.categoryFilter == category })
        override suspend fun insertRecord(record: CountRecord): Long {
            records.add(record)
            return record.id
        }
        override suspend fun updateRecord(record: CountRecord) {}
        override suspend fun deleteRecord(record: CountRecord) { records.remove(record) }
        override suspend fun deleteById(id: Long) { records.removeIf { it.id == id } }
        override suspend fun clearAllRecords() { records.clear() }
        override fun getTotalPiecesCounted() = flowOf(records.sumOf { it.totalCount })
        override fun getTotalSessionsCount() = flowOf(records.size)
    }

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("PieceCount", appName)
    }

    @Test
    fun `test Csv Export with JSON breakdown`() {
        val fakeDao = FakeDao()
        val repo = CountRepository(fakeDao)

        val itemsJson = JSONArray().apply {
            put(JSONObject().apply {
                put("label", "M5 Screw")
                put("confidence", 0.95)
                put("left", 10.0)
                put("top", 20.0)
                put("right", 50.0)
                put("bottom", 60.0)
            })
        }.toString()

        val record = CountRecord(
            id = 1,
            title = "Hardware Batch A",
            totalCount = 42,
            categoryFilter = "Hardware & Fasteners",
            mode = "Real-Time ML",
            confidenceThreshold = 0.50f,
            timestamp = 1700000000000L,
            breakdownSummary = "M5 Screw: 42",
            itemsJson = itemsJson,
            notes = "Checked bin 4"
        )

        val csv = repo.exportSingleToCsv(record)
        assertTrue(csv.contains("Hardware Batch A"))
        assertTrue(csv.contains("42"))
        assertTrue(csv.contains("Hardware & Fasteners"))
        assertTrue(csv.contains("M5 Screw"))
    }

    @Test
    fun `test Json Export formatting`() {
        val fakeDao = FakeDao()
        val repo = CountRepository(fakeDao)

        val record = CountRecord(
            id = 5,
            title = "Pills Inventory",
            totalCount = 100,
            categoryFilter = "Pills & Medicine",
            mode = "Small Parts / Tray",
            confidenceThreshold = 0.75f,
            timestamp = 1700000000000L,
            breakdownSummary = "Capsule: 100",
            notes = "Batch 99"
        )

        val json = repo.exportToJson(listOf(record))
        assertTrue(json.contains("\"totalCount\": 100"))
        assertTrue(json.contains("\"categoryFilter\": \"Pills & Medicine\""))
    }

    @Test
    fun `test Pipe and Wood Stack End count export`() {
        val fakeDao = FakeDao()
        val repo = CountRepository(fakeDao)

        val itemsJson = JSONArray().apply {
            put(JSONObject().apply {
                put("label", "Pipe End #1")
                put("confidence", 0.94)
                put("left", 120.0)
                put("top", 180.0)
                put("right", 180.0)
                put("bottom", 240.0)
                put("isCircular", true)
            })
            put(JSONObject().apply {
                put("label", "Pipe End #2")
                put("confidence", 0.92)
                put("left", 190.0)
                put("top", 180.0)
                put("right", 250.0)
                put("bottom", 240.0)
                put("isCircular", true)
            })
        }.toString()

        val record = CountRecord(
            id = 10,
            title = "Steel Conduits Rack 3",
            totalCount = 64,
            categoryFilter = "Pipes & Conduits",
            mode = "Pipes & Wood Stacks",
            confidenceThreshold = 0.60f,
            timestamp = 1700000000000L,
            breakdownSummary = "Pipe End: 64",
            itemsJson = itemsJson,
            notes = "2 inch EMT conduits bundle"
        )

        val csv = repo.exportSingleToCsv(record)
        assertTrue(csv.contains("Steel Conduits Rack 3"))
        assertTrue(csv.contains("Pipes & Conduits"))
        assertTrue(csv.contains("Pipes & Wood Stacks"))

        val shareText = repo.formatShareText(record)
        assertTrue(shareText.contains("64 pieces"))
        assertTrue(shareText.contains("Pipes & Conduits"))
    }
}
