package com.example.mobileassistant.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.mobileassistant.R
import com.example.mobileassistant.llm.ModelDownloader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService
import org.json.JSONObject
import java.io.IOException

/**
 * WakeWordService - Uses Vosk (FREE - Apache 2.0) for continuous keyword detection.
 * 
 * This service listens for the wake word "hello bunty" using Vosk's 
 * continuous speech recognition. When the keyword is detected, it triggers
 * the ConversationService for full command processing.
 */
class WakeWordService : Service(), RecognitionListener {

    private var model: Model? = null
    private var speechService: SpeechService? = null
    private val CHANNEL_ID = "WakeWordServiceChannel"
    private val handler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    
    // Wake words to detect (variations + similar sounding words)
    private val WAKE_WORDS = listOf(
        "bunty",
        "banti",
        "bun tea",
        "ban tea",
        "one tea",
        "banty",
        "bunny",
        "oh bunty",
        "hey bunty",
        "hello bunty",
        "mandy",
        "monty",
        "buntea"
    )

    private fun containsWakeWord(text: String): Boolean {
        val lowerText = text.lowercase()
        return WAKE_WORDS.any { lowerText.contains(it) }
    }
    
    private var isProcessingCommand = false
    private var isModelLoaded = false
    
    companion object {
        private const val TAG = "WakeWordService"
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "WakeWordService onCreate")
        
        createNotificationChannel()
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Mobile Assistant")
            .setContentText("Loading speech model...")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()

        startForeground(1, notification)
        
        // Initialize Vosk model
        initVoskModel()
        // Prefetch LLM model in background to reduce first-response latency
        prefetchLlmModelIfNeeded()

    }

    private fun initVoskModel() {
        Log.d(TAG, "Initializing Vosk model...")
        updateNotification("Loading speech model...")
        
        StorageService.unpack(this, "model-en-us", "model",
            { model: Model ->
                this.model = model
                this.isModelLoaded = true
                Log.d(TAG, "Vosk model loaded successfully!")
                updateNotification("Say 'Hello Bunty' to activate")
                startListening()
            },
            { exception: IOException ->
                Log.e(TAG, "Failed to unpack model: ${exception.message}", exception)
                updateNotification("Error loading model - restart app")
            }
        )
    }

    private fun startListening() {
        if (model == null || !isModelLoaded) {
            Log.e(TAG, "Model not initialized yet")
            return
        }
        
        if (isProcessingCommand) {
            Log.d(TAG, "Skip listening - processing command")
            return
        }
        
        try {
            // Stop any existing service
            speechService?.stop()
            speechService?.shutdown()
            
            val recognizer = Recognizer(model, 16000.0f)
            speechService = SpeechService(recognizer, 16000.0f)
            speechService?.startListening(this)
            
            Log.d(TAG, "✓ Started listening for wake word")
            updateNotification("🎤 Say 'Hello Bunty' to activate")
            
        } catch (e: IOException) {
            Log.e(TAG, "Error starting speech service", e)
            updateNotification("Error - tap to restart")
        }
    }

    private fun stopListening() {
        try {
            speechService?.stop()
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping speech service", e)
        }
    }

    // RecognitionListener callbacks
    override fun onPartialResult(hypothesis: String?) {
        if (hypothesis.isNullOrEmpty() || isProcessingCommand) return
        
        try {
            val json = JSONObject(hypothesis)
            val partial = json.optString("partial", "").lowercase().trim()
            
            if (partial.isNotEmpty()) {
                Log.d(TAG, "Partial: $partial")
                
                if (containsWakeWord(partial)) {
                    Log.d(TAG, "⚡ Wake word detected in partial: $partial")
                    onWakeWordDetected()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing partial result", e)
        }
    }

    override fun onResult(hypothesis: String?) {
        if (hypothesis.isNullOrEmpty() || isProcessingCommand) return
        
        try {
            val json = JSONObject(hypothesis)
            val text = json.optString("text", "").lowercase().trim()
            
            if (text.isNotEmpty()) {
                Log.d(TAG, "Result: $text")
                
                if (containsWakeWord(text)) {
                    Log.d(TAG, "⚡ Wake word detected in result: $text")
                    onWakeWordDetected()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing result", e)
        }
    }

    override fun onFinalResult(hypothesis: String?) {
        if (hypothesis.isNullOrEmpty()) return
        Log.d(TAG, "Final: $hypothesis")
    }

    override fun onError(exception: Exception?) {
        Log.e(TAG, "Recognition error", exception)
        // Restart listening after a brief delay
        if (!isProcessingCommand && isModelLoaded) {
            handler.postDelayed({ startListening() }, 1000)
        }
    }

    override fun onTimeout() {
        Log.d(TAG, "Timeout - restarting listening")
        if (!isProcessingCommand && isModelLoaded) {
            startListening()
        }
    }



    private fun onWakeWordDetected() {
        if (isProcessingCommand) return
        
        isProcessingCommand = true
        Log.d(TAG, "🎉 Wake word detected! Starting conversation...")
        
        // Stop listening for wake word
        stopListening()
        
        // Play activation beep
        playBeep()
        
        // Update notification
        updateNotification("⚡ Processing command...")
        
        // Start ConversationService
        val intent = Intent(this, ConversationService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        
        // Resume listening after delay
        handler.postDelayed({
            isProcessingCommand = false
            startListening()
        }, 20000) // 20 seconds for full conversation
    }

    private fun playBeep() {
        try {
            val toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100)
            toneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP, 200)
            handler.postDelayed({
                toneGenerator.release()
            }, 300)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play beep", e)
        }
    }

    private fun updateNotification(text: String) {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Mobile Assistant")
            .setContentText(text)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
        
        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(1, notification)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "onStartCommand called")
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        speechService?.stop()
        speechService?.shutdown()
        model?.close()
        serviceScope.cancel()
        Log.d(TAG, "WakeWordService destroyed")
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                "Wake Word Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Listens for wake word activation"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(serviceChannel)
        }
    }

    private fun prefetchLlmModelIfNeeded() {
        serviceScope.launch {
            try {
                val downloader = ModelDownloader(this@WakeWordService)
                if (!downloader.isModelDownloaded()) {
                    Log.d(TAG, "LLM model not found, starting download")
                    downloader.downloadModel(callback = object : ModelDownloader.DownloadCallback {
                        override fun onProgress(bytesDownloaded: Long, totalBytes: Long, percentage: Int) {
                            Log.d(TAG, "LLM model download: $percentage%")
                        }

                        override fun onComplete(modelPath: String) {
                            Log.d(TAG, "LLM model downloaded: $modelPath")
                        }

                        override fun onError(error: String) {
                            Log.e(TAG, "LLM model download failed: $error")
                        }
                    })
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to prefetch LLM model", e)
            }
        }
    }

}
