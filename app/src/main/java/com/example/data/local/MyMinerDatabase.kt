package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [MiningSessionEntity::class, BenchmarkResultEntity::class],
  version = 1,
  exportSchema = false,
)
abstract class MyMinerDatabase : RoomDatabase() {
  abstract fun miningSessionDao(): MiningSessionDao
  abstract fun benchmarkResultDao(): BenchmarkResultDao

  companion object {
    @Volatile private var instance: MyMinerDatabase? = null

    fun getInstance(context: Context): MyMinerDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                MyMinerDatabase::class.java,
                "myminer_local.db",
              )
              .build()
              .also { instance = it }
        }
    }
  }
}
