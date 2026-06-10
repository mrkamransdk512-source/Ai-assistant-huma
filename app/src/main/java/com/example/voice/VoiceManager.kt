package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

class VoiceManager(private val context: Context, private val onResult: (String) -> Unit) {

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null

    // Reactive states
    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking

    private val _rmsDb = MutableStateFlow(0f) // For live voice wave amplitude animations!
    val rmsDb: StateFlow<Float> = _rmsDb

    private val _ttsCompleted = MutableStateFlow(false)
    val ttsCompleted: StateFlow<Boolean> = _ttsCompleted

    private var selectedLanguage = Locale("en", "IN") // Native Indian English as default

    init {
        initializeTts()
    }

    private fun initializeTts() {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = tts?.setLanguage(selectedLanguage)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Log.e("VoiceManager", "Language pack not supported, falling back to US English")
                    tts?.setLanguage(Locale.US)
                }
                setupTtsListener()
            } else {
                Log.e("VoiceManager", "TTS Initialization failed")
            }
        }
    }

    private fun setupTtsListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _isSpeaking.value = true
                _ttsCompleted.value = false
            }

            override fun onDone(utteranceId: String?) {
                _isSpeaking.value = false
                _ttsCompleted.value = true
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _isSpeaking.value = false
            }
        })
    }

    fun speak(text: String, whisperQuiet: Boolean) {
        if (whisperQuiet) {
            // Whisper quiet mode - vibrate instead of speaking!
            _isSpeaking.value = true
            _ttsCompleted.value = false
            triggerVibration(200L)
            _isSpeaking.value = false
            _ttsCompleted.value = true
            return
        }

        stopTts() // stop any active speech first
        val utteranceId = System.currentTimeMillis().toString()
        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
        }
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
    }

    fun stopTts() {
        if (tts?.isSpeaking == true) {
            tts?.stop()
        }
        _isSpeaking.value = false
    }

    fun startListening() {
        stopTts() // Ensure TTS stops before listening to prevent self-echoing
        _isListening.value = true
        _rmsDb.value = 0f

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, selectedLanguage.language)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }

        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    Log.d("VoiceManager", "Ready for speech")
                }

                override fun onBeginningOfSpeech() {
                    Log.d("VoiceManager", "Speech started")
                }

                override fun onRmsChanged(rmsdB: Float) {
                    _rmsDb.value = rmsdB
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    _isListening.value = false
                }

                override fun onError(error: Int) {
                    _isListening.value = false
                    _rmsDb.value = 0f
                    val errorMsg = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                        SpeechRecognizer.ERROR_CLIENT -> "Client side error"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permissions missing"
                        SpeechRecognizer.ERROR_NETWORK -> "Network connection error"
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout"
                        SpeechRecognizer.ERROR_NO_MATCH -> "No voice match"
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice system busy"
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected"
                        else -> "Speech error: $error"
                    }
                    Log.e("VoiceManager", errorMsg)
                }

                override fun onResults(results: Bundle?) {
                    _isListening.value = false
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    if (!matches.isNullOrEmpty()) {
                        val speechText = matches[0]
                        onResult(speechText)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    // Update current partial results if needed
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            startListening(intent)
        }
    }

    fun stopListening() {
        speechRecognizer?.stopListening()
        _isListening.value = false
    }

    fun changeAccent(locale: Locale) {
        selectedLanguage = locale
        tts?.setLanguage(locale)
    }

    private fun triggerVibration(duration: Long) {
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
        if (vibrator != null && vibrator.hasVibrator()) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                vibrator.vibrate(android.os.VibrationEffect.createOneShot(duration, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(duration)
            }
        }
    }

    fun release() {
        speechRecognizer?.destroy()
        tts?.shutdown()
    }
}
