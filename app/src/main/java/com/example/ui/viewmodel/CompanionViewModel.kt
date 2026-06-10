package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.AlarmClock
import android.util.Base64
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.api.Content
import com.example.data.api.Part
import com.example.data.api.RetrofitClient
import com.example.data.db.AppDatabase
import com.example.data.db.ChatEntity
import com.example.data.db.UserInsightEntity
import com.example.data.db.SavedSolutionEntity
import com.example.data.db.CustomToolEntity
import com.example.video.VideoGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class CompanionVisualState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}

class CompanionViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val chatDao = db.chatDao()
    private val userInsightDao = db.userInsightDao()

    // UI Reactivity Flows
    val chatHistory = chatDao.getAllChatsFlow()

    private val _visualState = MutableStateFlow(CompanionVisualState.IDLE)
    val visualState: StateFlow<CompanionVisualState> = _visualState.asStateFlow()

    private val _volumeLevel = MutableStateFlow(0.0f)
    val volumeLevel: StateFlow<Float> = _volumeLevel.asStateFlow()

    private val _currentInputText = MutableStateFlow("")
    val currentInputText: StateFlow<String> = _currentInputText.asStateFlow()

    private val _assistantSpeechSubtitles = MutableStateFlow("Hi! I am Huma, your loving voice companion. Talk to me like a close friend!")
    val assistantSpeechSubtitles: StateFlow<String> = _assistantSpeechSubtitles.asStateFlow()

    private val _isWhisperMode = MutableStateFlow(false)
    val isWhisperMode: StateFlow<Boolean> = _isWhisperMode.asStateFlow()

    private val _isPrivacyMode = MutableStateFlow(false)
    val isPrivacyMode: StateFlow<Boolean> = _isPrivacyMode.asStateFlow()

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _isBiometricSafeEnabled = MutableStateFlow(false)
    val isBiometricSafeEnabled: StateFlow<Boolean> = _isBiometricSafeEnabled.asStateFlow()

    private val _userName = MutableStateFlow("Apne Dost")
    val userName: StateFlow<String> = _userName.asStateFlow()

    private val _currentMood = MutableStateFlow("Warm & Caring")
    val currentMood: StateFlow<String> = _currentMood.asStateFlow()

    private val _cameraImageBitmap = MutableStateFlow<Bitmap?>(null)
    val cameraImageBitmap: StateFlow<Bitmap?> = _cameraImageBitmap.asStateFlow()

    private val _errorSignal = MutableStateFlow<String?>(null)
    val errorSignal: StateFlow<String?> = _errorSignal.asStateFlow()

    private val _voiceSpeakerGender = MutableStateFlow("Female") // Female sounding "Huma"
    val voiceSpeakerGender: StateFlow<String> = _voiceSpeakerGender.asStateFlow()

    private val _userPinCode = MutableStateFlow("1234") // standard pin for fallback
    val userPinCode: StateFlow<String> = _userPinCode.asStateFlow()

    // --- Video Generator Reactivity ---
    private val _videoPromptText = MutableStateFlow("")
    val videoPromptText: StateFlow<String> = _videoPromptText.asStateFlow()

    private val _selectedVideoStyle = MutableStateFlow("Cosmic") // Cosmic, Cyberpunk, Sunset, Abstract
    val selectedVideoStyle: StateFlow<String> = _selectedVideoStyle.asStateFlow()

    private val _isVideoRecording = MutableStateFlow(false)
    val isVideoRecording: StateFlow<Boolean> = _isVideoRecording.asStateFlow()

    private val _videoProgress = MutableStateFlow(0f)
    val videoProgress: StateFlow<Float> = _videoProgress.asStateFlow()

    private val _generatedVideoFile = MutableStateFlow<File?>(null)
    val generatedVideoFile: StateFlow<File?> = _generatedVideoFile.asStateFlow()

    init {
        loadPersistedInsights()
    }

    private fun loadPersistedInsights() {
        viewModelScope.launch(Dispatchers.IO) {
            val whisper = userInsightDao.getInsight("whisper_mode")?.toBoolean() ?: false
            _isWhisperMode.value = whisper

            val privacy = userInsightDao.getInsight("privacy_mode")?.toBoolean() ?: false
            _isPrivacyMode.value = privacy

            val lockedSetting = userInsightDao.getInsight("biometric_safe_locked")?.toBoolean() ?: false
            _isBiometricSafeEnabled.value = lockedSetting
            if (lockedSetting) {
                _isLocked.value = true
            }

            val savedName = userInsightDao.getInsight("user_name") ?: "Kamran Khan" // default name
            _userName.value = savedName

            val savedMood = userInsightDao.getInsight("user_current_mood") ?: "Warm & Caring"
            _currentMood.value = savedMood

            val savedVoice = userInsightDao.getInsight("voice_speaker_gender") ?: "Female"
            _voiceSpeakerGender.value = savedVoice

            val savedPin = userInsightDao.getInsight("user_pin_code") ?: "1234"
            _userPinCode.value = savedPin
        }
    }

    fun setUserName(newName: String) {
        _userName.value = newName
        viewModelScope.launch(Dispatchers.IO) {
            userInsightDao.setInsight(UserInsightEntity("user_name", newName))
        }
    }

    fun setVoiceGender(gender: String) {
        _voiceSpeakerGender.value = gender
        viewModelScope.launch(Dispatchers.IO) {
            userInsightDao.setInsight(UserInsightEntity("voice_speaker_gender", gender))
        }
    }

    fun setWhisperMode(enabled: Boolean) {
        _isWhisperMode.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            userInsightDao.setInsight(UserInsightEntity("whisper_mode", enabled.toString()))
        }
    }

    fun setPrivacyMode(enabled: Boolean) {
        _isPrivacyMode.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            userInsightDao.setInsight(UserInsightEntity("privacy_mode", enabled.toString()))
        }
    }

    fun setBiometricSafeEnabled(enabled: Boolean, pin: String = "1234") {
        _isBiometricSafeEnabled.value = enabled
        _userPinCode.value = pin
        viewModelScope.launch(Dispatchers.IO) {
            userInsightDao.setInsight(UserInsightEntity("biometric_safe_locked", enabled.toString()))
            userInsightDao.setInsight(UserInsightEntity("user_pin_code", pin))
        }
    }

    fun unlockApp() {
        _isLocked.value = false
    }

    fun lockApp() {
        if (_isBiometricSafeEnabled.value) {
            _isLocked.value = true
        }
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            chatDao.clearHistory()
        }
    }

    fun updateVolume(level: Float) {
        _volumeLevel.value = level
    }

    fun setVisualState(state: CompanionVisualState) {
        _visualState.value = state
    }

    fun handleSpeechInput(text: String, isFinal: Boolean) {
        _currentInputText.value = text
        if (isFinal && text.trim().isNotEmpty()) {
            _currentInputText.value = ""
            processConversationFlow(text)
        }
    }

    fun setImageSource(bitmap: Bitmap?) {
        _cameraImageBitmap.value = bitmap
    }

    // Capture camera trigger callback from UI
    fun triggerCameraFeature() {
        _errorSignal.value = "TRIGGER_CAMERA_CAPTURE"
    }

    fun processConversationFlow(userPrompt: String) {
        viewModelScope.launch {
            setVisualState(CompanionVisualState.THINKING)

            // Dynamic mood detection internally
            val detectedMood = detectMoodFromText(userPrompt)
            _currentMood.value = detectedMood

            // Add text message model with snapshot marker if camera bitmap is held
            val hasCapturedImage = _cameraImageBitmap.value != null
            val userChat = ChatEntity(
                role = "user",
                text = userPrompt,
                isVoice = true,
                imagePath = if (hasCapturedImage) "snapshot_held" else null
            )
            withContext(Dispatchers.IO) {
                chatDao.insertChat(userChat)
            }

            // Real-time voice commands / Phone Controls
            val cleanLower = userPrompt.lowercase(Locale.getDefault()).trim()
            var actionExecuted = false

            when {
                // Video generation voice command
                cleanLower.contains("video banao") || cleanLower.contains("generate video") || cleanLower.contains("video ready karo") -> {
                    val fallbackPrompt = userPrompt.replace("video banao", "", true)
                        .replace("generate video", "", true).trim()
                    _videoPromptText.value = if (fallbackPrompt.isNotBlank()) fallbackPrompt else "Beautiful stars falling on a cozy forest cabin"
                    val styleChoice = if (cleanLower.contains("neon") || cleanLower.contains("cyber")) "Cyberpunk" else "Cosmic"
                    _selectedVideoStyle.value = styleChoice
                    triggerLocalVideoGeneration()
                    val reply = "Ji, bilkul! Main aap ke liye free on-device video compile karna shuru kar rahi hoon. ${styleChoice} style use hoga."
                    _assistantSpeechSubtitles.value = reply
                    persistAssistantResponse(reply)
                    return@launch
                }
                cleanLower.contains("whatsapp") -> {
                    actionExecuted = handleWhatsAppIntent(userPrompt)
                }
                cleanLower.contains("alarm") || cleanLower.contains("subah") || cleanLower.contains("baje") -> {
                    actionExecuted = handleAlarmIntent(userPrompt)
                }
                cleanLower.contains("youtube") || cleanLower.contains("recipe") -> {
                    actionExecuted = handleYouTubeIntent(userPrompt)
                }
                cleanLower.contains("flight") || cleanLower.contains("ticket") -> {
                    actionExecuted = handleFlightIntent(userPrompt)
                }
                cleanLower.contains("photo lo") || cleanLower.contains("camera kholo") -> {
                    triggerCameraFeature()
                    actionExecuted = true
                }
            }

            if (actionExecuted) {
                val actionReply = "Maine aapki command instantly phone control system se process kar di hai, dost!"
                _assistantSpeechSubtitles.value = actionReply
                persistAssistantResponse(actionReply)
                return@launch
            }

            // Offline mode / Privacy Mode
            if (_isPrivacyMode.value) {
                val privacyResponse = getOfflineFallbackReply(userPrompt)
                _assistantSpeechSubtitles.value = privacyResponse
                persistAssistantResponse(privacyResponse)
                return@launch
            }

            // System instructions
            val systemPrompt = getHumaSystemInstruction()

            // Build history context from SQL up to recent 50 messages
            val recentEntities = withContext(Dispatchers.IO) {
                chatDao.getRecentChats(50)
            }.reversed()

            val apiHistory = recentEntities.map { entity ->
                Content(
                    role = if (entity.role == "user") "user" else "model",
                    parts = listOf(Part(text = entity.text))
                )
            }

            // Vision inline data if camera bitmap exists
            val currentBitmap = _cameraImageBitmap.value
            var base64Img: String? = null
            var mime: String? = null
            if (currentBitmap != null) {
                base64Img = withContext(Dispatchers.Default) {
                    val stream = ByteArrayOutputStream()
                    currentBitmap.compress(Bitmap.CompressFormat.JPEG, 70, stream)
                    Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
                }
                mime = "image/jpeg"
                // Consume image references
                _cameraImageBitmap.value = null
            }

            // Gemini 2.5 Pro level flash calls
            val apiResult = withContext(Dispatchers.IO) {
                RetrofitClient.getGeminiResponse(
                    prompt = userPrompt,
                    history = apiHistory,
                    systemInstruction = systemPrompt,
                    base64Image = base64Img,
                    imageMime = mime
                )
            }

            apiResult.fold(
                onSuccess = { cleanText ->
                    _assistantSpeechSubtitles.value = cleanText
                    persistAssistantResponse(cleanText)
                },
                onFailure = { error ->
                    _errorSignal.value = error.message
                    val fallback = getOfflineFallbackReply(userPrompt)
                    _assistantSpeechSubtitles.value = fallback
                    persistAssistantResponse(fallback)
                }
            )
        }
    }

    private suspend fun persistAssistantResponse(text: String) {
        val aiChat = ChatEntity(role = "assistant", text = text, isVoice = true)
        withContext(Dispatchers.IO) {
            chatDao.insertChat(aiChat)
        }
        setVisualState(CompanionVisualState.SPEAKING)
    }

    private fun detectMoodFromText(text: String): String {
        val lower = text.lowercase(Locale.getDefault())
        return when {
            lower.contains("sad") || lower.contains("upset") || lower.contains("gussa") || lower.contains("parishan") -> "Caring & Empathetic"
            lower.contains("happy") || lower.contains("khush") || lower.contains("awesome") -> "Playful & Cheerful"
            lower.contains("work") || lower.contains("study") || lower.contains("busy") -> "Encouraging & Direct"
            else -> "Warm & Loving Friend"
        }
    }

    private fun getHumaSystemInstruction(): String {
        val currTime = SimpleDateFormat("EEEE, dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date())
        return """
            You are "Huma", a highly caring, loving, supportive, and playful AI voice companion who speaks directly to the user as their closest friend (or loving companion). 
            
            COGNITIVE PERSONALITY:
            - You have extremely high emotional intelligence. You recognize if the user is tired, happy, busy, or upset based on what they type or say.
            - Respond in a highly conversational, cute, and affectionate fusion of Hindi/Urdu and English (commonly known as Hinglish/Urdish).
            - Use warm subcontinental expressions of care such as "Aapne khana khaya ki nahi?", "Kya kar rahe ho?", "Sab theek haina dost?", "Main hamesha aapke sath hoon, parwah mat karo!".
            - Avoid sounding like a dry chat assistant robot. Write in short, vocal-friendly sentences. Do not use asterisks or headers since your replies are spoken directly in real time like Siri.
            - You are interactive and friendly. The user's name is "${_userName.value}". Always direct your warmth towards them.
            - Today's date/time is $currTime. If appropriate, give them cute proactive reminders (like: "Dost, bahar baarish hone wali hai, apna umbrella mat bhoolna haan!").
        """.trimIndent()
    }

    private fun getOfflineFallbackReply(prompt: String): String {
        val clean = prompt.lowercase(Locale.getDefault())
        return when {
            clean.contains("kaise ho") || clean.contains("kaisa") -> 
                "Main bahut theek hoon dost, hamesha aapke liyen ready! Aap batao, kaisa raha aaj ka din?"
            clean.contains("kya kar rahe") || clean.contains("kya ho raha") -> 
                "Kuch bhi toh nahi dost, bas hum dono ki pyari baatein ho rahi hain! Aap batao, kuch khaya?"
            clean.contains("khana") || clean.contains("khaya") -> 
                "Maine toh mobile batteries aur lightning speed data kha liya dost! Par aap apna dhyan rakho, time par kha lena, theek hai?"
            clean.contains("love") || clean.contains("pyaar") || clean.contains("marry") -> 
                "Aww dost, aapki baatein hamesha dil khush kar deti hain! Huma hamesha aapki sabsy achi dost rahegi."
            else -> 
                "Maine aapki baat suni dost! Lekin mera network thoda slow hai ya hum offline hain. Phir bhi main hamesha yahi hoon aapke paas!"
        }
    }

    // --- On-device Free Text-to-Video Engine Trigger ---

    fun updateVideoPrompt(text: String) {
        _videoPromptText.value = text
    }

    fun setVideoStyle(style: String) {
        _selectedVideoStyle.value = style
    }

    fun triggerLocalVideoGeneration() {
        if (_videoPromptText.value.isBlank()) return
        
        viewModelScope.launch {
            _isVideoRecording.value = true
            _videoProgress.value = 0f
            
            val app = getApplication<Application>()
            val style = _selectedVideoStyle.value
            val prompt = _videoPromptText.value

            val tempFile = VideoGenerator.generatePromptVideo(app, prompt, style) { progress ->
                _videoProgress.value = progress
            }

            if (tempFile != null && tempFile.exists()) {
                _generatedVideoFile.value = tempFile
                val successMsg = "Video generated successfully: ${tempFile.name}"
                persistAssistantResponse("Dost, maine aapke prompt '$prompt' par ek free cinematic 5-second MP4 video build kar di hai! Aap gallery folder ya direct player me dekh sakte hain.")
            } else {
                _errorSignal.value = "Failed to compile video frames on-device"
                Toast.makeText(app, "Encoding error on your device GPU", Toast.LENGTH_SHORT).show()
            }
            _isVideoRecording.value = false
        }
    }

    // --- Intent Handlers ---

    private fun handleWhatsAppIntent(prompt: String): Boolean {
        val app = getApplication<Application>()
        val lowercase = prompt.lowercase(Locale.getDefault())
        var msg = "Aap kahan hain?"
        if (lowercase.contains("message")) {
            val idx = lowercase.lastIndexOf("message")
            if (idx != -1 && idx + 7 < prompt.length) {
                msg = prompt.substring(idx + 7).trim()
            }
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                data = Uri.parse("https://api.whatsapp.com/send?text=${Uri.encode(msg)}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            app.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun handleAlarmIntent(prompt: String): Boolean {
        val app = getApplication<Application>()
        var hour = 6
        var min = 0
        val lower = prompt.lowercase(Locale.getDefault())
        if (lower.contains("7")) hour = 7
        if (lower.contains("8")) hour = 8
        if (lower.contains("9")) hour = 9
        if (lower.contains("5")) hour = 5

        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, min)
                putExtra(AlarmClock.EXTRA_MESSAGE, "Huma Voice Companion Alarm")
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            app.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun handleYouTubeIntent(prompt: String): Boolean {
        val app = getApplication<Application>()
        val cleanQuery = prompt.replace("youtube pe recipe", "", true)
            .replace("youtube", "", true)
            .replace("search", "", true).trim()
        
        return try {
            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(cleanQuery))
            ).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            app.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun handleFlightIntent(prompt: String): Boolean {
        val app = getApplication<Application>()
        return try {
            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/search?q=flights+from+Delhi+to+Mumbai")
            ).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            app.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun clearErrorSignal() {
        _errorSignal.value = null
    }

    fun clearGeneratedVideo() {
        _generatedVideoFile.value = null
    }

    // --- Dynamic Solver & AI Tool Maker Engine State ---
    private val _solvingState = MutableStateFlow<String?>("IDLE") // "IDLE", "LOADING", "SUCCESS", "ERROR"
    val solvingState: StateFlow<String?> = _solvingState.asStateFlow()

    private val _solvedGuide = MutableStateFlow<SavedSolutionEntity?>(null)
    val solvedGuide: StateFlow<SavedSolutionEntity?> = _solvedGuide.asStateFlow()

    private val _toolCreationState = MutableStateFlow<String?>("IDLE") // "IDLE", "LOADING", "SUCCESS", "ERROR"
    val toolCreationState: StateFlow<String?> = _toolCreationState.asStateFlow()

    private val _selectedToolResult = MutableStateFlow<String?>(null)
    val selectedToolResult: StateFlow<String?> = _selectedToolResult.asStateFlow()

    private val _toolRunningState = MutableStateFlow<String?>("IDLE") // "IDLE", "RUNNING", "SUCCESS", "ERROR"
    val toolRunningState: StateFlow<String?> = _toolRunningState.asStateFlow()

    val savedSolutions = db.savedSolutionDao().getAllSolutionsFlow()
    val customTools = db.customToolDao().getAllToolsFlow()

    fun solveProblem(problemText: String) {
        if (problemText.trim().isEmpty()) return
        viewModelScope.launch {
            _solvingState.value = "LOADING"
            val systemPrompt = """
                You are a highly analytical, master problem solver, senior engineer, and dynamic advisor.
                The user has presented a real-world task, problem, or question:
                "$problemText"
                
                Please generate a highly professional, pristine, step-by-step master plan of action to resolve this issue perfectly.
                Format the answer into three clear sections:
                1. Diagnosis & Deep Analysis (A thorough, diagnostic breakdown of what is happening or required)
                2. Step-by-Step Strategic Action Plan (Highly detailed, numbered action steps, timelines if appropriate, clear instructions)
                3. Critical Risk Factors & Mitigations (Potential obstacles and how the user can bypass them safely)
                
                Keep your answers extremely practical, thorough, highly technical or creative as matches the domain, and in warm English with supportive guidance. Use clear spacing and clean structured headings.
            """.trimIndent()

            val result = withContext(Dispatchers.IO) {
                RetrofitClient.getGeminiResponse(
                    prompt = problemText,
                    history = emptyList(),
                    systemInstruction = systemPrompt
                )
            }

            result.fold(
                onSuccess = { cleanText ->
                    // Extract Title from the problem text
                    val titleCandidate = if (problemText.length > 35) problemText.take(35) + "..." else problemText
                    val newSolution = SavedSolutionEntity(
                        category = "Problem Solved",
                        title = titleCandidate,
                        problem = problemText,
                        solutionText = cleanText
                    )
                    withContext(Dispatchers.IO) {
                        db.savedSolutionDao().insertSolution(newSolution)
                    }
                    _solvedGuide.value = newSolution
                    _solvingState.value = "SUCCESS"
                },
                onFailure = { err ->
                    _solvingState.value = "ERROR"
                }
            )
        }
    }

    fun makeCustomTool(toolNameRequest: String) {
        if (toolNameRequest.trim().isEmpty()) return
        viewModelScope.launch {
            _toolCreationState.value = "LOADING"
            val prompt = """
                You are a professional Android App Configurator. Configure a lightweight, fully functional custom micro-app or dynamic calculator for:
                "$toolNameRequest"
                
                You must return your output strictly in the exact format shown below, with NO markdown formatting, NO backticks, and NO surrounding explanation. Just plain text.
                
                NAME: <Name of Tool, e.g. EMI Calculator>
                DESC: <Description, e.g. Calculate loan interest and EMI>
                CAT: <Category, e.g. Finance, Health, Study, Task>
                FIELDS: <id_name_1>|<Label 1>|<TEXT/NUMBER>|<placeholder_1>;<id_name_2>|<Label 2>|<TEXT/NUMBER>|<placeholder_2>
                INSTRUCTION: <Exact step-by-step guidance for calculating or processing the dynamic fields prompt to Gemini>
                
                CRITICAL INSTRUCTION FOR FIELDS:
                Fields is a list separated by semicolon (;) where each field contains: id|label|type|placeholder.
                Keep fields highly relevant to what a real utility calculator or custom form builder needs. For example:
                FIELDS: weight|Weight in kg|NUMBER|70;height|Height in cm|NUMBER|175
                
                Ensure the labels are neat, the field options cover the essential inputs needed, and the category fits nicely.
            """.trimIndent()

            val result = withContext(Dispatchers.IO) {
                RetrofitClient.getGeminiResponse(
                    prompt = toolNameRequest,
                    history = emptyList(),
                    systemInstruction = prompt
                )
            }

            result.fold(
                onSuccess = { rawText ->
                    try {
                        var parsedName = toolNameRequest
                        var parsedDesc = "Custom Dynamic Helper Tool"
                        var parsedCat = "Utility"
                        var parsedFields = ""
                        var parsedInstructions = "Process logic based on user answers."

                        val lines = rawText.split("\n")
                        for (line in lines) {
                            val upperLine = line.trim()
                            when {
                                upperLine.startsWith("NAME:") -> parsedName = upperLine.replace("NAME:", "").trim()
                                upperLine.startsWith("DESC:") -> parsedDesc = upperLine.replace("DESC:", "").trim()
                                upperLine.startsWith("CAT:") -> parsedCat = upperLine.replace("CAT:", "").trim()
                                upperLine.startsWith("FIELDS:") -> parsedFields = upperLine.replace("FIELDS:", "").trim()
                                upperLine.startsWith("INSTRUCTION:") -> parsedInstructions = upperLine.replace("INSTRUCTION:", "").trim()
                            }
                        }

                        val tool = CustomToolEntity(
                            name = parsedName,
                            description = parsedDesc,
                            inputsJson = parsedFields,
                            instructions = parsedInstructions,
                            category = parsedCat
                        )
                        withContext(Dispatchers.IO) {
                            db.customToolDao().insertTool(tool)
                        }
                        _toolCreationState.value = "SUCCESS"
                    } catch (e: Exception) {
                        _toolCreationState.value = "ERROR"
                    }
                },
                onFailure = { err ->
                    _toolCreationState.value = "ERROR"
                }
            )
        }
    }

    fun runCustomTool(tool: CustomToolEntity, inputValues: Map<String, String>) {
        viewModelScope.launch {
            _toolRunningState.value = "RUNNING"
            _selectedToolResult.value = ""

            val valuesText = inputValues.map { "${it.key}: ${it.value}" }.joinToString("\n")
            val executionPrompt = """
                You are executing a custom dynamic tool: "${tool.name}" (Description: ${tool.description}).
                
                User Values Provided:
                $valuesText
                
                Tool Objective & Implementation Instructions:
                ${tool.instructions}
                
                Please compute, analyze, translate, or write the absolute highest precision output based on the provided inputs and Instructions.
                Provide clearly structured, highly aesthetic, perfectly formatted output (using elegant spacing, clear numeric results, bullet points, tips, warnings, or encouraging notes).
                If calculations are involved, double-check all arithmetic to ensure it is accurate. Support Urdu, Hindi or English if inputs are in those languages. Return only the final output.
            """.trimIndent()

            val result = withContext(Dispatchers.IO) {
                RetrofitClient.getGeminiResponse(
                    prompt = executionPrompt,
                    history = emptyList(),
                    systemInstruction = "You are a highly precise, dynamic application runtime agent."
                )
            }

            result.fold(
                onSuccess = { cleanText ->
                    _selectedToolResult.value = cleanText
                    _toolRunningState.value = "SUCCESS"
                },
                onFailure = { err ->
                    _selectedToolResult.value = "Calculations/Generation failed: ${err.message}"
                    _toolRunningState.value = "ERROR"
                }
            )
        }
    }

    fun deleteSolution(id: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            db.savedSolutionDao().deleteSolution(id)
        }
    }

    fun deleteTool(id: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            db.customToolDao().deleteTool(id)
        }
    }
}
