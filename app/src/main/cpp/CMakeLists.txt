cmake_minimum_required(VERSION 3.22.1)
project(llama_jni)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Reduce llama.cpp build surface
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)

add_subdirectory(${CMAKE_SOURCE_DIR}/../../../../third_party/llama.cpp
                 ${CMAKE_BINARY_DIR}/llama.cpp)

add_library(llama_jni SHARED
        llama_jni.cpp)

target_include_directories(llama_jni PRIVATE
        ${CMAKE_SOURCE_DIR}/../../../../third_party/llama.cpp/include)

target_link_libraries(llama_jni
        llama
        android
        log)
