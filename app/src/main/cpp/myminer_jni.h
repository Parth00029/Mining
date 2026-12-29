#pragma once

#include <jni.h>

#ifdef __cplusplus
extern "C" {
#endif

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeGetEngineInfoJson(JNIEnv* env, jobject thiz);

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeProbeHardwareJson(JNIEnv* env, jobject thiz);

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeStartBenchmark(
    JNIEnv* env,
    jobject thiz,
    jint threads,
    jint maxDurationSeconds
);

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeStopBenchmark(JNIEnv* env, jobject thiz);

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeStartMining(
    JNIEnv* env,
    jobject thiz,
    jstring configJson
);

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeSetMiningJob(
    JNIEnv* env,
    jobject thiz,
    jstring jobId,
    jstring blobHex,
    jstring seedHashHex,
    jstring targetHex
);

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativePollFoundSharesJson(JNIEnv* env, jobject thiz);

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeRecordShareOutcome(
    JNIEnv* env,
    jobject thiz,
    jboolean accepted,
    jstring errorMsg
);

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativePauseMining(JNIEnv* env, jobject thiz);

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeResumeMining(JNIEnv* env, jobject thiz);

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeStopMining(JNIEnv* env, jobject thiz);

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeMinerBridge_nativeGetSnapshotJson(JNIEnv* env, jobject thiz);

#ifdef __cplusplus
}
#endif
