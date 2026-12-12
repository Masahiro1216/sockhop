# libwheeltag.so: Chromaprint (audio fingerprints for AcoustID) and TagLib
# (tag writing) for WheelPlayer 2.0, behind a small JNI layer.
# android-native/build_wheeltag.sh builds Chromaprint and TagLib as static
# libraries first (each on its own: both define a "docs" target), then this.
# It has its own static C++ runtime, so libsockhop.so (ANDROID_STL=none) is
# untouched.
#
# SPDX-License-Identifier: GPL-2.0-or-later
cmake_minimum_required(VERSION 3.22)
project(wheeltag C CXX)

get_filename_component(ROOT "${CMAKE_CURRENT_SOURCE_DIR}/../.." ABSOLUTE)
if(NOT DEPS)
    set(DEPS "${ROOT}/build-android/${ANDROID_ABI}/wheeltag-deps")
endif()

add_library(chromaprint STATIC IMPORTED)
set_target_properties(chromaprint PROPERTIES IMPORTED_LOCATION "${DEPS}/chromaprint/src/libchromaprint.a")
add_library(tag STATIC IMPORTED)
set_target_properties(tag PROPERTIES IMPORTED_LOCATION "${DEPS}/taglib/taglib/libtag.a")

add_library(wheeltag SHARED ${ROOT}/app/src/main/cpp/wheeltag/wheeltag_jni.cpp)
target_link_libraries(wheeltag PRIVATE chromaprint tag log)
target_include_directories(wheeltag PRIVATE
    ${ROOT}/third_party/chromaprint/src
    ${ROOT}/third_party/taglib/taglib
    ${ROOT}/third_party/taglib/taglib/toolkit
    ${DEPS}/taglib)
target_compile_definitions(wheeltag PRIVATE CHROMAPRINT_NODLL TAGLIB_STATIC)
target_link_options(wheeltag PRIVATE -Wl,--exclude-libs,ALL -Wl,-z,max-page-size=16384)

# Not shipped: android-native/build_wheeltag.sh --selftest builds it to compare
# fingerprints and tag round trips between the host and the device.
add_executable(wheeltag_selftest EXCLUDE_FROM_ALL ${CMAKE_CURRENT_SOURCE_DIR}/selftest.cpp)
target_link_libraries(wheeltag_selftest PRIVATE chromaprint tag)
target_include_directories(wheeltag_selftest PRIVATE
    ${ROOT}/third_party/chromaprint/src
    ${ROOT}/third_party/taglib/taglib
    ${ROOT}/third_party/taglib/taglib/toolkit
    ${DEPS}/taglib)
target_compile_definitions(wheeltag_selftest PRIVATE CHROMAPRINT_NODLL TAGLIB_STATIC)
