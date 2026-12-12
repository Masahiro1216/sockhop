// JNI for WheelPlayer 2.0: Chromaprint fingerprints and TagLib tags.
// SPDX-License-Identifier: GPL-2.0-or-later
#include <jni.h>
#include <chromaprint.h>
#include <fileref.h>
#include <tpropertymap.h>
#include <string>

extern "C" JNIEXPORT jstring JNICALL
Java_llm_slop_sockhop_wheel_tag_Native_version(JNIEnv *env, jclass) {
    std::string v = std::string("chromaprint ") + chromaprint_get_version() + ", taglib "
        + std::to_string(TAGLIB_MAJOR_VERSION) + "." + std::to_string(TAGLIB_MINOR_VERSION)
        + "." + std::to_string(TAGLIB_PATCH_VERSION);
    return env->NewStringUTF(v.c_str());
}
