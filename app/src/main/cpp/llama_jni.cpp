#include <jni.h>
#include <android/log.h>

#include <string>
#include <vector>
#include <mutex>

#include "llama.h"

#define LOG_TAG "LlamaJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

struct LlamaState {
    llama_model * model = nullptr;
    llama_context * ctx = nullptr;
    const llama_vocab * vocab = nullptr;
    int n_ctx = 2048;
};

std::mutex g_mutex;
LlamaState g_state;

bool is_loaded() {
    return g_state.model != nullptr && g_state.ctx != nullptr && g_state.vocab != nullptr;
}

std::string jstring_to_string(JNIEnv * env, jstring jstr) {
    if (!jstr) return {};
    const char * chars = env->GetStringUTFChars(jstr, nullptr);
    std::string out(chars ? chars : "");
    if (chars) env->ReleaseStringUTFChars(jstr, chars);
    return out;
}

} // namespace

extern "C"
JNIEXPORT jboolean JNICALL
Java_com_example_mobileassistant_llm_LlamaBridge_nativeInit(
        JNIEnv * env,
        jclass,
        jstring jModelPath,
        jint nCtx,
        jint nThreads,
        jint nBatch) {

    std::lock_guard<std::mutex> lock(g_mutex);

    if (is_loaded()) {
        return JNI_TRUE;
    }

    const std::string model_path = jstring_to_string(env, jModelPath);
    if (model_path.empty()) {
        LOGE("Model path is empty");
        return JNI_FALSE;
    }

    llama_backend_init();
    ggml_backend_load_all();

    llama_model_params mparams = llama_model_default_params();
    mparams.n_gpu_layers = 0;

    llama_model * model = llama_model_load_from_file(model_path.c_str(), mparams);
    if (!model) {
        LOGE("Failed to load model: %s", model_path.c_str());
        return JNI_FALSE;
    }

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = nCtx > 0 ? (uint32_t) nCtx : 2048;
    cparams.n_batch = nBatch > 0 ? (uint32_t) nBatch : 256;
    cparams.n_threads = nThreads > 0 ? nThreads : 4;
    cparams.n_threads_batch = cparams.n_threads;
    cparams.no_perf = true;

    llama_context * ctx = llama_init_from_model(model, cparams);
    if (!ctx) {
        LOGE("Failed to create context");
        llama_model_free(model);
        return JNI_FALSE;
    }

    g_state.model = model;
    g_state.ctx = ctx;
    g_state.vocab = llama_model_get_vocab(model);
    g_state.n_ctx = (int) cparams.n_ctx;

    LOGI("Model loaded with ctx=%d threads=%d batch=%d", g_state.n_ctx, cparams.n_threads, cparams.n_batch);
    return JNI_TRUE;
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_example_mobileassistant_llm_LlamaBridge_nativeGenerate(
        JNIEnv * env,
        jclass,
        jstring jPrompt,
        jint maxTokens,
        jfloat temperature,
        jfloat topP,
        jint topK) {

    std::lock_guard<std::mutex> lock(g_mutex);

    if (!is_loaded()) {
        LOGE("Model not loaded");
        return env->NewStringUTF("");
    }

    const std::string prompt = jstring_to_string(env, jPrompt);
    if (prompt.empty()) {
        return env->NewStringUTF("");
    }

    llama_context * ctx = g_state.ctx;
    const llama_vocab * vocab = g_state.vocab;

    llama_memory_clear(llama_get_memory(ctx), true);

    const int n_prompt = -llama_tokenize(vocab, prompt.c_str(), (int) prompt.size(), nullptr, 0, true, true);
    if (n_prompt <= 0) {
        LOGE("Tokenize failed");
        return env->NewStringUTF("");
    }

    std::vector<llama_token> prompt_tokens(n_prompt);
    if (llama_tokenize(vocab, prompt.c_str(), (int) prompt.size(),
                       prompt_tokens.data(), (int) prompt_tokens.size(), true, true) < 0) {
        LOGE("Tokenize failed (second pass)");
        return env->NewStringUTF("");
    }

    int n_predict = maxTokens > 0 ? maxTokens : 128;
    int n_ctx = g_state.n_ctx;

    if ((int) prompt_tokens.size() + n_predict + 1 > n_ctx) {
        int trim = (int) prompt_tokens.size() + n_predict + 1 - n_ctx;
        if (trim > 0 && trim < (int) prompt_tokens.size()) {
            prompt_tokens.erase(prompt_tokens.begin(), prompt_tokens.begin() + trim);
        }
    }

    llama_batch batch = llama_batch_get_one(prompt_tokens.data(), (int) prompt_tokens.size());

    if (llama_model_has_encoder(g_state.model)) {
        if (llama_encode(ctx, batch)) {
            LOGE("Encode failed");
            return env->NewStringUTF("");
        }
        llama_token decoder_start_token_id = llama_model_decoder_start_token(g_state.model);
        if (decoder_start_token_id == LLAMA_TOKEN_NULL) {
            decoder_start_token_id = llama_vocab_bos(vocab);
        }
        batch = llama_batch_get_one(&decoder_start_token_id, 1);
    }

    if (llama_decode(ctx, batch)) {
        LOGE("Decode failed on prompt");
        return env->NewStringUTF("");
    }

    auto sparams = llama_sampler_chain_default_params();
    sparams.no_perf = true;
    llama_sampler * sampler = llama_sampler_chain_init(sparams);

    int k = topK > 0 ? topK : 40;
    float p = topP > 0.0f ? topP : 0.9f;
    float t = temperature > 0.0f ? temperature : 0.7f;

    llama_sampler_chain_add(sampler, llama_sampler_init_top_k(k));
    llama_sampler_chain_add(sampler, llama_sampler_init_top_p(p, 1));
    llama_sampler_chain_add(sampler, llama_sampler_init_temp(t));
    llama_sampler_chain_add(sampler, llama_sampler_init_dist(0));

    std::string output;
    output.reserve((size_t) n_predict * 4);

    llama_token new_token_id;
    for (int i = 0; i < n_predict; i++) {
        new_token_id = llama_sampler_sample(sampler, ctx, -1);
        if (llama_vocab_is_eog(vocab, new_token_id)) {
            break;
        }

        char buf[256];
        int n = llama_token_to_piece(vocab, new_token_id, buf, sizeof(buf), 0, true);
        if (n < 0) {
            LOGE("Token to piece failed");
            break;
        }

        output.append(buf, (size_t) n);

        llama_batch next = llama_batch_get_one(&new_token_id, 1);
        if (llama_decode(ctx, next)) {
            LOGE("Decode failed on token");
            break;
        }
    }

    llama_sampler_free(sampler);
    return env->NewStringUTF(output.c_str());
}

extern "C"
JNIEXPORT void JNICALL
Java_com_example_mobileassistant_llm_LlamaBridge_nativeUnload(
        JNIEnv *,
        jclass) {

    std::lock_guard<std::mutex> lock(g_mutex);

    if (g_state.ctx) {
        llama_free(g_state.ctx);
        g_state.ctx = nullptr;
    }
    if (g_state.model) {
        llama_model_free(g_state.model);
        g_state.model = nullptr;
    }
    g_state.vocab = nullptr;
    g_state.n_ctx = 2048;
}
