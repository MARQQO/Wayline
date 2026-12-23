#include <jni.h>
#include <string>
#include <vector>
#include <cstdint>

#include "wayline_types.h"
#include "wayline_engine.h"
#include "wayline_generator.h"

using namespace wayline;

namespace {

BoardState unpackBoard(
    JNIEnv* env,
    jint cols,
    jint rows,
    jint moveCount,
    jboolean phaseFlipped,
    jint keysCollected,
    jintArray arrowsFlat,
    jintArray obsMetaFlat,
    jobjectArray obsTypes
) {
    BoardState st;
    st.cols = cols;
    st.rows = rows;
    st.moveCount = moveCount;
    st.phaseFlipped = (phaseFlipped == JNI_TRUE);
    st.keysCollected = keysCollected;

    if (arrowsFlat != nullptr) {
        jsize n = env->GetArrayLength(arrowsFlat);
        jint* p = env->GetIntArrayElements(arrowsFlat, nullptr);
        int i = 0;
        if (p != nullptr && n > 0) {
            int arrowCount = p[i++];
            st.arrows.reserve(arrowCount);
            for (int a = 0; a < arrowCount && i + 2 < n; ++a) {
                Arrow ar;
                ar.id = p[i++];
                int dirOrd = p[i++];
                int len = p[i++];
                ar.dir = static_cast<Dir>(dirOrd);
                ar.cells.reserve(len);
                for (int c = 0; c < len && i + 1 < n; ++c) {
                    ar.cells.push_back({p[i], p[i + 1]});
                    i += 2;
                }
                st.arrows.push_back(std::move(ar));
            }
            env->ReleaseIntArrayElements(arrowsFlat, p, JNI_ABORT);
        }
    }

    if (obsMetaFlat != nullptr && obsTypes != nullptr) {
        jsize metaLen = env->GetArrayLength(obsMetaFlat);
        jsize typeCount = env->GetArrayLength(obsTypes);
        jint* mp = env->GetIntArrayElements(obsMetaFlat, nullptr);
        if (mp != nullptr) {
            int obsCount = std::min<int>(typeCount, metaLen / 4);
            st.obs.reserve(obsCount);
            for (int i = 0; i < obsCount; ++i) {
                auto jstr = static_cast<jstring>(env->GetObjectArrayElement(obsTypes, i));
                const char* utf = jstr ? env->GetStringUTFChars(jstr, nullptr) : "";
                Obstacle ob;
                ob.x = mp[i * 4 + 0];
                ob.y = mp[i * 4 + 1];
                ob.pair = mp[i * 4 + 2];
                ob.state = mp[i * 4 + 3];
                ob.type = utf ? utf : "";
                if (jstr && utf) env->ReleaseStringUTFChars(jstr, utf);
                if (jstr) env->DeleteLocalRef(jstr);
                st.obs.push_back(std::move(ob));
            }
            env->ReleaseIntArrayElements(obsMetaFlat, mp, JNI_ABORT);
        }
    }
    return st;
}

const Arrow* findArrow(const BoardState& st, int id) {
    for (const auto& a : st.arrows) if (a.id == id) return &a;
    return nullptr;
}

} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_wayline_arrows_engine_NativeEngine_nativeGetVersion(JNIEnv* env, jobject /*thiz*/) {
    return env->NewStringUTF("Wayline C++20 Swarm Core v4.0 (39 obstacles)");
}

JNIEXPORT jstring JNICALL
Java_com_wayline_arrows_engine_NativeEngine_nativeCheckExitRay(
    JNIEnv* env,
    jobject /*thiz*/,
    jint targetArrowId,
    jint cols,
    jint rows,
    jint moveCount,
    jboolean phaseFlipped,
    jint keysCollected,
    jintArray arrowsFlat,
    jintArray obsMetaFlat,
    jobjectArray obsTypes
) {
    BoardState st = unpackBoard(env, cols, rows, moveCount, phaseFlipped, keysCollected, arrowsFlat, obsMetaFlat, obsTypes);
    const Arrow* target = findArrow(st, targetArrowId);
    if (!target) return env->NewStringUTF("{\"ok\":false,\"blk\":-1,\"hx\":-1,\"hy\":-1,\"bo\":false,\"dir\":\"R\",\"abs\":false,\"hpc\":false,\"px\":0,\"py\":0,\"wp\":[],\"tch\":[],\"ev\":[]}");
    RayResult r = checkExitRay(*target, st);
    std::string json = rayResultToJson(r);
    return env->NewStringUTF(json.c_str());
}

JNIEXPORT jstring JNICALL
Java_com_wayline_arrows_engine_NativeEngine_nativeApplyExit(
    JNIEnv* env,
    jobject /*thiz*/,
    jint targetArrowId,
    jint cols,
    jint rows,
    jint moveCount,
    jboolean phaseFlipped,
    jint keysCollected,
    jintArray arrowsFlat,
    jintArray obsMetaFlat,
    jobjectArray obsTypes
) {
    BoardState st = unpackBoard(env, cols, rows, moveCount, phaseFlipped, keysCollected, arrowsFlat, obsMetaFlat, obsTypes);
    const Arrow* target = findArrow(st, targetArrowId);
    if (target) {
        RayResult r = checkExitRay(*target, st);
        if (r.isClear) {
            applyExit(targetArrowId, r, st);
        }
    }
    std::string json = boardStateToJson(st);
    return env->NewStringUTF(json.c_str());
}

JNIEXPORT jint JNICALL
Java_com_wayline_arrows_engine_NativeEngine_nativeFindHint(
    JNIEnv* env,
    jobject /*thiz*/,
    jint cols,
    jint rows,
    jint moveCount,
    jboolean phaseFlipped,
    jint keysCollected,
    jintArray arrowsFlat,
    jintArray obsMetaFlat,
    jobjectArray obsTypes
) {
    BoardState st = unpackBoard(env, cols, rows, moveCount, phaseFlipped, keysCollected, arrowsFlat, obsMetaFlat, obsTypes);
    return findHintArrowId(st);
}

JNIEXPORT jboolean JNICALL
Java_com_wayline_arrows_engine_NativeEngine_nativeVerifySolvable(
    JNIEnv* env,
    jobject /*thiz*/,
    jint cols,
    jint rows,
    jint moveCount,
    jboolean phaseFlipped,
    jint keysCollected,
    jintArray arrowsFlat,
    jintArray obsMetaFlat,
    jobjectArray obsTypes
) {
    BoardState st = unpackBoard(env, cols, rows, moveCount, phaseFlipped, keysCollected, arrowsFlat, obsMetaFlat, obsTypes);
    return verifySolvable(st, nullptr, nullptr) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_wayline_arrows_engine_NativeEngine_nativeGenerateHardLevel(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong seed,
    jint difficulty1to5
) {
    LevelSpec spec = generateCustomHardSwarm(static_cast<uint64_t>(seed), difficulty1to5);
    std::string json = levelSpecToJson(spec);
    return env->NewStringUTF(json.c_str());
}

} // extern "C"
