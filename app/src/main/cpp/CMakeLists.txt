cmake_minimum_required(VERSION 3.22.1)
project(myminer_native LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

option(MYMINER_WITH_RANDOMX "Build vendored upstream Monero RandomX (rx/0) engine" ON)

find_library(LOG_LIB log)
find_library(ANDROID_LIB android)

set(RANDOMX_DIR "${CMAKE_CURRENT_SOURCE_DIR}/third_party/randomx")
set(RANDOMX_SOURCES_PRESENT OFF)
if (MYMINER_WITH_RANDOMX AND EXISTS "${RANDOMX_DIR}/src/randomx.h")
    set(RANDOMX_SOURCES_PRESENT ON)
endif()

if (RANDOMX_SOURCES_PRESENT)
    message(STATUS "MyMiner: Compiling genuine upstream RandomX v1.2.1 from ${RANDOMX_DIR}")

    set(RANDOMX_SOURCES
        ${RANDOMX_DIR}/src/aes_hash.cpp
        ${RANDOMX_DIR}/src/allocator.cpp
        ${RANDOMX_DIR}/src/argon2_core.c
        ${RANDOMX_DIR}/src/argon2_ref.c
        ${RANDOMX_DIR}/src/argon2_ssse3.c
        ${RANDOMX_DIR}/src/argon2_avx2.c
        ${RANDOMX_DIR}/src/assembly_generator_x86.cpp
        ${RANDOMX_DIR}/src/blake2/blake2b.c
        ${RANDOMX_DIR}/src/blake2_generator.cpp
        ${RANDOMX_DIR}/src/bytecode_machine.cpp
        ${RANDOMX_DIR}/src/cpu.cpp
        ${RANDOMX_DIR}/src/dataset.cpp
        ${RANDOMX_DIR}/src/instruction.cpp
        ${RANDOMX_DIR}/src/instructions_portable.cpp
        ${RANDOMX_DIR}/src/randomx.cpp
        ${RANDOMX_DIR}/src/reciprocal.c
        ${RANDOMX_DIR}/src/soft_aes.cpp
        ${RANDOMX_DIR}/src/superscalar.cpp
        ${RANDOMX_DIR}/src/virtual_machine.cpp
        ${RANDOMX_DIR}/src/virtual_memory.c
        ${RANDOMX_DIR}/src/vm_compiled.cpp
        ${RANDOMX_DIR}/src/vm_compiled_light.cpp
        ${RANDOMX_DIR}/src/vm_interpreted.cpp
        ${RANDOMX_DIR}/src/vm_interpreted_light.cpp
    )

    if (CMAKE_ANDROID_ARCH_ABI STREQUAL "arm64-v8a")
        list(APPEND RANDOMX_SOURCES
            ${RANDOMX_DIR}/src/jit_compiler_a64.cpp
            ${RANDOMX_DIR}/src/jit_compiler_a64_static.S
        )
        set_property(SOURCE ${RANDOMX_DIR}/src/jit_compiler_a64_static.S PROPERTY LANGUAGE C)
    elseif (CMAKE_ANDROID_ARCH_ABI STREQUAL "x86_64")
        list(APPEND RANDOMX_SOURCES
            ${RANDOMX_DIR}/src/jit_compiler_x86.cpp
            ${RANDOMX_DIR}/src/jit_compiler_x86_static.S
        )
        set_property(SOURCE ${RANDOMX_DIR}/src/jit_compiler_x86_static.S PROPERTY LANGUAGE C)
    endif()

    add_library(randomx STATIC ${RANDOMX_SOURCES})
    target_include_directories(randomx PUBLIC "${RANDOMX_DIR}/src")
    set_property(TARGET randomx PROPERTY POSITION_INDEPENDENT_CODE ON)
    set_property(TARGET randomx PROPERTY CXX_STANDARD 11)

    if (CMAKE_ANDROID_ARCH_ABI STREQUAL "arm64-v8a")
        target_compile_options(randomx PRIVATE -march=armv8-a+crypto -O3 -fvisibility=hidden)
        target_compile_definitions(randomx PRIVATE HAVE_HWCAP=1)
    elseif (CMAKE_ANDROID_ARCH_ABI STREQUAL "x86_64")
        target_compile_options(randomx PRIVATE -maes -O3 -fvisibility=hidden)
    else()
        target_compile_options(randomx PRIVATE -O2 -fvisibility=hidden)
    endif()
endif()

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
    # 16 KB page-size alignment for Android 15+/targetSdk 37 compatibility
    target_link_options(myminer_native PRIVATE "-Wl,-z,max-page-size=16384")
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

if (RANDOMX_SOURCES_PRESENT)
    target_compile_definitions(myminer_native PRIVATE MYMINER_HAS_RANDOMX=1)
    target_include_directories(myminer_native PRIVATE "${RANDOMX_DIR}/src")
    target_link_libraries(myminer_native randomx ${LOG_LIB} ${ANDROID_LIB})
else()
    message(WARNING "MyMiner: Vendored RandomX source not found at ${RANDOMX_DIR}. Building probe/bridge only.")
    target_compile_definitions(myminer_native PRIVATE MYMINER_HAS_RANDOMX=0)
    target_link_libraries(myminer_native ${LOG_LIB} ${ANDROID_LIB})
endif()
