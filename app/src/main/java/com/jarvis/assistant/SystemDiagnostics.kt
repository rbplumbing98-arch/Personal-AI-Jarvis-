package com.jarvis.assistant

/** Pure diagnostic rules so readiness reporting can be unit-tested without Android hardware. */
internal object SystemDiagnostics {
    enum class State { PASS, WARN, FAIL }
    data class Check(val name: String, val state: State, val detail: String)
    data class Inputs(val networkValidated: Boolean, val onlineAiConfigured: Boolean, val localModelValid: Boolean, val onlineVoiceConfigured: Boolean, val offlineVoiceReady: Boolean, val microphonePermission: Boolean, val notificationAccess: Boolean)
    fun evaluate(input: Inputs): List<Check> = listOf(
        Check("AI brain", if (input.onlineAiConfigured || input.localModelValid) State.PASS else State.FAIL, when {
            input.onlineAiConfigured && input.localModelValid -> "Online provider and local model available"
            input.onlineAiConfigured -> "Online provider configured; local model not verified"
            input.localModelValid -> "Local model available; no online provider configured"
            else -> "No configured online provider or valid local model"
        }),
        Check("Network", if (input.networkValidated) State.PASS else State.WARN, if (input.networkValidated) "Validated internet connection" else "Offline or internet not validated"),
        Check("Online voice", State.WARN, if (input.onlineVoiceConfigured) "Credentials configured; provider quota and playback require a live test" else "Not configured; automatic speech requires an installed offline voice"),
        Check("Offline voice", if (input.offlineVoiceReady) State.PASS else State.FAIL, if (input.offlineVoiceReady) "Installed local speech engine ready" else "No verified installed local English voice"),
        Check("Microphone", if (input.microphonePermission) State.PASS else State.FAIL, if (input.microphonePermission) "Microphone permission granted" else "Microphone permission not granted"),
        Check("Notifications", if (input.notificationAccess) State.PASS else State.WARN, if (input.notificationAccess) "Notification access granted" else "Optional: enable notification access to read messages")
    )
    fun overall(checks: List<Check>): State = when {
        checks.any { it.state == State.FAIL } -> State.FAIL
        checks.any { it.state == State.WARN } -> State.WARN
        else -> State.PASS
    }
}