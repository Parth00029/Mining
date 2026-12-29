#pragma once

#include <atomic>
#include <condition_variable>
#include <cstdint>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

struct randomx_cache;
struct randomx_vm;

namespace myminer {

// RandomX memory requirements (upstream Monero RandomX spec, rx/0)
constexpr int64_t kRandomXLightCacheBytes = 256LL * 1024LL * 1024LL;        // ~256 MiB
constexpr int64_t kRandomXFastDatasetBytes = 2080LL * 1024LL * 1024LL;      // ~2080 MiB
constexpr int64_t kRandomXScratchpadPerThreadBytes = 2LL * 1024LL * 1024LL; // 2 MiB / thread
constexpr int64_t kAndroidSafetyHeadroomBytes = 512LL * 1024LL * 1024LL;    // Keep OS alive

enum class EngineState : int32_t {
    STOPPED = 0,
    INITIALIZING = 1,
    BENCHMARKING = 2,
    CONNECTING = 3,
    MINING = 4,
    PAUSED = 5,
    ERROR = 6
};

struct EngineInfo {
    bool randomXIntegrated = false;
    std::string engineName;
    std::string engineVersion;
    std::string license;
    std::string algorithm;
    std::string statusDetail;
};

struct EngineSnapshot {
    EngineState state = EngineState::STOPPED;
    double hashrateCurrent = 0.0;
    double hashrateAvg = 0.0;
    double hashratePeak = 0.0;
    int64_t acceptedShares = 0;
    int64_t rejectedShares = 0;
    int64_t submittedShares = 0;
    int64_t poolDifficulty = 0;
    int64_t uptimeSeconds = 0;
    bool randomXLightMode = true;
    std::string lastError;
};

struct FoundShare {
    std::string jobId;
    std::string nonceHex;      // 8 lowercase hex chars (4 bytes LE from blob[39..42])
    std::string resultHashHex; // 64 lowercase hex chars (32 bytes RandomX hash)
};

struct MiningJob {
    std::string jobId;
    std::vector<uint8_t> blob;
    std::vector<uint8_t> seedHash;
    uint64_t target64 = 0;
    uint64_t difficulty = 0;
    uint64_t generation = 0;
};

/**
 * Real Monero RandomX (rx/0) engine adapter using vendored upstream tevador/RandomX v1.2.1.
 *
 * Strictly enforces:
 * - Light Mode (256 MiB cache + 2 MiB scratchpad/thread) for 3 GB physical RAM safety.
 * - Real cryptographic PoW hashing only (ZERO fake loops, ZERO fabricated metrics).
 * - Non-blocking lifecycle: worker threads run asynchronously with atomic stop/pause controls.
 */
class RandomXEngineAdapter {
public:
    RandomXEngineAdapter() = default;
    ~RandomXEngineAdapter();

    RandomXEngineAdapter(const RandomXEngineAdapter&) = delete;
    RandomXEngineAdapter& operator=(const RandomXEngineAdapter&) = delete;

    EngineInfo getEngineInfo() const;
    EngineSnapshot getSnapshot() const;

    // Non-blocking: validates memory/args and launches bounded real RandomX benchmark thread(s).
    // Returns empty string if started successfully, or an honest error message.
    std::string startBenchmark(int32_t threads, int32_t maxDurationSeconds);
    void stopBenchmark();

    // Non-blocking: configures worker count / low-perf mode and enters CONNECTING/MINING state.
    // Hashing begins only after Stratum delivers a real job via setMiningJob().
    std::string startMining(const std::string& configJson);
    std::string setMiningJob(
        const std::string& jobId,
        const std::string& blobHex,
        const std::string& seedHashHex,
        const std::string& targetHex
    );
    std::vector<FoundShare> pollFoundShares();
    void recordShareOutcome(bool accepted, const std::string& errorMsg);

    void pauseMining();
    void resumeMining();
    void stopMining();

private:
    bool validateMemoryForRandomX(int32_t threads, bool fastMode, std::string& outError) const;
    void stopAllWorkersLocked();
    void runBenchmarkCoordinator(int32_t threads, int32_t maxDurationSeconds);
    void runMiningCoordinator();
    void resetStats();

    mutable std::mutex stateMutex_;
    EngineState state_ = EngineState::STOPPED;
    std::string lastError_;

    // Configuration
    int32_t configuredThreads_ = 1;
    bool lowPerformanceMode_ = true;

    // Lifecycle flags (never require holding stateMutex_ inside hot hash loop)
    std::atomic<bool> stopRequested_{true};
    std::atomic<bool> pauseRequested_{false};
    std::atomic<bool> isBenchmark_{false};

    // Real measured statistics
    std::atomic<uint64_t> totalHashes_{0};
    std::atomic<double> hashrateCurrent_{0.0};
    std::atomic<double> hashrateAvg_{0.0};
    std::atomic<double> hashratePeak_{0.0};
    std::atomic<int64_t> acceptedShares_{0};
    std::atomic<int64_t> rejectedShares_{0};
    std::atomic<int64_t> submittedShares_{0};
    std::atomic<int64_t> poolDifficulty_{0};
    std::atomic<int64_t> startTimeEpochMs_{0};
    std::atomic<int64_t> uptimeSeconds_{0};

    // Job synchronization
    std::mutex jobMutex_;
    std::condition_variable jobCv_;
    MiningJob currentJob_;
    std::atomic<uint64_t> jobGeneration_{0};

    // Found shares queue (consumed by StratumMiningClient.kt)
    std::mutex sharesMutex_;
    std::vector<FoundShare> foundShares_;

    // Coordinator thread
    std::thread coordinatorThread_;
};

} // namespace myminer
