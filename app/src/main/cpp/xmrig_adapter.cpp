#include "xmrig_adapter.hpp"
#include "hardware_probe.hpp"

#include <android/log.h>
#include <sstream>

#define LOG_TAG "MyMinerNative"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace myminer {

XmrigAdapter::~XmrigAdapter() {
    stopMining();
}

EngineInfo XmrigAdapter::getEngineInfo() const {
    EngineInfo info;
    info.license = "GPL-3.0 (upstream XMRig)";
    info.algorithm = "rx/0 (Monero RandomX)";
#if MYMINER_HAS_XMRIG
    info.xmrigIntegrated = true;
    info.engineName = "XMRig";
    info.engineVersion = "vendored";
    info.statusDetail = "Upstream XMRig core linked into libmyminer_native.so.";
#else
    info.xmrigIntegrated = false;
    info.engineName = "XMRig (NOT INTEGRATED)";
    info.engineVersion = "unlinked";
    info.statusDetail =
        "Native bridge and ARM64 hardware probe are present, but upstream GPL-3.0 "
        "XMRig/RandomX sources (with libuv & OpenSSL for arm64-v8a) are not vendored "
        "in app/src/main/cpp/third_party/xmrig. No hashing loop is executed.";
#endif
    return info;
}

EngineSnapshot XmrigAdapter::getSnapshot() const {
    EngineSnapshot snap;
    snap.state = state_;
    snap.lastError = lastError_;
    // Never return fabricated hashrate, shares, or difficulty.
    snap.hashrateCurrent = 0.0;
    snap.hashrateAvg = 0.0;
    snap.hashratePeak = 0.0;
    snap.acceptedShares = 0;
    snap.rejectedShares = 0;
    snap.submittedShares = 0;
    snap.poolDifficulty = 0;
    snap.uptimeSeconds = 0;
    snap.randomXLightMode = true;
    return snap;
}

bool XmrigAdapter::validateMemoryForRandomX(
    int32_t threads,
    bool fastMode,
    std::string& outError
) const {
    const auto hw = probeDeviceHardware();
    if (!hw.isArm64) {
        outError = "Incompatible architecture (" + hw.arch + "). RandomX ARM64 build requires arm64-v8a.";
        return false;
    }

    const int64_t requiredBytes =
        (fastMode ? kRandomXFastDatasetBytes : kRandomXLightCacheBytes) +
        (static_cast<int64_t>(threads) * kRandomXScratchpadPerThreadBytes) +
        kAndroidSafetyHeadroomBytes;

    if (hw.availableRamBytes > 0 && hw.availableRamBytes < requiredBytes) {
        std::ostringstream oss;
        oss << "Insufficient available RAM for RandomX "
            << (fastMode ? "fast (2080 MiB dataset)" : "light (256 MiB cache)")
            << " mode with " << threads << " thread(s). Available: "
            << (hw.availableRamBytes / (1024LL * 1024LL)) << " MiB, required with safety headroom: "
            << (requiredBytes / (1024LL * 1024LL)) << " MiB.";
        outError = oss.str();
        return false;
    }

    return true;
}

std::string XmrigAdapter::startBenchmark(int32_t threads, int32_t maxDurationSeconds) {
    if (threads < 1 || threads > 3) {
        lastError_ = "Thread count must be between 1 and 3 on low-memory mobile devices.";
        state_ = EngineState::ERROR;
        return lastError_;
    }
    if (maxDurationSeconds < 10 || maxDurationSeconds > 120) {
        lastError_ = "Benchmark duration must be strictly bounded between 10 and 120 seconds.";
        state_ = EngineState::ERROR;
        return lastError_;
    }

    std::string memError;
    if (!validateMemoryForRandomX(threads, /*fastMode=*/false, memError)) {
        lastError_ = memError;
        state_ = EngineState::ERROR;
        LOGW("RandomX memory check failed: %s", memError.c_str());
        return lastError_;
    }

#if MYMINER_HAS_XMRIG
    // When upstream XMRig core is vendored and linked, initialize xmrig::Controller
    // in RandomX light-mode benchmark configuration here, respecting maxDurationSeconds
    // and reporting real H/s via atomic counters.
    state_ = EngineState::ERROR;
    lastError_ =
        "XMRig headers detected, but Controller lifecycle wiring inside xmrig_adapter.cpp "
        "must be matched to the exact vendored XMRig commit before running.";
    return lastError_;
#else
    state_ = EngineState::ERROR;
    lastError_ =
        "NOT IMPLEMENTED: Upstream GPL-3.0 XMRig/RandomX engine is not linked in this build. "
        "Refusing to run a fake hashing loop or report simulated H/s.";
    LOGW("%s", lastError_.c_str());
    return lastError_;
#endif
}

void XmrigAdapter::stopBenchmark() {
    if (state_ == EngineState::BENCHMARKING || state_ == EngineState::INITIALIZING) {
        state_ = EngineState::STOPPED;
    }
}

std::string XmrigAdapter::startMining(const std::string& configJson) {
    if (configJson.empty()) {
        lastError_ = "Empty mining configuration JSON.";
        state_ = EngineState::ERROR;
        return lastError_;
    }

    std::string memError;
    if (!validateMemoryForRandomX(/*threads=*/1, /*fastMode=*/false, memError)) {
        lastError_ = memError;
        state_ = EngineState::ERROR;
        return lastError_;
    }

#if MYMINER_HAS_XMRIG
    state_ = EngineState::ERROR;
    lastError_ =
        "XMRig headers detected, but Stratum Controller wiring inside xmrig_adapter.cpp "
        "must be bound to the exact vendored XMRig release (with libuv & OpenSSL).";
    return lastError_;
#else
    state_ = EngineState::ERROR;
    lastError_ =
        "NOT IMPLEMENTED: Upstream GPL-3.0 XMRig/RandomX engine is not compiled into this APK. "
        "Use the Pool Connection Tester to verify Stratum TCP/TLS reachability separately.";
    LOGW("%s", lastError_.c_str());
    return lastError_;
#endif
}

void XmrigAdapter::pauseMining() {
    if (state_ == EngineState::MINING) {
        state_ = EngineState::PAUSED;
    }
}

void XmrigAdapter::resumeMining() {
    if (state_ == EngineState::PAUSED) {
        state_ = EngineState::MINING;
    }
}

void XmrigAdapter::stopMining() {
    state_ = EngineState::STOPPED;
    LOGI("Native miner adapter stopped.");
}

} // namespace myminer
