package com.agnoton.app.offline

internal data class LocalReminder(
    val delayMinutes: Int,
    val subject: String,
)

@Suppress("ReturnCount")
internal fun localReminder(input: String): LocalReminder? {
    val reminder = REMINDER.matchEntire(input.trim()) ?: return null
    val (rawMinutes, subject) = reminder.destructured
    val minutes = rawMinutes.toIntOrNull()?.takeIf { it in 1..MAX_MINUTES } ?: return null
    return LocalReminder(minutes, subject.trim().take(MAX_SUBJECT))
}

private val REMINDER = Regex("""(?i)^remind me in ([0-9]{1,4}) minutes? (?:to |about )?(.{1,240})$""")
private const val MAX_MINUTES = 1440
private const val MAX_SUBJECT = 240
