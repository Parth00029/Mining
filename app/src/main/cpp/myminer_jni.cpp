#include "myminer_jni.h"
#include "hardware_probe.hpp"
#include "xmrig_adapter.hpp"

#include <mutex>
#include <sstream>
#include <string>

namespace {

std::mutex g_adapterMutex;
myminer::XmrigAdapter g_adapter;

std::string jsonEscape(const std::string& input) {
    std::ostringstream oss;
    for (unsigned char c : input) {
        switch (c) {
            case '\"': oss << "\\\""; break;
            case '\\': oss << "\\\\"; break;
            case '\b': oss << "\\b"; break;
            case '\f': oss << "\\f"; break;
            case '\n': oss << "\\n"; break;
            case '\r': oss << "\\r"; break;
            case '\t': oss << "\\t"; break;
            default:
                if (c < 0x20) {
                    oss << ' ';
                } else {
                    oss << static_cast<char>(c);
                }
        }
    }
    return oss.str();
}

jstring toJString(JNIEnv* env, const std::string& str) {
    return env->NewStringUTF(str.c_str());
}

} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeGetEngineInfoJson(JNIEnv* env, jobject) {
    std::lock_guard<std::mutex> lock(g_adapterMutex);
    const auto info = g_adapter.getEngineInfo();
    std::ostringstream oss;
    oss << "{"
        << "\"xmrigIntegrated\":" << (info.xmrigIntegrated ? "true" : "false") << ","
        << "\"engineName\":\"" << jsonEscape(info.engineName) << "\","
        << "\"engineVersion\":\"" << jsonEscape(info.engineVersion) << "\","
        << "\"license\":\"" << jsonEscape(info.license) << "\","
        << "\"algorithm\":\"" << jsonEscape(info.algorithm) << "\","
        << "\"statusDetail\":\"" << jsonEscape(info.statusDetail) << "\""
        << "}";
    return toJString(env, oss.str());
}

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeProbeHardwareJson(JNIEnv* env, jobject) {
    const auto hw = myminer::probeDeviceHardware();
    std::ostringstream oss;
    oss << "{"
        << "\"arch\":\"" << jsonEscape(hw.arch) << "\","
        << "\"isArm64\":" << (hw.isArm64 ? "true" : "false") << ","
        << "\"hasAes\":" << (hw.hasAes ? "true" : "false") << ","
        << "\"hasSha2\":" << (hw.hasSha2 ? "true" : "false") << ","
        << "\"hasNeon\":" << (hw.hasNeon ? "true" : "false") << ","
        << "\"hasCrc32\":" << (hw.hasCrc32 ? "true" : "false") << ","
        << "\"onlineCores\":" << hw.onlineCores << ","
        << "\"totalRamBytes\":" << hw.totalRamBytes << ","
        << "\"availableRamBytes\":" << hw.availableRamBytes << ","
        << "\"pageSizeBytes\":" << hw.pageSizeBytes << ","
        << "\"cpuFeatures\":\"" << jsonEscape(hw.cpuFeatures) << "\""
        << "}";
    return toJString(env, oss.str());
}

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeStartBenchmark(
    JNIEnv* env,
    jobject,
    jint threads,
    jint maxDurationSeconds
) {
    std::lock_guard<std::mutex> lock(g_adapterMutex);
    const std::string error = g_adapter.startBenchmark(threads, maxDurationSeconds);
    return toJString(env, error);
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeStopBenchmark(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_adapterMutex);
    g_adapter.stopBenchmark();
}

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeStartMining(
    JNIEnv* env,
    jobject,
    jstring configJson
) {
    std::string cfg;
    if (configJson != nullptr) {
        const char* utf = env->GetStringUTFChars(configJson, nullptr);
        if (utf != nullptr) {
            cfg.assign(utf);
            env->ReleaseStringUTFChars(configJson, utf);
        }
    }
    std::lock_guard<std::mutex> lock(g_adapterMutex);
    const std::string error = g_adapter.startMining(cfg);
    return toJString(env, error);
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativePauseMining(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_adapterMutex);
    g_adapter.pauseMining();
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeResumeMining(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_adapterMutex);
    g_adapter.resumeMining();
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeStopMining(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_adapterMutex);
    g_adapter.stopMining();
}

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeGetSnapshotJson(JNIEnv* env, jobject) {
    std::lock_guard<std::mutex> lock(g_adapterMutex);
    const auto snap = g_adapter.getSnapshot();
    std::ostringstream oss;
    oss << "{"
        << "\"state\":" << static_cast<int32_t>(snap.state) << ","
        << "\"hashrateCurrent\":" << snap.hashrateCurrent << ","
        << "\"hashrateAvg\":" << snap.hashrateAvg << ","
        << "\"hashratePeak\":" << snap.hashratePeak << ","
        << "\"acceptedShares\":" << snap.acceptedShares << ","
        << "\"rejectedShares\":" << snap.rejectedShares << ","
        << "\"submittedShares\":" << snap.submittedShares << ","
        << "\"poolDifficulty\":" << snap.poolDifficulty << ","
        << "\"uptimeSeconds\":" << snap.uptimeSeconds << ","
        << "\"randomXLightMode\":" << (snap.randomXLightMode ? "true" : "false") << ","
        << "\"lastError\":\"" << jsonEscape(snap.lastError) << "\""
        << "}";
    return toJString(env, oss.str());
}

} // extern "C"
