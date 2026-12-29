#pragma once

#include <cstdint>
#include <string>

namespace myminer {

struct NativeHardwareProbe {
    std::string arch;
    std::string cpuFeatures;
    bool isArm64 = false;
    bool hasAes = false;
    bool hasSha2 = false;
    bool hasNeon = false;
    bool hasCrc32 = false;
    int32_t onlineCores = 0;
    int64_t totalRamBytes = 0;
    int64_t availableRamBytes = 0;
    int64_t pageSizeBytes = 0;
};

NativeHardwareProbe probeDeviceHardware();

} // namespace myminer
