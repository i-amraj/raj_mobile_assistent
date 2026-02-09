package com.example.mobileassistant.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.example.mobileassistant.R
import com.example.mobileassistant.actions.ActionExecutor
import com.example.mobileassistant.llm.LLMEngine
import com.example.mobileassistant.tts.TTSManager
import com.example.mobileassistant.ui.ListeningActivity
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService
import org.json.JSONObject
import kotlinx.coroutines.*
import java.io.IOException

/**
 * ConversationService - Handles the full conversation flow with UI updates
 */
class ConversationService : Service(), RecognitionListener {

    private var model: Model? = null
    private var speechService: SpeechService? = null
    private lateinit var ttsManager: TTSManager
    private lateinit var llmEngine: LLMEngine
    private lateinit var actionExecutor: ActionExecutor
    
    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())
    private val handler = Handler(Looper.getMainLooper())
    
    private val CHANNEL_ID = "ConversationServiceChannel"
    private var recognizedText = ""
    private var isListening = false
    private var hasRecognizedSomething = false
    
    companion object {
        private const val TAG = "ConversationService"
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "ConversationService started")

        // Initialize components
        ttsManager = TTSManager(this)
        llmEngine = LLMEngine(this)
        actionExecutor = ActionExecutor(this)
        llmEngine.preloadModel()
        
        // Launch popup first
        launchListeningPopup()
        
        // Short delay then initialize
        handler.postDelayed({
            initializeComponents()
        }, 500)
    }

    private fun launchListeningPopup() {
        val intent = Intent(this, ListeningActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
    }

    private fun updatePopupState(state: String, text: String = "") {
        val intent = Intent(ListeningActivity.ACTION_UPDATE_STATE).apply {
            putExtra(ListeningActivity.EXTRA_STATE, state)
            putExtra(ListeningActivity.EXTRA_TEXT, text)
        }
        LocalBroadcastManager.getInstance(this).sendBroadcast(intent)
    }

    private fun closePopup() {
        updatePopupState(ListeningActivity.STATE_CLOSE)
    }

    private fun initializeComponents() {
        Log.d(TAG, "Initializing components...")
        
        // Initialize TTS
        ttsManager.initialize(
            onReady = {
                Log.d(TAG, "TTS ready")
                // Speak ready prompt
                ttsManager.speak("I'm listening") {
                    initializeSpeechRecognition()
                }
            },
            onError = { error ->
                Log.e(TAG, "TTS init error: $error")
                initializeSpeechRecognition()
            }
        )
    }

    private fun initializeSpeechRecognition() {
        Log.d(TAG, "Initializing speech recognition...")
        
        StorageService.unpack(this, "model-en-us", "model",
            { model: Model ->
                this.model = model
                Log.d(TAG, "Model loaded for conversation")
                startListening()
            },
            { exception: IOException ->
                Log.e(TAG, "Failed to load model", exception)
                showErrorAndClose("Sorry, I couldn't start listening.")
            }
        )
    }

    private fun startListening() {
        if (model == null) {
            Log.e(TAG, "Model not initialized")
            return
        }
        
        try {
            val recognizer = Recognizer(model, 16000.0f)
            speechService = SpeechService(recognizer, 16000.0f)
            speechService?.startListening(this)
            isListening = true
            recognizedText = ""
            hasRecognizedSomething = false
            
            updatePopupState(ListeningActivity.STATE_LISTENING)
            Log.d(TAG, "Started listening for command...")
            
            // Timeout after 8 seconds
            handler.postDelayed({
                if (isListening && !hasRecognizedSomething) {
                    Log.d(TAG, "Listening timeout - no speech detected")
                    stopListening()
                    showErrorAndClose("I didn't hear anything. Say 'Hello Bunty' to try again.")
                }
            }, 8000)
            
        } catch (e: IOException) {
            Log.e(TAG, "Error starting speech service", e)
            showErrorAndClose("Sorry, I couldn't start listening.")
        }
    }

    private fun stopListening() {
        isListening = false
        try {
            speechService?.stop()
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping", e)
        }
    }

    // RecognitionListener callbacks
    override fun onPartialResult(hypothesis: String?) {
        if (hypothesis.isNullOrEmpty() || !isListening) return
        
        try {
            val json = JSONObject(hypothesis)
            val partial = json.optString("partial", "").trim()
            if (partial.isNotEmpty()) {
                hasRecognizedSomething = true
                Log.d(TAG, "Partial: $partial")
                updatePopupState(ListeningActivity.STATE_LISTENING, partial)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing partial", e)
        }
    }

    override fun onResult(hypothesis: String?) {
        if (hypothesis.isNullOrEmpty() || !isListening) return
        
        try {
            val json = JSONObject(hypothesis)
            val text = json.optString("text", "").trim()
            if (text.isNotEmpty()) {
                hasRecognizedSomething = true
                recognizedText = text
                Log.d(TAG, "Result: $text")
                stopListening()
                processUserInput(text)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing result", e)
        }
    }

    override fun onFinalResult(hypothesis: String?) {
        if (hypothesis.isNullOrEmpty() || recognizedText.isNotEmpty()) return
        
        try {
            val json = JSONObject(hypothesis)
            val text = json.optString("text", "").trim()
            if (text.isNotEmpty()) {
                recognizedText = text
                Log.d(TAG, "Final: $text")
                stopListening()
                processUserInput(text)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing final", e)
        }
    }

    override fun onError(exception: Exception?) {
        Log.e(TAG, "Recognition error", exception)
        if (!hasRecognizedSomething) {
            showErrorAndClose("Sorry, there was an error.")
        }
    }

    override fun onTimeout() {
        Log.d(TAG, "Recognition timeout")
        if (!hasRecognizedSomething) {
            showErrorAndClose("I didn't hear anything.")
        }
    }

    private fun processUserInput(userInput: String) {
        Log.d(TAG, "Processing: $userInput")
        updatePopupState(ListeningActivity.STATE_PROCESSING, userInput)
        
        serviceScope.launch {
            try {
                delay(300)
                
                // Process with LLM
                val llmResponse = llmEngine.processCommand(userInput)
                Log.d(TAG, "LLM response: $llmResponse")
                
                // Execute action
                val result = withContext(Dispatchers.IO) {
                    actionExecutor.executeCommand(llmResponse)
                }
                Log.d(TAG, "Action result: ${result.message}")
                
                // Get response text
                val responseText = when {
                    result.isConversation && result.response.isNotEmpty() -> result.response
                    result.success -> "Done!"
                    else -> "Sorry, I couldn't do that."
                }
                
                // Show response
                updatePopupState(ListeningActivity.STATE_RESPONDING, responseText)
                
                // Speak response
                ttsManager.speak(responseText) {
                    // Close after speaking
                    handler.postDelayed({
                        closePopup()
                        handler.postDelayed({ stopSelf() }, 300)
                    }, 1000)
                }
                
            } catch (e: Exception) {
                Log.e(TAG, "Error processing", e)
                showErrorAndClose("Sorry, something went wrong.")
            }
        }
    }

    private fun showErrorAndClose(message: String) {
        Log.d(TAG, "Showing error: $message")
        updatePopupState(ListeningActivity.STATE_RESPONDING, message)
        
        ttsManager.speak(message) {
            handler.postDelayed({
                closePopup()
                handler.postDelayed({ stopSelf() }, 300)
            }, 500)
        }
    }

    private fun createNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Mobile Assistant")
            .setContentText(text)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Conversation Service",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        serviceScope.cancel()
        speechService?.stop()
        speechService?.shutdown()
        model?.close()
        ttsManager.shutdown()
        llmEngine.shutdown()
        Log.d(TAG, "ConversationService stopped")
    }
}
