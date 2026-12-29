#include "myminer_jni.h"
#include "hardware_probe.hpp"
#include "xmrig_adapter.hpp"

#include <sstream>
#include <string>

namespace {

myminer::RandomXEngineAdapter g_adapter;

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

std::string fromJString(JNIEnv* env, jstring jstr) {
    if (jstr == nullptr) return "";
    const char* utf = env->GetStringUTFChars(jstr, nullptr);
    if (utf == nullptr) return "";
    std::string out(utf);
    env->ReleaseStringUTFChars(jstr, utf);
    return out;
}

jstring toJString(JNIEnv* env, const std::string& str) {
    return env->NewStringUTF(str.c_str());
}

} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeGetEngineInfoJson(JNIEnv* env, jobject) {
    const auto info = g_adapter.getEngineInfo();
    std::ostringstream oss;
    oss << "{"
        << "\"xmrigIntegrated\":" << (info.randomXIntegrated ? "true" : "false") << ","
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
    return toJString(env, g_adapter.startBenchmark(threads, maxDurationSeconds));
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeStopBenchmark(JNIEnv*, jobject) {
    g_adapter.stopBenchmark();
}

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeStartMining(
    JNIEnv* env,
    jobject,
    jstring configJson
) {
    return toJString(env, g_adapter.startMining(fromJString(env, configJson)));
}

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeSetMiningJob(
    JNIEnv* env,
    jobject,
    jstring jobId,
    jstring blobHex,
    jstring seedHashHex,
    jstring targetHex
) {
    const std::string err = g_adapter.setMiningJob(
        fromJString(env, jobId),
        fromJString(env, blobHex),
        fromJString(env, seedHashHex),
        fromJString(env, targetHex)
    );
    return toJString(env, err);
}

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativePollFoundSharesJson(JNIEnv* env, jobject) {
    const auto shares = g_adapter.pollFoundShares();
    std::ostringstream oss;
    oss << "[";
    for (size_t i = 0; i < shares.size(); ++i) {
        if (i > 0) oss << ",";
        oss << "{"
            << "\"jobId\":\"" << jsonEscape(shares[i].jobId) << "\","
            << "\"nonce\":\"" << jsonEscape(shares[i].nonceHex) << "\","
            << "\"result\":\"" << jsonEscape(shares[i].resultHashHex) << "\""
            << "}";
    }
    oss << "]";
    return toJString(env, oss.str());
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeRecordShareOutcome(
    JNIEnv* env,
    jobject,
    jboolean accepted,
    jstring errorMsg
) {
    g_adapter.recordShareOutcome(accepted == JNI_TRUE, fromJString(env, errorMsg));
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativePauseMining(JNIEnv*, jobject) {
    g_adapter.pauseMining();
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeResumeMining(JNIEnv*, jobject) {
    g_adapter.resumeMining();
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeStopMining(JNIEnv*, jobject) {
    g_adapter.stopMining();
}

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeGetSnapshotJson(JNIEnv* env, jobject) {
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
