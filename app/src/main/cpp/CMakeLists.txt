project(Starfish4a)
cmake_minimum_required(VERSION 3.22.1)

set(CMAKE_SHARED_LINKER_FLAGS "${CMAKE_SHARED_LINKER_FLAGS} -Wl,-z,max-page-size=16384")

add_library(vsp-pty SHARED
        vsp-pty.cpp)

target_link_libraries(vsp-pty
        android
        log)

add_library(yuv2rgb SHARED
        yuv2rgb.cpp)

target_link_libraries(yuv2rgb
        android)

add_library(ioctl-hook SHARED
        ioctl-hook.c)

target_link_libraries(ioctl-hook
        android)
