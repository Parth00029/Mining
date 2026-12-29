package com.example.hardware

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.example.model.BatterySnapshot
import com.example.model.HardwareReport
import com.example.model.ThermalLevel
import com.example.model.ThermalSnapshot
import com.example.nativebridge.NativeMinerBridge
import java.io.File

/**
 * Reads strictly real Android hardware, memory, thermal, battery, and CPU metrics.
 * Returns null ("N/A") whenever Android SELinux or OEM restrictions block a sensor.
 */
class DeviceTelemetryMonitor(private val context: Context) {

  private var prevCpuTotal: Long = -1L
  private var prevCpuIdle: Long = -1L

  fun inspectHardware(): HardwareReport {
    val supportedAbis = Build.SUPPORTED_ABIS?.toList().orEmpty()
    val primaryAbi = supportedAbis.firstOrNull() ?: "unknown"
    val nativeProbe = NativeMinerBridge.probeHardwareJsonOrNull()
    val isArm64 = nativeProbe?.optBoolean("isArm64", false) ?: primaryAbi.equals("arm64-v8a", ignoreCase = true)

    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(memInfo)

    val totalRamMb =
      (nativeProbe?.optLong("totalRamBytes", 0L)?.takeIf { it > 0L } ?: memInfo.totalMem) / (1024L * 1024L)
    val availRamMb =
      (nativeProbe?.optLong("availableRamBytes", 0L)?.takeIf { it > 0L } ?: memInfo.availMem) / (1024L * 1024L)
    val usedRamMb = (totalRamMb - availRamMb).coerceAtLeast(0L)

    val cpuFeatures =
      nativeProbe?.optString("cpuFeatures", "")?.takeIf { it.isNotBlank() }
        ?: readProcCpuFeatures()

    val hasAes =
      when {
        nativeProbe != null -> nativeProbe.optBoolean("hasAes", false)
        cpuFeatures.isNotBlank() -> hasFeatureToken(cpuFeatures, "aes")
        else -> null
      }
    val hasSha2 =
      when {
        nativeProbe != null -> nativeProbe.optBoolean("hasSha2", false)
        cpuFeatures.isNotBlank() -> hasFeatureToken(cpuFeatures, "sha2")
        else -> null
      }
    val hasNeon =
      when {
        nativeProbe != null -> nativeProbe.optBoolean("hasNeon", false)
        cpuFeatures.isNotBlank() -> hasFeatureToken(cpuFeatures, "asimd") || hasFeatureToken(cpuFeatures, "neon")
        else -> null
      }

    val cores =
      nativeProbe?.optInt("onlineCores", 0)?.takeIf { it > 0 }
        ?: Runtime.getRuntime().availableProcessors()

    val fitsLight =
      availRamMb >=
        (HardwareReport.RANDOMX_LIGHT_CACHE_MB +
          HardwareReport.RANDOMX_SCRATCHPAD_PER_THREAD_MB +
          HardwareReport.ANDROID_RAM_HEADROOM_MB)
    val fitsFast =
      availRamMb >=
        (HardwareReport.RANDOMX_FAST_DATASET_MB +
          HardwareReport.RANDOMX_SCRATCHPAD_PER_THREAD_MB +
          HardwareReport.ANDROID_RAM_HEADROOM_MB)

    val maxSafeThreads =
      when {
        !isArm64 || !fitsLight -> 1
        totalRamMb <= 3500L -> if (cores >= 4) 2 else 1
        cores >= 6 -> 3
        cores >= 4 -> 2
        else -> 1
      }

    val socModel =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Build.SOC_MODEL.takeIf { it.isNotBlank() && it != Build.UNKNOWN } ?: readProcHardware()
      } else {
        readProcHardware()
      }

    return HardwareReport(
      primaryAbi = nativeProbe?.optString("arch", primaryAbi) ?: primaryAbi,
      supportedAbis = supportedAbis,
      isArm64 = isArm64,
      deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
      socModel = socModel.ifBlank { "Unavailable" },
      androidRelease = Build.VERSION.RELEASE ?: "Unknown",
      apiLevel = Build.VERSION.SDK_INT,
      cpuCores = cores,
      hasHardwareAes = hasAes,
      hasSha2 = hasSha2,
      hasNeon = hasNeon,
      totalRamMb = totalRamMb,
      availableRamMb = availRamMb,
      usedRamMb = usedRamMb,
      fitsRandomXLight = fitsLight,
      fitsRandomXFast = fitsFast,
      maxSafeThreads = maxSafeThreads,
      cpuFeaturesRaw = cpuFeatures.trim(),
    )
  }

  fun readThermalSnapshot(batteryTempCelsius: Float?): ThermalSnapshot {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    val level =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
        mapThermalStatus(pm.currentThermalStatus)
      } else {
        ThermalLevel.UNAVAILABLE
      }

    val cpuTemp = readCpuTemperatureCelsius()
    return ThermalSnapshot(
      level = level,
      cpuTempCelsius = cpuTemp,
      batteryTempCelsius = batteryTempCelsius,
    )
  }

  fun readBatterySnapshot(): BatterySnapshot {
    val intent =
      runCatching {
          context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }
        .getOrNull() ?: return BatterySnapshot()

    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    val percent =
      if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else null

    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val isCharging =
      status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL

    val rawTemp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
    val tempC =
      if (rawTemp != Int.MIN_VALUE && rawTemp > -500 && rawTemp < 1500) {
        rawTemp / 10f
      } else {
        null
      }

    return BatterySnapshot(
      levelPercent = percent,
      isCharging = isCharging,
      temperatureCelsius = tempC,
    )
  }

  /**
   * Attempts to measure real device CPU utilization from `/proc/stat`.
   * On Android 8+ SELinux commonly blocks `/proc/stat`, in which case this returns null ("N/A").
   */
  fun readCpuUsagePercent(): Float? {
    val line =
      runCatching { File("/proc/stat").bufferedReader().use { it.readLine() } }
        .getOrNull() ?: return null
    if (!line.startsWith("cpu ")) return null

    val parts = line.trim().split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
    if (parts.size < 4) return null

    val idle = parts[3] + (parts.getOrNull(4) ?: 0L)
    val total = parts.sum()

    val result =
      if (prevCpuTotal > 0L && total > prevCpuTotal) {
        val dTotal = total - prevCpuTotal
        val dIdle = (idle - prevCpuIdle).coerceAtLeast(0L)
        (((dTotal - dIdle).toFloat() / dTotal.toFloat()) * 100f).coerceIn(0f, 100f)
      } else {
        null
      }

    prevCpuTotal = total
    prevCpuIdle = idle
    return result
  }

  /**
   * Reads CPU/SoC thermal zone temperature if accessible without root.
   * Never substitutes battery temperature for CPU temperature.
   */
  private fun readCpuTemperatureCelsius(): Float? {
    val thermalDir = File("/sys/class/thermal")
    val zones = runCatching { thermalDir.listFiles { f -> f.name.startsWith("thermal_zone") } }.getOrNull()
      ?: return null

    for (zone in zones) {
      val type = runCatching { File(zone, "type").readText().trim().lowercase() }.getOrNull() ?: continue
      val isCpuZone =
        type.contains("cpu") || type.contains("soc") || type.contains("tsens") || type.contains("ap") || type.contains("core")
      if (!isCpuZone) continue

      val raw = runCatching { File(zone, "temp").readText().trim().toDoubleOrNull() }.getOrNull() ?: continue
      val celsius = if (raw > 1000.0) (raw / 1000.0).toFloat() else raw.toFloat()
      if (celsius in 5f..125f) {
        return celsius
      }
    }
    return null
  }

  private fun readProcCpuFeatures(): String {
    return runCatching {
        File("/proc/cpuinfo").useLines { lines ->
          lines.firstOrNull { it.startsWith("Features") }?.substringAfter(":", "")?.trim() ?: ""
        }
      }
      .getOrDefault("")
  }

  private fun readProcHardware(): String {
    return runCatching {
        File("/proc/cpuinfo").useLines { lines ->
          lines.firstOrNull { it.startsWith("Hardware") }?.substringAfter(":", "")?.trim() ?: ""
        }
      }
      .getOrDefault("")
  }

  private fun hasFeatureToken(features: String, token: String): Boolean {
    return features.lowercase().split(Regex("\\s+")).any { it == token }
  }

  companion object {
    fun mapThermalStatus(status: Int): ThermalLevel {
      return when (status) {
        PowerManager.THERMAL_STATUS_NONE -> ThermalLevel.NONE
        PowerManager.THERMAL_STATUS_LIGHT -> ThermalLevel.LIGHT
        PowerManager.THERMAL_STATUS_MODERATE -> ThermalLevel.MODERATE
        PowerManager.THERMAL_STATUS_SEVERE -> ThermalLevel.SEVERE
        PowerManager.THERMAL_STATUS_CRITICAL -> ThermalLevel.CRITICAL
        PowerManager.THERMAL_STATUS_EMERGENCY -> ThermalLevel.EMERGENCY
        PowerManager.THERMAL_STATUS_SHUTDOWN -> ThermalLevel.SHUTDOWN
        else -> ThermalLevel.UNAVAILABLE
      }
    }
  }
}
