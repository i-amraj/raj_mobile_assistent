package com.example.mobileassistant.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.mobileassistant.services.WakeWordService

class MainActivity : ComponentActivity() {

    companion object {
        private const val TAG = "MainActivity"
        private const val PERMISSION_REQUEST_CODE = 1001
    }

    private var isServiceRunning by mutableStateOf(false)
    private var permissionStatus by mutableStateOf(PermissionStatus.CHECKING)
    private var statusMessage by mutableStateOf("Checking permissions...")
    private var missingPermissions by mutableStateOf<List<String>>(emptyList())

    enum class PermissionStatus {
        CHECKING,
        GRANTED,
        DENIED,
        PERMANENTLY_DENIED
    }

    // Required permissions (without notification - it's optional)
    private val requiredPermissions = arrayOf(
        Manifest.permission.RECORD_AUDIO
    )
    
    // Optional permissions
    private val optionalPermissions = mutableListOf<String>().apply {
        add(Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }.toTypedArray()

    private val settingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        checkAndRequestPermissions()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(TAG, "MainActivity onCreate")
        
        setContent {
            MobileAssistantApp(
                isServiceRunning = isServiceRunning,
                permissionStatus = permissionStatus,
                statusMessage = statusMessage,
                missingPermissions = missingPermissions,
                onStartService = { startWakeWordService() },
                onStopService = { stopWakeWordService() },
                onRequestPermissions = { requestPermissionsDirectly() },
                onOpenSettings = { openAppSettings() }
            )
        }

        checkAndRequestPermissions()
    }

    private fun checkAndRequestPermissions() {
        Log.d(TAG, "Checking permissions...")
        
        // Check required permissions
        val requiredNotGranted = requiredPermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        
        if (requiredNotGranted.isEmpty()) {
            // Required permissions granted - can start
            Log.d(TAG, "Required permissions granted!")
            permissionStatus = PermissionStatus.GRANTED
            statusMessage = "Starting assistant..."
            
            // Request optional permissions silently
            requestOptionalPermissions()
            
            // Start service
            startWakeWordService()
        } else {
            // Need to request required permissions
            missingPermissions = requiredNotGranted.map { getPermissionName(it) }
            
            // Check if permanently denied
            val permanentlyDenied = requiredNotGranted.filter { 
                !shouldShowRequestPermissionRationale(it) &&
                getSharedPreferences("permissions", MODE_PRIVATE).getBoolean(it, false)
            }
            
            if (permanentlyDenied.isNotEmpty()) {
                permissionStatus = PermissionStatus.PERMANENTLY_DENIED
                statusMessage = "Please grant Microphone permission in Settings"
            } else {
                permissionStatus = PermissionStatus.DENIED
                statusMessage = "Microphone permission required"
                requestPermissionsDirectly()
            }
        }
    }

    private fun requestOptionalPermissions() {
        val optionalNotGranted = optionalPermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        
        if (optionalNotGranted.isNotEmpty()) {
            ActivityCompat.requestPermissions(
                this, 
                optionalNotGranted.toTypedArray(), 
                PERMISSION_REQUEST_CODE + 1
            )
        }
    }

    private fun requestPermissionsDirectly() {
        Log.d(TAG, "Requesting permissions")
        
        // Mark that we've asked
        val prefs = getSharedPreferences("permissions", MODE_PRIVATE).edit()
        requiredPermissions.forEach { prefs.putBoolean(it, true) }
        prefs.apply()
        
        // Request only required permissions first
        ActivityCompat.requestPermissions(this, requiredPermissions, PERMISSION_REQUEST_CODE)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        
        if (requestCode == PERMISSION_REQUEST_CODE) {
            // Check if RECORD_AUDIO is granted
            val audioIndex = permissions.indexOf(Manifest.permission.RECORD_AUDIO)
            val audioGranted = audioIndex >= 0 && grantResults[audioIndex] == PackageManager.PERMISSION_GRANTED
            
            if (audioGranted) {
                Log.d(TAG, "Microphone permission granted!")
                permissionStatus = PermissionStatus.GRANTED
                statusMessage = "Starting assistant..."
                
                // Request optional permissions
                requestOptionalPermissions()
                
                // Start service
                startWakeWordService()
            } else {
                // Check if permanently denied
                val permanentlyDenied = !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
                
                if (permanentlyDenied) {
                    permissionStatus = PermissionStatus.PERMANENTLY_DENIED
                    statusMessage = "Open Settings to grant Microphone permission"
                    missingPermissions = listOf("Microphone")
                } else {
                    permissionStatus = PermissionStatus.DENIED
                    statusMessage = "Microphone permission required"
                    missingPermissions = listOf("Microphone")
                }
            }
        } else if (requestCode == PERMISSION_REQUEST_CODE + 1) {
            // Optional permissions result - just log
            Log.d(TAG, "Optional permissions result received")
        }
    }

    private fun openAppSettings() {
        Log.d(TAG, "Opening app settings")
        Toast.makeText(this, "Please enable Microphone permission", Toast.LENGTH_LONG).show()
        
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
        settingsLauncher.launch(intent)
    }

    private fun getPermissionName(permission: String): String {
        return when (permission) {
            Manifest.permission.RECORD_AUDIO -> "Microphone"
            Manifest.permission.CAMERA -> "Camera"
            Manifest.permission.POST_NOTIFICATIONS -> "Notifications"
            else -> permission.substringAfterLast(".")
        }
    }

    private fun startWakeWordService() {
        Log.d(TAG, "Starting WakeWordService")
        try {
            val intent = Intent(this, WakeWordService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            isServiceRunning = true
            statusMessage = "🎤 Say 'Hello Bunty' to activate"
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start service", e)
            statusMessage = "Error starting service"
        }
    }

    private fun stopWakeWordService() {
        Log.d(TAG, "Stopping WakeWordService")
        stopService(Intent(this, WakeWordService::class.java))
        isServiceRunning = false
        statusMessage = "Assistant stopped"
    }

    override fun onResume() {
        super.onResume()
        if (permissionStatus == PermissionStatus.PERMANENTLY_DENIED) {
            checkAndRequestPermissions()
        }
    }
}

@Composable
fun MobileAssistantApp(
    isServiceRunning: Boolean,
    permissionStatus: MainActivity.PermissionStatus,
    statusMessage: String,
    missingPermissions: List<String>,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "main")
    
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0D0D1A),
                        Color(0xFF1A1A2E),
                        Color(0xFF16213E)
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 48.dp)
            ) {
                Text(text = "🤖", fontSize = 48.sp)
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Mobile Assistant",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "100% Offline • FREE • Open Source",
                    fontSize = 14.sp,
                    color = Color(0xFF00D9FF)
                )
            }
            
            // Main Status
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.weight(1f)
            ) {
                when (permissionStatus) {
                    MainActivity.PermissionStatus.CHECKING -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Color(0xFF00D9FF))
                            Spacer(modifier = Modifier.height(16.dp))
                            Text("Checking permissions...", color = Color.White)
                        }
                    }
                    MainActivity.PermissionStatus.DENIED,
                    MainActivity.PermissionStatus.PERMANENTLY_DENIED -> {
                        PermissionRequestUI(
                            isPermanentlyDenied = permissionStatus == MainActivity.PermissionStatus.PERMANENTLY_DENIED,
                            missingPermissions = missingPermissions,
                            onRequestPermissions = onRequestPermissions,
                            onOpenSettings = onOpenSettings
                        )
                    }
                    MainActivity.PermissionStatus.GRANTED -> {
                        AssistantStatusUI(
                            isRunning = isServiceRunning,
                            statusMessage = statusMessage,
                            pulseScale = pulseScale
                        )
                    }
                }
            }
            
            // Bottom Controls
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(bottom = 32.dp)
            ) {
                if (permissionStatus == MainActivity.PermissionStatus.GRANTED) {
                    Button(
                        onClick = { if (isServiceRunning) onStopService() else onStartService() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isServiceRunning) Color(0xFFFF6B6B) else Color(0xFF00D9FF)
                        ),
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = if (isServiceRunning) "⏹️ Stop Assistant" else "▶️ Start Assistant",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.05f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "💡 Voice Commands:",
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 14.sp
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "• \"Hello Bunty\" - Wake word\n• \"Turn on/off flashlight\"\n• \"Set volume to 50\"\n• \"Open WhatsApp\"\n• \"What time is it?\"",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 13.sp,
                                lineHeight = 20.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionRequestUI(
    isPermanentlyDenied: Boolean,
    missingPermissions: List<String>,
    onRequestPermissions: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF2A2A4A)),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = "🎤", fontSize = 64.sp)
            Spacer(modifier = Modifier.height(16.dp))
            
            Text(
                text = "Microphone Access Required",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            Text(
                text = if (isPermanentlyDenied) 
                    "Microphone permission was denied.\nPlease enable it in Settings to use voice commands."
                else 
                    "We need microphone access to listen for your voice commands.",
                fontSize = 14.sp,
                color = Color.White.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )
            
            Spacer(modifier = Modifier.height(24.dp))
            
            Button(
                onClick = if (isPermanentlyDenied) onOpenSettings else onRequestPermissions,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00D9FF)),
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = if (isPermanentlyDenied) "⚙️ Open Settings" else "🎤 Allow Microphone",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }
            
            if (isPermanentlyDenied) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Tap 'Permissions' → Enable 'Microphone'",
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.5f)
                )
            }
        }
    }
}

@Composable
fun AssistantStatusUI(
    isRunning: Boolean,
    statusMessage: String,
    pulseScale: Float
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(200.dp)
        ) {
            if (isRunning) {
                Box(
                    modifier = Modifier
                        .size(200.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFF00D9FF).copy(alpha = 0.25f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }
            
            Box(
                modifier = Modifier
                    .size(150.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                if (isRunning) Color(0xFF00D9FF).copy(alpha = 0.15f)
                                else Color.Gray.copy(alpha = 0.1f),
                                Color.Transparent
                            )
                        )
                    )
            )
            
            Box(
                modifier = Modifier
                    .size(100.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = if (isRunning) listOf(
                                Color(0xFF00D9FF),
                                Color(0xFF6C63FF)
                            ) else listOf(
                                Color.Gray,
                                Color.DarkGray
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isRunning) "🎙️" else "🔇",
                    fontSize = 40.sp
                )
            }
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        
        Text(
            text = statusMessage,
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium,
            color = if (isRunning) Color(0xFF00D9FF) else Color.Gray,
            textAlign = TextAlign.Center
        )
        
        if (isRunning) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Say the wake word to activate",
                fontSize = 14.sp,
                color = Color.White.copy(alpha = 0.6f)
            )
        }
    }
}
