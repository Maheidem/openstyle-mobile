#include <android/log.h>
#include <jni.h>

#include <cstring>
#include <ctime>
#include <mutex>
#include <string>
#include <vector>

#include "transcribe.h"
#include "transcribe/diarize.h"
#include "transcribe/vad.h"

namespace {

constexpr const char* kLogTag = "OpenstyleAsr";

struct AsrContext {
    transcribe_model* model = nullptr;
    transcribe_session* session = nullptr;
};

struct VadContext {
    transcribe_model* model = nullptr;
    transcribe_vad_session* session = nullptr;
};

struct DiarizeContext {
    transcribe_model* model = nullptr;
    transcribe_diarize_session* session = nullptr;
};

void android_log_cb(transcribe_log_level level, const char* msg, void* /*userdata*/) {
    if (!msg) return;
    int prio = ANDROID_LOG_INFO;
    switch (level) {
        case TRANSCRIBE_LOG_LEVEL_NONE:
            return;
        case TRANSCRIBE_LOG_LEVEL_ERROR:
            prio = ANDROID_LOG_ERROR;
            break;
        case TRANSCRIBE_LOG_LEVEL_WARN:
            prio = ANDROID_LOG_WARN;
            break;
        case TRANSCRIBE_LOG_LEVEL_DEBUG:
            prio = ANDROID_LOG_DEBUG;
            break;
        case TRANSCRIBE_LOG_LEVEL_INFO:
        case TRANSCRIBE_LOG_LEVEL_CONT:
        default:
            prio = ANDROID_LOG_INFO;
            break;
    }
    __android_log_print(prio, kLogTag, "%s", msg);
}

std::once_flag g_init_once;

void ensure_backends_initialized() {
    std::call_once(g_init_once, []() {
        transcribe_log_set(android_log_cb, nullptr);
        transcribe_status st = transcribe_init_backends_default();
        if (st != TRANSCRIBE_OK) {
            __android_log_print(
                ANDROID_LOG_WARN,
                kLogTag,
                "transcribe_init_backends_default returned %d (%s)",
                static_cast<int>(st),
                transcribe_status_string(st)
            );
        }
        __android_log_print(
            ANDROID_LOG_INFO,
            kLogTag,
            "transcribe.cpp version=%s commit=%s",
            transcribe_version(),
            transcribe_version_commit()
        );
    });
}

void throw_runtime(JNIEnv* env, const std::string& msg) {
    jclass exCls = env->FindClass("java/lang/RuntimeException");
    if (exCls) {
        env->ThrowNew(exCls, msg.c_str());
    }
}

// Converts standard UTF-8 (including 4-byte supplementary code points) safely to jstring.
jstring utf8_to_jstring(JNIEnv* env, const char* str) {
    if (!str || str[0] == '\0') {
        return env->NewStringUTF("");
    }
    const size_t len = std::strlen(str);
    bool has_four_byte_utf8 = false;
    for (size_t i = 0; i < len; ++i) {
        if (static_cast<unsigned char>(str[i]) >= 0xF0) {
            has_four_byte_utf8 = true;
            break;
        }
    }
    if (!has_four_byte_utf8) {
        return env->NewStringUTF(str);
    }

    jbyteArray bytes = env->NewByteArray(static_cast<jsize>(len));
    if (!bytes) return nullptr;
    env->SetByteArrayRegion(bytes, 0, static_cast<jsize>(len), reinterpret_cast<const jbyte*>(str));

    jclass stringCls = env->FindClass("java/lang/String");
    jmethodID ctor = env->GetMethodID(stringCls, "<init>", "([BLjava/lang/String;)V");
    jstring charset = env->NewStringUTF("UTF-8");
    jstring result = static_cast<jstring>(env->NewObject(stringCls, ctor, bytes, charset));
    env->DeleteLocalRef(charset);
    env->DeleteLocalRef(stringCls);
    env->DeleteLocalRef(bytes);
    return result;
}

std::string jstring_to_std(JNIEnv* env, jstring jstr) {
    if (!jstr) return {};
    const char* utf = env->GetStringUTFChars(jstr, nullptr);
    if (!utf) return {};
    std::string out(utf);
    env->ReleaseStringUTFChars(jstr, utf);
    return out;
}

bool is_result_bearing_status(transcribe_status st) {
    return st == TRANSCRIBE_OK ||
           st == TRANSCRIBE_ERR_OUTPUT_TRUNCATED ||
           st == TRANSCRIBE_ERR_OUTPUT_REPETITION;
}

}  // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_openstyle_mobile_asr_TranscribeNative_nativeLibraryVersion(
    JNIEnv* env,
    jobject /*thiz*/
) {
    ensure_backends_initialized();
    std::string ver = std::string(transcribe_version()) + " (" + transcribe_version_commit() + ")";
    return utf8_to_jstring(env, ver.c_str());
}

JNIEXPORT jlong JNICALL
Java_com_openstyle_mobile_asr_TranscribeNative_nativeLoadAsr(
    JNIEnv* env,
    jobject /*thiz*/,
    jstring modelPath,
    jint nThreads
) {
    ensure_backends_initialized();
    std::string path = jstring_to_std(env, modelPath);
    if (path.empty()) {
        throw_runtime(env, "Model path is empty");
        return 0;
    }

    transcribe_model_load_params loadParams;
    transcribe_model_load_params_init(&loadParams);
    loadParams.backend = TRANSCRIBE_BACKEND_CPU;
    loadParams.no_mmap = false;
    loadParams.metadata_only = false;

    transcribe_model* model = nullptr;
    transcribe_status st = transcribe_model_load_file(path.c_str(), &loadParams, &model);
    if (st != TRANSCRIBE_OK || !model) {
        throw_runtime(
            env,
            "Failed to load ASR model (" + std::to_string(st) + ": " + transcribe_status_string(st) + "): " + path
        );
        return 0;
    }

    uint32_t roles = transcribe_model_roles(model);
    if ((roles & TRANSCRIBE_ROLE_ASR) == 0u) {
        transcribe_model_free(model);
        throw_runtime(env, "Loaded GGUF does not support ASR role: " + path);
        return 0;
    }

    transcribe_session_params sessParams;
    transcribe_session_params_init(&sessParams);
    sessParams.n_threads = nThreads > 0 ? static_cast<int>(nThreads) : 4;
    sessParams.kv_type = TRANSCRIBE_KV_TYPE_AUTO;

    transcribe_session* session = nullptr;
    st = transcribe_session_init(model, &sessParams, &session);
    if (st != TRANSCRIBE_OK || !session) {
        transcribe_model_free(model);
        throw_runtime(
            env,
            "Failed to initialize ASR session (" + std::to_string(st) + ": " + transcribe_status_string(st) + ")"
        );
        return 0;
    }

    auto* ctx = new AsrContext{model, session};
    return reinterpret_cast<jlong>(ctx);
}

JNIEXPORT jobjectArray JNICALL
Java_com_openstyle_mobile_asr_TranscribeNative_nativeGetModelInfo(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong handle
) {
    auto* ctx = reinterpret_cast<AsrContext*>(handle);
    if (!ctx || !ctx->model) {
        throw_runtime(env, "Invalid ASR handle");
        return nullptr;
    }

    transcribe_capabilities caps;
    transcribe_capabilities_init(&caps);
    transcribe_model_get_capabilities(ctx->model, &caps);

    transcribe_timings timings;
    transcribe_timings_init(&timings);
    if (ctx->session) {
        transcribe_get_timings(ctx->session, &timings);
    }

    const char* arch = transcribe_model_arch_string(ctx->model);
    const char* variant = transcribe_model_variant_string(ctx->model);
    const char* backend = transcribe_model_backend(ctx->model);
    const bool supportsStyle = transcribe_model_supports(ctx->model, TRANSCRIBE_FEATURE_TRANSCRIPT_STYLE);

    std::vector<std::string> fields = {
        arch ? arch : "",
        variant ? variant : "",
        backend ? backend : "",
        std::to_string(static_cast<int>(caps.max_timestamp_kind)),
        supportsStyle ? "1" : "0",
        caps.supports_language_detect ? "1" : "0",
        std::to_string(caps.max_audio_ms),
        std::to_string(timings.load_ms),
    };

    jclass stringCls = env->FindClass("java/lang/String");
    jobjectArray arr = env->NewObjectArray(static_cast<jsize>(fields.size()), stringCls, nullptr);
    for (size_t i = 0; i < fields.size(); ++i) {
        jstring s = utf8_to_jstring(env, fields[i].c_str());
        env->SetObjectArrayElement(arr, static_cast<jsize>(i), s);
        env->DeleteLocalRef(s);
    }
    env->DeleteLocalRef(stringCls);
    return arr;
}

JNIEXPORT jobject JNICALL
Java_com_openstyle_mobile_asr_TranscribeNative_nativeTranscribePcm(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong handle,
    jfloatArray pcmArray,
    jstring language,
    jboolean cleanStyle,
    jboolean wordTimestamps
) {
    auto* ctx = reinterpret_cast<AsrContext*>(handle);
    if (!ctx || !ctx->session) {
        throw_runtime(env, "ASR handle is not loaded");
        return nullptr;
    }
    if (!pcmArray) {
        throw_runtime(env, "PCM array is null");
        return nullptr;
    }
    const jsize nSamples = env->GetArrayLength(pcmArray);
    if (nSamples <= 0) {
        throw_runtime(env, "PCM array must be non-empty");
        return nullptr;
    }

    std::string langStr = jstring_to_std(env, language);

    jfloat* pcmPtr = env->GetFloatArrayElements(pcmArray, nullptr);
    if (!pcmPtr) {
        throw_runtime(env, "Failed to access PCM float array");
        return nullptr;
    }

    auto monotonic_ms = []() -> double {
        struct timespec ts {};
        clock_gettime(CLOCK_MONOTONIC, &ts);
        return static_cast<double>(ts.tv_sec) * 1000.0 + static_cast<double>(ts.tv_nsec) / 1e6;
    };

    transcribe_reset_timings(ctx->session);

    transcribe_run_params params;
    transcribe_run_params_init(&params);
    params.task = TRANSCRIBE_TASK_TRANSCRIBE;
    params.timestamps = wordTimestamps ? TRANSCRIBE_TIMESTAMPS_WORD : TRANSCRIBE_TIMESTAMPS_NONE;
    params.language = (langStr.empty() || langStr == "auto") ? nullptr : langStr.c_str();
    params.transcript_style = cleanStyle
        ? TRANSCRIBE_TRANSCRIPT_STYLE_CLEAN
        : TRANSCRIBE_TRANSCRIPT_STYLE_VERBATIM;

    const double t0 = monotonic_ms();
    transcribe_status st = transcribe_run(
        ctx->session,
        pcmPtr,
        static_cast<int>(nSamples),
        &params
    );
    const double tRunMs = monotonic_ms() - t0;

    env->ReleaseFloatArrayElements(pcmArray, pcmPtr, JNI_ABORT);

    if (!is_result_bearing_status(st)) {
        throw_runtime(
            env,
            "transcribe_run failed (" + std::to_string(st) + ": " + transcribe_status_string(st) + ")"
        );
        return nullptr;
    }

    const char* fullText = transcribe_full_text(ctx->session);
    const char* detectedLang = transcribe_detected_language(ctx->session);
    const char* statusName = transcribe_status_string(st);
    const bool truncated = transcribe_was_truncated(ctx->session);
    const int retTsKind = static_cast<int>(transcribe_returned_timestamp_kind(ctx->session));

    transcribe_timings timings;
    transcribe_timings_init(&timings);
    transcribe_get_timings(ctx->session, &timings);

    __android_log_print(
        ANDROID_LOG_INFO,
        kLogTag,
        "nativeTranscribePcm samples=%d runMs=%.1f melMs=%.1f encodeMs=%.1f decodeMs=%.1f words=%d",
        static_cast<int>(nSamples),
        tRunMs,
        timings.mel_ms,
        timings.encode_ms,
        timings.decode_ms,
        transcribe_n_words(ctx->session)
    );

    const int nWords = transcribe_n_words(ctx->session);
    jclass wordCls = env->FindClass("com/openstyle/mobile/asr/NativeWord");
    jmethodID wordCtor = env->GetMethodID(wordCls, "<init>", "(JJLjava/lang/String;)V");
    jobjectArray wordsArr = env->NewObjectArray(nWords, wordCls, nullptr);

    for (int i = 0; i < nWords; ++i) {
        transcribe_word w;
        transcribe_word_init(&w);
        if (transcribe_get_word(ctx->session, i, &w) == TRANSCRIBE_OK && w.text != nullptr) {
            jstring wText = utf8_to_jstring(env, w.text);
            jobject wObj = env->NewObject(
                wordCls,
                wordCtor,
                static_cast<jlong>(w.t0_ms),
                static_cast<jlong>(w.t1_ms),
                wText
            );
            env->SetObjectArrayElement(wordsArr, i, wObj);
            env->DeleteLocalRef(wObj);
            env->DeleteLocalRef(wText);
        }
    }

    jclass resultCls = env->FindClass("com/openstyle/mobile/asr/NativeTranscribeResult");
    jmethodID resultCtor = env->GetMethodID(
        resultCls,
        "<init>",
        "(ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;ZIFFFF[Lcom/openstyle/mobile/asr/NativeWord;)V"
    );

    jstring jStatusName = utf8_to_jstring(env, statusName ? statusName : "");
    jstring jText = utf8_to_jstring(env, fullText ? fullText : "");
    jstring jDetectedLang = utf8_to_jstring(env, detectedLang ? detectedLang : "");

    jobject resultObj = env->NewObject(
        resultCls,
        resultCtor,
        static_cast<jint>(st),
        jStatusName,
        jText,
        jDetectedLang,
        static_cast<jboolean>(truncated ? JNI_TRUE : JNI_FALSE),
        static_cast<jint>(retTsKind),
        static_cast<jfloat>(timings.load_ms),
        static_cast<jfloat>(timings.mel_ms),
        static_cast<jfloat>(timings.encode_ms),
        static_cast<jfloat>(timings.decode_ms),
        wordsArr
    );

    env->DeleteLocalRef(jDetectedLang);
    env->DeleteLocalRef(jText);
    env->DeleteLocalRef(jStatusName);
    env->DeleteLocalRef(resultCls);
    env->DeleteLocalRef(wordsArr);
    env->DeleteLocalRef(wordCls);
    return resultObj;
}

JNIEXPORT void JNICALL
Java_com_openstyle_mobile_asr_TranscribeNative_nativeFreeAsr(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jlong handle
) {
    auto* ctx = reinterpret_cast<AsrContext*>(handle);
    if (!ctx) return;
    if (ctx->session) {
        transcribe_session_free(ctx->session);
        ctx->session = nullptr;
    }
    if (ctx->model) {
        transcribe_model_free(ctx->model);
        ctx->model = nullptr;
    }
    delete ctx;
}

JNIEXPORT jlong JNICALL
Java_com_openstyle_mobile_asr_TranscribeNative_nativeLoadVad(
    JNIEnv* env,
    jobject /*thiz*/,
    jstring modelPath,
    jint nThreads
) {
    ensure_backends_initialized();
    std::string path = jstring_to_std(env, modelPath);
    if (path.empty()) {
        throw_runtime(env, "VAD model path is empty");
        return 0;
    }

    transcribe_model_load_params loadParams;
    transcribe_model_load_params_init(&loadParams);
    loadParams.backend = TRANSCRIBE_BACKEND_CPU;
    loadParams.no_mmap = false;

    transcribe_model* model = nullptr;
    transcribe_status st = transcribe_model_load_file(path.c_str(), &loadParams, &model);
    if (st != TRANSCRIBE_OK || !model) {
        throw_runtime(
            env,
            "Failed to load VAD model (" + std::to_string(st) + ": " + transcribe_status_string(st) + "): " + path
        );
        return 0;
    }

    if ((transcribe_model_roles(model) & TRANSCRIBE_ROLE_VAD) == 0u) {
        transcribe_model_free(model);
        throw_runtime(env, "Model does not support VAD role: " + path);
        return 0;
    }

    transcribe_vad_session_params sp;
    transcribe_vad_session_params_init(&sp);
    sp.n_threads = nThreads > 0 ? static_cast<int>(nThreads) : 1;

    transcribe_vad_session* sess = nullptr;
    st = transcribe_vad_session_init(model, &sp, &sess);
    if (st != TRANSCRIBE_OK || !sess) {
        transcribe_model_free(model);
        throw_runtime(
            env,
            "Failed to init VAD session (" + std::to_string(st) + ": " + transcribe_status_string(st) + ")"
        );
        return 0;
    }

    auto* ctx = new VadContext{model, sess};
    return reinterpret_cast<jlong>(ctx);
}

JNIEXPORT jlongArray JNICALL
Java_com_openstyle_mobile_asr_TranscribeNative_nativeRunVad(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong handle,
    jfloatArray pcmArray,
    jdouble threshold,
    jint minSpeechMs,
    jint minSilenceMs,
    jint speechPadMs
) {
    auto* ctx = reinterpret_cast<VadContext*>(handle);
    if (!ctx || !ctx->session) {
        throw_runtime(env, "VAD handle is not loaded");
        return nullptr;
    }
    if (!pcmArray) {
        throw_runtime(env, "VAD PCM array is null");
        return nullptr;
    }
    const jsize nSamples = env->GetArrayLength(pcmArray);
    if (nSamples <= 0) {
        return env->NewLongArray(0);
    }

    jfloat* pcmPtr = env->GetFloatArrayElements(pcmArray, nullptr);
    if (!pcmPtr) {
        throw_runtime(env, "Failed to access VAD PCM float array");
        return nullptr;
    }

    transcribe_vad_params vp;
    transcribe_vad_params_init(&vp);
    vp.threshold = threshold;
    vp.min_speech_ms = minSpeechMs;
    vp.min_silence_ms = minSilenceMs;
    vp.speech_pad_ms = speechPadMs;

    transcribe_status st = transcribe_vad_run(ctx->session, pcmPtr, static_cast<int>(nSamples), &vp);
    env->ReleaseFloatArrayElements(pcmArray, pcmPtr, JNI_ABORT);

    if (st != TRANSCRIBE_OK) {
        throw_runtime(
            env,
            "transcribe_vad_run failed (" + std::to_string(st) + ": " + transcribe_status_string(st) + ")"
        );
        return nullptr;
    }

    transcribe_vad_result res;
    transcribe_vad_result_init(&res);
    st = transcribe_vad_get_result(ctx->session, &res);
    if (st != TRANSCRIBE_OK) {
        throw_runtime(
            env,
            "transcribe_vad_get_result failed (" + std::to_string(st) + ": " + transcribe_status_string(st) + ")"
        );
        return nullptr;
    }

    std::vector<jlong> out;
    out.reserve(static_cast<size_t>(res.n_segments) * 2);
    for (int i = 0; i < res.n_segments; ++i) {
        transcribe_vad_segment seg;
        transcribe_vad_segment_init(&seg);
        if (transcribe_vad_get_segment(ctx->session, i, &seg) == TRANSCRIBE_OK &&
            seg.end_sample > seg.start_sample) {
            out.push_back(static_cast<jlong>((seg.start_sample * 1000LL) / 16000LL));
            out.push_back(static_cast<jlong>((seg.end_sample * 1000LL) / 16000LL));
        }
    }

    jlongArray jOut = env->NewLongArray(static_cast<jsize>(out.size()));
    if (!out.empty()) {
        env->SetLongArrayRegion(jOut, 0, static_cast<jsize>(out.size()), out.data());
    }
    return jOut;
}

JNIEXPORT void JNICALL
Java_com_openstyle_mobile_asr_TranscribeNative_nativeFreeVad(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jlong handle
) {
    auto* ctx = reinterpret_cast<VadContext*>(handle);
    if (!ctx) return;
    if (ctx->session) {
        transcribe_vad_session_free(ctx->session);
        ctx->session = nullptr;
    }
    if (ctx->model) {
        transcribe_model_free(ctx->model);
        ctx->model = nullptr;
    }
    delete ctx;
}

JNIEXPORT jlong JNICALL
Java_com_openstyle_mobile_asr_TranscribeNative_nativeLoadDiarizer(
    JNIEnv* env,
    jobject /*thiz*/,
    jstring modelPath,
    jint nThreads
) {
    ensure_backends_initialized();
    std::string path = jstring_to_std(env, modelPath);
    if (path.empty()) {
        throw_runtime(env, "Diarizer model path is empty");
        return 0;
    }

    transcribe_model_load_params loadParams;
    transcribe_model_load_params_init(&loadParams);
    loadParams.backend = TRANSCRIBE_BACKEND_CPU;
    loadParams.no_mmap = false;

    transcribe_model* model = nullptr;
    transcribe_status st = transcribe_model_load_file(path.c_str(), &loadParams, &model);
    if (st != TRANSCRIBE_OK || !model) {
        throw_runtime(
            env,
            "Failed to load diarizer model (" + std::to_string(st) + ": " + transcribe_status_string(st) + "): " + path
        );
        return 0;
    }

    if ((transcribe_model_roles(model) & TRANSCRIBE_ROLE_DIARIZE) == 0u) {
        transcribe_model_free(model);
        throw_runtime(env, "Model does not support DIARIZE role: " + path);
        return 0;
    }

    transcribe_diarize_session_params sp;
    transcribe_diarize_session_params_init(&sp);
    sp.n_threads = nThreads > 0 ? static_cast<int>(nThreads) : 4;

    transcribe_diarize_session* sess = nullptr;
    st = transcribe_diarize_session_init(model, &sp, &sess);
    if (st != TRANSCRIBE_OK || !sess) {
        transcribe_model_free(model);
        throw_runtime(
            env,
            "Failed to init diarizer session (" + std::to_string(st) + ": " + transcribe_status_string(st) + ")"
        );
        return 0;
    }

    auto* ctx = new DiarizeContext{model, sess};
    return reinterpret_cast<jlong>(ctx);
}

JNIEXPORT jlongArray JNICALL
Java_com_openstyle_mobile_asr_TranscribeNative_nativeRunDiarizer(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong handle,
    jfloatArray pcmArray
) {
    auto* ctx = reinterpret_cast<DiarizeContext*>(handle);
    if (!ctx || !ctx->session) {
        throw_runtime(env, "Diarizer handle is not loaded");
        return nullptr;
    }
    if (!pcmArray) {
        throw_runtime(env, "Diarizer PCM array is null");
        return nullptr;
    }
    const jsize nSamples = env->GetArrayLength(pcmArray);
    if (nSamples <= 160) {
        return env->NewLongArray(0);
    }

    jfloat* pcmPtr = env->GetFloatArrayElements(pcmArray, nullptr);
    if (!pcmPtr) {
        throw_runtime(env, "Failed to access diarizer PCM float array");
        return nullptr;
    }

    struct timespec ts0 {};
    clock_gettime(CLOCK_MONOTONIC, &ts0);
    const double t0 = static_cast<double>(ts0.tv_sec) * 1000.0 + static_cast<double>(ts0.tv_nsec) / 1e6;

    transcribe_status st = transcribe_diarize_run(
        ctx->session,
        pcmPtr,
        static_cast<int>(nSamples),
        nullptr
    );
    env->ReleaseFloatArrayElements(pcmArray, pcmPtr, JNI_ABORT);

    struct timespec ts1 {};
    clock_gettime(CLOCK_MONOTONIC, &ts1);
    const double wallMs = (static_cast<double>(ts1.tv_sec) * 1000.0 + static_cast<double>(ts1.tv_nsec) / 1e6) - t0;

    if (st != TRANSCRIBE_OK) {
        throw_runtime(
            env,
            "transcribe_diarize_run failed (" + std::to_string(st) + ": " + transcribe_status_string(st) + ")"
        );
        return nullptr;
    }

    const int nSegs = transcribe_diarize_n_segments(ctx->session);
    __android_log_print(
        ANDROID_LOG_INFO,
        kLogTag,
        "nativeRunDiarizer samples=%d wallMs=%.1f segments=%d",
        static_cast<int>(nSamples),
        wallMs,
        nSegs
    );

    std::vector<jlong> out;
    out.reserve(static_cast<size_t>(nSegs) * 3);
    for (int i = 0; i < nSegs; ++i) {
        transcribe_speaker_segment seg;
        transcribe_speaker_segment_init(&seg);
        if (transcribe_diarize_get_segment(ctx->session, i, &seg) == TRANSCRIBE_OK &&
            seg.t1_ms > seg.t0_ms && seg.speaker_id > 0) {
            out.push_back(static_cast<jlong>(seg.t0_ms));
            out.push_back(static_cast<jlong>(seg.t1_ms));
            out.push_back(static_cast<jlong>(seg.speaker_id));
        }
    }

    jlongArray jOut = env->NewLongArray(static_cast<jsize>(out.size()));
    if (!out.empty()) {
        env->SetLongArrayRegion(jOut, 0, static_cast<jsize>(out.size()), out.data());
    }
    return jOut;
}

JNIEXPORT void JNICALL
Java_com_openstyle_mobile_asr_TranscribeNative_nativeFreeDiarizer(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jlong handle
) {
    auto* ctx = reinterpret_cast<DiarizeContext*>(handle);
    if (!ctx) return;
    if (ctx->session) {
        transcribe_diarize_session_free(ctx->session);
        ctx->session = nullptr;
    }
    if (ctx->model) {
        transcribe_model_free(ctx->model);
        ctx->model = nullptr;
    }
    delete ctx;
}

}  // extern "C"
