cmake_minimum_required(VERSION 3.22.1)
project(handy_jni C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

include(FetchContent)

# whisper.cpp مثبّت على إصدار محدد. يُنزَّل مرة واحدة وقت البناء فقط؛ التطبيق نفسه يعمل دون إنترنت.
# لاستخدام نسخة محلية بدل التنزيل: مرّر -DWHISPER_SOURCE_DIR=/path/to/whisper.cpp
set(WHISPER_SOURCE_DIR "" CACHE PATH "Local whisper.cpp source (optional)")

set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(WHISPER_ALL_WARNINGS OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)   # خيوط ggml الداخلية؛ لا حاجة لـ libomp.so
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)   # بناء عام يعمل على كل معالجات arm64

if (WHISPER_SOURCE_DIR)
    FetchContent_Declare(whisper SOURCE_DIR ${WHISPER_SOURCE_DIR})
else()
    FetchContent_Declare(whisper
        URL https://github.com/ggml-org/whisper.cpp/archive/refs/tags/v1.9.6.tar.gz
        DOWNLOAD_EXTRACT_TIMESTAMP TRUE)
endif()
FetchContent_MakeAvailable(whisper)

add_library(handy_jni SHARED handy_jni.cpp)

find_library(LOG_LIB log)
target_link_libraries(handy_jni whisper ${LOG_LIB} android)

if (NOT CMAKE_BUILD_TYPE STREQUAL "Debug")
    target_compile_options(handy_jni PRIVATE -O3 -fvisibility=hidden)
    target_link_options(handy_jni PRIVATE -Wl,--gc-sections -Wl,--exclude-libs,ALL)
endif()
