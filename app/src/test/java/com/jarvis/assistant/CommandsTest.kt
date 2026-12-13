package com.jarvis.assistant

import org.junit.Assert.*
import org.junit.Test

class CommandsTest {
    @Test fun reminders() {
        assertEquals(Commands.Reminder(16, 0, "call the supplier"), Commands.reminder("remind me at 4 to call the supplier", 12, 0))
        assertEquals(Commands.Reminder(9, 30, "buy paint"), Commands.reminder("remind me to buy paint at 9:30 a.m.", 12, 0))
        assertNull(Commands.reminder("remind me to buy paint", 12, 0))
    }
    @Test fun searchAndTime() {
        assertEquals("waterproofing", Commands.search("google waterproofing"))
        assertTrue(Commands.isTimeQuestion("what time is it"))
        assertFalse(Commands.isTimeQuestion("time in london"))
    }
}
