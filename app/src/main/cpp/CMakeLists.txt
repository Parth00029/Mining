cmake_minimum_required(VERSION 3.22.1)
project(myminer_native LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

option(MYMINER_WITH_XMRIG "Link vendored upstream GPL-3.0 XMRig / RandomX sources" OFF)

find_library(LOG_LIB log)
find_library(ANDROID_LIB android)

add_library(
    myminer_native
    SHARED
    myminer_jni.cpp
    hardware_probe.cpp
    xmrig_adapter.cpp
)

target_include_directories(
    myminer_native
    PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
)

if (CMAKE_ANDROID_ARCH_ABI STREQUAL "arm64-v8a")
    target_compile_options(
        myminer_native
        PRIVATE
        -march=armv8-a+crypto
        -O3
        -fvisibility=hidden
        -Wall
        -Wextra
    )
    target_compile_definitions(myminer_native PRIVATE MYMINER_ARCH_ARM64=1)
else()
    target_compile_options(
        myminer_native
        PRIVATE
        -O2
        -fvisibility=hidden
        -Wall
        -Wextra
    )
endif()

# Optional upstream XMRig (GPL-3.0) integration.
# Never substitutes a fake hashing loop when XMRig sources are absent.
set(XMRIG_SOURCE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/third_party/xmrig")
if (MYMINER_WITH_XMRIG AND EXISTS "${XMRIG_SOURCE_DIR}/CMakeLists.txt")
    message(STATUS "MyMiner: Enabling upstream XMRig integration from ${XMRIG_SOURCE_DIR}")

    # Disable desktop/GPU/HTTP backends for low-memory Android ARM64 builds
    set(WITH_OPENCL OFF CACHE BOOL "" FORCE)
    set(WITH_CUDA OFF CACHE BOOL "" FORCE)
    set(WITH_HTTP OFF CACHE BOOL "" FORCE)
    set(WITH_MSR OFF CACHE BOOL "" FORCE)
    set(WITH_HWLOC OFF CACHE BOOL "" FORCE)
    set(WITH_DMI OFF CACHE BOOL "" FORCE)
    set(WITH_ASM ON CACHE BOOL "" FORCE)
    set(WITH_RANDOMX ON CACHE BOOL "" FORCE)
    set(WITH_ARGON2 OFF CACHE BOOL "" FORCE)
    set(WITH_KAWPOW OFF CACHE BOOL "" FORCE)
    set(WITH_GHOSTRIDER OFF CACHE BOOL "" FORCE)
    set(WITH_CN_LITE OFF CACHE BOOL "" FORCE)
    set(WITH_CN_HEAVY OFF CACHE BOOL "" FORCE)
    set(WITH_CN_PICO OFF CACHE BOOL "" FORCE)
    set(WITH_CN_FEMTO OFF CACHE BOOL "" FORCE)
    set(WITH_TLS ON CACHE BOOL "" FORCE)
    set(BUILD_STATIC ON CACHE BOOL "" FORCE)

    # Note: XMRig expects libuv and OpenSSL (TLS) prebuilt for Android arm64-v8a.
    # Provide -DOPENSSL_ROOT_DIR=... and -DUV_LIBRARY=... -DUV_INCLUDE_DIR=... via Gradle cmake arguments.
    add_subdirectory("${XMRIG_SOURCE_DIR}" "${CMAKE_BINARY_DIR}/xmrig" EXCLUDE_FROM_ALL)
    target_compile_definitions(myminer_native PRIVATE MYMINER_HAS_XMRIG=1)
    target_include_directories(myminer_native PRIVATE "${XMRIG_SOURCE_DIR}/src")
    target_link_libraries(myminer_native xmrig-core ${LOG_LIB} ${ANDROID_LIB})
else()
    message(WARNING "MyMiner: Upstream XMRig source not vendored at ${XMRIG_SOURCE_DIR}. Building hardware probe & JNI bridge stub ONLY (no hashing engine).")
    target_compile_definitions(myminer_native PRIVATE MYMINER_HAS_XMRIG=0)
    target_link_libraries(myminer_native ${LOG_LIB} ${ANDROID_LIB})
endif()
