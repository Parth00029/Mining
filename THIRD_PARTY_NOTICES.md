# Third-Party Notices

## RandomX v1.2.1 (Vendored in `app/src/main/cpp/third_party/randomx/`)
- Upstream repository: https://github.com/tevador/RandomX
- Tag / Commit: `v1.2.1` (`102f8acf90a7649ada410de5499a7ec62e49e1da`)
- License: BSD 3-Clause License (full text preserved at `app/src/main/cpp/third_party/randomx/LICENSE`)
- Used as the genuine Monero RandomX (`rx/0`) CPU Proof-of-Work engine (Light Mode, ARM64 JIT with safe fallback).
- Includes bundled Argon2 and BLAKE2 reference implementations from upstream RandomX.

## XMRig (Protocol & Licensing Attribution)
- Upstream repository: https://github.com/xmrig/xmrig
- License: GNU General Public License v3.0 (GPL-3.0) (full verbatim text preserved at `LICENSE`)
- Stratum JSON-RPC `rx/0` job/share format compatibility follows XMRig/Monero Stratum conventions.
- Note: The standalone XMRig CLI executable (`libuv` + `OpenSSL`) is not embedded; MyMiner uses vendored RandomX v1.2.1 directly plus Android's native strict-TLS Conscrypt `SSLSocket` Stratum client to avoid shipping a separate OpenSSL CA bundle.

## Android & Jetpack Libraries
- AndroidX Core, Activity Compose, Lifecycle, Navigation Compose, Room, DataStore Preferences, Compose Material 3 — Apache License 2.0
- Kotlin Coroutines — Apache License 2.0

## Bundled Fonts
- Space Grotesk, Inter, JetBrains Mono — SIL Open Font License 1.1
