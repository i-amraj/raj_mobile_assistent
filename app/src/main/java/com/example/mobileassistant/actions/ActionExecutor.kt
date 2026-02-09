package com.example.mobileassistant.actions

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.provider.Settings
import android.util.Log
import org.json.JSONObject

/**
 * ActionExecutor - Executes device commands from LLM JSON output (FREE)
 * 
 * Parses the JSON response from the LLM and executes the appropriate
 * device control action.
 */
class ActionExecutor(private val context: Context) {

    companion object {
        private const val TAG = "ActionExecutor"
    }

    data class ActionResult(
        val success: Boolean,
        val message: String,
        val isConversation: Boolean = false,
        val response: String = ""
    )

    fun executeCommand(jsonResponse: String): ActionResult {
        return try {
            // Clean up JSON response (remove markdown code blocks if present)
            val cleanJson = jsonResponse
                .replace("```json", "")
                .replace("```", "")
                .trim()
            
            val json = JSONObject(cleanJson)
            val action = json.getString("action")
            
            Log.d(TAG, "Executing action: $action")
            
            when (action) {
                "flashlight" -> {
                    val state = json.getString("state")
                    toggleFlashlight(state == "on")
                }
                "volume" -> {
                    val level = json.getInt("level")
                    val type = json.optString("type", "media")
                    setVolume(type, level)
                }
                "open_app" -> {
                    val appName = json.getString("app")
                    openApp(appName)
                }
                "wifi" -> {
                    openWifiSettings()
                }
                "bluetooth" -> {
                    openBluetoothSettings()
                }
                "brightness" -> {
                    val level = json.getInt("level")
                    setBrightness(level)
                }
                "time" -> {
                    val currentTime = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
                        .format(java.util.Date())
                    ActionResult(true, "Time response", true, "The current time is $currentTime")
                }
                "date" -> {
                    val currentDate = java.text.SimpleDateFormat("EEEE, MMMM d, yyyy", java.util.Locale.getDefault())
                        .format(java.util.Date())
                    ActionResult(true, "Date response", true, "Today is $currentDate")
                }
                "conversation" -> {
                    val response = json.getString("response")
                    ActionResult(true, "Conversation response", true, response)
                }
                else -> {
                    ActionResult(false, "Unknown action: $action")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse/execute command", e)
            // If JSON parsing fails, treat as conversation
            ActionResult(true, "Treating as conversation", true, 
                "I'm sorry, I didn't understand that command. Could you please repeat?")
        }
    }

    private fun toggleFlashlight(on: Boolean): ActionResult {
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cameraManager.cameraIdList[0]
            cameraManager.setTorchMode(cameraId, on)
            val state = if (on) "on" else "off"
            ActionResult(true, "Flashlight turned $state", true, "Flashlight turned $state")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to toggle flashlight", e)
            ActionResult(false, "Failed to control flashlight: ${e.message}")
        }
    }

    private fun setVolume(type: String, level: Int): ActionResult {
        return try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val streamType = when (type.lowercase()) {
                "ring", "ringtone" -> AudioManager.STREAM_RING
                "media", "music" -> AudioManager.STREAM_MUSIC
                "alarm" -> AudioManager.STREAM_ALARM
                "notification" -> AudioManager.STREAM_NOTIFICATION
                else -> AudioManager.STREAM_MUSIC
            }
            
            val maxVolume = audioManager.getStreamMaxVolume(streamType)
            val targetVolume = (maxVolume * level / 100).coerceIn(0, maxVolume)
            audioManager.setStreamVolume(streamType, targetVolume, 0)
            
            ActionResult(true, "Volume set to $level%", true, "$type volume set to $level percent")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set volume", e)
            ActionResult(false, "Failed to set volume: ${e.message}")
        }
    }

    private fun openApp(appName: String): ActionResult {
        return try {
            val packageName = mapAppNameToPackage(appName)
            val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                ActionResult(true, "Opened $appName", true, "Opening $appName")
            } else {
                // Try to search for the app
                val searchIntent = Intent(Intent.ACTION_VIEW).apply {
                    data = android.net.Uri.parse("market://search?q=$appName")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(searchIntent)
                    ActionResult(true, "Searching for $appName", true, "I couldn't find $appName, opening app store to search")
                } catch (e: Exception) {
                    ActionResult(false, "App not found: $appName", true, "Sorry, I couldn't find the app $appName")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open app", e)
            ActionResult(false, "Failed to open app: ${e.message}")
        }
    }

    private fun openWifiSettings(): ActionResult {
        return try {
            val intent = Intent(Settings.ACTION_WIFI_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ActionResult(true, "Opened WiFi settings", true, "Opening WiFi settings. Please toggle WiFi manually.")
        } catch (e: Exception) {
            ActionResult(false, "Failed to open WiFi settings")
        }
    }

    private fun openBluetoothSettings(): ActionResult {
        return try {
            val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ActionResult(true, "Opened Bluetooth settings", true, "Opening Bluetooth settings. Please toggle Bluetooth manually.")
        } catch (e: Exception) {
            ActionResult(false, "Failed to open Bluetooth settings")
        }
    }

    private fun setBrightness(level: Int): ActionResult {
        return try {
            val intent = Intent(Settings.ACTION_DISPLAY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ActionResult(true, "Opened display settings", true, "Opening display settings. Please adjust brightness to $level percent.")
        } catch (e: Exception) {
            ActionResult(false, "Failed to open display settings")
        }
    }

    private fun mapAppNameToPackage(appName: String): String {
        val lowerName = appName.lowercase().trim()
        return when {
            lowerName.contains("whatsapp") -> "com.whatsapp"
            lowerName.contains("chrome") -> "com.android.chrome"
            lowerName.contains("youtube") -> "com.google.android.youtube"
            lowerName.contains("camera") -> "com.android.camera"
            lowerName.contains("photos") || lowerName.contains("gallery") -> "com.google.android.apps.photos"
            lowerName.contains("settings") -> "com.android.settings"
            lowerName.contains("phone") || lowerName.contains("dialer") -> "com.android.dialer"
            lowerName.contains("messages") || lowerName.contains("sms") -> "com.google.android.apps.messaging"
            lowerName.contains("maps") -> "com.google.android.apps.maps"
            lowerName.contains("gmail") || lowerName.contains("email") -> "com.google.android.gm"
            lowerName.contains("calendar") -> "com.google.android.calendar"
            lowerName.contains("clock") || lowerName.contains("alarm") -> "com.google.android.deskclock"
            lowerName.contains("calculator") -> "com.google.android.calculator"
            lowerName.contains("music") -> "com.google.android.music"
            lowerName.contains("spotify") -> "com.spotify.music"
            lowerName.contains("instagram") -> "com.instagram.android"
            lowerName.contains("facebook") -> "com.facebook.katana"
            lowerName.contains("twitter") || lowerName.contains("x") -> "com.twitter.android"
            lowerName.contains("telegram") -> "org.telegram.messenger"
            lowerName.contains("netflix") -> "com.netflix.mediaclient"
            else -> appName // Return as-is, might be a package name
        }
    }
}
