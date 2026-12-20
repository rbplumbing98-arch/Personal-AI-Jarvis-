package com.jarvis.assistant

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class VoiceInput(
    private val ctx: Context,
    private val onText: (String) -> Unit,
    private val onListening: (Boolean) -> Unit,
    private val onFail: (String) -> Unit
) {
    private var rec: SpeechRecognizer? = null
    private var retryingNetwork = false
    private var stopped = false

    fun start() {
        stopped = false
        retryingNetwork = false
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            onListening(false)
            onFail("No Android speech-recognition service is enabled. Enable Google Speech Services or another voice input service in Android Settings.")
            return
        }
        startRecognizer(preferOffline = !isOnline())
    }

    private fun startRecognizer(preferOffline: Boolean) {
        if (stopped) return
        destroyRecognizer()
        val recognizer = try {
            if (preferOffline && Build.VERSION.SDK_INT >= 31 &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
            } else {
                SpeechRecognizer.createSpeechRecognizer(ctx)
            }
        } catch (_: Exception) {
            SpeechRecognizer.createSpeechRecognizer(ctx)
        }
        rec = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { onListening(true) }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onResults(results: Bundle?) {
                onListening(false)
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (spoken.isNullOrBlank()) onFail("I did not catch that, sir. Please try again.")
                else onText(spoken)
                destroyRecognizer()
            }

            override fun onError(error: Int) {
                onListening(false)
                // Some Android speech services disconnect when asked for offline recognition
                // without a downloaded language pack. Retry once through the online service.
                if (!retryingNetwork && isOnline() &&
                    (error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED ||
                     error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                     error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)) {
                    retryingNetwork = true
                    startRecognizer(preferOffline = false)
                    return
                }
                destroyRecognizer()
                val message = when (error) {
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                    SpeechRecognizer.ERROR_SERVER, SpeechRecognizer.ERROR_SERVER_DISCONNECTED ->
                        "Android speech service disconnected (code $error). Check your connection, then try the microphone again."
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        "I did not catch that, sir. Please speak again."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        "Microphone permission is required. Allow it in Android App permissions."
                    SpeechRecognizer.ERROR_AUDIO ->
                        "I could not access the microphone. Close other apps using it and try again."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                        "Android speech service is busy. Wait a moment and try again."
                    SpeechRecognizer.ERROR_CLIENT ->
                        "Android speech recognition stopped. Tap the microphone again."
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                        "English (UK) speech recognition is not installed or supported. Install an English speech pack in your Android speech-recognition settings."
                    else -> "Voice input failed (code $error). Check that a speech-recognition service and English language pack are installed."
                }
                onFail(message)
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-GB")
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-GB")
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        try {
            recognizer.startListening(intent)
        } catch (_: Exception) {
            destroyRecognizer()
            onListening(false)
            onFail("Could not start Android voice input. Check microphone permission and the installed speech service.")
        }
    }

    private fun isOnline(): Boolean {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun destroyRecognizer() {
        try { rec?.cancel() } catch (_: Exception) {}
        try { rec?.destroy() } catch (_: Exception) {}
        rec = null
    }

    fun stop() {
        stopped = true
        onListening(false)
        destroyRecognizer()
    }
}
