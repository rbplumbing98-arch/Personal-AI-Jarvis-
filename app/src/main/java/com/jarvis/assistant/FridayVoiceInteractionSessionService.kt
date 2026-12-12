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

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)

        // Launch through Android's assistant session API. A normal application
        // startActivity() call from this background service can be blocked by
        // Android's background-activity launch restrictions.
        val launch = Intent(context, MainActivity::class.java)
            .putExtra("friday_voice_assist", true)

        startVoiceActivity(launch)
        hide()
    }
}
