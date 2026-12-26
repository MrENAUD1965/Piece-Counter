package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [CountRecord::class], version = 1, exportSchema = false)
abstract class CountDatabase : RoomDatabase() {
    abstract fun countRecordDao(): CountRecordDao

    companion object {
        @Volatile
        private var INSTANCE: CountDatabase? = null

        fun getDatabase(context: Context): CountDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    CountDatabase::class.java,
                    "piece_counter_db"
                ).fallbackToDestructiveMigration().build()
                INSTANCE = instance
                instance
            }
        }
    }
}
