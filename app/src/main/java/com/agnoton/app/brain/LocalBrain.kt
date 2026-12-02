package com.agnoton.app.brain

import com.agnoton.app.data.BrainMode
import java.math.BigDecimal
import java.math.MathContext
import java.text.DateFormat
import java.util.Date
import java.util.Locale

internal enum class Route { Local, Gateway }

internal fun pickRoute(
    mode: BrainMode,
    cloudEnabled: Boolean,
    gatewayReady: Boolean,
    networkAvailable: Boolean,
    hasLocalAnswer: Boolean,
): Route {
    val cloudReady = cloudEnabled && gatewayReady && networkAvailable
    return if (hasLocalAnswer || mode == BrainMode.Private || !cloudReady) Route.Local else Route.Gateway
}

internal object LocalBrain {
    private const val DECIMAL = """(-?\d{1,12}(?:\.\d{1,6})?)"""
    private val calculation = Regex("""(?:calculate\s+)?$DECIMAL\s*([+\-*/×÷])\s*$DECIMAL""")

    fun answer(prompt: String): String? {
        val request = prompt.trim().lowercase(Locale.ROOT).trimEnd('?', '.')
        return when (request) {
            "time", "what time is it", "what is the time" -> {
                "It's **" + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date()) + "**."
            }
            "help", "what can you do", "what works offline", "how does agnoton work" ->
                "**On this phone**\n\n" +
                    "- Ask for the current time.\n" +
                    "- Calculate something like 24 × 18.\n" +
                    "- Search and reopen chats from History.\n\n" +
                    "Set up Brain Gateway in Settings for open-ended chat."
            else -> calculate(request)
        }
    }

    private fun calculate(request: String): String? {
        val match = calculation.matchEntire(request) ?: return null
        val (left, operator, right) = match.destructured
        val a = BigDecimal(left)
        val b = BigDecimal(right)
        val result =
            when (operator) {
                "+" -> a + b
                "-" -> a - b
                "*", "×" -> a * b
                else -> b.takeUnless { it.signum() == 0 }?.let { a.divide(it, MathContext.DECIMAL64) }
            }
        return result?.let { "**" + it.stripTrailingZeros().toPlainString() + "**" } ?: "Division by zero is undefined."
    }
}
