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

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)

        // Use the assistant-session launch API rather than a background
        // application startActivity() call, which Android may block.
        val launch = Intent(appContext, MainActivity::class.java)
            .putExtra("friday_voice_assist", true)

        startVoiceActivity(launch)
        hide()
    }
}
