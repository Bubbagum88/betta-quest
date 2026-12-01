cmake_minimum_required(VERSION 3.22)
project(xrprobe C)

find_package(OpenXR REQUIRED CONFIG)   # from the Khronos loader AAR (prefab)
add_library(xrprobe SHARED probe.c)
target_compile_definitions(xrprobe PRIVATE XR_USE_PLATFORM_ANDROID)
target_link_libraries(xrprobe OpenXR::openxr_loader android log)
