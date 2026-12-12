cmake_minimum_required(VERSION 3.22.1)
project(threebeans_android LANGUAGES CXX)
set(CMAKE_CXX_STANDARD 11)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

file(GLOB_RECURSE THREEBEANS_CORE_SOURCES CONFIGURE_DEPENDS
    "${CMAKE_CURRENT_SOURCE_DIR}/src/core/*.cpp")
list(FILTER THREEBEANS_CORE_SOURCES EXCLUDE REGEX "gpu_render_ogl\\.cpp$")
list(FILTER THREEBEANS_CORE_SOURCES EXCLUDE REGEX "gpu_shader_glsl\\.cpp$")

add_library(threebeans_core SHARED
    ${THREEBEANS_CORE_SOURCES}
    app/src/main/cpp/native_bridge.cpp)
target_compile_definitions(threebeans_core PRIVATE THREEBEANS_ANDROID=1 LOG_LEVEL=2)
target_include_directories(threebeans_core PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/src/core)
target_compile_options(threebeans_core PRIVATE -O2 -fexceptions -frtti)
target_link_libraries(threebeans_core PRIVATE log android)
