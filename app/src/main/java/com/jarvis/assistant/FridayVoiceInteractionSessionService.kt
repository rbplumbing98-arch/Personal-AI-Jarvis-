package com.jarvis.assistant

import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService

/** Creates the assistant session requested by Android when the user invokes Friday. */
class FridayVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession =
        FridayVoiceInteractionSession(this)
}

private class FridayVoiceInteractionSession(
    context: android.content.Context
) : VoiceInteractionSession(context) {
    private val appContext = context.applicationContext

    override fun onPrepareShow(args: Bundle?, showFlags: Int) {
        super.onPrepareShow(args, showFlags)
        // Friday uses its own full-screen activity for the assistant interface.
        // Suppress the empty default session window to avoid a flash.
        setUiEnabled(false)
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)

        val launch = Intent(appContext, MainActivity::class.java)
            .putExtra("friday_voice_assist", true)

        // Android 8+ assistant-activity API places Friday above the current app
        // without the transient voice-session window used by startVoiceActivity.
        startAssistantActivity(launch)
    }
}
