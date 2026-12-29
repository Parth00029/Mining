package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "mining_sessions")
data class MiningSessionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val startedAtMillis: Long,
  val endedAtMillis: Long? = null,
  val durationSeconds: Long = 0L,
  val mode: String,
  val threads: Int,
  val lowPerformanceMode: Boolean,
  val poolHostname: String,
  val avgHashrateHps: Double? = null,
  val peakHashrateHps: Double? = null,
  val acceptedShares: Long = 0L,
  val rejectedShares: Long = 0L,
  val exitStatus: String,
  val notes: String,
)

@Entity(tableName = "benchmark_results")
data class BenchmarkResultEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val timestampMillis: Long,
  val threads: Int,
  val durationLimitSeconds: Int,
  val succeeded: Boolean,
  val measuredHashrateHps: Double? = null,
  val algorithm: String,
  val randomXMode: String,
  val availableRamMb: Long,
  val hardwareAbi: String,
  val hasAes: Boolean?,
  val errorMessage: String? = null,
)
