package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.MinerSettings
import com.example.model.PoolConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.minerSettingsStore: DataStore<Preferences> by
  preferencesDataStore(name = "myminer_settings")

/**
 * Stores conservative mining preferences and non-secret public pool configuration in DataStore.
 * Never stores wallet private keys or seed phrases.
 */
class MinerSettingsDataStore(private val context: Context) {

  private object Keys {
    val SELECTED_THREADS = intPreferencesKey("selected_threads")
    val LOW_PERF_MODE = booleanPreferencesKey("low_performance_mode")
    val PAUSE_WHILE_CHARGING = booleanPreferencesKey("pause_while_charging")
    val THERMAL_PAUSE_ENABLED = booleanPreferencesKey("thermal_pause_enabled")
    val CRITICAL_BATTERY_PERCENT = intPreferencesKey("critical_battery_percent")
    val BENCHMARK_DURATION_SEC = intPreferencesKey("benchmark_duration_sec")

    val POOL_HOSTNAME = stringPreferencesKey("pool_hostname")
    val POOL_PORT = stringPreferencesKey("pool_port")
    val WALLET_ADDRESS = stringPreferencesKey("wallet_address")
    val WORKER_NAME = stringPreferencesKey("worker_name")
    val POOL_PASSWORD = stringPreferencesKey("pool_password")
    val POOL_TLS_ENABLED = booleanPreferencesKey("pool_tls_enabled")
  }

  val settingsFlow: Flow<MinerSettings> =
    context.minerSettingsStore.data.map { prefs ->
      MinerSettings(
        selectedThreads = (prefs[Keys.SELECTED_THREADS] ?: 1).coerceIn(1, 3),
        lowPerformanceMode = prefs[Keys.LOW_PERF_MODE] ?: true,
        pauseWhileCharging = prefs[Keys.PAUSE_WHILE_CHARGING] ?: true,
        thermalPauseEnabled = prefs[Keys.THERMAL_PAUSE_ENABLED] ?: true,
        criticalBatteryCutoffPercent = (prefs[Keys.CRITICAL_BATTERY_PERCENT] ?: 15).coerceIn(10, 40),
        benchmarkDurationSeconds = (prefs[Keys.BENCHMARK_DURATION_SEC] ?: 30).coerceIn(15, 60),
        poolConfig =
          PoolConfig(
            hostname = prefs[Keys.POOL_HOSTNAME].orEmpty(),
            port = prefs[Keys.POOL_PORT] ?: "443",
            walletAddress = prefs[Keys.WALLET_ADDRESS].orEmpty(),
            workerName = prefs[Keys.WORKER_NAME] ?: "myminer-android",
            password = prefs[Keys.POOL_PASSWORD] ?: "x",
            tlsEnabled = prefs[Keys.POOL_TLS_ENABLED] ?: true,
          ),
      )
    }

  suspend fun updateThreads(threads: Int) {
    context.minerSettingsStore.edit { it[Keys.SELECTED_THREADS] = threads.coerceIn(1, 3) }
  }

  suspend fun updateLowPerformanceMode(enabled: Boolean) {
    context.minerSettingsStore.edit { it[Keys.LOW_PERF_MODE] = enabled }
  }

  suspend fun updatePauseWhileCharging(enabled: Boolean) {
    context.minerSettingsStore.edit { it[Keys.PAUSE_WHILE_CHARGING] = enabled }
  }

  suspend fun updateThermalPauseEnabled(enabled: Boolean) {
    context.minerSettingsStore.edit { it[Keys.THERMAL_PAUSE_ENABLED] = enabled }
  }

  suspend fun updateCriticalBatteryCutoff(percent: Int) {
    context.minerSettingsStore.edit { it[Keys.CRITICAL_BATTERY_PERCENT] = percent.coerceIn(10, 40) }
  }

  suspend fun updateBenchmarkDuration(seconds: Int) {
    context.minerSettingsStore.edit { it[Keys.BENCHMARK_DURATION_SEC] = seconds.coerceIn(15, 60) }
  }

  suspend fun savePoolConfig(config: PoolConfig) {
    context.minerSettingsStore.edit {
      it[Keys.POOL_HOSTNAME] = config.hostname.trim()
      it[Keys.POOL_PORT] = config.port.trim()
      it[Keys.WALLET_ADDRESS] = config.walletAddress.trim()
      it[Keys.WORKER_NAME] = config.workerName.trim()
      it[Keys.POOL_PASSWORD] = config.password
      it[Keys.POOL_TLS_ENABLED] = config.tlsEnabled
    }
  }
}
