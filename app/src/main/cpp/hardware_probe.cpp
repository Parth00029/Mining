#include "hardware_probe.hpp"

#include <cstdio>
#include <cstring>
#include <fstream>
#include <sstream>
#include <unistd.h>

#if defined(__aarch64__) && defined(__linux__)
#include <asm/hwcap.h>
#include <sys/auxv.h>
#endif

namespace myminer {

namespace {

int64_t readMemAvailableFromProc() {
    std::ifstream meminfo("/proc/meminfo");
    if (!meminfo.is_open()) {
        return -1;
    }
    std::string line;
    while (std::getline(meminfo, line)) {
        if (line.rfind("MemAvailable:", 0) == 0) {
            std::istringstream iss(line.substr(13));
            int64_t kb = 0;
            if (iss >> kb) {
                return kb * 1024LL;
            }
        }
    }
    return -1;
}

std::string readCpuFeaturesFromProc() {
    std::ifstream cpuinfo("/proc/cpuinfo");
    if (!cpuinfo.is_open()) {
        return "";
    }
    std::string line;
    while (std::getline(cpuinfo, line)) {
        if (line.rfind("Features", 0) == 0) {
            const auto colon = line.find(':');
            if (colon != std::string::npos) {
                return line.substr(colon + 1);
            }
        }
    }
    return "";
}

} // namespace

NativeHardwareProbe probeDeviceHardware() {
    NativeHardwareProbe result;

#if defined(__aarch64__)
    result.arch = "arm64-v8a";
    result.isArm64 = true;
#elif defined(__arm__)
    result.arch = "armeabi-v7a";
#elif defined(__x86_64__)
    result.arch = "x86_64";
#else
    result.arch = "unknown";
#endif

    result.onlineCores = static_cast<int32_t>(sysconf(_SC_NPROCESSORS_ONLN));
    result.pageSizeBytes = static_cast<int64_t>(sysconf(_SC_PAGESIZE));
    const long physPages = sysconf(_SC_PHYS_PAGES);
    if (physPages > 0 && result.pageSizeBytes > 0) {
        result.totalRamBytes = static_cast<int64_t>(physPages) * result.pageSizeBytes;
    }
    result.availableRamBytes = readMemAvailableFromProc();
    result.cpuFeatures = readCpuFeaturesFromProc();

#if defined(__aarch64__) && defined(__linux__)
    const unsigned long hwcap = getauxval(AT_HWCAP);
#ifdef HWCAP_AES
    result.hasAes = (hwcap & HWCAP_AES) != 0;
#endif
#ifdef HWCAP_SHA2
    result.hasSha2 = (hwcap & HWCAP_SHA2) != 0;
#endif
#ifdef HWCAP_ASIMD
    result.hasNeon = (hwcap & HWCAP_ASIMD) != 0;
#endif
#ifdef HWCAP_CRC32
    result.hasCrc32 = (hwcap & HWCAP_CRC32) != 0;
#endif
#endif

    return result;
}

} // namespace myminer
