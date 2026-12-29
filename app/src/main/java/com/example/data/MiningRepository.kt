package com.example.data

import android.content.Context
import com.example.data.local.BenchmarkResultEntity
import com.example.data.local.MiningSessionEntity
import com.example.data.local.MyMinerDatabase
import com.example.data.preferences.MinerSettingsDataStore
import com.example.hardware.DeviceTelemetryMonitor
import com.example.model.CheckState
import com.example.model.CompatibilityCheckItem
import com.example.model.EarningsSnapshot
import com.example.model.HardwareReport
import com.example.model.LiveTelemetry
import com.example.model.MinerSettings
import com.example.model.MiningStatus
import com.example.model.NativeEngineInfo
import com.example.model.PoolConfig
import com.example.model.PoolConnectionResult
import com.example.nativebridge.NativeMinerBridge
import com.example.pool.PoolConnectionTester
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject

/**
 * Single source of truth coordinating Room persistence, DataStore preferences,
 * real device telemetry, strict-TLS Stratum pool testing, and JNI bridge calls.
 */
class MiningRepository(context: Context) {

  private val appContext = context.applicationContext
  private val db = MyMinerDatabase.getInstance(appContext)
  private val sessionDao = db.miningSessionDao()
  private val benchmarkDao = db.benchmarkResultDao()
  private val settingsStore = MinerSettingsDataStore(appContext)
  private val telemetryMonitor = DeviceTelemetryMonitor(appContext)
  private val poolTester = PoolConnectionTester()

  val settingsFlow: Flow<MinerSettings> = settingsStore.settingsFlow
  val sessionsFlow: Flow<List<MiningSessionEntity>> = sessionDao.observeAll()
  val benchmarksFlow: Flow<List<BenchmarkResultEntity>> = benchmarkDao.observeAll()
  val latestBenchmarkFlow: Flow<BenchmarkResultEntity?> = benchmarkDao.observeLatestSuccessful()

  private val _nativeEngineInfo = MutableStateFlow(NativeMinerBridge.getEngineInfo())
  val nativeEngineInfo: StateFlow<NativeEngineInfo> = _nativeEngineInfo.asStateFlow()

  private val _hardwareReport = MutableStateFlow(telemetryMonitor.inspectHardware())
  val hardwareReport: StateFlow<HardwareReport> = _hardwareReport.asStateFlow()

  private val _liveTelemetry = MutableStateFlow(sampleTelemetry(MiningStatus.STOPPED, 1, true, null))
  val liveTelemetry: StateFlow<LiveTelemetry> = _liveTelemetry.asStateFlow()

  private val _poolConnection = MutableStateFlow(PoolConnectionResult())
  val poolConnection: StateFlow<PoolConnectionResult> = _poolConnection.asStateFlow()

  private val _earnings = MutableStateFlow(EarningsSnapshot())
  val earnings: StateFlow<EarningsSnapshot> = _earnings.asStateFlow()

  fun refreshDeviceAndEngine() {
    val info = NativeMinerBridge.getEngineInfo()
    val hw = telemetryMonitor.inspectHardware()
    _nativeEngineInfo.value = info
    _hardwareReport.value = hw
    _liveTelemetry.update { current ->
      sampleTelemetry(
        status = current.miningStatus,
        threads = current.activeThreads,
        lowPerf = current.lowPerformanceMode,
        message = current.lastStatusMessage,
        durationSeconds = current.durationSeconds,
      )
    }
  }

  fun updateLiveTelemetry(
    status: MiningStatus,
    threads: Int,
    lowPerf: Boolean,
    message: String?,
    durationSeconds: Long = 0L,
  ) {
    val nativeSnap = NativeMinerBridge.getSnapshot()
    val fresh = sampleTelemetry(status, threads, lowPerf, message, durationSeconds)
    _liveTelemetry.value =
      fresh.copy(
        hashrateHps = if (nativeSnap.hashrateCurrent > 0.0) nativeSnap.hashrateCurrent else null,
        avgHashrateHps = if (nativeSnap.hashrateAvg > 0.0) nativeSnap.hashrateAvg else null,
        peakHashrateHps = if (nativeSnap.hashratePeak > 0.0) nativeSnap.hashratePeak else null,
        acceptedShares = nativeSnap.acceptedShares,
        rejectedShares = nativeSnap.rejectedShares,
        submittedShares = nativeSnap.submittedShares,
      )
  }

  private fun sampleTelemetry(
    status: MiningStatus,
    threads: Int,
    lowPerf: Boolean,
    message: String?,
    durationSeconds: Long = 0L,
  ): LiveTelemetry {
    val hw = telemetryMonitor.inspectHardware()
    _hardwareReport.value = hw
    val battery = telemetryMonitor.readBatterySnapshot()
    val thermal = telemetryMonitor.readThermalSnapshot(battery.temperatureCelsius)
    val cpuUsage = telemetryMonitor.readCpuUsagePercent()

    return LiveTelemetry(
      miningStatus = status,
      hashrateHps = null,
      avgHashrateHps = null,
      peakHashrateHps = null,
      acceptedShares = 0L,
      rejectedShares = 0L,
      submittedShares = 0L,
      durationSeconds = durationSeconds,
      cpuUsagePercent = cpuUsage,
      cpuTempCelsius = thermal.cpuTempCelsius,
      memoryUsedMb = hw.usedRamMb.takeIf { hw.totalRamMb > 0L },
      memoryTotalMb = hw.totalRamMb.takeIf { hw.totalRamMb > 0L },
      memoryAvailableMb = hw.availableRamMb.takeIf { hw.totalRamMb > 0L },
      thermal = thermal,
      battery = battery,
      lastStatusMessage = message,
      activeThreads = threads,
      lowPerformanceMode = lowPerf,
    )
  }

  fun buildCompatibilityChecks(): List<CompatibilityCheckItem> {
    val hw = _hardwareReport.value
    val engine = _nativeEngineInfo.value

    val lightRequired =
      HardwareReport.RANDOMX_LIGHT_CACHE_MB +
        HardwareReport.RANDOMX_SCRATCHPAD_PER_THREAD_MB +
        HardwareReport.ANDROID_RAM_HEADROOM_MB
    val fastRequired =
      HardwareReport.RANDOMX_FAST_DATASET_MB +
        HardwareReport.RANDOMX_SCRATCHPAD_PER_THREAD_MB +
        HardwareReport.ANDROID_RAM_HEADROOM_MB

    return listOf(
      CompatibilityCheckItem(
        id = "abi",
        title = "ARM64 Architecture",
        value = hw.primaryAbi,
        detail =
          if (hw.isArm64) "64-bit ARMv8 ABI confirmed."
          else "Non-ARM64 ABI (${hw.supportedAbis.joinToString()}). XMRig ARM64 binary will not load.",
        state = if (hw.isArm64) CheckState.PASS else CheckState.FAIL,
      ),
      CompatibilityCheckItem(
        id = "native_lib",
        title = "Native Library (JNI)",
        value = if (engine.libraryLoaded) "Loaded" else "Missing",
        detail = engine.loadError ?: "libmyminer_native.so loaded successfully.",
        state = if (engine.libraryLoaded) CheckState.PASS else CheckState.FAIL,
      ),
      CompatibilityCheckItem(
        id = "xmrig_engine",
        title = "XMRig / RandomX Core",
        value = if (engine.xmrigIntegrated) "Linked" else "NOT INTEGRATED",
        detail = engine.statusDetail,
        state = if (engine.xmrigIntegrated) CheckState.PASS else CheckState.FAIL,
      ),
      CompatibilityCheckItem(
        id = "ram_light",
        title = "RandomX Light Mode RAM",
        value = "${hw.availableRamMb} / ${lightRequired} MiB",
        detail =
          if (hw.fitsRandomXLight) "Available RAM meets 256 MiB cache + scratchpad + 512 MiB OS headroom."
          else "Low free RAM. Android LMK may kill RandomX initialization.",
        state = if (hw.fitsRandomXLight) CheckState.PASS else CheckState.WARN,
      ),
      CompatibilityCheckItem(
        id = "ram_fast",
        title = "RandomX Fast Mode RAM",
        value = "${hw.availableRamMb} / ${fastRequired} MiB",
        detail =
          if (hw.fitsRandomXFast) "Sufficient free RAM for 2080 MiB dataset."
          else "Unsafe on ${hw.totalRamMb} MiB devices (virtual RAM swap cannot replace physical RAM). Forced to Light Mode.",
        state = if (hw.fitsRandomXFast) CheckState.PASS else CheckState.WARN,
      ),
      CompatibilityCheckItem(
        id = "aes",
        title = "Hardware AES Crypto",
        value =
          when (hw.hasHardwareAes) {
            true -> "Supported"
            false -> "Not detected"
            null -> "N/A"
          },
        detail = "Checked via ARM64 HWCAP_AES / /proc/cpuinfo for RandomX performance.",
        state =
          when (hw.hasHardwareAes) {
            true -> CheckState.PASS
            false -> CheckState.WARN
            null -> CheckState.UNKNOWN
          },
      ),
    )
  }

  suspend fun runRealBenchmark(threads: Int, durationLimitSeconds: Int): BenchmarkResultEntity {
    refreshDeviceAndEngine()
    val hw = _hardwareReport.value
    val startMs = System.currentTimeMillis()
    val errorMsg = NativeMinerBridge.startBenchmark(threads, durationLimitSeconds)
    val snap = NativeMinerBridge.getSnapshot()
    val succeeded = errorMsg == null && snap.hashrateCurrent > 0.0

    val record =
      BenchmarkResultEntity(
        timestampMillis = startMs,
        threads = threads,
        durationLimitSeconds = durationLimitSeconds,
        succeeded = succeeded,
        measuredHashrateHps = if (succeeded) snap.hashrateCurrent else null,
        algorithm = "rx/0 (Monero RandomX)",
        randomXMode = "light (256 MiB)",
        availableRamMb = hw.availableRamMb,
        hardwareAbi = hw.primaryAbi,
        hasAes = hw.hasHardwareAes,
        errorMessage = errorMsg ?: if (!succeeded) "Native engine returned no measured RandomX hashes." else null,
      )

    benchmarkDao.insert(record)
    return record
  }

  suspend fun testPoolConnection(config: PoolConfig): PoolConnectionResult {
    _poolConnection.value =
      PoolConnectionResult(
        connectionState = com.example.model.ConnectionState.TESTING,
        statusMessage = "Testing Stratum ${if (config.tlsEnabled) "TLS" else "TCP"} handshake…",
      )
    val result = poolTester.testConnection(config)
    _poolConnection.value = result
    return result
  }

  fun buildMiningConfigJson(settings: MinerSettings): String {
    val pool = settings.poolConfig
    return JSONObject()
      .put("algo", "rx/0")
      .put("threads", settings.selectedThreads)
      .put("lowPerformanceMode", settings.lowPerformanceMode)
      .put("maxCpuUsagePercent", if (settings.lowPerformanceMode) 25 else 75)
      .put("randomXLightMode", !_hardwareReport.value.fitsRandomXFast)
      .put(
        "pool",
        JSONObject()
          .put("host", pool.hostname.trim())
          .put("port", pool.port.trim().toIntOrNull() ?: 443)
          .put("user", pool.walletAddress.trim())
          .put("pass", pool.password)
          .put("rigId", pool.workerName.trim())
          .put("tls", pool.tlsEnabled)
          .put("verifyTlsCert", true),
      )
      .toString()
  }

  suspend fun recordSession(session: MiningSessionEntity): Long = sessionDao.insert(session)

  suspend fun updateSession(session: MiningSessionEntity) = sessionDao.update(session)

  suspend fun deleteSession(id: Long) = sessionDao.deleteById(id)

  suspend fun clearSessions() = sessionDao.clearAll()

  suspend fun deleteBenchmark(id: Long) = benchmarkDao.deleteById(id)

  suspend fun clearBenchmarks() = benchmarkDao.clearAll()

  suspend fun updateThreads(threads: Int) = settingsStore.updateThreads(threads)

  suspend fun updateLowPerformanceMode(enabled: Boolean) = settingsStore.updateLowPerformanceMode(enabled)

  suspend fun updatePauseWhileCharging(enabled: Boolean) = settingsStore.updatePauseWhileCharging(enabled)

  suspend fun updateThermalPauseEnabled(enabled: Boolean) = settingsStore.updateThermalPauseEnabled(enabled)

  suspend fun updateCriticalBatteryCutoff(percent: Int) = settingsStore.updateCriticalBatteryCutoff(percent)

  suspend fun updateBenchmarkDuration(seconds: Int) = settingsStore.updateBenchmarkDuration(seconds)

  suspend fun savePoolConfig(config: PoolConfig) = settingsStore.savePoolConfig(config)
}
