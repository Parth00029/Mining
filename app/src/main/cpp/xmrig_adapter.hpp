#pragma once

#include <cstdint>
#include <string>

namespace myminer {

// RandomX memory requirements (upstream Monero RandomX spec, rx/0)
constexpr int64_t kRandomXLightCacheBytes = 256LL * 1024LL * 1024LL;  // ~256 MiB
constexpr int64_t kRandomXFastDatasetBytes = 2080LL * 1024LL * 1024LL; // ~2080 MiB
constexpr int64_t kRandomXScratchpadPerThreadBytes = 2LL * 1024LL * 1024LL; // 2 MiB / thread
constexpr int64_t kAndroidSafetyHeadroomBytes = 512LL * 1024LL * 1024LL; // Keep OS alive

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
    bool xmrigIntegrated = false;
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

class XmrigAdapter {
public:
    XmrigAdapter() = default;
    ~XmrigAdapter();

    XmrigAdapter(const XmrigAdapter&) = delete;
    XmrigAdapter& operator=(const XmrigAdapter&) = delete;

    EngineInfo getEngineInfo() const;
    EngineSnapshot getSnapshot() const;

    // Returns empty string on success, or explicit honest error message on failure.
    std::string startBenchmark(int32_t threads, int32_t maxDurationSeconds);
    void stopBenchmark();

    std::string startMining(const std::string& configJson);
    void pauseMining();
    void resumeMining();
    void stopMining();

private:
    bool validateMemoryForRandomX(int32_t threads, bool fastMode, std::string& outError) const;

    EngineState state_ = EngineState::STOPPED;
    std::string lastError_;
};

} // namespace myminer
