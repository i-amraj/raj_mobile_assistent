package com.example.mobileassistant.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.localbroadcastmanager.content.LocalBroadcastManager

/**
 * ListeningActivity - Google Assistant style popup overlay
 * 
 * Features:
 * - Appears over other apps when wake word detected
 * - Shows animated listening indicator
 * - Displays real-time speech transcription
 * - Shows response with TTS
 */
class ListeningActivity : ComponentActivity() {

    companion object {
        const val ACTION_UPDATE_STATE = "com.example.mobileassistant.UPDATE_STATE"
        const val EXTRA_STATE = "state"
        const val EXTRA_TEXT = "text"
        
        const val STATE_LISTENING = "listening"
        const val STATE_PROCESSING = "processing"
        const val STATE_RESPONDING = "responding"
        const val STATE_CLOSE = "close"
    }

    private var currentState by mutableStateOf(STATE_LISTENING)
    private var displayText by mutableStateOf("")
    private var partialText by mutableStateOf("")

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            intent?.let {
                val newState = it.getStringExtra(EXTRA_STATE) ?: STATE_LISTENING
                val text = it.getStringExtra(EXTRA_TEXT) ?: ""
                
                when (newState) {
                    STATE_LISTENING -> {
                        currentState = STATE_LISTENING
                        partialText = text
                    }
                    STATE_PROCESSING -> {
                        currentState = STATE_PROCESSING
                        displayText = text
                        partialText = ""
                    }
                    STATE_RESPONDING -> {
                        currentState = STATE_RESPONDING
                        displayText = text
                    }
                    STATE_CLOSE -> {
                        finish()
                        overridePendingTransition(0, android.R.anim.fade_out)
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        setupWindow()
        
        // Register receiver
        LocalBroadcastManager.getInstance(this).registerReceiver(
            stateReceiver,
            IntentFilter(ACTION_UPDATE_STATE)
        )

        setContent {
            ListeningPopupScreen(
                state = currentState,
                displayText = displayText,
                partialText = partialText,
                onDismiss = { 
                    finish()
                    overridePendingTransition(0, android.R.anim.fade_out)
                }
            )
        }
    }

    private fun setupWindow() {
        // Show over lock screen
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        
        // Keep screen on
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        
        // Transparent background
        window.setBackgroundDrawableResource(android.R.color.transparent)
        
        // Status bar
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        LocalBroadcastManager.getInstance(this).unregisterReceiver(stateReceiver)
    }

    override fun onBackPressed() {
        super.onBackPressed()
        overridePendingTransition(0, android.R.anim.fade_out)
    }
}

@Composable
fun ListeningPopupScreen(
    state: String,
    displayText: String,
    partialText: String,
    onDismiss: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "listening")
    
    // Pulsing animation
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.6f,
        targetValue = 0.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Status label
            AnimatedContent(
                targetState = state,
                transitionSpec = {
                    fadeIn(tween(200)) togetherWith fadeOut(tween(200))
                },
                label = "status"
            ) { currentState ->
                Text(
                    text = when (currentState) {
                        ListeningActivity.STATE_LISTENING -> "Listening..."
                        ListeningActivity.STATE_PROCESSING -> "Processing..."
                        ListeningActivity.STATE_RESPONDING -> "Bunty"
                        else -> ""
                    },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF00D9FF)
                )
            }
            
            Spacer(modifier = Modifier.height(40.dp))
            
            // Animated circle
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(160.dp)
            ) {
                // Outer pulse ring (only when listening)
                if (state == ListeningActivity.STATE_LISTENING) {
                    Box(
                        modifier = Modifier
                            .size(160.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(Color(0xFF00D9FF).copy(alpha = pulseAlpha * 0.5f))
                    )
                    Box(
                        modifier = Modifier
                            .size(140.dp)
                            .scale(pulseScale * 0.9f)
                            .clip(CircleShape)
                            .background(Color(0xFF00D9FF).copy(alpha = pulseAlpha * 0.3f))
                    )
                }
                
                // Processing spinner
                if (state == ListeningActivity.STATE_PROCESSING) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(140.dp),
                        color = Color(0xFF00D9FF),
                        strokeWidth = 3.dp
                    )
                }
                
                // Inner main circle
                Box(
                    modifier = Modifier
                        .size(100.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = when (state) {
                                    ListeningActivity.STATE_LISTENING -> listOf(
                                        Color(0xFF00D9FF),
                                        Color(0xFF00B4D8)
                                    )
                                    ListeningActivity.STATE_PROCESSING -> listOf(
                                        Color(0xFF6C63FF),
                                        Color(0xFF5A52D5)
                                    )
                                    else -> listOf(
                                        Color(0xFF00D9FF),
                                        Color(0xFF6C63FF)
                                    )
                                }
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when (state) {
                            ListeningActivity.STATE_LISTENING -> "🎤"
                            ListeningActivity.STATE_PROCESSING -> "⚡"
                            ListeningActivity.STATE_RESPONDING -> "🤖"
                            else -> "🎤"
                        },
                        fontSize = 40.sp
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(40.dp))
            
            // Text content
            AnimatedContent(
                targetState = state,
                transitionSpec = {
                    fadeIn(tween(300)) togetherWith fadeOut(tween(300))
                },
                label = "text"
            ) { currentState ->
                when (currentState) {
                    ListeningActivity.STATE_LISTENING -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (partialText.isNotEmpty()) {
                                Text(
                                    text = "\"$partialText\"",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            } else {
                                Text(
                                    text = "Say something...",
                                    fontSize = 18.sp,
                                    color = Color.White.copy(alpha = 0.5f)
                                )
                            }
                            
                            Spacer(modifier = Modifier.height(24.dp))
                            WaveformAnimation()
                        }
                    }
                    ListeningActivity.STATE_PROCESSING -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "You said:",
                                fontSize = 14.sp,
                                color = Color.White.copy(alpha = 0.5f)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "\"$displayText\"",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    ListeningActivity.STATE_RESPONDING -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = displayText,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                lineHeight = 30.sp,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                            
                            Spacer(modifier = Modifier.height(20.dp))
                            SpeakingAnimation()
                        }
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(48.dp))
            
            // Tap to dismiss hint
            Text(
                text = "Tap anywhere to close",
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.3f)
            )
        }
    }
}

@Composable
fun WaveformAnimation() {
    val infiniteTransition = rememberInfiniteTransition(label = "wave")
    
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(5) { index ->
            val height by infiniteTransition.animateFloat(
                initialValue = 10f,
                targetValue = 35f,
                animationSpec = infiniteRepeatable(
                    animation = tween(400 + index * 80),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "bar$index"
            )
            
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .height(height.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF00D9FF),
                                Color(0xFF6C63FF)
                            )
                        )
                    )
            )
        }
    }
}

@Composable
fun SpeakingAnimation() {
    val infiniteTransition = rememberInfiniteTransition(label = "speak")
    
    val scale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "speakScale"
    )
    
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { index ->
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .scale(if (index == 1) scale else 1f)
                    .clip(CircleShape)
                    .background(Color(0xFF00D9FF))
            )
        }
    }
}
