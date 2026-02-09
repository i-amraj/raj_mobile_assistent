# Mobile Voice AI Agent - Phase 1 (Conversational AI Assistant)

## Executive Summary

This document outlines the development plan for an Android-based **100% FREE and OPEN-SOURCE** offline voice AI agent. The system will wake on voice command, process natural language queries, and respond using an on-device language model. This Phase 1 focuses exclusively on conversational capabilities, with device automation planned for Phase 2.

**🆓 All components are free and open-source - no paid subscriptions or API keys required!**

---

## Project Objectives

### Primary Goals:

- Implement wake word detection for hands-free activation
- Convert speech to text with high accuracy
- Process queries using lightweight on-device LLM
- Generate natural, contextually appropriate responses
- Convert responses to speech with natural voice
- Ensure complete offline functionality
- Maintain battery efficiency for production use
- **Use only free and open-source technologies**

---

## Technology Stack (100% Free & Open-Source)

### Wake Word Detection

**Primary:** Snowboy (100% free, open-source, no licensing restrictions)

**Alternative:** Pocketsphinx (CMU Sphinx, BSD license)

**✨ Change from Original Plan:** Replaced paid Porcupine with free Snowboy. Snowboy is battle-tested, lightweight, and allows custom wake word training via their free web interface.

**Why Snowboy:**
- ✅ Completely free forever
- ✅ No API keys or accounts needed for usage
- ✅ Train custom wake words online (still works!)
- ✅ Very low battery consumption (~1-2% per hour)
- ✅ Small model size (~1MB)
- ✅ Works 100% offline after setup

### Speech Recognition

**Primary:** Vosk offline speech recognition (Apache 2.0 license, completely free)

**Alternative:** Pocketsphinx (for even lighter footprint)

**✨ Change from Original Plan:** Removed online-only Android SpeechRecognizer as primary option since it contradicts the "completely offline" goal.

**Why Vosk:**
- ✅ 100% offline operation
- ✅ Supports 20+ languages
- ✅ Lightweight models (40MB - 1.8GB options)
- ✅ No internet required
- ✅ No API keys
- ✅ Active development and community support

### Language Model Engine

**Runtime:** llama.cpp (MIT license, 100% free and open-source)

**Recommended Models (All Free):**

- **Llama 3.2 3B Instruct** (Meta, for command execution - RECOMMENDED)
- **Llama 3.2 1B Instruct** (Meta, for low-end devices)
- **Phi-3.5 Mini** (Microsoft, 3.8B parameters, MIT license)
- **Gemma 2B** (Google, Apache 2.0 license)
- **Qwen2.5 3B** (Alibaba, Apache 2.0 license)
- **TinyLlama 1.1B** (fallback for very old devices)

**✨ Improvement:** All models are free, open-source, and can be downloaded from Hugging Face at no cost.

**Best Model for Device Control:** Llama 3.2 3B Instruct (~2GB quantized)
- Excellent instruction following
- Superior command understanding
- Fast inference (2-4 tokens/sec on mid-range phones)

### Text-to-Speech

**Primary:** Android TextToSpeech API (built-in, free)

**Enhanced Option:** Piper TTS (MIT license, offline, more natural voices)

**Alternative:** eSpeak-NG (open-source, very lightweight)

**✨ All TTS options are completely free!**

---

## System Architecture

### Processing Pipeline:

1. **Wake Word Detection** (Snowboy) → Continuous monitoring in background service
2. **Speech-to-Text** (Vosk) → Convert audio to text (with timeout handling)
3. **Intent Classification** → Determine if command or conversation (optional but recommended)
4. **LLM Processing** (llama.cpp + Llama 3.2 3B) → Generate contextual response or parse command
5. **Response Optimization** → Limit token length, ensure coherence
6. **Text-to-Speech** (Android TTS or Piper) → Convert to natural voice
7. **Audio Playback** → Deliver response to user

---

## Enhanced Project Structure

```
voice-agent-app/
├── app/
│   ├── services/
│   │   ├── WakeWordService.kt          (Snowboy integration)
│   │   ├── ConversationService.kt
│   │   └── AudioManager.kt
│   │
│   ├── llm/
│   │   ├── LLMEngine.kt                (llama.cpp JNI wrapper)
│   │   ├── ModelManager.kt             (Download & load models)
│   │   ├── PromptTemplates.kt
│   │   └── CommandParser.kt            (Parse JSON from LLM)
│   │
│   ├── speech/
│   │   ├── SpeechRecognitionManager.kt (Vosk wrapper)
│   │   └── VoiceActivityDetector.kt
│   │
│   ├── tts/
│   │   ├── TTSManager.kt               (Android TTS)
│   │   ├── PiperTTS.kt                 (Optional: Piper integration)
│   │   └── VoiceCache.kt               (optional optimization)
│   │
│   ├── actions/
│   │   ├── ActionExecutor.kt           (Execute device commands)
│   │   ├── FlashlightController.kt
│   │   ├── VolumeController.kt
│   │   └── AppLauncher.kt
│   │
│   ├── utils/
│   │   ├── PermissionHandler.kt
│   │   ├── BatteryOptimizer.kt
│   │   └── ErrorHandler.kt
│   │
│   ├── ui/
│   │   ├── MainActivity.kt
│   │   ├── SettingsActivity.kt
│   │   └── StatusIndicator.kt
│   │
│   └── data/
│       ├── ConversationHistory.kt
│       └── PreferencesManager.kt
│
├── assets/
│   ├── models/          (LLM model files - downloaded on first run)
│   ├── vosk/            (Vosk speech models)
│   ├── snowboy/         (Wake word models)
│   └── piper/           (Optional: Piper TTS voices)
│
└── README.md
```

---

## Detailed Implementation Plan

### Phase 0: Project Setup (Days 1-2) [x]

#### Android Studio Configuration:

- Create new project with Kotlin DSL
- Set minSdk = 26, targetSdk = 34
- Enable ViewBinding and Kotlin Coroutines
- Configure ProGuard for release optimization

#### Required Permissions:

- RECORD_AUDIO (runtime permission)
- FOREGROUND_SERVICE
- FOREGROUND_SERVICE_MICROPHONE (Android 14+)
- WAKE_LOCK (for background operation)
- REQUEST_IGNORE_BATTERY_OPTIMIZATIONS (user must approve)
- INTERNET (only for initial model download, can be removed after)

#### Dependencies (All Free & Open-Source):

```gradle
dependencies {
    // Kotlin
    implementation "org.jetbrains.kotlin:kotlin-stdlib:1.9.0"
    
    // Coroutines
    implementation "org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3"
    
    // Lifecycle
    implementation "androidx.lifecycle:lifecycle-runtime-ktx:2.6.2"
    implementation "androidx.lifecycle:lifecycle-service:2.6.2"
    
    // Room Database
    implementation "androidx.room:room-runtime:2.6.0"
    kapt "androidx.room:room-compiler:2.6.0"
    implementation "androidx.room:room-ktx:2.6.0"
    
    // WorkManager
    implementation "androidx.work:work-runtime-ktx:2.9.0"
    
    // Snowboy Wake Word (add .aar from GitHub)
    implementation files('libs/snowboy.aar')
    
    // Vosk Speech Recognition
    implementation "com.alphacephei:vosk-android:0.3.47"
    
    // JSON parsing
    implementation "org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.0"
}
```

**✨ Improvement:** All dependencies are free and open-source!

---

### Phase 1: Wake Word Detection with Snowboy (Days 3-4) [/]

#### Implementation Steps:

1. **Download Snowboy library:**
   - Clone: https://github.com/Kitt-AI/snowboy
   - Copy `snowboy/swig/Android/snowboy.aar` to `app/libs/`

2. **Train custom wake word "Hello Bunty":**
   - Go to: https://snowboy.kitt.ai/
   - Click "Create Hotword"
   - Record "Hello Bunty" 3 times in quiet environment
   - Download `hello_bunty.pmdl` file
   - Place in `app/src/main/assets/snowboy/`

3. **Download common.res file:**
   - Get from: https://github.com/Kitt-AI/snowboy/tree/master/resources
   - Place in `app/src/main/assets/snowboy/`

4. **Create WakeWordService:**

```kotlin
class WakeWordService : Service() {
    private var snowboyDetector: SnowboyDetect? = null
    private var audioRecord: AudioRecord? = null
    private var isListening = false
    
    override fun onCreate() {
        super.onCreate()
        initSnowboy()
        startForegroundService()
        startListening()
    }
    
    private fun initSnowboy() {
        // Copy assets to internal storage
        val resourceFile = copyAsset("snowboy/common.res")
        val modelFile = copyAsset("snowboy/hello_bunty.pmdl")
        
        // Initialize detector
        snowboyDetector = SnowboyDetect(resourceFile, modelFile)
        snowboyDetector?.setSensitivity("0.5")  // Adjust 0.0-1.0
        snowboyDetector?.setAudioGain(1.0)
    }
    
    private fun startListening() {
        isListening = true
        val bufferSize = AudioRecord.getMinBufferSize(
            16000, 
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        
        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            16000,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize
        )
        
        audioRecord?.startRecording()
        
        // Process in background thread
        Thread {
            val buffer = ShortArray(bufferSize)
            while (isListening) {
                val read = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                if (read > 0) {
                    val result = snowboyDetector?.runDetection(buffer, read)
                    if (result == 1) {
                        // Wake word detected!
                        onWakeWordDetected()
                    }
                }
            }
        }.start()
    }
    
    private fun onWakeWordDetected() {
        // Play beep sound
        playBeep()
        
        // Pause wake word detection
        isListening = false
        
        // Start speech recognition
        val intent = Intent(this, ConversationService::class.java)
        startService(intent)
    }
    
    private fun copyAsset(filename: String): String {
        val outFile = File(filesDir, filename)
        outFile.parentFile?.mkdirs()
        if (!outFile.exists()) {
            assets.open(filename).use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        }
        return outFile.absolutePath
    }
}
```

#### Testing Criteria:

- Wake word detected consistently within 3 meters
- False positive rate < 5% in normal environment
- Service runs stable for 8+ hours without crashes
- Battery consumption < 2% per hour

#### ⚠️ Known Issues:

- Android Doze mode may delay detection. Use PowerManager WakeLock appropriately.
- Some manufacturers (Xiaomi, Huawei) aggressively kill background services. Provide user guidance for disabling battery optimization.

---

### Phase 2: Speech Recognition with Vosk (Days 5-6)

#### Vosk Integration:

1. **Add dependency:**
```gradle
implementation 'com.alphacephei:vosk-android:0.3.47'
```

2. **Download model:**
   - Lightweight: vosk-model-small-en-us-0.15 (~40MB)
   - Better quality: vosk-model-en-us-0.22 (~1.8GB)
   - Download from: https://alphacephei.com/vosk/models

3. **Unzip to assets:**
   - Place in `app/src/main/assets/vosk/model/`
   - Or download to internal storage on first run

4. **Implementation:**

```kotlin
class SpeechRecognitionManager(private val context: Context) {
    private var recognizer: Recognizer? = null
    private var audioRecord: AudioRecord? = null
    
    fun initialize() {
        // Copy model to cache if in assets
        val modelPath = File(context.filesDir, "vosk-model-small-en-us")
        if (!modelPath.exists()) {
            modelPath.mkdirs()
            // Extract from assets...
        }
        
        // Initialize model
        val model = Model(modelPath.absolutePath)
        recognizer = Recognizer(model, 16000.0f)
    }
    
    fun startListening(onResult: (String) -> Unit, onError: () -> Unit) {
        val bufferSize = AudioRecord.getMinBufferSize(
            16000,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        
        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            16000,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize
        )
        
        audioRecord?.startRecording()
        
        Thread {
            val buffer = ShortArray(bufferSize)
            var silenceCount = 0
            
            while (true) {
                val read = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                if (read > 0) {
                    if (recognizer?.acceptWaveForm(buffer, read) == true) {
                        val result = recognizer?.result
                        result?.let {
                            val json = JSONObject(it)
                            val text = json.optString("text", "")
                            if (text.isNotEmpty()) {
                                onResult(text)
                                break
                            }
                        }
                    }
                    
                    // Silence detection
                    if (isBufferSilent(buffer)) {
                        silenceCount++
                        if (silenceCount > 50) { // ~3 seconds
                            val finalResult = recognizer?.finalResult()
                            finalResult?.let {
                                val json = JSONObject(it)
                                val text = json.optString("text", "")
                                if (text.isNotEmpty()) {
                                    onResult(text)
                                } else {
                                    onError()
                                }
                            }
                            break
                        }
                    } else {
                        silenceCount = 0
                    }
                }
            }
            
            audioRecord?.stop()
            audioRecord?.release()
        }.start()
    }
    
    private fun isBufferSilent(buffer: ShortArray): Boolean {
        val threshold = 500
        return buffer.all { kotlin.math.abs(it.toInt()) < threshold }
    }
}
```

#### Error Handling:

- No speech detected → Play error tone, re-enable wake word
- Unintelligible speech → Ask user to repeat
- Service crash → Auto-restart with exponential backoff
- Timeout after 10 seconds of no speech

**✨ Improvement:** Vosk is 100% free and works completely offline!

---

### Phase 3: LLM Integration with llama.cpp (Days 7-11)

#### Model Selection (All Free):

**For Command Execution (Recommended):**
- **Llama 3.2 3B Instruct Q4_K_M** (~2GB)
  - Download: https://huggingface.co/bartowski/Llama-3.2-3B-Instruct-GGUF
  - Best for device control and instruction following

**For Low-End Devices:**
- **Llama 3.2 1B Instruct Q4_0** (~700MB)
  - Download: https://huggingface.co/bartowski/Llama-3.2-1B-Instruct-GGUF

#### llama.cpp Integration:

1. **Get llama.cpp Android build:**
```bash
git clone https://github.com/ggerganov/llama.cpp
cd llama.cpp
# Follow Android build instructions in README
```

Or use prebuilt library from:
- https://github.com/ggerganov/llama.cpp/releases

2. **Create JNI wrapper (LLMEngine.kt):**

```kotlin
class LLMEngine(private val context: Context) {
    private var modelPath: String? = null
    private var nativeHandle: Long = 0
    
    external fun initModel(modelPath: String, nThreads: Int): Long
    external fun generateText(handle: Long, prompt: String, maxTokens: Int): String
    external fun freeModel(handle: Long)
    
    companion object {
        init {
            System.loadLibrary("llama-android")
        }
    }
    
    fun initialize(modelFileName: String) {
        modelPath = File(context.filesDir, modelFileName).absolutePath
        val nThreads = Runtime.getRuntime().availableProcessors()
        nativeHandle = initModel(modelPath!!, nThreads)
    }
    
    fun generate(prompt: String, maxTokens: Int = 120): String {
        return generateText(nativeHandle, prompt, maxTokens)
    }
    
    fun cleanup() {
        if (nativeHandle != 0L) {
            freeModel(nativeHandle)
            nativeHandle = 0
        }
    }
}
```

3. **Download model on first launch:**

```kotlin
class ModelManager(private val context: Context) {
    
    suspend fun downloadModelIfNeeded() = withContext(Dispatchers.IO) {
        val modelFile = File(context.filesDir, "llama-3.2-3b-instruct-q4.gguf")
        
        if (!modelFile.exists()) {
            val url = "https://huggingface.co/bartowski/Llama-3.2-3B-Instruct-GGUF/resolve/main/Llama-3.2-3B-Instruct-Q4_K_M.gguf"
            
            // Use Android DownloadManager
            val request = DownloadManager.Request(Uri.parse(url))
                .setTitle("Downloading AI Model")
                .setDescription("Llama 3.2 3B")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationUri(Uri.fromFile(modelFile))
            
            val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            downloadManager.enqueue(request)
        }
    }
}
```

#### Prompt Engineering for Commands:

```kotlin
object PromptTemplates {
    
    fun createCommandPrompt(userInput: String): String {
        return """
You are a command interpreter for an Android device.
Output ONLY valid JSON, no explanations.

Available actions:
- flashlight: {"action": "flashlight", "state": "on/off"}
- volume: {"action": "volume", "level": 0-100, "type": "ring/media/alarm"}
- open_app: {"action": "open_app", "app": "app_name"}
- wifi: {"action": "wifi", "state": "on/off"}
- bluetooth: {"action": "bluetooth", "state": "on/off"}
- conversation: {"action": "conversation", "response": "your response"}

User command: $userInput

JSON output:
""".trimIndent()
    }
}
```

#### Inference Optimization:

- Set max_tokens = 80-120 (prevents rambling)
- Use temperature = 0.3 for commands (more deterministic)
- Enable CPU acceleration (NEON on ARM)
- Target 2-4 tokens/second on mid-range devices
- Keep model loaded in memory for instant responses

#### Memory Management:

- Monitor heap usage, unload model if memory critical
- Use Android Profiler to detect memory leaks
- Use memory-mapped files for efficient loading

**🔧 Note:** Model is downloaded post-install, not bundled in APK (avoids 150MB limit).

---

### Phase 4: Text-to-Speech (Day 12)

#### Android TTS Implementation:

```kotlin
class TTSManager(private val context: Context) {
    private var tts: TextToSpeech? = null
    
    fun initialize(onReady: () -> Unit) {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                tts?.setSpeechRate(1.0f)
                tts?.setPitch(1.0f)
                onReady()
            }
        }
    }
    
    fun speak(text: String, onComplete: () -> Unit = {}) {
        val utteranceId = "tts_${System.currentTimeMillis()}"
        
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                // Started speaking
            }
            
            override fun onDone(utteranceId: String?) {
                onComplete()
            }
            
            override fun onError(utteranceId: String?) {
                onComplete()
            }
        })
        
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }
    
    fun stop() {
        tts?.stop()
    }
    
    fun shutdown() {
        tts?.shutdown()
    }
}
```

#### Enhanced TTS with Piper (Optional):

**Download Piper:**
- https://github.com/rhasspy/piper
- Download voice models from: https://github.com/rhasspy/piper/releases

**Integration:**
```kotlin
// Use Piper binary with ProcessBuilder
// Fallback to Android TTS if Piper unavailable
```

#### User Experience:

- Play subtle chime before speaking (use Android MediaPlayer)
- Show visual indicator (pulsing animation) while speaking
- Allow user to interrupt and ask new question

**✨ All TTS options are completely free!**

---

### Phase 5: Command Execution (Day 13)

#### Action Executor:

```kotlin
class ActionExecutor(private val context: Context) {
    
    fun executeCommand(jsonResponse: String) {
        try {
            val json = JSONObject(jsonResponse)
            val action = json.getString("action")
            
            when (action) {
                "flashlight" -> {
                    val state = json.getString("state")
                    toggleFlashlight(state == "on")
                }
                "volume" -> {
                    val level = json.getInt("level")
                    val type = json.getString("type")
                    setVolume(type, level)
                }
                "open_app" -> {
                    val appName = json.getString("app")
                    openApp(appName)
                }
                "wifi" -> {
                    val state = json.getString("state")
                    // Note: Direct WiFi control removed in Android 10+
                    openWifiSettings()
                }
                "conversation" -> {
                    val response = json.getString("response")
                    speakResponse(response)
                }
            }
        } catch (e: Exception) {
            Log.e("ActionExecutor", "Failed to parse command", e)
        }
    }
    
    private fun toggleFlashlight(on: Boolean) {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val cameraId = cameraManager.cameraIdList[0]
        cameraManager.setTorchMode(cameraId, on)
    }
    
    private fun setVolume(type: String, level: Int) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val streamType = when (type) {
            "ring" -> AudioManager.STREAM_RING
            "media" -> AudioManager.STREAM_MUSIC
            "alarm" -> AudioManager.STREAM_ALARM
            else -> AudioManager.STREAM_MUSIC
        }
        
        val maxVolume = audioManager.getStreamMaxVolume(streamType)
        val targetVolume = (maxVolume * level / 100)
        audioManager.setStreamVolume(streamType, targetVolume, 0)
    }
    
    private fun openApp(appName: String) {
        val packageName = mapAppNameToPackage(appName)
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        intent?.let {
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(it)
        }
    }
    
    private fun mapAppNameToPackage(appName: String): String {
        return when (appName.lowercase()) {
            "whatsapp" -> "com.whatsapp"
            "chrome" -> "com.android.chrome"
            "youtube" -> "com.google.android.youtube"
            "camera" -> "com.android.camera"
            else -> appName
        }
    }
}
```

---

### Phase 6: Integration & Testing (Days 14-15)

#### End-to-End Testing:

1. Test complete pipeline: Wake → Listen → Process → Execute/Respond
2. Measure latency at each stage (target: < 6s total)
3. Test with various accents and noise levels
4. Verify offline functionality (enable airplane mode)
5. Test battery drain (should be < 5%/hour in standby)

#### Error Scenarios:

- Ambient noise interference
- Multiple people speaking simultaneously
- Low memory situations
- App killed by system, auto-restart
- Model corruption detection and re-download

#### Performance Benchmarks:

- Wake word latency: < 500ms
- Speech recognition: < 2s after user stops speaking
- LLM inference: < 3s for 80-token response
- TTS: < 1s to start speaking
- **Total: < 6s from wake word to response**

**✨ Improvement:** Added command execution phase and specific testing for device control.

---

## Revised Development Timeline

| Phase | Duration | Deliverables |
|-------|----------|--------------|
| Project Setup | Days 1-2 | Android project, all free dependencies configured |
| Wake Word Detection (Snowboy) | Days 3-4 | Foreground service, wake word reliably triggers listening |
| Speech Recognition (Vosk) | Days 5-6 | Offline STT, silence detection, error handling |
| LLM Integration (llama.cpp + Llama 3.2) | Days 7-11 | Model loading, command parsing, conversation |
| Text-to-Speech (Android TTS) | Day 12 | Voice responses with UX feedback |
| Command Execution | Day 13 | Device control actions working |
| Integration & Testing | Days 14-15 | E2E testing, performance benchmarks, bug fixes |
| **TOTAL** | **15 days** | **Production-ready AI assistant with device control** |

---

## Free & Open-Source Technology Summary

### Complete Stack (All Free):

| Component | Technology | License | Cost |
|-----------|-----------|---------|------|
| **Wake Word** | Snowboy | Apache 2.0 | ✅ FREE |
| **Speech-to-Text** | Vosk | Apache 2.0 | ✅ FREE |
| **LLM Runtime** | llama.cpp | MIT | ✅ FREE |
| **AI Model** | Llama 3.2 3B | Meta License | ✅ FREE |
| **Text-to-Speech** | Android TTS | Android | ✅ FREE |
| **Database** | Room (SQLite) | Apache 2.0 | ✅ FREE |
| **Language** | Kotlin | Apache 2.0 | ✅ FREE |

**Total Cost: $0.00 forever! 🎉**

---

## Critical Issues & Solutions

### 1. Offline Operation ✅ SOLVED

**Solution:** 
- Snowboy: 100% offline wake word
- Vosk: 100% offline speech recognition
- llama.cpp: 100% offline AI processing
- Android TTS: Works offline (voices may need download)

**Result:** Entire app works in airplane mode after initial setup!

### 2. APK Size Constraints ✅ SOLVED

**Solution:**
- Don't bundle models in APK
- Download on first launch using DownloadManager
- Show progress notification
- Support resume if interrupted

### 3. No Paid Subscriptions ✅ SOLVED

**Solution:**
- Replaced Porcupine (paid after free tier) with Snowboy (free forever)
- All other components already free and open-source

### 4. Battery Optimization ✅ ADDRESSED

**Solution:**
- Snowboy uses ~1-2% battery/hour (very efficient)
- Unload LLM when idle > 10 minutes
- Adaptive sampling rate
- User can set "active hours"

### 5. Privacy & Security ✅ ENHANCED

**Solution:**
- 100% offline = 100% private
- No cloud processing
- Encrypted local storage (Android Keystore)
- Auto-delete conversations after 30 days
- Optional incognito mode

---

## Performance Optimization Strategies

### Model Optimization

- Use Q4_K_M quantization (best quality/size for mobile)
- Enable KV cache for faster conversations
- Limit context window to 2048 tokens
- Implement prompt caching

### Runtime Optimization

- Use Kotlin Coroutines for non-blocking operations
- Thread pools (1 for wake word, 1 for LLM)
- Memory-mapped files for model loading
- Hardware acceleration (NEON SIMD)

### User Experience Optimization

- Start TTS on first complete sentence (streaming)
- Preload common phrases in TTS cache
- Visual progress indicators
- Interrupt gesture (tap to stop)

---

## Phase 1 Success Criteria

The project is considered successful when ALL of the following are met:

1. **Wake Word Reliability:** 95%+ detection rate within 3 meters, < 5% false positives
2. **Speech Recognition Accuracy:** 90%+ word accuracy in quiet environment
3. **Command Execution:** 95%+ accuracy for supported commands
4. **Response Quality:** Coherent, contextually appropriate answers 80%+ of the time
5. **Response Latency:** Total time from wake word to response < 6 seconds
6. **Offline Functionality:** Works 100% in airplane mode
7. **Battery Efficiency:** < 5% battery drain per hour in standby mode
8. **Stability:** No crashes for 8+ hours of continuous operation
9. **Memory Management:** App stays under 500MB RAM (idle), under 3GB (active)
10. **Cost:** $0.00 - completely free to build and use!

---

## Phase 2 Preview: Advanced Device Automation

After Phase 1 is stable, add:

- **Advanced Intent Classification:** Better command understanding
- **More Actions:** SMS, calls, calendar, reminders, automation workflows
- **Accessibility Services:** Deep system integration
- **Personal Memory:** Learn preferences, contacts, routines
- **Multi-Step Workflows:** "Goodnight" = lock + DND + alarm
- **Context Awareness:** Time, location, app state
- **Voice Profiles:** Multiple user support

---

## Essential Resources & Documentation

### Download Links (All Free):

**Snowboy:**
- GitHub: https://github.com/Kitt-AI/snowboy
- Train models: https://snowboy.kitt.ai/

**Vosk:**
- Website: https://alphacephei.com/vosk/
- Models: https://alphacephei.com/vosk/models
- GitHub: https://github.com/alphacep/vosk-android-demo

**llama.cpp:**
- GitHub: https://github.com/ggerganov/llama.cpp
- Android guide: https://github.com/ggerganov/llama.cpp/tree/master/examples/llama.android

**Models (Llama 3.2):**
- 3B Instruct: https://huggingface.co/bartowski/Llama-3.2-3B-Instruct-GGUF
- 1B Instruct: https://huggingface.co/bartowski/Llama-3.2-1B-Instruct-GGUF

**Piper TTS (Optional):**
- GitHub: https://github.com/rhasspy/piper
- Voice models: https://github.com/rhasspy/piper/releases

### Community Support:

- r/LocalLLaMA (Reddit community for on-device AI)
- llama.cpp Discord server
- Android Developers Slack
- Vosk Telegram group
- Stack Overflow (tags: android, llama.cpp, vosk)

---

## Final Recommendations

1. **Start with Snowboy:** Easiest to set up, train your wake word in 5 minutes
2. **Use Vosk small model first:** 40MB model is enough for testing, upgrade later
3. **Start with Llama 3.2 1B:** Faster iteration, less RAM, upgrade to 3B when ready
4. **Test on Real Devices:** Emulators can't simulate microphone/battery properly
5. **Iterate Rapidly:** Get end-to-end working before optimizing
6. **Monitor Performance:** Use Android Profiler from day 1
7. **Document Everything:** Keep log of bugs, device quirks, solutions
8. **Join Communities:** r/LocalLLaMA has many developers building similar projects

---

## Budget Breakdown

### Development Costs:
- Android Studio: **FREE**
- All libraries: **FREE**
- All models: **FREE**
- Training wake word: **FREE**
- Testing on your phone: **FREE**
- **Total: $0.00**

### Running Costs:
- No API calls: **FREE**
- No subscriptions: **FREE**
- No cloud services: **FREE**
- Electricity to charge phone: **~$0.01/month**
- **Total: ~$0.01/month**

---

## Comparison: This Plan vs. Commercial Alternatives

| Feature | Your Open-Source App | Google Assistant | Alexa App | Siri |
|---------|---------------------|------------------|-----------|------|
| **Cost** | ✅ $0 | Free (data cost) | Free (data cost) | Free (data cost) |
| **Privacy** | ✅ 100% local | ❌ Cloud | ❌ Cloud | ❌ Cloud |
| **Offline** | ✅ Yes | ❌ No | ❌ No | ❌ No |
| **Customizable** | ✅ Fully | ❌ No | ❌ No | ❌ No |
| **Open Source** | ✅ Yes | ❌ No | ❌ No | ❌ No |
| **Device Control** | ✅ Yes | ✅ Yes | ✅ Yes | ✅ Yes |
| **Custom Wake Word** | ✅ Yes | ❌ No | ❌ No | ❌ No |
| **Data Collection** | ✅ None | ❌ Extensive | ❌ Extensive | ❌ Extensive |

---

**🎉 Congratulations! You now have a complete plan to build a FREE, OPEN-SOURCE, OFFLINE voice AI assistant with zero ongoing costs!**

**Good luck with your project! 🚀**

*This plan uses only free and open-source technologies. No paid services, no subscriptions, no hidden costs!*