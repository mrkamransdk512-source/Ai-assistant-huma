package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.launch
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.rememberAsyncImagePainter
import com.example.data.db.ChatEntity
import com.example.service.CompanionVoiceManager
import com.example.ui.screen.CreatorScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.CompanionViewModel
import com.example.ui.viewmodel.CompanionVisualState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import androidx.biometric.BiometricPrompt
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import kotlin.math.sin
import kotlin.math.cos

class MainActivity : FragmentActivity() {

    private var voiceManager: CompanionVoiceManager? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MyApplicationTheme {
                val viewModel: CompanionViewModel = viewModel()
                val visualState by viewModel.visualState.collectAsState()
                val isLocked by viewModel.isLocked.collectAsState()
                val isBiometricSafeEnabled by viewModel.isBiometricSafeEnabled.collectAsState()
                val userPinCode by viewModel.userPinCode.collectAsState()

                val context = LocalContext.current
                val scope = rememberCoroutineScope()

                var pinEnteredState by remember { mutableStateOf("") }
                var showPinError by remember { mutableStateOf(false) }

                DisposableEffect(Unit) {
                    voiceManager = CompanionVoiceManager(
                        context = context,
                        onSpeechVolumeChanged = { vol -> viewModel.updateVolume(vol) },
                        onSpeechPartialResult = { partial -> viewModel.handleSpeechInput(partial, isFinal = false) },
                        onSpeechFinalResult = { text -> viewModel.handleSpeechInput(text, isFinal = true) },
                        onSpeechError = { err -> 
                            viewModel.setVisualState(CompanionVisualState.IDLE)
                            Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                        },
                        onTtsSpeakingStarted = { viewModel.setVisualState(CompanionVisualState.SPEAKING) },
                        onTtsSpeakingFinished = { viewModel.setVisualState(CompanionVisualState.IDLE) }
                    )

                    scope.launch {
                        delay(1200)
                        if (!isLocked) {
                            val greetingMessage = "Assalam-o-Alaikum dost! Main Huma hoon. Aaj kaisa raha aap ka din? Sab theek haina?"
                            viewModel.setVisualState(CompanionVisualState.SPEAKING)
                            voiceManager?.speak(greetingMessage)
                        }
                    }

                    onDispose {
                        voiceManager?.destroy()
                    }
                }

                LaunchedEffect(visualState) {
                    if (visualState == CompanionVisualState.SPEAKING) {
                        val speechText = viewModel.assistantSpeechSubtitles.value
                        val isWhisper = viewModel.isWhisperMode.value
                        voiceManager?.setWhisperMode(isWhisper)
                        voiceManager?.speak(speechText)
                    }
                }

                val errorSignal by viewModel.errorSignal.collectAsState()
                val cameraLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.TakePicturePreview()
                ) { bitmap ->
                    if (bitmap != null) {
                        viewModel.setImageSource(bitmap)
                        Toast.makeText(context, "Photo captured! Ask Huma what is in it.", Toast.LENGTH_SHORT).show()
                        viewModel.processConversationFlow("Huma, is photo me kya hai? Describe perfectly.")
                    }
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { permMap ->
                    val micOk = permMap[Manifest.permission.RECORD_AUDIO] ?: false
                    val camOk = permMap[Manifest.permission.CAMERA] ?: false
                    if (micOk && camOk) {
                        Toast.makeText(context, "All access granted!", Toast.LENGTH_SHORT).show()
                    }
                }

                LaunchedEffect(errorSignal) {
                    if (errorSignal == "TRIGGER_CAMERA_CAPTURE") {
                        val cameraApproved = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                        if (cameraApproved) {
                            cameraLauncher.launch()
                        } else {
                            permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                        }
                        viewModel.clearErrorSignal()
                    }
                }

                val checkAccessFunc: () -> Unit = {
                    val recordApproved = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    val cameraApproved = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    if (!recordApproved || !cameraApproved) {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.RECORD_AUDIO,
                                Manifest.permission.CAMERA,
                                Manifest.permission.VIBRATE
                            )
                        )
                    }
                }

                LaunchedEffect(Unit) {
                    checkAccessFunc()
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF090A10)) 
                            .drawBehind {
                                val brush = Brush.radialGradient(
                                    colors = listOf(Color(0x334E1D96), Color.Transparent),
                                    center = Offset(size.width * 0.2f, size.height * 0.2f),
                                    radius = size.width * 0.8f
                                )
                                drawRect(brush)

                                val bottomBrush = Brush.radialGradient(
                                    colors = listOf(Color(0x228B1D4B), Color.Transparent),
                                    center = Offset(size.width * 0.8f, size.height * 0.8f),
                                    radius = size.width * 0.8f
                                )
                                drawRect(bottomBrush)
                            }
                            .padding(innerPadding)
                    ) {
                        if (isLocked) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xE005050C))
                                    .clickable(
                                        indication = null,
                                        interactionSource = remember { MutableInteractionSource() }
                                    ) {},
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp)
                                        .background(Color(0x30FFFFFF), RoundedCornerShape(24.dp))
                                        .border(1.dp, Color(0x30FFFFFF), RoundedCornerShape(24.dp))
                                        .padding(28.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "Lock icon",
                                        tint = Color(0xFFFF4081),
                                        modifier = Modifier.size(56.dp)
                                    )
                                    Text(
                                        text = "Privacy Safe Secured",
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Huma app is encrypted. Please authenticate to look at your conversation secrets.",
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center,
                                        color = Color.LightGray
                                    )

                                    Button(
                                        onClick = {
                                            showBiometricPrompt(
                                                this@MainActivity,
                                                onSuccess = {
                                                    viewModel.unlockApp()
                                                    Toast.makeText(context, "Welcome back, Dost!", Toast.LENGTH_SHORT).show()
                                                },
                                                onError = { err ->
                                                    Toast.makeText(context, "Biometric failed, use PIN fallback: $err", Toast.LENGTH_SHORT).show()
                                                }
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6200EE)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().testTag("biometric_trigger_button")
                                    ) {
                                        Icon(Icons.Default.Lock, contentDescription = "Lock")
                                        Spacer(Modifier.width(8.dp))
                                        Text("Unlock with Bio-Safe")
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    OutlinedTextField(
                                        value = pinEnteredState,
                                        onValueChange = {
                                            pinEnteredState = it
                                            showPinError = false
                                        },
                                        placeholder = { Text("Or enter backup PIN (Default: 1234)", color = Color.Gray) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                        keyboardActions = KeyboardActions(onDone = {
                                            if (pinEnteredState == userPinCode) {
                                                viewModel.unlockApp()
                                            } else {
                                                showPinError = true
                                            }
                                        }),
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedBorderColor = Color(0xFFFF4081),
                                            unfocusedBorderColor = Color.Gray
                                        )
                                    )

                                    if (showPinError) {
                                        Text("Incorrect secure pin. Try again.", color = Color.Red, fontSize = 12.sp)
                                    }

                                    Button(
                                        onClick = {
                                            if (pinEnteredState == userPinCode) {
                                                viewModel.unlockApp()
                                            } else {
                                                showPinError = true
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                                        border = BorderStroke(1.dp, Color.White),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Submit Pin", color = Color.White)
                                    }
                                }
                            }
                        } else {
                            HumaInteractiveApp(
                                viewModel = viewModel,
                                voiceManager = voiceManager,
                                onCheckAccess = checkAccessFunc
                            )
                        }
                    }
                }
            }
        }
    }

    private fun showBiometricPrompt(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val biometricPrompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    onError(errString.toString())
                }

                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    onError("Failed authentication fingerprint match")
                }
            })

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Huma App Lock")
            .setSubtitle("Confirm biological fingerprint keys to enter")
            .setNegativeButtonText("Use PIN code Instead")
            .build()

        try {
            biometricPrompt.authenticate(promptInfo)
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Not supported device")
        }
    }
}

// --- Main App Flow Interface with Smooth Page Navigation ---

data class HumaNavigationItem(val label: String, val icon: ImageVector, val index: Int)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HumaInteractiveApp(
    viewModel: CompanionViewModel,
    voiceManager: CompanionVoiceManager?,
    onCheckAccess: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } 
    val visualState by viewModel.visualState.collectAsState()
    val volumeLevel by viewModel.volumeLevel.collectAsState()
    val subtitles by viewModel.assistantSpeechSubtitles.collectAsState()
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "HUMA",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 4.sp,
                    color = Color.White
                )
                Text(
                    text = "your loving voice companion",
                    fontSize = 11.sp,
                    color = Color(0xFFFF4081),
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.sp
                )
            }

            val currentMood by viewModel.currentMood.collectAsState()
            Box(
                modifier = Modifier
                    .background(Color(0x20FFFDCB), RoundedCornerShape(12.dp))
                    .border(1.dp, Color(0x30FFFDCB), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = "Mood",
                        tint = Color(0xFFFF4081),
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = currentMood,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (selectedTab) {
                0 -> VoiceOrbScreen(viewModel, voiceManager, haptic, onCheckAccess)
                1 -> CreatorScreen(viewModel)
                2 -> TextToVideoMakerScreen(viewModel, haptic)
                3 -> ChatHistoryLogsScreen(viewModel)
                4 -> CompanionSettingsScreen(viewModel)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0x1BFFFFFF), RoundedCornerShape(24.dp))
                    .border(1.dp, Color(0x20FFFFFF), RoundedCornerShape(24.dp))
                    .padding(vertical = 10.dp, horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val items = listOf(
                    HumaNavigationItem("Huma Voice", Icons.Default.Home, 0),
                    HumaNavigationItem("AI Creator", Icons.Default.Build, 1),
                    HumaNavigationItem("AI Video", Icons.Default.PlayArrow, 2),
                    HumaNavigationItem("Memories", Icons.Default.List, 3),
                    HumaNavigationItem("Settings", Icons.Default.Settings, 4)
                )

                items.forEach { item ->
                    val isSelected = selectedTab == item.index
                    val activeColor = if (isSelected) Color(0xFFFF4081) else Color.Gray

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                selectedTab = item.index
                            }
                            .padding(4.dp)
                            .testTag("nav_tab_${item.index}")
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = activeColor,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = item.label,
                            color = activeColor,
                            fontSize = 9.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }
    }
}

// --- SCREEN 1: Voice Orb (Siri-Style) ---

@Composable
fun VoiceOrbScreen(
    viewModel: CompanionViewModel,
    voiceManager: CompanionVoiceManager?,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
    onCheckAccess: () -> Unit
) {
    val visualState by viewModel.visualState.collectAsState()
    val volumeLevel by viewModel.volumeLevel.collectAsState()
    val subtitles by viewModel.assistantSpeechSubtitles.collectAsState()
    val localTextInput by viewModel.currentInputText.collectAsState()
    val userName by viewModel.userName.collectAsState()
    val cameraImageBitmap by viewModel.cameraImageBitmap.collectAsState()
    val isWhisperMode by viewModel.isWhisperMode.collectAsState()

    val scope = rememberCoroutineScope()

    // Floating orb animations
    val transition = rememberInfiniteTransition(label = "OrbGlow")
    val idleScale by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "IdlePulse"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 10.dp)
        ) {
            Text(
                text = "Kaho, $userName",
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (isWhisperMode) "Silent Whisper mode is Active. Huma will rustle and vibrate." else "Say 'Huma, alarm lagao' or tap 'Star' to scan images",
                fontSize = 12.sp,
                color = Color.LightGray,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            if (cameraImageBitmap != null) {
                Box(
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .size(100.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.DarkGray)
                        .border(2.dp, Color(0xFFFF4081), RoundedCornerShape(16.dp))
                ) {
                    Image(
                        bitmap = cameraImageBitmap!!.asImageBitmap(),
                        contentDescription = "Captured snap preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    IconButton(
                        onClick = { viewModel.setImageSource(null) },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(24.dp)
                            .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Clear image", tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        // --- THE MAJESTIC SIRI-STYLE ORB DECK ---
        Box(
            modifier = Modifier
                .size(280.dp),
            contentAlignment = Alignment.Center
        ) {
            val shockwaveColor = when (visualState) {
                CompanionVisualState.IDLE -> Color(0x228B2CBF)
                CompanionVisualState.LISTENING -> Color(0x3300FF66)
                CompanionVisualState.THINKING -> Color(0x4400F5FF)
                CompanionVisualState.SPEAKING -> Color(0x33FF4081)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (visualState != CompanionVisualState.IDLE) 0.85f else 0.4f)
                    .drawBehind {
                        val baseRadius = size.minDimension / 3.2f
                        val multiplier = if (visualState == CompanionVisualState.LISTENING) {
                            1f + volumeLevel * 1.5f
                        } else if (visualState == CompanionVisualState.SPEAKING) {
                            1.1f + sin(System.currentTimeMillis() / 200.0).toFloat() * 0.15f
                        } else {
                            idleScale
                        }
                        
                        drawCircle(
                            color = shockwaveColor,
                            radius = baseRadius * multiplier * 1.4f,
                            center = center
                        )
                        drawCircle(
                            color = shockwaveColor.copy(alpha = 0.5f),
                            radius = baseRadius * multiplier * 1.8f,
                            center = center
                        )
                    }
            )

            val coreColor = when (visualState) {
                CompanionVisualState.IDLE -> Brush.verticalGradient(listOf(Color(0xFF7B2CBF), Color(0xFF9D4EDD)))
                CompanionVisualState.LISTENING -> Brush.verticalGradient(listOf(Color(0xFF00FF66), Color(0xFF00B4D8)))
                CompanionVisualState.THINKING -> Brush.verticalGradient(listOf(Color(0xFF0077B6), Color(0xFF00F5FF)))
                CompanionVisualState.SPEAKING -> Brush.verticalGradient(listOf(Color(0xFFFF4081), Color(0xFFFF85A1)))
            }

            Box(
                modifier = Modifier
                    .size(140.dp)
                    .clip(CircleShape)
                    .background(coreColor)
                    .border(2.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onCheckAccess()

                        if (visualState == CompanionVisualState.IDLE || visualState == CompanionVisualState.SPEAKING) {
                            voiceManager?.stopTts()
                            viewModel.setVisualState(CompanionVisualState.LISTENING)
                            voiceManager?.startListening()
                        } else {
                            voiceManager?.stopListening()
                            viewModel.setVisualState(CompanionVisualState.IDLE)
                        }
                    }
                    .testTag("core_siri_orb"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = when (visualState) {
                            CompanionVisualState.IDLE -> Icons.Default.Home
                            CompanionVisualState.LISTENING -> Icons.Default.PlayArrow
                            CompanionVisualState.THINKING -> Icons.Default.Info
                            CompanionVisualState.SPEAKING -> Icons.Default.PlayArrow
                        },
                        contentDescription = "Orb status icon",
                        tint = Color.White,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = visualState.name,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    )
                }
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0x12FFFFFF)),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color(0x1FFFFFFF))
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                color = if (visualState == CompanionVisualState.SPEAKING) Color(0xFFFF4081) else Color.Gray,
                                shape = CircleShape
                            )
                    )
                    Text(
                        text = "HUMA Voice Subtitles:",
                        color = Color(0xFFFF85A1),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = subtitles,
                    color = Color.White,
                    fontSize = 14.sp,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.triggerCameraFeature()
                },
                modifier = Modifier
                    .background(Color(0x22FFFFFF), CircleShape)
                    .border(1.dp, Color(0x30FFFFFF), CircleShape)
                    .size(48.dp)
            ) {
                Icon(Icons.Default.Star, contentDescription = "Camera analysis", tint = Color.White)
            }

            OutlinedTextField(
                value = localTextInput,
                onValueChange = { viewModel.handleSpeechInput(it, isFinal = false) },
                placeholder = { Text("Ask something...", color = Color.Gray) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    if (localTextInput.trim().isNotEmpty()) {
                        viewModel.processConversationFlow(localTextInput)
                        viewModel.handleSpeechInput("", isFinal = true)
                    }
                }),
                modifier = Modifier.weight(1f).testTag("dialogue_text_field"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFFFF4081),
                    unfocusedBorderColor = Color(0x20FFFFFF),
                    focusedContainerColor = Color(0x10FFFFFF),
                    unfocusedContainerColor = Color(0x08FFFFFF)
                ),
                shape = RoundedCornerShape(24.dp)
            )

            IconButton(
                onClick = {
                    if (localTextInput.trim().isNotEmpty()) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.processConversationFlow(localTextInput)
                        viewModel.handleSpeechInput("", isFinal = true)
                    }
                },
                modifier = Modifier
                    .background(Color(0xFFE91E63), CircleShape)
                    .size(48.dp)
            ) {
                Icon(Icons.Default.ArrowForward, contentDescription = "Send prompt", tint = Color.White)
            }
        }
    }
}

// --- SCREEN 2: Free Text-To-Video Maker ---

@Composable
fun TextToVideoMakerScreen(
    viewModel: CompanionViewModel,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback
) {
    val promptText by viewModel.videoPromptText.collectAsState()
    val isRecording by viewModel.isVideoRecording.collectAsState()
    val progress by viewModel.videoProgress.collectAsState()
    val generatedFile by viewModel.generatedVideoFile.collectAsState()
    val activeStyle by viewModel.selectedVideoStyle.collectAsState()

    val context = LocalContext.current
    var isSimulatedPlayerActive by remember { mutableStateOf(false) }

    LaunchedEffect(generatedFile) {
        if (generatedFile != null && generatedFile!!.exists()) {
            isSimulatedPlayerActive = true
        } else {
            isSimulatedPlayerActive = false
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Free AI Video Generator",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "Huma offline GPU engine compiles custom cinematic video MP4 files on-device for free!",
                    fontSize = 11.sp,
                    color = Color.LightGray
                )
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0x12FFFFFF)),
                border = BorderStroke(1.dp, Color(0x20FFFFFF)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Enter Video Storyboard Prompt:",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = promptText,
                        onValueChange = { viewModel.updateVideoPrompt(it) },
                        placeholder = { Text("Example: Dreamy spaceship zooming past glowing violet stars...", color = Color.Gray) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                            .testTag("video_prompt_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFFFF4081),
                            unfocusedBorderColor = Color(0x20FFFFFF)
                        ),
                        singleLine = false,
                        maxLines = 3
                    )

                    Text(
                        text = "Select Cinematic Art Style:",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val styles = listOf("Cosmic", "Cyberpunk", "Sunset", "Abstract")
                        styles.forEach { style ->
                            val isSelected = activeStyle == style
                            val borderCol = if (isSelected) Color(0xFFFF4081) else Color(0x20FFFFFF)
                            val bgCol = if (isSelected) Color(0x30FF4081) else Color(0x10FFFFFF)

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(bgCol)
                                    .border(1.dp, borderCol, RoundedCornerShape(12.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.setVideoStyle(style)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = style,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.triggerLocalVideoGeneration()
                        },
                        enabled = !isRecording && promptText.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("compile_video_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6200EE))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Play Icon")
                            Text("Compile Free MP4 Video", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (isRecording) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0x30FF4081)),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0x60FF4081))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Encoding H.264 Video Frames...",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        LinearProgressIndicator(
                            progress = { progress },
                            color = Color(0xFFFF4081),
                            trackColor = Color.LightGray,
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                        )
                        Text(
                            text = "${(progress * 100).toInt()}% Done",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        if (isSimulatedPlayerActive && generatedFile != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0x1BFFFFFF)),
                    border = BorderStroke(1.dp, Color(0xFFFF4081)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "🎥 Preview Generated MP4 Video:",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            val infiniteTransition = rememberInfiniteTransition(label = "simPlayer")
                            val glowAlpha by infiniteTransition.animateFloat(
                                initialValue = 0.5f,
                                targetValue = 1.0f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(1500, easing = EaseInOutQuad),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "glow"
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawBehind {
                                        drawRect(
                                            Brush.sweepGradient(
                                                listOf(
                                                    Color(0xFFE91E63),
                                                    Color(0xFF9C27B0),
                                                    Color(0xFF3F51B5),
                                                    Color(0xFFE91E63)
                                                )
                                            ),
                                            alpha = glowAlpha
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        contentDescription = "Playing",
                                        tint = Color.White,
                                        modifier = Modifier.size(54.dp)
                                    )
                                    Text(
                                        text = promptText,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    try {
                                        val uri = Uri.fromFile(generatedFile)
                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(uri, "video/mp4")
                                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
                                        }
                                        context.startActivity(intent)
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Sharing or raw download available in gallery.", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0x30FFFFFF))
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "Open video")
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Play/Share Video", fontSize = 11.sp, color = Color.White)
                            }

                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.clearGeneratedVideo()
                                    Toast.makeText(context, "Video Cache Cleaned!", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                                border = BorderStroke(1.dp, Color.Gray)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.LightGray)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Discard", fontSize = 11.sp, color = Color.LightGray)
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- SCREEN 3: Chat History Memories logs ---

@Composable
fun ChatHistoryLogsScreen(
    viewModel: CompanionViewModel
) {
    val conversationsList by viewModel.chatHistory.collectAsState(initial = emptyList())
    val listState = rememberLazyListState()

    LaunchedEffect(conversationsList.size) {
        if (conversationsList.isNotEmpty()) {
            listState.animateScrollToItem(conversationsList.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "Conversational Memories",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        Text(
            text = "Huma learns from your daily pattern logs to establish emotional affinity.",
            color = Color.LightGray,
            fontSize = 11.sp,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        if (conversationsList.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.List,
                        contentDescription = "Empty memory logo",
                        tint = Color.Gray,
                        modifier = Modifier.size(54.dp)
                    )
                    Text(
                        text = "Conversational records is blank.",
                        color = Color.Gray,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "Talk to Huma inside voice screen to start building logs.",
                        color = Color.DarkGray,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(conversationsList) { chat ->
                    val isAssistant = chat.role == "assistant"
                    val itemBg = if (isAssistant) Color(0x1BFFFFFF) else Color(0x356200EE)
                    val bubbleAlign = if (isAssistant) Alignment.Start else Alignment.End

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = bubbleAlign
                    ) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = itemBg),
                            shape = RoundedCornerShape(
                                topStart = 16.dp,
                                topEnd = 16.dp,
                                bottomStart = if (isAssistant) 4.dp else 16.dp,
                                bottomEnd = if (isAssistant) 16.dp else 4.dp
                            ),
                            border = BorderStroke(1.dp, if (isAssistant) Color(0x20FFFFFF) else Color(0x506200EE))
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (isAssistant) "Huma" else "You",
                                    color = if (isAssistant) Color(0xFFFF85A1) else Color(0xFF00FF66),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = chat.text,
                                    color = Color.White,
                                    fontSize = 13.sp
                                )

                                if (chat.imagePath != null) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 4.dp)
                                            .size(80.dp)
                                            .background(Color.DarkGray, RoundedCornerShape(8.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Star, contentDescription = "Vision snapshot taken", tint = Color.LightGray)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- SCREEN 4: Companion Settings screen ---

@Composable
fun CompanionSettingsScreen(
    viewModel: CompanionViewModel
) {
    val whisperMode by viewModel.isWhisperMode.collectAsState()
    val privacyMode by viewModel.isPrivacyMode.collectAsState()
    val biometricLock by viewModel.isBiometricSafeEnabled.collectAsState()
    val userName by viewModel.userName.collectAsState()

    val context = LocalContext.current
    var inputName by remember { mutableStateOf(userName) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Huma Settings Deck",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0x12FFFFFF)),
                border = BorderStroke(1.dp, Color(0x20FFFFFF)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Customize Personalization Details:",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )

                    OutlinedTextField(
                        value = inputName,
                        onValueChange = { inputName = it },
                        label = { Text("Your Friendly Nickname", color = Color.Gray) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedLabelColor = Color(0xFFFF4081)
                        ),
                        singleLine = true
                    )

                    Button(
                        onClick = {
                            if (inputName.trim().isNotEmpty()) {
                                viewModel.setUserName(inputName.trim())
                                Toast.makeText(context, "Perfect name is saved, dost!", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("save_settings_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6200EE))
                    ) {
                        Text("Save Profile Preferences")
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0x12FFFFFF)),
                border = BorderStroke(1.dp, Color(0x20FFFFFF)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Tweak Functional Options:",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Silent Whisper Mode", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("Vibrates only instead of speaking TTS output", color = Color.LightGray, fontSize = 10.sp)
                        }
                        Switch(
                            checked = whisperMode,
                            onCheckedChange = { viewModel.setWhisperMode(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFFFF4081),
                                checkedTrackColor = Color(0x50FF4081)
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("On-device offline Privacy", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("Enforces 100% offline local memory answers", color = Color.LightGray, fontSize = 10.sp)
                        }
                        Switch(
                            checked = privacyMode,
                            onCheckedChange = { viewModel.setPrivacyMode(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFFFF4081),
                                checkedTrackColor = Color(0x50FF4081)
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Biometric Shield Safe Lock", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("Asks secure fingerprint before unlocking Huma chat logs", color = Color.LightGray, fontSize = 10.sp)
                        }
                        Switch(
                            checked = biometricLock,
                            onCheckedChange = { viewModel.setBiometricSafeEnabled(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFFFF4081),
                                checkedTrackColor = Color(0x50FF4081)
                            )
                        )
                    }
                }
            }
        }

        item {
            Button(
                onClick = {
                    viewModel.clearHistory()
                    Toast.makeText(context, "All memory logs cleared!", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                border = BorderStroke(1.dp, Color.Red)
            ) {
                Icon(Icons.Default.Delete, contentDescription = "DANGER ZONE", tint = Color.Red)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Clear Conversational Memories", color = Color.Red, fontWeight = FontWeight.Bold)
            }
        }
    }
}
