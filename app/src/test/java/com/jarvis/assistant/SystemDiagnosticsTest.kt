package com.jarvis.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class SystemDiagnosticsTest {
    @Test fun fullyConfiguredDeviceStillRequiresLiveOnlineVoiceTest() {
        val checks = SystemDiagnostics.evaluate(SystemDiagnostics.Inputs(true, true, true, true, true, true, true))
        assertEquals(6, checks.size)
        assertEquals(SystemDiagnostics.State.WARN, SystemDiagnostics.overall(checks))
    }
    @Test fun missingBrainAndOfflineVoiceFailsReadiness() {
        val checks = SystemDiagnostics.evaluate(SystemDiagnostics.Inputs(false, false, false, false, false, false, false))
        assertEquals(SystemDiagnostics.State.FAIL, SystemDiagnostics.overall(checks))
        assertEquals(SystemDiagnostics.State.FAIL, checks.first().state)
        assertEquals(SystemDiagnostics.State.FAIL, checks[3].state)
    }
    @Test fun optionalNotificationAccessOnlyWarns() {
        val checks = SystemDiagnostics.evaluate(SystemDiagnostics.Inputs(true, true, true, false, true, true, false))
        assertEquals(SystemDiagnostics.State.WARN, checks.last().state)
        assertEquals(SystemDiagnostics.State.WARN, SystemDiagnostics.overall(checks))
    }
}