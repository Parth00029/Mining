# MyMiner — Native Android Monero (XMR) RandomX CPU Miner

MyMiner is a native Kotlin + Jetpack Compose + Material 3 Android application (`minSdk = 26`, `targetSdk = 37`) integrating the **official Monero RandomX v1.2.1** Proof-of-Work engine (`tevador/RandomX`, BSD 3-Clause, commit `102f8acf90a7649ada410de5499a7ec62e49e1da`) via C++/JNI and a **strict-TLS Monero Stratum JSON-RPC 2.0 client** (`StratumMiningClient.kt`) using Android's native Conscrypt CA store.

> **Feasibility & Honesty Notice**
> - **NO fake hashing loop**, **NO simulated hashrate**, **NO fabricated shares**, and **NO invented XMR earnings**.
> - Full **GNU GPL v3.0** license text is preserved at `LICENSE`; RandomX v1.2.1 BSD 3-Clause license is at `app/src/main/cpp/third_party/randomx/LICENSE`.
> - **Lava Yuva 2 (UNISOC T606, 3 GB Physical RAM)**: Uses **RandomX Light Mode** (`256 MiB` cache + `2 MiB` scratchpad/thread) with OS headroom guard. Fast Mode (`2080 MiB`) is disabled on 3 GB RAM devices. Mobile CPU mining is **not profitable**.

## Phone-Only Cloud Build (GitHub Actions)

Because AI Studio's cloud container lacks Android NDK/CMake, push this repository to GitHub `main` (or trigger `workflow_dispatch`):
1. `.github/workflows/build-apk.yml` installs **Android NDK `27.2.12479018`** and **CMake `3.22.1`** on `ubuntu-latest`.
2. Builds `gradle :app:assembleDebug --stacktrace --no-daemon`, compiling genuine **`lib/arm64-v8a/libmyminer_native.so`** linked with **RandomX v1.2.1 (ARM64 JIT + `HWCAP_AES` + `RANDOMX_FLAG_SECURE` W^X with interpreted fallback)**.
3. Explicitly verifies `lib/arm64-v8a/libmyminer_native.so` exists inside `app/build/outputs/apk/debug/app-debug.apk`.
4. Uploads the `app-debug-apk` backup artifact and publishes the directly downloadable `.apk` under **GitHub Releases → Assets**.

## Security & Thermal Protections

- Strict TLS certificate + HTTPS hostname verification (`endpointIdentificationAlgorithm = "HTTPS"`) — never disabled.
- No hardcoded pools, no private keys, no seed phrases (explicitly rejected by validator).
- `START_NOT_STICKY` foreground service (`specialUse`) with persistent Stop/Pause/Resume notification, Android 13+ `POST_NOTIFICATIONS` runtime flow, thermal pause/stop listener, pause-while-charging toggle, and critical battery cutoff.
