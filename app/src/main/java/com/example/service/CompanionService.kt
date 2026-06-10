package com.example.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale

class CompanionVoiceManager(
    private val context: Context,
    private val onSpeechVolumeChanged: (Float) -> Unit,
    private val onSpeechPartialResult: (String) -> Unit,
    private val onSpeechFinalResult: (String) -> Unit,
    private val onSpeechError: (String) -> Unit,
    private val onTtsSpeakingStarted: () -> Unit,
    private val onTtsSpeakingFinished: () -> Unit
) {
    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var isTtsInitialized = false
    private var isWhisperMode = false

    private val vibrator: Vibrator by lazy {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    init {
        initializeTts()
        initializeSpeechRecognizer()
    }

    fun setWhisperMode(whisper: Boolean) {
        this.isWhisperMode = whisper
        if (whisper) {
            stopTts()
        }
    }

    private fun initializeTts() {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isTtsInitialized = true
                
                // Try Indian English accent for natural subcontinental flavor
                val indianLocale = Locale("en", "IN")
                val result = tts?.setLanguage(indianLocale)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    // Fallback to standard English
                    tts?.setLanguage(Locale.US)
                }

                tts?.setSpeechRate(0.95f) // Warm, friendly, conversational pace
                tts?.setPitch(1.0f)

                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        onTtsSpeakingStarted()
                    }

                    override fun onDone(utteranceId: String?) {
                        onTtsSpeakingFinished()
                    }

                    @Deprecated("Deprecated in Java", ReplaceWith("onSpeechError(error.toString())"))
                    override fun onError(utteranceId: String?) {
                        onTtsSpeakingFinished()
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        onTtsSpeakingFinished()
                        super.onError(utteranceId, errorCode)
                    }
                })
            } else {
                Log.e("VoiceManager", "TTS initialization failed")
            }
        }
    }

    private fun initializeSpeechRecognizer() {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    vibrate(100) // gentle buzz
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    // map RMS dB to float 0.0 - 1.0 for UI visual equalizer ripples
                    val volume = ((rmsdB + 2f) / 15f).coerceIn(0.0f, 1.0f)
                    onSpeechVolumeChanged(volume)
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    val errorMessage = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                        SpeechRecognizer.ERROR_CLIENT -> "Client error"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permission missing"
                        SpeechRecognizer.ERROR_NETWORK -> "Network error"
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout"
                        SpeechRecognizer.ERROR_NO_MATCH -> "No match/Silent"
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Service busy"
                        SpeechRecognizer.ERROR_SERVER -> "Server error"
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Speech timeout. Tap to retry."
                        else -> "Unknown speech error code: $error"
                    }
                    onSpeechError(errorMessage)
                    vibrate(intArrayOf(0, 100, 50, 100)) // double short vibrations for error warning
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    if (!matches.isNullOrEmpty()) {
                        val query = matches[0]
                        onSpeechFinalResult(query)
                    } else {
                        onSpeechError("No speech detected.")
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    if (!matches.isNullOrEmpty()) {
                        onSpeechPartialResult(matches[0])
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
    }

    fun speak(text: String) {
        if (isWhisperMode) {
            // In Whisper Quiet mode: do check-points with physical vibrations
            vibrate(100)
            // Skip TTS but call start/finish hooks so UI renders chat details
            onTtsSpeakingStarted()
            // We can delay slightly to emulate reading speed
            Thread {
                val delayTime = (text.length * 40L).coerceIn(1000L, 4000L)
                Thread.sleep(delayTime)
                onTtsSpeakingFinished()
            }.start()
            return
        }

        if (isTtsInitialized && tts != null) {
            tts?.stop()
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "KAMRAN_TTS_ID")
        }
    }

    fun startListening() {
        // Cut off TTS speaking immediately if user interrupts
        stopTts()

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            // Request subcontinental speech variants if available
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_SUPPORTED_LANGUAGES, "en-IN")
        }

        try {
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            onSpeechError("Speech Recognizer failed to start: ${e.localizedMessage}")
        }
    }

    fun stopListening() {
        speechRecognizer?.stopListening()
    }

    fun stopTts() {
        if (tts != null && tts?.isSpeaking == true) {
            tts?.stop()
            onTtsSpeakingFinished()
        }
    }

    fun vibrate(durationMs: Int) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(durationMs.toLong(), VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(durationMs.toLong())
        }
    }

    fun vibrate(pattern: IntArray) {
        val longPattern = pattern.map { it.toLong() }.toLongArray()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(longPattern, -1))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(longPattern, -1)
        }
    }

    fun destroy() {
        tts?.stop()
        tts?.shutdown()
        speechRecognizer?.destroy()
    }
}
