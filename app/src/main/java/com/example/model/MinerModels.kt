package com.example.model

enum class MiningStatus(val label: String) {
  STOPPED("Stopped"),
  INITIALIZING("Initializing"),
  BENCHMARKING("Benchmarking"),
  CONNECTING("Connecting"),
  MINING("Mining"),
  PAUSED("Paused"),
  ERROR("Error"),
}

enum class ThermalLevel(val label: String, val isElevated: Boolean, val isSevere: Boolean) {
  UNAVAILABLE("N/A", false, false),
  NONE("Nominal", false, false),
  LIGHT("Light", false, false),
  MODERATE("Moderate", true, false),
  SEVERE("Severe", true, true),
  CRITICAL("Critical", true, true),
  EMERGENCY("Emergency", true, true),
  SHUTDOWN("Shutdown", true, true),
}

enum class CheckState {
  PASS,
  WARN,
  FAIL,
  UNKNOWN,
}

data class CompatibilityCheckItem(
  val id: String,
  val title: String,
  val value: String,
  val detail: String,
  val state: CheckState,
)

data class NativeEngineInfo(
  val libraryLoaded: Boolean,
  val xmrigIntegrated: Boolean,
  val engineName: String,
  val engineVersion: String,
  val license: String,
  val algorithm: String,
  val statusDetail: String,
  val loadError: String? = null,
)

data class NativeEngineSnapshot(
  val state: MiningStatus = MiningStatus.STOPPED,
  val hashrateCurrent: Double = 0.0,
  val hashrateAvg: Double = 0.0,
  val hashratePeak: Double = 0.0,
  val acceptedShares: Long = 0L,
  val rejectedShares: Long = 0L,
  val submittedShares: Long = 0L,
  val poolDifficulty: Long? = null,
  val uptimeSeconds: Long = 0L,
  val randomXLightMode: Boolean = true,
  val lastError: String? = null,
)

data class HardwareReport(
  val primaryAbi: String = "unknown",
  val supportedAbis: List<String> = emptyList(),
  val isArm64: Boolean = false,
  val deviceModel: String = "",
  val socModel: String = "",
  val androidRelease: String = "",
  val apiLevel: Int = 0,
  val cpuCores: Int = 0,
  val hasHardwareAes: Boolean? = null,
  val hasSha2: Boolean? = null,
  val hasNeon: Boolean? = null,
  val totalRamMb: Long = 0L,
  val availableRamMb: Long = 0L,
  val usedRamMb: Long = 0L,
  val fitsRandomXLight: Boolean = false,
  val fitsRandomXFast: Boolean = false,
  val maxSafeThreads: Int = 1,
  val cpuFeaturesRaw: String = "",
) {
  companion object {
    const val RANDOMX_LIGHT_CACHE_MB = 256L
    const val RANDOMX_FAST_DATASET_MB = 2080L
    const val RANDOMX_SCRATCHPAD_PER_THREAD_MB = 2L
    const val ANDROID_RAM_HEADROOM_MB = 512L
  }
}

data class ThermalSnapshot(
  val level: ThermalLevel = ThermalLevel.UNAVAILABLE,
  val cpuTempCelsius: Float? = null,
  val batteryTempCelsius: Float? = null,
)

data class BatterySnapshot(
  val levelPercent: Int? = null,
  val isCharging: Boolean = false,
  val temperatureCelsius: Float? = null,
)

data class LiveTelemetry(
  val miningStatus: MiningStatus = MiningStatus.STOPPED,
  val hashrateHps: Double? = null,
  val avgHashrateHps: Double? = null,
  val peakHashrateHps: Double? = null,
  val acceptedShares: Long = 0L,
  val rejectedShares: Long = 0L,
  val submittedShares: Long = 0L,
  val durationSeconds: Long = 0L,
  val cpuUsagePercent: Float? = null,
  val cpuTempCelsius: Float? = null,
  val memoryUsedMb: Long? = null,
  val memoryTotalMb: Long? = null,
  val memoryAvailableMb: Long? = null,
  val thermal: ThermalSnapshot = ThermalSnapshot(),
  val battery: BatterySnapshot = BatterySnapshot(),
  val lastStatusMessage: String? = null,
  val activeThreads: Int = 1,
  val lowPerformanceMode: Boolean = true,
)

data class PoolConfig(
  val hostname: String = "",
  val port: String = "443",
  val walletAddress: String = "",
  val workerName: String = "myminer-android",
  val password: String = "x",
  val tlsEnabled: Boolean = true,
)

enum class ConnectionState {
  DISCONNECTED,
  TESTING,
  TCP_ONLY_REACHABLE,
  AUTHENTICATED,
  FAILED,
}

data class PoolConnectionResult(
  val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
  val authenticated: Boolean = false,
  val tlsVerified: Boolean = false,
  val tlsProtocol: String? = null,
  val poolDifficulty: Long? = null,
  val lastAcceptedShareTimestamp: Long? = null,
  val rejectedShareCount: Long = 0L,
  val errorMessage: String? = null,
  val statusMessage: String = "Not connected",
  val checkedAtMillis: Long? = null,
)

data class EarningsSnapshot(
  val confirmedBalanceXmr: Double? = null,
  val pendingBalanceXmr: Double? = null,
  val totalEarnedXmr: Double? = null,
  val minimumPayoutXmr: Double? = null,
  val lastPayoutTimestamp: Long? = null,
  val poolReportedRewardNote: String = "No pool-reported payment data available.",
  val submittedShares: Long = 0L,
  val acceptedShares: Long = 0L,
  val latestBenchmarkHps: Double? = null,
)

data class MinerSettings(
  val selectedThreads: Int = 1,
  val lowPerformanceMode: Boolean = true,
  val pauseWhileCharging: Boolean = true,
  val thermalPauseEnabled: Boolean = true,
  val criticalBatteryCutoffPercent: Int = 15,
  val benchmarkDurationSeconds: Int = 30,
  val poolConfig: PoolConfig = PoolConfig(),
)
