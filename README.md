# MyMiner — Native Android Monero (XMR) CPU Miner Console

MyMiner is a native Kotlin + Jetpack Compose + Material 3 Android application (`minSdk = 26`, `targetSdk = 37`) designed around an honest C++/NDK/CMake JNI bridge targeting upstream GPL-3.0 [XMRig](https://github.com/xmrig/xmrig) (Monero RandomX, `rx/0`).

> **Feasibility & Honesty Notice**
> - **NO fake hashing loop**, **NO simulated hashrate**, **NO fabricated shares**, and **NO invented XMR earnings**.
> - In this build container, **Android NDK / CMake** and vendored **XMRig (`libuv` + `OpenSSL` for `arm64-v8a`)** are **not installed**, so `libmyminer_native.so` and the RandomX CPU mining engine are explicitly marked **NOT INTEGRATED** at runtime.
> - **Lava Yuva 2 (UNISOC T606, 3 GB Physical RAM)**: RandomX Fast Mode (~2080 MiB dataset) will **not** fit safely in 3 GB physical RAM (3 GB virtual RAM swap is not equivalent to physical RAM). Light Mode (~256 MiB cache + 2 MiB/thread) is still constrained and mobile CPU mining is **not profitable**.

---

## Implemented Architecture

- **Dashboard UI**: Dark graphite (`#0B0D0F`) & charcoal (`#14181C`) with emerald green (`#10B981`) highlights, bundled `Space Grotesk` / `Inter` / `JetBrains Mono` typography, adaptive `NavigationBar` (phones) / `NavigationRail` (tablets/foldables).
- **Real Telemetry (`DeviceTelemetryMonitor.kt`)**: Reads `Build.SUPPORTED_ABIS`, `ActivityManager.MemoryInfo`, `/proc/cpuinfo` (`aes`, `sha2`, `asimd`/`neon`), `PowerManager.currentThermalStatus`, `BatteryManager`, `/proc/stat` CPU%, and `/sys/class/thermal/` CPU temp — displaying **`N/A`** whenever Android blocks a sensor.
- **Native JNI & CMake (`app/src/main/cpp/`)**: Complete `CMakeLists.txt`, `hardware_probe.{hpp,cpp}`, `xmrig_adapter.{hpp,cpp}`, `myminer_jni.{h,cpp}` targeting `arm64-v8a`.
- **Pool Settings & Strict-TLS Stratum Verifier (`PoolValidator.kt`, `PoolConnectionTester.kt`)**: RFC-1123/IPv4 hostname checks, port range checks, Monero Base58 public address validation (`4...` 95/106 chars, `8...` 95 chars), seed-phrase blocking, and strict TLS certificate + HTTPS hostname verification (`endpointIdentificationAlgorithm = "HTTPS"`). No pool is hardcoded.
- **Foreground Mining Service (`MiningForegroundService.kt`)**: `foregroundServiceType="specialUse"`, `START_NOT_STICKY`, Android 13+ `POST_NOTIFICATIONS` runtime flow, persistent notification with **Stop / Pause / Resume** actions, `OnThermalStatusChangedListener` pause/stop, battery cutoff & pause-while-charging guards.
- **Persistence**: Preferences DataStore for conservative defaults (1 thread, low perf ON, pause while charging ON, TLS ON) + Room database for benchmark attempts and session logs.

---

## Building the Debug APK

```bash
./gradlew assembleDebug
```

Output location: `app/build/outputs/apk/debug/app-debug.apk`

## Completing Upstream XMRig / RandomX Integration (Local Machine)

See `app/src/main/cpp/third_party/xmrig/README.md` for exact steps to install Android NDK + CMake, cross-compile `libuv` & `OpenSSL 3.x` for `arm64-v8a`, vendor `xmrig` (GPL-3.0), and bind `xmrig::Controller` in `xmrig_adapter.cpp`.

## Troubleshooting

- **"Native Engine: NOT LOADED"**: Normal when built without Android NDK / CMake or without vendored XMRig sources. Install NDK + CMake in Android Studio SDK Manager to compile `libmyminer_native.so`.
- **CPU Temp or CPU Usage displays `N/A`**: Android 13 SELinux restricts `/proc/stat` and some `/sys/class/thermal/` zones for non-root apps. MyMiner refuses to fabricate readings.
- **TLS verification failed**: Pool server certificate is expired, self-signed, or mismatched with the hostname. MyMiner never disables TLS certificate verification.

## License

See `LICENSE` and `THIRD_PARTY_NOTICES.md`. Upstream XMRig integration is governed by **GNU GPL v3.0**.
