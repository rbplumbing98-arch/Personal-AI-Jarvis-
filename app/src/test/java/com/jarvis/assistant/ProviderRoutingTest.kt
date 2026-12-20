package com.jarvis.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue\nimport org.junit.Assert.assertFalse
import org.junit.Test

class ProviderRoutingTest {
    @Test fun hybridStartsWithQwenThenUsesBackups() {
        assertEquals(listOf("qwen", "nvidia", "anthropic"), ProviderRouting.candidates("hybrid", "nvidia"))
    }
    @Test fun explicitProviderIsTriedFirstWithoutDuplicates() {
        assertEquals(listOf("anthropic", "qwen", "nvidia"), ProviderRouting.candidates("anthropic", "qwen"))
    }
    @Test fun offlineModeNeverSelectsCloudRouting() {
        assertTrue(ProviderRouting.isOfflineOnly("local"))
        assertTrue(!ProviderRouting.isOfflineOnly("hybrid"))
        assertTrue(!ProviderRouting.isOfflineOnly("qwen"))
    }
    @Test fun localModePrefersInstalledModelAndUsesSelectedOnlineFallback() {
        assertTrue(ProviderRouting.shouldPreferLocal("local", true))
        assertEquals(listOf("nvidia", "qwen", "anthropic"), ProviderRouting.candidates("local", "nvidia"))
    }
}