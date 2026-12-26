package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CountRecordDao {
    @Query("SELECT * FROM count_records ORDER BY timestamp DESC")
    fun getAllRecords(): Flow<List<CountRecord>>

    @Query("SELECT * FROM count_records WHERE id = :id LIMIT 1")
    suspend fun getRecordById(id: Long): CountRecord?

    @Query("SELECT * FROM count_records WHERE categoryFilter = :category ORDER BY timestamp DESC")
    fun getRecordsByCategory(category: String): Flow<List<CountRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: CountRecord): Long

    @Update
    suspend fun updateRecord(record: CountRecord)

    @Delete
    suspend fun deleteRecord(record: CountRecord)

    @Query("DELETE FROM count_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM count_records")
    suspend fun clearAllRecords()

    @Query("SELECT SUM(totalCount) FROM count_records")
    fun getTotalPiecesCounted(): Flow<Int?>

    @Query("SELECT COUNT(*) FROM count_records")
    fun getTotalSessionsCount(): Flow<Int>
}
