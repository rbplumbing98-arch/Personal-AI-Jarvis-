package com.jarvis.assistant

/** Pure voice-command parsing so it can be unit tested. */
object Commands {
    data class Reminder(val hour: Int, val minute: Int, val text: String) {
        fun clock() = "%d:%02d".format(hour, minute)
    }

    private const val TIME = """(\d{1,2})(?:[:h](\d{2}))?\s*(a\.?m\.?|p\.?m\.?)?"""
    private val timeFirst = Regex("""^remind me at $TIME to (.+)$""")
    private val timeLast = Regex("""^remind me to (.+) at $TIME$""")

    fun reminder(l: String, nowHour: Int, nowMinute: Int): Reminder? {
        timeFirst.find(l.trim())?.destructured?.let { (h, m, ap, text) -> return build(h, m, ap, text.trimEnd('.', '!', '?'), nowHour, nowMinute) }
        timeLast.find(l.trim())?.destructured?.let { (text, h, m, ap) -> return build(h, m, ap, text, nowHour, nowMinute) }
        return null
    }

    private fun build(h: String, m: String, ap: String, text: String, nowHour: Int, nowMinute: Int): Reminder? {
        var hour = h.toInt()
        val minute = m.toIntOrNull() ?: 0
        if (hour > 23 || minute > 59) return null
        if (ap.startsWith("p") && hour < 12) hour += 12
        if (ap.startsWith("a") && hour == 12) hour = 0
        if (ap.isEmpty() && hour in 1..11 && hour * 60 + minute <= nowHour * 60 + nowMinute) hour += 12
        return Reminder(hour, minute, text)
    }

    fun search(l: String): String? =
        Regex("""^(?:google|search google for|search for|research|look up)\s+(.+)$""").find(l.trim())?.groupValues?.get(1)

    fun isTimeQuestion(l: String) =
        Regex("""^(?:what(?:'s| is) the time|what time is it|time)(?: now| please)?[?.]?$""").matches(l.trim())

    fun isYes(l: String) = Regex("""^(yes|yes please|confirm|approve|do it)[.!]?$""").matches(l.trim())
    fun isNo(l: String) = Regex("""^(no|cancel|never mind|don't)[.!]?$""").matches(l.trim())
}
