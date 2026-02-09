package com.example.mobileassistant.llm

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * LLMEngine - On-device LLM (llama.cpp via JNI) + rule-based fallback.
 */
class LLMEngine(private val context: Context) {

    companion object {
        private const val TAG = "LLMEngine"
        private const val DEFAULT_CTX = 2048
        private const val DEFAULT_MAX_TOKENS = 160
    }

    private val modelDownloader = ModelDownloader(context)
    private val loadMutex = Mutex()
    @Volatile private var modelLoaded = false
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    fun preloadModel() {
        // Preload in background to reduce first-response latency
        scope.launch {
            try {
                ensureModelLoaded()
            } catch (_: Exception) {
            }
        }
    }

    fun shutdown() {
        if (modelLoaded) {
            LlamaBridge.nativeUnload()
            modelLoaded = false
        }
    }

    /**
     * Process user input and return JSON command or conversation
     */
    suspend fun processCommand(userInput: String): String = withContext(Dispatchers.IO) {
        Log.d(TAG, "Processing: $userInput")

        val loaded = ensureModelLoaded()
        if (loaded) {
            val response = generateWithLocalModel(userInput)
            if (response.isNotEmpty() && response.contains("action")) {
                Log.d(TAG, "Local LLM response: $response")
                return@withContext response
            }
        }

        val fallback = generateRuleBased(userInput)
        Log.d(TAG, "Rule-based response: $fallback")
        fallback
    }

    private suspend fun ensureModelLoaded(): Boolean {
        return loadMutex.withLock {
            if (modelLoaded) return true

            val modelPath = prepareModel()
            if (modelPath.isNullOrEmpty()) return false

            val threads = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(2, 4)
            val ok = LlamaBridge.nativeInit(modelPath, DEFAULT_CTX, threads, 256)
            modelLoaded = ok
            Log.d(TAG, "LLM native init: $ok")
            ok
        }
    }

    private suspend fun prepareModel(): String? {
        val existing = modelDownloader.getModelPath()
        if (!existing.isNullOrEmpty()) return existing

        Log.d(TAG, "Model not found, downloading...")
        val done = CompletableDeferred<String?>()
        modelDownloader.downloadModel(callback = object : ModelDownloader.DownloadCallback {
            override fun onProgress(bytesDownloaded: Long, totalBytes: Long, percentage: Int) {
                Log.d(TAG, "Model download: $percentage%")
            }

            override fun onComplete(modelPath: String) {
                done.complete(modelPath)
            }

            override fun onError(error: String) {
                Log.e(TAG, "Model download error: $error")
                done.complete(null)
            }
        })
        return done.await()
    }

    private fun generateWithLocalModel(userInput: String): String {
        val prompt = buildPrompt(userInput)
        val raw = LlamaBridge.nativeGenerate(prompt, DEFAULT_MAX_TOKENS, 0.7f, 0.9f, 40)
        return extractJson(raw)
    }

    private fun buildPrompt(userInput: String): String {
        return """You are Bunty, a helpful voice assistant. Your job is to understand user commands and return a JSON response.

IMPORTANT RULES:
1. Always respond with ONLY valid JSON, no extra text
2. For commands, return: {"action": "ACTION_NAME", "param": "value", "response": "spoken response"}
3. For conversation, return: {"action": "conversation", "response": "your spoken reply"}

AVAILABLE ACTIONS:
- {"action": "flashlight", "state": "on/off", "response": "Turning flashlight on/off"}
- {"action": "volume", "level": 0-100, "type": "media", "response": "Setting volume to X"}
- {"action": "open_app", "app": "whatsapp/youtube/chrome/camera/settings", "response": "Opening app"}
- {"action": "wifi", "state": "on/off", "response": "Turning WiFi on/off"}
- {"action": "bluetooth", "state": "on/off", "response": "Turning Bluetooth on/off"}
- {"action": "time", "response": "The current time is..."}
- {"action": "date", "response": "Today is ..."}
- {"action": "conversation", "response": "your response to user"}

EXAMPLES:
User: "turn on the flashlight" → {"action": "flashlight", "state": "on", "response": "Turning on the flashlight"}
User: "torch off" → {"action": "flashlight", "state": "off", "response": "Turning off the flashlight"}
User: "open whatsapp" → {"action": "open_app", "app": "whatsapp", "response": "Opening WhatsApp"}
User: "volume 50" → {"action": "volume", "level": 50, "type": "media", "response": "Setting volume to 50 percent"}
User: "what's the time" → {"action": "time", "response": "The current time is..."}
User: "hello" → {"action": "conversation", "response": "Hello! How can I help you today?"}
User: "who are you" → {"action": "conversation", "response": "I'm Bunty, your voice assistant!"}

Note: The user speaks, so their input might have transcription errors. Use context to understand their intent.

User said: "$userInput"

Return only the JSON response:"""
    }

    private fun extractJson(text: String): String {
        val jsonStart = text.indexOf("{")
        val jsonEnd = text.lastIndexOf("}") + 1
        return if (jsonStart >= 0 && jsonEnd > jsonStart) {
            val jsonStr = text.substring(jsonStart, jsonEnd)
            try {
                JSONObject(jsonStr)
                jsonStr
            } catch (_: Exception) {
                ""
            }
        } else {
            ""
        }
    }

    /**
     * Simple rule-based command parsing (fallback)
     */
    private fun generateRuleBased(userInput: String): String {
        val input = userInput.lowercase().trim()

        // Flashlight commands
        if (input.contains("flashlight") || input.contains("torch") ||
            input.contains("flash light") || input.contains("flash")) {
            val state = when {
                input.contains("off") || input.contains("disable") || input.contains("close") -> "off"
                else -> "on"
            }
            return """{"action": "flashlight", "state": "$state", "response": "Turning ${if (state == "on") "on" else "off"} the flashlight"}"""
        }

        // Volume commands
        if (input.contains("volume")) {
            val level = when {
                input.contains("max") || input.contains("full") || input.contains("100") -> 100
                input.contains("half") || input.contains("50") -> 50
                input.contains("low") || input.contains("25") -> 25
                input.contains("mute") || input.contains("silent") || input.contains("0") -> 0
                else -> {
                    val regex = Regex("(\\d+)")
                    val match = regex.find(input)
                    match?.value?.toIntOrNull() ?: 50
                }
            }
            return """{"action": "volume", "level": $level, "type": "media", "response": "Setting volume to $level percent"}"""
        }

        // Open app commands
        if (input.contains("open") || input.contains("launch") || input.contains("start")) {
            val appName = when {
                input.contains("whatsapp") -> "whatsapp"
                input.contains("youtube") -> "youtube"
                input.contains("chrome") || input.contains("browser") -> "chrome"
                input.contains("camera") -> "camera"
                input.contains("settings") -> "settings"
                input.contains("phone") || input.contains("call") -> "phone"
                input.contains("message") || input.contains("sms") -> "messages"
                input.contains("map") -> "maps"
                input.contains("gmail") || input.contains("email") -> "gmail"
                input.contains("instagram") -> "instagram"
                input.contains("facebook") -> "facebook"
                input.contains("spotify") -> "spotify"
                else -> {
                    val parts = input.split("open", "launch", "start")
                    if (parts.size > 1) parts[1].trim() else "unknown"
                }
            }
            return """{"action": "open_app", "app": "$appName", "response": "Opening $appName"}"""
        }

        // WiFi commands
        if (input.contains("wifi") || input.contains("wi-fi")) {
            val state = if (input.contains("off") || input.contains("disable")) "off" else "on"
            return """{"action": "wifi", "state": "$state", "response": "Turning WiFi $state"}"""
        }

        // Bluetooth commands
        if (input.contains("bluetooth")) {
            val state = if (input.contains("off") || input.contains("disable")) "off" else "on"
            return """{"action": "bluetooth", "state": "$state", "response": "Turning Bluetooth $state"}"""
        }

        // Time query
        if (input.contains("time") || input.contains("what time")) {
            val currentTime = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
                .format(java.util.Date())
            return """{"action": "time", "response": "The current time is $currentTime"}"""
        }

        // Date query
        if (input.contains("date") || input.contains("what day") || input.contains("today")) {
            val currentDate = java.text.SimpleDateFormat("EEEE, MMMM d, yyyy", java.util.Locale.getDefault())
                .format(java.util.Date())
            return """{"action": "date", "response": "Today is $currentDate"}"""
        }

        // Greeting
        if (input.contains("hello") || input.contains("hi") || input.contains("hey")) {
            return """{"action": "conversation", "response": "Hello! I'm Bunty, your voice assistant. How can I help you?"}"""
        }

        // Thank you
        if (input.contains("thank") || input.contains("thanks")) {
            return """{"action": "conversation", "response": "You're welcome! Is there anything else I can help with?"}"""
        }

        // Who are you
        if (input.contains("who are you") || input.contains("your name")) {
            return """{"action": "conversation", "response": "I'm Bunty, your offline voice assistant!"}"""
        }

        // Default - try to be helpful
        return """{"action": "conversation", "response": "I heard you say: $userInput. Try saying 'turn on flashlight' or 'open whatsapp'"}"""
    }
}
