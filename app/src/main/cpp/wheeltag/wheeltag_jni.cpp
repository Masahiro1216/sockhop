// JNI for WheelPlayer 2.0: Chromaprint fingerprints and TagLib tags.
// SPDX-License-Identifier: GPL-2.0-or-later
#include <jni.h>
#include <chromaprint.h>
#include <fileref.h>
#include <tpropertymap.h>
#include <tvariant.h>
#include <string>
#include <vector>

namespace {

std::string str(JNIEnv *env, jstring s) {
    if (!s) return {};
    const char *c = env->GetStringUTFChars(s, nullptr);
    std::string r(c);
    env->ReleaseStringUTFChars(s, c);
    return r;
}

// Java's modified UTF-8 can't carry 4-byte UTF-8 (emoji), so tag text goes both ways as UTF-8 byte[].
jbyteArray bytes(JNIEnv *env, const char *p, size_t n) {
    jbyteArray a = env->NewByteArray((jsize) n);
    env->SetByteArrayRegion(a, 0, (jsize) n, reinterpret_cast<const jbyte *>(p));
    return a;
}

std::string fromBytes(JNIEnv *env, jbyteArray a) {
    if (!a) return {};
    jsize n = env->GetArrayLength(a);
    std::string r((size_t) n, '\0');
    if (n > 0) env->GetByteArrayRegion(a, 0, n, reinterpret_cast<jbyte *>(&r[0]));
    return r;
}

TagLib::String tl(const std::string &s) { return TagLib::String(s, TagLib::String::UTF8); }

} // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_llm_slop_sockhop_wheel_tag_Native_version(JNIEnv *env, jclass) {
    std::string v = std::string("chromaprint ") + chromaprint_get_version() + ", taglib "
        + std::to_string(TAGLIB_MAJOR_VERSION) + "." + std::to_string(TAGLIB_MINOR_VERSION)
        + "." + std::to_string(TAGLIB_PATCH_VERSION);
    return env->NewStringUTF(v.c_str());
}

// ---------- fingerprints ----------

extern "C" JNIEXPORT jlong JNICALL
Java_llm_slop_sockhop_wheel_tag_Native_fpStart(JNIEnv *, jclass, jint rate, jint channels) {
    ChromaprintContext *ctx = chromaprint_new(CHROMAPRINT_ALGORITHM_DEFAULT);
    if (!ctx) return 0;
    if (!chromaprint_start(ctx, rate, channels)) { chromaprint_free(ctx); return 0; }
    return reinterpret_cast<jlong>(ctx);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_llm_slop_sockhop_wheel_tag_Native_fpFeed(JNIEnv *env, jclass, jlong h, jshortArray pcm, jint n) {
    auto *ctx = reinterpret_cast<ChromaprintContext *>(h);
    jshort *p = env->GetShortArrayElements(pcm, nullptr);
    int ok = chromaprint_feed(ctx, reinterpret_cast<const int16_t *>(p), n);
    env->ReleaseShortArrayElements(pcm, p, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

/** Finishes and frees the context. Returns the compressed fingerprint (what AcoustID takes), or null. */
extern "C" JNIEXPORT jstring JNICALL
Java_llm_slop_sockhop_wheel_tag_Native_fpFinish(JNIEnv *env, jclass, jlong h) {
    auto *ctx = reinterpret_cast<ChromaprintContext *>(h);
    jstring out = nullptr;
    char *fp = nullptr;
    if (chromaprint_finish(ctx) && chromaprint_get_fingerprint(ctx, &fp) && fp) {
        out = env->NewStringUTF(fp);
        chromaprint_dealloc(fp);
    }
    chromaprint_free(ctx);
    return out;
}

// ---------- tags ----------

/** All text tags as [key, value, key, value, ...] in UTF-8 (a key with several values repeats), or null. */
extern "C" JNIEXPORT jobjectArray JNICALL
Java_llm_slop_sockhop_wheel_tag_Native_readTags(JNIEnv *env, jclass, jstring path) {
    TagLib::FileRef f(str(env, path).c_str(), false);
    if (f.isNull()) return nullptr;
    std::vector<std::string> kv;
    for (const auto &e : f.properties()) {
        for (const auto &v : e.second) {
            kv.push_back(e.first.to8Bit(true));
            kv.push_back(v.to8Bit(true));
        }
    }
    jclass byteArr = env->FindClass("[B");
    jobjectArray a = env->NewObjectArray((jsize) kv.size(), byteArr, nullptr);
    for (size_t i = 0; i < kv.size(); i++) {
        jbyteArray b = bytes(env, kv[i].data(), kv[i].size());
        env->SetObjectArrayElement(a, (jsize) i, b);
        env->DeleteLocalRef(b);
    }
    return a;
}

/** The front cover (or the first picture), or null. */
extern "C" JNIEXPORT jbyteArray JNICALL
Java_llm_slop_sockhop_wheel_tag_Native_readPicture(JNIEnv *env, jclass, jstring path) {
    TagLib::FileRef f(str(env, path).c_str(), false);
    if (f.isNull()) return nullptr;
    const auto pics = f.complexProperties("PICTURE");
    if (pics.isEmpty()) return nullptr;
    TagLib::ByteVector data = pics.front().value("data").toByteVector();
    for (const auto &p : pics) {
        if (p.value("pictureType").toString() == "Front Cover") { data = p.value("data").toByteVector(); break; }
    }
    return bytes(env, data.data(), data.size());
}

/**
 * Replaces every text tag with [kv] (same layout as readTags) and, when [setPicture], every
 * picture with [picture] (null removes them). Returns false if the file can't be opened or saved.
 */
extern "C" JNIEXPORT jboolean JNICALL
Java_llm_slop_sockhop_wheel_tag_Native_writeTags(JNIEnv *env, jclass, jstring path, jobjectArray kv,
                                                  jboolean setPicture, jbyteArray picture, jstring mime) {
    TagLib::FileRef f(str(env, path).c_str(), false);
    if (f.isNull()) return JNI_FALSE;
    TagLib::PropertyMap map;
    jsize n = env->GetArrayLength(kv);
    for (jsize i = 0; i + 1 < n; i += 2) {
        auto k = (jbyteArray) env->GetObjectArrayElement(kv, i);
        auto v = (jbyteArray) env->GetObjectArrayElement(kv, i + 1);
        map[tl(fromBytes(env, k))].append(tl(fromBytes(env, v)));
        env->DeleteLocalRef(k);
        env->DeleteLocalRef(v);
    }
    // Keys that are there now but not in [kv] are cleared, so the result is exactly [kv].
    const TagLib::PropertyMap old = f.properties();
    for (const auto &e : old) if (!map.contains(e.first)) map.insert(e.first, TagLib::StringList());
    f.setProperties(map);
    if (setPicture) {
        TagLib::List<TagLib::VariantMap> pics;
        if (picture) {
            const std::string data = fromBytes(env, picture);
            TagLib::VariantMap p;
            p.insert("data", TagLib::ByteVector(data.data(), (unsigned int) data.size()));
            p.insert("mimeType", tl(str(env, mime)));
            p.insert("pictureType", TagLib::String("Front Cover"));
            p.insert("description", TagLib::String(""));
            pics.append(p);
        }
        f.setComplexProperties("PICTURE", pics);
    }
    return f.save() ? JNI_TRUE : JNI_FALSE;
}
