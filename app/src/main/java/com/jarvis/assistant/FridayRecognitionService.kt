package com.jarvis.assistant

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

/**
 * Compatibility recognizer declaration required by VoiceInteractionService metadata.
 * Android 12+ handles assistant speech recognition independently; Friday's Android UI
 * uses its existing speech-input flow. Older Android versions receive a clear error
 * rather than a recognizer that hangs indefinitely.
 */
class FridayRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent, listener: Callback) {
        listener.error(SpeechRecognizer.ERROR_NOT_AVAILABLE)
    }

    override fun onStopListening(listener: Callback) {
        listener.error(SpeechRecognizer.ERROR_NOT_AVAILABLE)
    }

    override fun onCancel(listener: Callback) {
        listener.error(SpeechRecognizer.ERROR_CLIENT)
    }
}
