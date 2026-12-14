package com.jarvis.assistant

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/** Listens for "Jarvis" while the app is on screen. */
class WakeWord(private val ctx: Context, private val canListen: () -> Boolean, private val onWake: (String) -> Unit) : RecognitionListener {
    private val handler = Handler(Looper.getMainLooper())
    private var rec: SpeechRecognizer? = null
    private var running = false
    private val loop = Runnable { listen() }

    fun start() { running = true; next(800) }

    fun stop() {
        running = false
        handler.removeCallbacks(loop)
        rec?.destroy()
        rec = null
    }

    /** Free the microphone for a few seconds so normal listening can start. */
    fun hold() {
        if (!running) return
        stop()
        running = true
        next(4000)
    }

    private fun next(delay: Long) {
        handler.removeCallbacks(loop)
        if (running) handler.postDelayed(loop, delay)
    }

    private fun listen() {
        val allowed = ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!allowed || !canListen() || !SpeechRecognizer.isRecognitionAvailable(ctx)) return next(1500)
        rec?.destroy()
        rec = SpeechRecognizer.createSpeechRecognizer(ctx).also {
            it.setRecognitionListener(this)
            it.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM))
        }
    }

    override fun onResults(results: Bundle?) {
        val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
        val match = Regex("\\bjarvis\\b", RegexOption.IGNORE_CASE).find(heard)
        next(1500)
        if (match != null && canListen()) onWake(heard.substring(match.range.last + 1).trim(' ', ',', '.'))
    }

    override fun onError(error: Int) {
        next(if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) 700 else 5000)
    }

    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onPartialResults(partialResults: Bundle?) {}
    override fun onEvent(eventType: Int, params: Bundle?) {}
}

