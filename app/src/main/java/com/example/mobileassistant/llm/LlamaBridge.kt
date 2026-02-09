package com.example.mobileassistant.llm

object LlamaBridge {
    init {
        System.loadLibrary("llama_jni")
    }

    external fun nativeInit(modelPath: String, nCtx: Int, nThreads: Int, nBatch: Int): Boolean
    external fun nativeGenerate(prompt: String, maxTokens: Int, temperature: Float, topP: Float, topK: Int): String
    external fun nativeUnload()
}
