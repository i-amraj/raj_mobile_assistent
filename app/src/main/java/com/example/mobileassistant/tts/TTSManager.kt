package com.example.mobileassistant.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale

/**
 * TTSManager - Android Text-to-Speech (FREE - Built into Android)
 * 
 * Handles voice output for the assistant's responses.
 */
class TTSManager(private val context: Context) {

    private var tts: TextToSpeech? = null
    private var isInitialized = false
    
    companion object {
        private const val TAG = "TTSManager"
    }

    fun initialize(onReady: () -> Unit, onError: (String) -> Unit) {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = tts?.setLanguage(Locale.US)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Log.e(TAG, "Language not supported")
                    onError("TTS language not supported")
                } else {
                    isInitialized = true
                    tts?.setSpeechRate(1.0f)
                    tts?.setPitch(1.0f)
                    Log.d(TAG, "TTS initialized successfully")
                    onReady()
                }
            } else {
                Log.e(TAG, "TTS initialization failed")
                onError("TTS initialization failed")
            }
        }
    }

    fun speak(text: String, onComplete: () -> Unit = {}) {
        if (!isInitialized) {
            Log.e(TAG, "TTS not initialized")
            onComplete()
            return
        }

        val utteranceId = "tts_${System.currentTimeMillis()}"
        
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                Log.d(TAG, "Started speaking: $text")
            }

            override fun onDone(utteranceId: String?) {
                Log.d(TAG, "Finished speaking")
                onComplete()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                Log.e(TAG, "TTS error")
                onComplete()
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                Log.e(TAG, "TTS error code: $errorCode")
                onComplete()
            }
        })

        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun stop() {
        tts?.stop()
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
        isInitialized = false
    }

    fun isReady(): Boolean = isInitialized
}
