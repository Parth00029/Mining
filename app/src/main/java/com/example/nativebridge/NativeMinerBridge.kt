package com.example.nativebridge

import com.example.BuildConfig
import com.example.model.MiningStatus
import com.example.model.NativeEngineInfo
import com.example.model.NativeEngineSnapshot
import org.json.JSONObject

/**
 * JNI bridge to `libmyminer_native.so` (`app/src/main/cpp/myminer_jni.cpp`).
 *
 * Strictly honest: if the native library is not compiled into this APK (e.g., built without NDK)
 * or upstream GPL-3.0 XMRig/RandomX sources are not linked, this class reports that explicitly
 * and never substitutes simulated hashing or fabricated metrics.
 */
object NativeMinerBridge {

  private const val NATIVE_LIB_NAME = "myminer_native"

  val isLibraryLoaded: Boolean
  val loadErrorMessage: String?

  init {
    var loaded = false
    var error: String? = null
    try {
      System.loadLibrary(NATIVE_LIB_NAME)
      loaded = true
    } catch (t: UnsatisfiedLinkError) {
      error =
        if (!BuildConfig.NATIVE_BUILD_CONFIGURED) {
          "lib$NATIVE_LIB_NAME.so was not compiled into this APK because Android NDK/CMake were unavailable in the build environment."
        } else {
          "Failed to load lib$NATIVE_LIB_NAME.so: ${t.message ?: "UnsatisfiedLinkError"}"
        }
    } catch (t: SecurityException) {
      error = "SecurityException loading native library: ${t.message}"
    }
    isLibraryLoaded = loaded
    loadErrorMessage = error
  }

  private external fun nativeGetEngineInfoJson(): String
  private external fun nativeProbeHardwareJson(): String
  private external fun nativeStartBenchmark(threads: Int, maxDurationSeconds: Int): String
  private external fun nativeStopBenchmark()
  private external fun nativeStartMining(configJson: String): String
  private external fun nativePauseMining()
  private external fun nativeResumeMining()
  private external fun nativeStopMining()
  private external fun nativeGetSnapshotJson(): String

  fun getEngineInfo(): NativeEngineInfo {
    if (!isLibraryLoaded) {
      return NativeEngineInfo(
        libraryLoaded = false,
        xmrigIntegrated = false,
        engineName = "XMRig (NOT INTEGRATED)",
        engineVersion = "unavailable",
        license = "GPL-3.0 (upstream XMRig)",
        algorithm = "rx/0 (Monero RandomX)",
        statusDetail =
          loadErrorMessage
            ?: "Native library lib$NATIVE_LIB_NAME.so is not present in this build. " +
              "No RandomX hashing or pool mining is executed.",
        loadError = loadErrorMessage,
      )
    }

    return runCatching {
        val json = JSONObject(nativeGetEngineInfoJson())
        NativeEngineInfo(
          libraryLoaded = true,
          xmrigIntegrated = json.optBoolean("xmrigIntegrated", false),
          engineName = json.optString("engineName", "XMRig"),
          engineVersion = json.optString("engineVersion", "unknown"),
          license = json.optString("license", "GPL-3.0"),
          algorithm = json.optString("algorithm", "rx/0 (Monero RandomX)"),
          statusDetail = json.optString("statusDetail", ""),
        )
      }
      .getOrElse { ex ->
        NativeEngineInfo(
          libraryLoaded = true,
          xmrigIntegrated = false,
          engineName = "XMRig (JNI error)",
          engineVersion = "error",
          license = "GPL-3.0",
          algorithm = "rx/0 (Monero RandomX)",
          statusDetail = "JNI call failed: ${ex.message}",
          loadError = ex.message,
        )
      }
  }

  fun probeHardwareJsonOrNull(): JSONObject? {
    if (!isLibraryLoaded) return null
    return runCatching { JSONObject(nativeProbeHardwareJson()) }.getOrNull()
  }

  /**
   * Starts a bounded native RandomX benchmark.
   * @return null on success, or an explicit honest error message if unavailable/failed.
   */
  fun startBenchmark(threads: Int, maxDurationSeconds: Int): String? {
    if (!isLibraryLoaded) {
      return loadErrorMessage
        ?: "Cannot run RandomX benchmark: lib$NATIVE_LIB_NAME.so is not loaded in this APK."
    }
    return runCatching {
        val result = nativeStartBenchmark(threads, maxDurationSeconds)
        result.ifBlank { null }
      }
      .getOrElse { ex -> "JNI benchmark error: ${ex.message}" }
  }

  fun stopBenchmark() {
    if (isLibraryLoaded) {
      runCatching { nativeStopBenchmark() }
    }
  }

  /**
   * Starts native RandomX pool mining with validated JSON configuration.
   * @return null on success, or an explicit honest error message.
   */
  fun startMining(configJson: String): String? {
    if (!isLibraryLoaded) {
      return loadErrorMessage
        ?: "Cannot start RandomX mining: lib$NATIVE_LIB_NAME.so is not loaded. " +
          "Use Pool Settings to verify Stratum TCP/TLS reachability separately."
    }
    return runCatching {
        val result = nativeStartMining(configJson)
        result.ifBlank { null }
      }
      .getOrElse { ex -> "JNI startMining error: ${ex.message}" }
  }

  fun pauseMining() {
    if (isLibraryLoaded) runCatching { nativePauseMining() }
  }

  fun resumeMining() {
    if (isLibraryLoaded) runCatching { nativeResumeMining() }
  }

  fun stopMining() {
    if (isLibraryLoaded) runCatching { nativeStopMining() }
  }

  fun getSnapshot(): NativeEngineSnapshot {
    if (!isLibraryLoaded) return NativeEngineSnapshot(state = MiningStatus.STOPPED)
    return runCatching {
        val json = JSONObject(nativeGetSnapshotJson())
        val stateCode = json.optInt("state", 0)
        val status = MiningStatus.entries.getOrElse(stateCode) { MiningStatus.ERROR }
        val diff = json.optLong("poolDifficulty", 0L).takeIf { it > 0L }
        val err = json.optString("lastError", "").takeIf { it.isNotBlank() }
        NativeEngineSnapshot(
          state = status,
          hashrateCurrent = json.optDouble("hashrateCurrent", 0.0),
          hashrateAvg = json.optDouble("hashrateAvg", 0.0),
          hashratePeak = json.optDouble("hashratePeak", 0.0),
          acceptedShares = json.optLong("acceptedShares", 0L),
          rejectedShares = json.optLong("rejectedShares", 0L),
          submittedShares = json.optLong("submittedShares", 0L),
          poolDifficulty = diff,
          uptimeSeconds = json.optLong("uptimeSeconds", 0L),
          randomXLightMode = json.optBoolean("randomXLightMode", true),
          lastError = err,
        )
      }
      .getOrDefault(NativeEngineSnapshot(state = MiningStatus.ERROR, lastError = "Malformed JNI snapshot."))
  }
}
