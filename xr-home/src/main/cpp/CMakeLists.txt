cmake_minimum_required(VERSION 3.22)
project(bettahome C)

find_package(OpenXR REQUIRED CONFIG)   # from the Khronos loader AAR (prefab)
add_library(bettahome SHARED home.c env.c scene.c anim_sample.c guardian_draw.c wm/wm_geom.c wm/wm_input.c wm/wm_layers.c wm/wm_desktop.c wm/wm_devices.c)
target_compile_definitions(bettahome PRIVATE XR_USE_PLATFORM_ANDROID XR_USE_GRAPHICS_API_OPENGL_ES)
target_link_libraries(bettahome OpenXR::openxr_loader EGL GLESv3 android log m z)
