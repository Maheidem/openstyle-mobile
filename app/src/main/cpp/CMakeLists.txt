cmake_minimum_required(VERSION 3.22.1)
project(openstyle_asr LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

get_filename_component(
    TRANSCRIBE_CPP_DIR
    "${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party/transcribe.cpp"
    ABSOLUTE
)

if(NOT EXISTS "${TRANSCRIBE_CPP_DIR}/CMakeLists.txt")
    message(FATAL_ERROR "Missing third_party/transcribe.cpp at ${TRANSCRIBE_CPP_DIR}. Run scripts/fetch-transcribe-cpp.sh first.")
endif()

# Force library-only static posture for Android JNI embedding.
set(TRANSCRIBE_BUILD_SHARED   OFF CACHE BOOL "" FORCE)
set(TRANSCRIBE_BUILD_TESTS    OFF CACHE BOOL "" FORCE)
set(TRANSCRIBE_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(TRANSCRIBE_BUILD_TOOLS    OFF CACHE BOOL "" FORCE)
set(TRANSCRIBE_USE_OPENMP     OFF CACHE BOOL "" FORCE)
set(TRANSCRIBE_INSTALL        OFF CACHE BOOL "" FORCE)

add_subdirectory(
    "${TRANSCRIBE_CPP_DIR}"
    "${CMAKE_CURRENT_BINARY_DIR}/transcribe_build"
)

# Upstream src/CMakeLists.txt uses ${CMAKE_SOURCE_DIR}/include; supply the
# actual transcribe.cpp include directory so both transcribe and our JNI wrapper
# resolve <transcribe.h> cleanly when included as a subdirectory.
target_include_directories(transcribe PUBLIC "${TRANSCRIBE_CPP_DIR}/include")

add_library(openstyle_asr SHARED
    openstyle_asr_jni.cpp
)

target_include_directories(openstyle_asr PRIVATE
    "${TRANSCRIBE_CPP_DIR}/include"
)

target_link_libraries(openstyle_asr PRIVATE
    transcribe
    log
    android
)

# Google Play mandatory 16 KB page-size ELF alignment (Android 15+ / API 35+)
target_link_options(openstyle_asr PRIVATE
    "-Wl,-z,max-page-size=16384"
)
