package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MiningSessionDao {
  @Query("SELECT * FROM mining_sessions ORDER BY startedAtMillis DESC")
  fun observeAll(): Flow<List<MiningSessionEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(session: MiningSessionEntity): Long

  @Update
  suspend fun update(session: MiningSessionEntity)

  @Query("DELETE FROM mining_sessions WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM mining_sessions")
  suspend fun clearAll()
}

@Dao
interface BenchmarkResultDao {
  @Query("SELECT * FROM benchmark_results ORDER BY timestampMillis DESC")
  fun observeAll(): Flow<List<BenchmarkResultEntity>>

  @Query("SELECT * FROM benchmark_results WHERE succeeded = 1 ORDER BY timestampMillis DESC LIMIT 1")
  fun observeLatestSuccessful(): Flow<BenchmarkResultEntity?>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(result: BenchmarkResultEntity): Long

  @Query("DELETE FROM benchmark_results WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM benchmark_results")
  suspend fun clearAll()
}
