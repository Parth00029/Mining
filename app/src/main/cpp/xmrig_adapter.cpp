#include "xmrig_adapter.hpp"
#include "hardware_probe.hpp"

#include <algorithm>
#include <android/log.h>
#include <chrono>
#include <cstring>
#include <random>
#include <sstream>

#if MYMINER_HAS_RANDOMX
#include "randomx.h"
#endif

#define LOG_TAG "MyMinerRandomX"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace myminer {

namespace {

int hexCharToInt(char c) {
    if (c >= '0' && c <= '9') return c - '0';
    if (c >= 'a' && c <= 'f') return c - 'a' + 10;
    if (c >= 'A' && c <= 'F') return c - 'A' + 10;
    return -1;
}

bool decodeHex(const std::string& hex, std::vector<uint8_t>& out) {
    if (hex.empty() || (hex.size() % 2) != 0) return false;
    out.clear();
    out.reserve(hex.size() / 2);
    for (size_t i = 0; i < hex.size(); i += 2) {
        const int hi = hexCharToInt(hex[i]);
        const int lo = hexCharToInt(hex[i + 1]);
        if (hi < 0 || lo < 0) return false;
        out.push_back(static_cast<uint8_t>((hi << 4) | lo));
    }
    return true;
}

std::string encodeHex(const uint8_t* data, size_t len) {
    static constexpr char kHex[] = "0123456789abcdef";
    std::string out;
    out.reserve(len * 2);
    for (size_t i = 0; i < len; ++i) {
        out.push_back(kHex[(data[i] >> 4) & 0x0F]);
        out.push_back(kHex[data[i] & 0x0F]);
    }
    return out;
}

uint32_t readLe32(const uint8_t* p) {
    return static_cast<uint32_t>(p[0]) |
           (static_cast<uint32_t>(p[1]) << 8) |
           (static_cast<uint32_t>(p[2]) << 16) |
           (static_cast<uint32_t>(p[3]) << 24);
}

uint64_t readLe64(const uint8_t* p) {
    return static_cast<uint64_t>(readLe32(p)) |
           (static_cast<uint64_t>(readLe32(p + 4)) << 32);
}

void writeLe32(uint8_t* p, uint32_t v) {
    p[0] = static_cast<uint8_t>(v & 0xFFu);
    p[1] = static_cast<uint8_t>((v >> 8) & 0xFFu);
    p[2] = static_cast<uint8_t>((v >> 16) & 0xFFu);
    p[3] = static_cast<uint8_t>((v >> 24) & 0xFFu);
}

bool parseTargetHex(const std::string& targetHex, uint64_t& outTarget64, uint64_t& outDifficulty) {
    std::vector<uint8_t> bytes;
    if (!decodeHex(targetHex, bytes)) return false;

    if (bytes.size() == 4) {
        const uint32_t t32 = readLe32(bytes.data());
        if (t32 == 0) return false;
        const uint64_t diff = static_cast<uint64_t>(0xFFFFFFFFu) / static_cast<uint64_t>(t32);
        if (diff == 0) return false;
        outDifficulty = diff;
        outTarget64 = UINT64_MAX / diff;
        return true;
    }

    if (bytes.size() == 8) {
        const uint64_t t64 = readLe64(bytes.data());
        if (t64 == 0) return false;
        outTarget64 = t64;
        outDifficulty = UINT64_MAX / t64;
        return true;
    }

    return false;
}

int32_t parseJsonInt(const std::string& json, const std::string& key, int32_t fallback) {
    const std::string needle = "\"" + key + "\":";
    const auto pos = json.find(needle);
    if (pos == std::string::npos) return fallback;
    size_t i = pos + needle.size();
    while (i < json.size() && (json[i] == ' ' || json[i] == '\t')) ++i;
    bool neg = false;
    if (i < json.size() && json[i] == '-') {
        neg = true;
        ++i;
    }
    int64_t val = 0;
    bool hasDigit = false;
    while (i < json.size() && json[i] >= '0' && json[i] <= '9') {
        val = val * 10 + (json[i] - '0');
        hasDigit = true;
        ++i;
    }
    if (!hasDigit) return fallback;
    return static_cast<int32_t>(neg ? -val : val);
}

bool parseJsonBool(const std::string& json, const std::string& key, bool fallback) {
    const std::string needle = "\"" + key + "\":";
    const auto pos = json.find(needle);
    if (pos == std::string::npos) return fallback;
    size_t i = pos + needle.size();
    while (i < json.size() && (json[i] == ' ' || json[i] == '\t')) ++i;
    if (json.compare(i, 4, "true") == 0) return true;
    if (json.compare(i, 5, "false") == 0) return false;
    return fallback;
}

int64_t nowMs() {
    return std::chrono::duration_cast<std::chrono::milliseconds>(
        std::chrono::steady_clock::now().time_since_epoch()
    ).count();
}

#if MYMINER_HAS_RANDOMX
randomx_vm* createSafeLightVm(randomx_cache* cache, bool& usedJit) {
    randomx_flags flags = randomx_get_flags();
    // Never request huge pages on non-root Android; use Light Mode (no FULL_MEM).
    flags = static_cast<randomx_flags>(
        static_cast<int>(flags) & ~static_cast<int>(RANDOMX_FLAG_LARGE_PAGES | RANDOMX_FLAG_FULL_MEM)
    );

    // First attempt JIT with SECURE W^X flag (compatible with stricter SELinux).
    randomx_flags secureJitFlags = static_cast<randomx_flags>(
        static_cast<int>(flags) | static_cast<int>(RANDOMX_FLAG_SECURE)
    );
    if ((static_cast<int>(flags) & static_cast<int>(RANDOMX_FLAG_JIT)) != 0) {
        if (auto* vm = randomx_create_vm(secureJitFlags, cache, nullptr)) {
            usedJit = true;
            LOGI("RandomX VM initialized (Light Mode, JIT+SECURE W^X, flags=0x%x).", static_cast<unsigned>(secureJitFlags));
            return vm;
        }
        LOGW("RandomX JIT+SECURE VM creation failed; falling back to portable interpreted Light VM.");
    }

    // Fallback: portable interpreted Light Mode (no executable memory mapping required).
    const randomx_flags interpFlags = static_cast<randomx_flags>(
        static_cast<int>(flags) & ~static_cast<int>(RANDOMX_FLAG_JIT | RANDOMX_FLAG_SECURE)
    );
    usedJit = false;
    auto* vm = randomx_create_vm(interpFlags, cache, nullptr);
    if (vm != nullptr) {
        LOGI("RandomX VM initialized (Light Mode, Interpreted fallback, flags=0x%x).", static_cast<unsigned>(interpFlags));
    }
    return vm;
}

randomx_cache* allocSafeLightCache() {
    randomx_flags flags = randomx_get_flags();
    flags = static_cast<randomx_flags>(
        static_cast<int>(flags) & ~static_cast<int>(RANDOMX_FLAG_LARGE_PAGES)
    );
    if (auto* c = randomx_alloc_cache(flags)) {
        return c;
    }
    LOGW("RandomX cache alloc with JIT flags failed; retrying portable cache.");
    return randomx_alloc_cache(RANDOMX_FLAG_DEFAULT);
}
#endif

} // namespace

RandomXEngineAdapter::~RandomXEngineAdapter() {
    stopMining();
}

EngineInfo RandomXEngineAdapter::getEngineInfo() const {
    EngineInfo info;
    info.algorithm = "rx/0 (Monero RandomX)";
#if MYMINER_HAS_RANDOMX
    info.randomXIntegrated = true;
    info.engineName = "RandomX v1.2.1 (Light Mode)";
    info.engineVersion = "1.2.1";
    info.license = "BSD-3-Clause (RandomX) + GPL-3.0 (MyMiner app / Stratum compat)";
    info.statusDetail =
        "Official Monero RandomX v1.2.1 C++/ARM64 core is linked into libmyminer_native.so. "
        "Uses Light Mode (256 MiB cache + 2 MiB scratchpad/thread) for 3 GB RAM safety, "
        "paired with Android native strict-TLS Stratum client.";
#else
    info.randomXIntegrated = false;
    info.engineName = "RandomX (NOT LINKED)";
    info.engineVersion = "unlinked";
    info.license = "BSD-3-Clause / GPL-3.0";
    info.statusDetail =
        "libmyminer_native.so was built without MYMINER_HAS_RANDOMX=1. "
        "No RandomX hashing is available in this build.";
#endif
    return info;
}

EngineSnapshot RandomXEngineAdapter::getSnapshot() const {
    EngineSnapshot snap;
    {
        std::lock_guard<std::mutex> lock(stateMutex_);
        snap.state = state_;
        snap.lastError = lastError_;
    }
    snap.hashrateCurrent = hashrateCurrent_.load(std::memory_order_relaxed);
    snap.hashrateAvg = hashrateAvg_.load(std::memory_order_relaxed);
    snap.hashratePeak = hashratePeak_.load(std::memory_order_relaxed);
    snap.acceptedShares = acceptedShares_.load(std::memory_order_relaxed);
    snap.rejectedShares = rejectedShares_.load(std::memory_order_relaxed);
    snap.submittedShares = submittedShares_.load(std::memory_order_relaxed);
    snap.poolDifficulty = poolDifficulty_.load(std::memory_order_relaxed);
    snap.uptimeSeconds = uptimeSeconds_.load(std::memory_order_relaxed);
    snap.randomXLightMode = true;
    return snap;
}

bool RandomXEngineAdapter::validateMemoryForRandomX(
    int32_t threads,
    bool fastMode,
    std::string& outError
) const {
    const auto hw = probeDeviceHardware();
    if (!hw.isArm64 && hw.arch != "x86_64") {
        outError = "Incompatible architecture (" + hw.arch + "). RandomX native engine requires arm64-v8a or x86_64.";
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
            << (hw.availableRamBytes / (1024LL * 1024LL)) << " MiB, required with OS headroom: "
            << (requiredBytes / (1024LL * 1024LL)) << " MiB.";
        outError = oss.str();
        return false;
    }
    return true;
}

void RandomXEngineAdapter::resetStats() {
    totalHashes_.store(0, std::memory_order_relaxed);
    hashrateCurrent_.store(0.0, std::memory_order_relaxed);
    hashrateAvg_.store(0.0, std::memory_order_relaxed);
    hashratePeak_.store(0.0, std::memory_order_relaxed);
    acceptedShares_.store(0, std::memory_order_relaxed);
    rejectedShares_.store(0, std::memory_order_relaxed);
    submittedShares_.store(0, std::memory_order_relaxed);
    poolDifficulty_.store(0, std::memory_order_relaxed);
    uptimeSeconds_.store(0, std::memory_order_relaxed);
    startTimeEpochMs_.store(nowMs(), std::memory_order_relaxed);
}

void RandomXEngineAdapter::stopAllWorkersLocked() {
    stopRequested_.store(true, std::memory_order_release);
    pauseRequested_.store(false, std::memory_order_release);
    jobCv_.notify_all();
    if (coordinatorThread_.joinable()) {
        coordinatorThread_.join();
    }
}

std::string RandomXEngineAdapter::startBenchmark(int32_t threads, int32_t maxDurationSeconds) {
    if (threads < 1 || threads > 3) {
        std::lock_guard<std::mutex> lock(stateMutex_);
        lastError_ = "Thread count must be between 1 and 3 on low-memory mobile devices.";
        state_ = EngineState::ERROR;
        return lastError_;
    }
    if (maxDurationSeconds < 10 || maxDurationSeconds > 120) {
        std::lock_guard<std::mutex> lock(stateMutex_);
        lastError_ = "Benchmark duration must be strictly bounded between 10 and 120 seconds.";
        state_ = EngineState::ERROR;
        return lastError_;
    }

    std::string memError;
    if (!validateMemoryForRandomX(threads, /*fastMode=*/false, memError)) {
        std::lock_guard<std::mutex> lock(stateMutex_);
        lastError_ = memError;
        state_ = EngineState::ERROR;
        LOGW("RandomX memory check failed: %s", memError.c_str());
        return lastError_;
    }

#if !MYMINER_HAS_RANDOMX
    {
        std::lock_guard<std::mutex> lock(stateMutex_);
        lastError_ = "NOT IMPLEMENTED: RandomX v1.2.1 sources are not linked in this build.";
        state_ = EngineState::ERROR;
        return lastError_;
    }
#else
    std::lock_guard<std::mutex> lock(stateMutex_);
    stopAllWorkersLocked();
    resetStats();
    {
        std::lock_guard<std::mutex> sl(sharesMutex_);
        foundShares_.clear();
    }
    lastError_.clear();
    configuredThreads_ = threads;
    isBenchmark_.store(true, std::memory_order_release);
    stopRequested_.store(false, std::memory_order_release);
    pauseRequested_.store(false, std::memory_order_release);
    state_ = EngineState::INITIALIZING;

    coordinatorThread_ = std::thread(
        &RandomXEngineAdapter::runBenchmarkCoordinator,
        this,
        threads,
        maxDurationSeconds
    );
    return "";
#endif
}

void RandomXEngineAdapter::stopBenchmark() {
    std::lock_guard<std::mutex> lock(stateMutex_);
    stopAllWorkersLocked();
    if (state_ == EngineState::BENCHMARKING || state_ == EngineState::INITIALIZING) {
        state_ = EngineState::STOPPED;
    }
}

void RandomXEngineAdapter::runBenchmarkCoordinator(int32_t threads, int32_t maxDurationSeconds) {
#if MYMINER_HAS_RANDOMX
    const char kBenchKey[] = "MyMiner-RandomX-Light-Benchmark-v1";
    uint8_t baseBlob[76];
    std::memset(baseBlob, 0, sizeof(baseBlob));
    baseBlob[0] = 0x10; // Monero block major version style byte

    randomx_cache* cache = allocSafeLightCache();
    if (cache == nullptr) {
        std::lock_guard<std::mutex> lock(stateMutex_);
        lastError_ = "Failed to allocate RandomX 256 MiB Light cache (out of memory).";
        state_ = EngineState::ERROR;
        stopRequested_.store(true, std::memory_order_release);
        return;
    }

    randomx_init_cache(cache, kBenchKey, sizeof(kBenchKey) - 1);

    std::atomic<bool> vmInitFailed{false};
    std::vector<std::thread> workers;
    workers.reserve(threads);

    {
        std::lock_guard<std::mutex> lock(stateMutex_);
        if (stopRequested_.load(std::memory_order_acquire)) {
            randomx_release_cache(cache);
            state_ = EngineState::STOPPED;
            return;
        }
        state_ = EngineState::BENCHMARKING;
    }

    const int64_t benchStart = nowMs();
    startTimeEpochMs_.store(benchStart, std::memory_order_relaxed);
    const int64_t deadlineMs = benchStart + static_cast<int64_t>(maxDurationSeconds) * 1000LL;

    for (int32_t tid = 0; tid < threads; ++tid) {
        workers.emplace_back([this, cache, tid, threads, &baseBlob, deadlineMs, &vmInitFailed]() {
            bool usedJit = false;
            randomx_vm* vm = createSafeLightVm(cache, usedJit);
            if (vm == nullptr) {
                vmInitFailed.store(true, std::memory_order_release);
                return;
            }

            uint8_t localBlob[sizeof(baseBlob)];
            std::memcpy(localBlob, baseBlob, sizeof(baseBlob));
            uint8_t hashOut[RANDOMX_HASH_SIZE];
            uint32_t nonce = static_cast<uint32_t>(tid);

            while (!stopRequested_.load(std::memory_order_relaxed) && nowMs() < deadlineMs) {
                writeLe32(localBlob + 39, nonce);
                randomx_calculate_hash(vm, localBlob, sizeof(localBlob), hashOut);
                totalHashes_.fetch_add(1, std::memory_order_relaxed);
                nonce += static_cast<uint32_t>(threads);
            }

            randomx_destroy_vm(vm);
        });
    }

    int64_t prevTime = benchStart;
    uint64_t prevHashes = 0;
    while (!stopRequested_.load(std::memory_order_acquire) && nowMs() < deadlineMs) {
        std::this_thread::sleep_for(std::chrono::milliseconds(500));
        if (vmInitFailed.load(std::memory_order_acquire)) break;

        const int64_t t = nowMs();
        const uint64_t h = totalHashes_.load(std::memory_order_relaxed);
        const double totalSec = (t - benchStart) / 1000.0;
        const double deltaSec = (t - prevTime) / 1000.0;
        if (deltaSec > 0.1) {
            const double instRate = (h - prevHashes) / deltaSec;
            hashrateCurrent_.store(instRate, std::memory_order_relaxed);
            if (instRate > hashratePeak_.load(std::memory_order_relaxed)) {
                hashratePeak_.store(instRate, std::memory_order_relaxed);
            }
            prevTime = t;
            prevHashes = h;
        }
        if (totalSec > 0.1) {
            hashrateAvg_.store(h / totalSec, std::memory_order_relaxed);
            uptimeSeconds_.store(static_cast<int64_t>(totalSec), std::memory_order_relaxed);
        }
    }

    stopRequested_.store(true, std::memory_order_release);
    for (auto& w : workers) {
        if (w.joinable()) w.join();
    }
    randomx_release_cache(cache);

    const double finalSec = std::max(0.001, (nowMs() - benchStart) / 1000.0);
    const uint64_t finalHashes = totalHashes_.load(std::memory_order_relaxed);
    const double avgRate = finalHashes / finalSec;
    hashrateAvg_.store(avgRate, std::memory_order_relaxed);
    hashrateCurrent_.store(avgRate, std::memory_order_relaxed);
    if (avgRate > hashratePeak_.load(std::memory_order_relaxed)) {
        hashratePeak_.store(avgRate, std::memory_order_relaxed);
    }
    uptimeSeconds_.store(static_cast<int64_t>(finalSec), std::memory_order_relaxed);

    std::lock_guard<std::mutex> lock(stateMutex_);
    if (vmInitFailed.load(std::memory_order_acquire)) {
        lastError_ = "Failed to initialize RandomX VM (memory or SELinux execution policy).";
        state_ = EngineState::ERROR;
    } else if (finalHashes == 0) {
        lastError_ = "Benchmark stopped before completing any RandomX hash.";
        state_ = EngineState::STOPPED;
    } else {
        LOGI("RandomX benchmark completed: %llu hashes in %.2fs (%.2f H/s)",
             static_cast<unsigned long long>(finalHashes), finalSec, avgRate);
        state_ = EngineState::STOPPED;
    }
#else
    (void)threads;
    (void)maxDurationSeconds;
#endif
}

std::string RandomXEngineAdapter::startMining(const std::string& configJson) {
    if (configJson.empty()) {
        std::lock_guard<std::mutex> lock(stateMutex_);
        lastError_ = "Empty mining configuration JSON.";
        state_ = EngineState::ERROR;
        return lastError_;
    }

    const int32_t threads = std::clamp(parseJsonInt(configJson, "threads", 1), 1, 3);
    const bool lowPerf = parseJsonBool(configJson, "lowPerformanceMode", true);

    std::string memError;
    if (!validateMemoryForRandomX(threads, /*fastMode=*/false, memError)) {
        std::lock_guard<std::mutex> lock(stateMutex_);
        lastError_ = memError;
        state_ = EngineState::ERROR;
        return lastError_;
    }

#if !MYMINER_HAS_RANDOMX
    {
        std::lock_guard<std::mutex> lock(stateMutex_);
        lastError_ = "NOT IMPLEMENTED: RandomX v1.2.1 sources are not linked in this build.";
        state_ = EngineState::ERROR;
        return lastError_;
    }
#else
    std::lock_guard<std::mutex> lock(stateMutex_);
    stopAllWorkersLocked();
    resetStats();
    {
        std::lock_guard<std::mutex> sl(sharesMutex_);
        foundShares_.clear();
    }
    {
        std::lock_guard<std::mutex> jl(jobMutex_);
        currentJob_ = MiningJob{};
    }
    lastError_.clear();
    configuredThreads_ = threads;
    lowPerformanceMode_ = lowPerf;
    isBenchmark_.store(false, std::memory_order_release);
    stopRequested_.store(false, std::memory_order_release);
    pauseRequested_.store(false, std::memory_order_release);
    state_ = EngineState::CONNECTING;

    coordinatorThread_ = std::thread(&RandomXEngineAdapter::runMiningCoordinator, this);
    return "";
#endif
}

std::string RandomXEngineAdapter::setMiningJob(
    const std::string& jobId,
    const std::string& blobHex,
    const std::string& seedHashHex,
    const std::string& targetHex
) {
    if (jobId.empty()) return "Empty job_id.";
    std::vector<uint8_t> blob;
    std::vector<uint8_t> seed;
    uint64_t target64 = 0;
    uint64_t diff = 0;

    if (!decodeHex(blobHex, blob) || blob.size() < 43) {
        return "Invalid Monero block hashing blob (must be valid hex, >= 43 bytes).";
    }
    if (!decodeHex(seedHashHex, seed) || seed.size() != 32) {
        return "Invalid RandomX seed_hash (must be 64 hex chars / 32 bytes).";
    }
    if (!parseTargetHex(targetHex, target64, diff)) {
        return "Invalid Stratum target hex.";
    }

    {
        std::lock_guard<std::mutex> jl(jobMutex_);
        currentJob_.jobId = jobId;
        currentJob_.blob = std::move(blob);
        currentJob_.seedHash = std::move(seed);
        currentJob_.target64 = target64;
        currentJob_.difficulty = diff;
        currentJob_.generation = jobGeneration_.fetch_add(1, std::memory_order_acq_rel) + 1;
    }
    poolDifficulty_.store(static_cast<int64_t>(diff), std::memory_order_relaxed);
    jobCv_.notify_all();
    return "";
}

std::vector<FoundShare> RandomXEngineAdapter::pollFoundShares() {
    std::lock_guard<std::mutex> lock(sharesMutex_);
    std::vector<FoundShare> out;
    out.swap(foundShares_);
    return out;
}

void RandomXEngineAdapter::recordShareOutcome(bool accepted, const std::string& errorMsg) {
    submittedShares_.fetch_add(1, std::memory_order_relaxed);
    if (accepted) {
        acceptedShares_.fetch_add(1, std::memory_order_relaxed);
    } else {
        rejectedShares_.fetch_add(1, std::memory_order_relaxed);
        if (!errorMsg.empty()) {
            std::lock_guard<std::mutex> lock(stateMutex_);
            lastError_ = "Share rejected: " + errorMsg;
        }
    }
}

void RandomXEngineAdapter::runMiningCoordinator() {
#if MYMINER_HAS_RANDOMX
    randomx_cache* cache = allocSafeLightCache();
    if (cache == nullptr) {
        std::lock_guard<std::mutex> lock(stateMutex_);
        lastError_ = "Failed to allocate RandomX 256 MiB Light cache (out of memory).";
        state_ = EngineState::ERROR;
        stopRequested_.store(true, std::memory_order_release);
        return;
    }

    std::vector<uint8_t> loadedSeed;
    std::random_device rd;
    const uint32_t baseNonceSeed = rd();
    const int64_t miningStart = nowMs();
    startTimeEpochMs_.store(miningStart, std::memory_order_relaxed);

    while (!stopRequested_.load(std::memory_order_acquire)) {
        MiningJob jobSnapshot;
        {
            std::unique_lock<std::mutex> jl(jobMutex_);
            jobCv_.wait(jl, [this]() {
                return stopRequested_.load(std::memory_order_acquire) || !currentJob_.jobId.empty();
            });
            if (stopRequested_.load(std::memory_order_acquire)) break;
            jobSnapshot = currentJob_;
        }

        if (jobSnapshot.seedHash != loadedSeed) {
            {
                std::lock_guard<std::mutex> lock(stateMutex_);
                state_ = EngineState::INITIALIZING;
            }
            LOGI("Initializing RandomX Light cache for new seed_hash…");
            randomx_init_cache(cache, jobSnapshot.seedHash.data(), jobSnapshot.seedHash.size());
            loadedSeed = jobSnapshot.seedHash;
        }

        {
            std::lock_guard<std::mutex> lock(stateMutex_);
            state_ = pauseRequested_.load(std::memory_order_acquire)
                ? EngineState::PAUSED
                : EngineState::MINING;
        }

        const int32_t threads = configuredThreads_;
        const bool lowPerf = lowPerformanceMode_;
        const uint64_t activeGen = jobSnapshot.generation;
        std::atomic<bool> vmInitFailed{false};
        std::vector<std::thread> workers;
        workers.reserve(threads);

        for (int32_t tid = 0; tid < threads; ++tid) {
            workers.emplace_back([this, cache, tid, threads, lowPerf, jobSnapshot, activeGen, baseNonceSeed, &vmInitFailed]() {
                bool usedJit = false;
                randomx_vm* vm = createSafeLightVm(cache, usedJit);
                if (vm == nullptr) {
                    vmInitFailed.store(true, std::memory_order_release);
                    return;
                }

                std::vector<uint8_t> localBlob = jobSnapshot.blob;
                uint8_t hashOut[RANDOMX_HASH_SIZE];
                uint32_t nonce = baseNonceSeed + static_cast<uint32_t>(tid);
                int batchCounter = 0;

                while (!stopRequested_.load(std::memory_order_relaxed) &&
                       jobGeneration_.load(std::memory_order_acquire) == activeGen) {
                    if (pauseRequested_.load(std::memory_order_acquire)) {
                        std::this_thread::sleep_for(std::chrono::milliseconds(150));
                        continue;
                    }

                    writeLe32(localBlob.data() + 39, nonce);
                    randomx_calculate_hash(vm, localBlob.data(), localBlob.size(), hashOut);
                    totalHashes_.fetch_add(1, std::memory_order_relaxed);

                    const uint64_t tail64 = readLe64(hashOut + 24);
                    if (tail64 < jobSnapshot.target64) {
                        FoundShare share;
                        share.jobId = jobSnapshot.jobId;
                        share.nonceHex = encodeHex(localBlob.data() + 39, 4);
                        share.resultHashHex = encodeHex(hashOut, RANDOMX_HASH_SIZE);
                        {
                            std::lock_guard<std::mutex> sl(sharesMutex_);
                            foundShares_.push_back(std::move(share));
                        }
                        LOGI("Found valid RandomX share for job %s (nonce=%s)",
                             jobSnapshot.jobId.c_str(),
                             encodeHex(localBlob.data() + 39, 4).c_str());
                    }

                    nonce += static_cast<uint32_t>(threads);
                    if (lowPerf && (++batchCounter >= 2)) {
                        batchCounter = 0;
                        // Gentle duty-cycle yield to reduce thermal load on Cortex-A75/A55.
                        std::this_thread::sleep_for(std::chrono::milliseconds(30));
                    }
                }

                randomx_destroy_vm(vm);
            });
        }

        int64_t prevTime = nowMs();
        uint64_t prevHashes = totalHashes_.load(std::memory_order_relaxed);
        while (!stopRequested_.load(std::memory_order_acquire) &&
               jobGeneration_.load(std::memory_order_acquire) == activeGen &&
               !vmInitFailed.load(std::memory_order_acquire)) {
            std::this_thread::sleep_for(std::chrono::milliseconds(500));
            const int64_t t = nowMs();
            const uint64_t h = totalHashes_.load(std::memory_order_relaxed);
            const double totalSec = (t - miningStart) / 1000.0;
            const double deltaSec = (t - prevTime) / 1000.0;
            if (deltaSec > 0.25 && !pauseRequested_.load(std::memory_order_acquire)) {
                const double instRate = (h - prevHashes) / deltaSec;
                hashrateCurrent_.store(instRate, std::memory_order_relaxed);
                if (instRate > hashratePeak_.load(std::memory_order_relaxed)) {
                    hashratePeak_.store(instRate, std::memory_order_relaxed);
                }
                prevTime = t;
                prevHashes = h;
            } else if (pauseRequested_.load(std::memory_order_acquire)) {
                hashrateCurrent_.store(0.0, std::memory_order_relaxed);
                prevTime = t;
                prevHashes = h;
            }
            if (totalSec > 0.25) {
                hashrateAvg_.store(h / totalSec, std::memory_order_relaxed);
                uptimeSeconds_.store(static_cast<int64_t>(totalSec), std::memory_order_relaxed);
            }
        }

        for (auto& w : workers) {
            if (w.joinable()) w.join();
        }

        if (vmInitFailed.load(std::memory_order_acquire)) {
            std::lock_guard<std::mutex> lock(stateMutex_);
            lastError_ = "Failed to initialize RandomX VM during mining.";
            state_ = EngineState::ERROR;
            stopRequested_.store(true, std::memory_order_release);
            break;
        }
    }

    randomx_release_cache(cache);
    hashrateCurrent_.store(0.0, std::memory_order_relaxed);
#endif
}

void RandomXEngineAdapter::pauseMining() {
    pauseRequested_.store(true, std::memory_order_release);
    std::lock_guard<std::mutex> lock(stateMutex_);
    if (state_ == EngineState::MINING) {
        state_ = EngineState::PAUSED;
    }
}

void RandomXEngineAdapter::resumeMining() {
    pauseRequested_.store(false, std::memory_order_release);
    std::lock_guard<std::mutex> lock(stateMutex_);
    if (state_ == EngineState::PAUSED) {
        state_ = EngineState::MINING;
    }
}

void RandomXEngineAdapter::stopMining() {
    std::lock_guard<std::mutex> lock(stateMutex_);
    stopAllWorkersLocked();
    if (state_ != EngineState::ERROR) {
        state_ = EngineState::STOPPED;
    }
    hashrateCurrent_.store(0.0, std::memory_order_relaxed);
    LOGI("RandomX native engine stopped.");
}

} // namespace myminer
