cmake_minimum_required(VERSION 3.22.1)
project("wayline_native" LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_FLAGS "${CMAKE_CXX_FLAGS} -O2 -Wall -Wextra -Wno-unused-parameter")

add_library(
    wayline_native
    SHARED
    wayline_engine.cpp
    wayline_generator.cpp
    jni_bridge.cpp
)

find_library(log-lib log)

target_link_libraries(
    wayline_native
    ${log-lib}
)
