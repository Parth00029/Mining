package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.MyMinerApplication
import com.example.data.local.BenchmarkResultEntity
import com.example.data.local.MiningSessionEntity
import com.example.model.CompatibilityCheckItem
import com.example.model.ConnectionState
import com.example.model.EarningsSnapshot
import com.example.model.HardwareReport
import com.example.model.LiveTelemetry
import com.example.model.MinerSettings
import com.example.model.MiningStatus
import com.example.model.NativeEngineInfo
import com.example.model.PoolConfig
import com.example.model.PoolConnectionResult
import com.example.pool.PoolValidationResult
import com.example.pool.PoolValidator
import com.example.service.MiningForegroundService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = (application as MyMinerApplication).repository

  val settings: StateFlow<MinerSettings> =
    repository.settingsFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = MinerSettings(),
    )

  val nativeEngineInfo: StateFlow<NativeEngineInfo> = repository.nativeEngineInfo
  val hardwareReport: StateFlow<HardwareReport> = repository.hardwareReport
  val liveTelemetry: StateFlow<LiveTelemetry> = repository.liveTelemetry
  val poolConnection: StateFlow<PoolConnectionResult> = repository.poolConnection

  val sessions: StateFlow<List<MiningSessionEntity>> =
    repository.sessionsFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = emptyList(),
    )

  val benchmarks: StateFlow<List<BenchmarkResultEntity>> =
    repository.benchmarksFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = emptyList(),
    )

  val earnings: StateFlow<EarningsSnapshot> =
    combine(repository.earnings, repository.latestBenchmarkFlow, repository.liveTelemetry) {
      base, latestBench, live ->
      base.copy(
        submittedShares = live.submittedShares,
        acceptedShares = live.acceptedShares,
        latestBenchmarkHps = latestBench?.measuredHashrateHps,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = EarningsSnapshot(),
    )

  private val _compatibilityChecks = MutableStateFlow(repository.buildCompatibilityChecks())
  val compatibilityChecks: StateFlow<List<CompatibilityCheckItem>> = _compatibilityChecks.asStateFlow()

  private val _isBenchmarkRunning = MutableStateFlow(false)
  val isBenchmarkRunning: StateFlow<Boolean> = _isBenchmarkRunning.asStateFlow()

  private val _benchmarkMessage = MutableStateFlow<String?>(null)
  val benchmarkMessage: StateFlow<String?> = _benchmarkMessage.asStateFlow()

  private val _poolValidation = MutableStateFlow<PoolValidationResult?>(null)
  val poolValidation: StateFlow<PoolValidationResult?> = _poolValidation.asStateFlow()

  private val _snackbarMessage = MutableStateFlow<String?>(null)
  val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

  init {
    // Poll real device telemetry (RAM, thermal status, battery, CPU%) gently every 3 seconds.
    // Never starts mining or creates fake hashrate.
    viewModelScope.launch {
      while (isActive) {
        repository.refreshDeviceAndEngine()
        _compatibilityChecks.value = repository.buildCompatibilityChecks()
        delay(3_000L)
      }
    }
  }

  fun refreshDiagnostics() {
    repository.refreshDeviceAndEngine()
    _compatibilityChecks.value = repository.buildCompatibilityChecks()
  }

  fun startMining() {
    val currentPool = settings.value.poolConfig
    val validation = PoolValidator.validate(currentPool)
    if (!validation.isValid) {
      _snackbarMessage.value = "Configure a valid pool hostname and Monero wallet address in Pool Settings first."
      repository.updateLiveTelemetry(
        status = MiningStatus.ERROR,
        threads = settings.value.selectedThreads,
        lowPerf = settings.value.lowPerformanceMode,
        message = "Pool configuration invalid or incomplete.",
      )
      return
    }
    MiningForegroundService.startMining(getApplication())
  }

  fun stopMining() {
    MiningForegroundService.sendAction(getApplication(), MiningForegroundService.ACTION_STOP)
  }

  fun pauseMining() {
    MiningForegroundService.sendAction(getApplication(), MiningForegroundService.ACTION_PAUSE)
  }

  fun resumeMining() {
    MiningForegroundService.sendAction(getApplication(), MiningForegroundService.ACTION_RESUME)
  }

  fun setThreadCount(threads: Int) {
    val maxSafe = hardwareReport.value.maxSafeThreads
    val clamped = threads.coerceIn(1, maxSafe.coerceAtLeast(1))
    viewModelScope.launch {
      repository.updateThreads(clamped)
      if (threads > maxSafe) {
        _snackbarMessage.value = "Limited to $maxSafe thread(s) based on RAM/CPU safety check."
      }
    }
  }

  fun setLowPerformanceMode(enabled: Boolean) {
    viewModelScope.launch { repository.updateLowPerformanceMode(enabled) }
  }

  fun setPauseWhileCharging(enabled: Boolean) {
    viewModelScope.launch { repository.updatePauseWhileCharging(enabled) }
  }

  fun setThermalPauseEnabled(enabled: Boolean) {
    viewModelScope.launch { repository.updateThermalPauseEnabled(enabled) }
  }

  fun setCriticalBatteryCutoff(percent: Int) {
    viewModelScope.launch { repository.updateCriticalBatteryCutoff(percent) }
  }

  fun setBenchmarkDuration(seconds: Int) {
    viewModelScope.launch { repository.updateBenchmarkDuration(seconds) }
  }

  fun runBenchmark() {
    if (_isBenchmarkRunning.value) return
    viewModelScope.launch {
      _isBenchmarkRunning.value = true
      _benchmarkMessage.value = "Checking hardware and attempting RandomX initialization…"
      val record =
        repository.runRealBenchmark(
          threads = settings.value.selectedThreads,
          durationLimitSeconds = settings.value.benchmarkDurationSeconds,
        )
      _compatibilityChecks.value = repository.buildCompatibilityChecks()
      _benchmarkMessage.value =
        if (record.succeeded) {
          "Measured ${String.format("%.1f H/s", record.measuredHashrateHps ?: 0.0)} on ${record.threads} thread(s)."
        } else {
          record.errorMessage ?: "Benchmark could not run."
        }
      _isBenchmarkRunning.value = false
    }
  }

  fun validateAndSavePool(config: PoolConfig) {
    val validation = PoolValidator.validate(config)
    _poolValidation.value = validation
    if (!validation.isValid) {
      _snackbarMessage.value = "Fix highlighted pool configuration errors before saving."
      return
    }
    viewModelScope.launch {
      repository.savePoolConfig(config)
      _snackbarMessage.value = "Pool settings saved locally. Tap Test Connection to verify Stratum handshake."
    }
  }

  fun testPoolConnection(config: PoolConfig) {
    val validation = PoolValidator.validate(config)
    _poolValidation.value = validation
    if (!validation.isValid) {
      _snackbarMessage.value = "Cannot test connection: fix pool validation errors first."
      return
    }
    if (poolConnection.value.connectionState == ConnectionState.TESTING) return
    viewModelScope.launch {
      repository.savePoolConfig(config)
      val res = repository.testPoolConnection(config)
      _snackbarMessage.value = res.errorMessage ?: res.statusMessage
    }
  }

  fun deleteSession(id: Long) {
    viewModelScope.launch { repository.deleteSession(id) }
  }

  fun clearSessions() {
    viewModelScope.launch { repository.clearSessions() }
  }

  fun deleteBenchmark(id: Long) {
    viewModelScope.launch { repository.deleteBenchmark(id) }
  }

  fun clearBenchmarks() {
    viewModelScope.launch { repository.clearBenchmarks() }
  }

  fun clearSnackbar() {
    _snackbarMessage.value = null
  }
}
