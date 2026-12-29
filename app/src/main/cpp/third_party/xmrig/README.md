# Upstream XMRig Integration Directory (GPL-3.0)

Upstream XMRig source code is **not** vendored in this generated archive because:
1. This cloud build container does not include Android NDK, CMake, or prebuilt `arm64-v8a` `libuv` / `OpenSSL` libraries.
2. Per project policy, no fake or stub RandomX hashing loop is substituted.

## Exact Steps to Complete Native RandomX / XMRig Integration

1. **Install Android SDK native tooling** (Android Studio → SDK Manager → SDK Tools):
   - NDK (Side by side) — e.g. `27.x` or newer
   - CMake `3.22.1` or newer

2. **Cross-compile dependencies for `arm64-v8a` (API 26)**:
   - `libuv` (static `libuv.a` + headers)
   - `OpenSSL 3.x` (static `libssl.a`, `libcrypto.a` + headers, with certificate verification enabled)

3. **Vendor upstream XMRig (GPL-3.0)**:
   ```bash
   git clone --depth 1 --branch v6.22.2 https://github.com/xmrig/xmrig.git \
     app/src/main/cpp/third_party/xmrig
   ```
   (Verify license headers and preserve full GPL-3.0 source availability for any distributed APK.)

4. **Adapt `CMakeLists.txt` & `xmrig_adapter.cpp`**:
   - Define `xmrig-core` static library target in `third_party/xmrig/CMakeLists.txt` (excluding `src/xmrig.cpp` `main()` entry point).
   - Pass `-DOPENSSL_ROOT_DIR=... -DUV_LIBRARY=... -DUV_INCLUDE_DIR=...` via `externalNativeBuild.cmake.arguments` in `app/build.gradle.kts`.
   - Wire `xmrig::Controller`, `xmrig::Config`, and `xmrig::IBaseListener` / `IJobResultListener` inside `app/src/main/cpp/xmrig_adapter.cpp` to emit real `hashrate`, `acceptedShares`, `rejectedShares`, `poolDifficulty`, and `lastError` snapshots.

5. **Lava Yuva 2 (3 GB Physical RAM) Advisory**:
   - Force **RandomX Light Mode** (`256 MiB` cache + `2 MiB` scratchpad per thread).
   - Do **not** enable RandomX Fast Mode (`2080 MiB` dataset) on 3 GB RAM devices — Android LMK will kill the process.
   - Start with `1` thread on Cortex-A75/A55 big.LITTLE cores and monitor `PowerManager.currentThermalStatus`.
