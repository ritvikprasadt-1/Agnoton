package com.agnoton.app.device

import kotlinx.serialization.Serializable

private const val MAX_RESOURCE_LENGTH = 128
private const val MAX_PACKAGE_LENGTH = 180
internal const val MAX_STEPS = 6
internal const val MAX_INPUT_LENGTH = 200

@Serializable
data class DeviceTarget(
    val packageName: String,
    val activity: String,
    val title: String,
)

@Serializable
enum class DeviceOperation { Click, EnterText, VisionTap }

@Serializable
data class DeviceStep(
    val operation: DeviceOperation,
    val resource: String,
    val evidence: String = "",
    val horizontalPercent: Int = 50,
    val verticalPercent: Int = 50,
) {
    internal fun isValid() =
        when (operation) {
            DeviceOperation.Click -> resource.validResource() && evidence.validResource() && resource != evidence
            DeviceOperation.EnterText -> resource.validResource() && evidence.isEmpty()
            DeviceOperation.VisionTap ->
                horizontalPercent in VISION_RANGE &&
                    verticalPercent in VISION_RANGE &&
                    resource.isEmpty() &&
                    evidence.isEmpty()
        }
}

@Serializable
data class DeviceSkill(
    val id: String,
    val name: String,
    val target: DeviceTarget,
    val steps: List<DeviceStep>,
)

internal enum class DeviceMode { Visible, Background }

internal data class DeviceRequest(
    val target: DeviceTarget,
    val mode: DeviceMode = DeviceMode.Visible,
    val steps: List<DeviceStep> = emptyList(),
    val input: String = "",
    val inspect: Boolean = false,
) {
    val validSteps get() = steps.size <= MAX_STEPS && steps.all(DeviceStep::isValid)
    val requiresInput get() = steps.any { it.operation == DeviceOperation.EnterText }
    val usesVision get() = steps.any { it.operation == DeviceOperation.VisionTap }
}

internal enum class DeviceRoute { Intent, Accessibility, Unavailable }

internal data class DeviceCapabilities(
    val visibleAccess: Boolean,
    val vision: Boolean = false,
)

internal fun DeviceCapabilities.select(request: DeviceRequest): DeviceRoute =
    when {
        request.mode == DeviceMode.Background -> DeviceRoute.Unavailable
        request.steps.isEmpty() && !request.inspect -> DeviceRoute.Intent
        visibleAccess -> DeviceRoute.Accessibility
        else -> DeviceRoute.Unavailable
    }

internal sealed interface DeviceResult {
    data class Verified(
        val steps: Int,
        val recordable: Boolean,
    ) : DeviceResult

    data object HandedOff : DeviceResult

    data class Inspected(
        val controls: List<String>,
        val truncated: Boolean,
    ) : DeviceResult

    data class Failed(
        val reason: String,
    ) : DeviceResult
}

internal fun String.validResource(): Boolean {
    val acceptableLength = length in 1..MAX_RESOURCE_LENGTH
    return acceptableLength && all { it.isLetterOrDigit() || it == '_' }
}

internal fun String.validPackage(): Boolean {
    val acceptableLength = length in 1..MAX_PACKAGE_LENGTH
    return acceptableLength && all { it.isLetterOrDigit() || it == '_' || it == '.' }
}

internal fun String.isSensitive(): Boolean {
    if (length > MAX_CLASSIFICATION_LENGTH) return true
    val words = lowercase().replace('-', '_')
    return SENSITIVE_MARKERS.any(words::contains) ||
        CONTACT_OR_TOKEN.containsMatchIn(this)
}

private const val MIN_VISION_PERCENT = 10
private const val MAX_VISION_PERCENT = 90
private val VISION_RANGE = MIN_VISION_PERCENT..MAX_VISION_PERCENT
private val SENSITIVE_MARKERS =
    listOf(
        "password",
        "passcode",
        "credential",
        "payment",
        "sign in",
        "sign_in",
        "login",
        "otp",
        "banking",
        "token",
        "private key",
        "private_key",
        "card number",
        "card_number",
        "pin code",
        "pin_code",
        "android:id/pin",
        "api key",
        "api_key",
        "security code",
        "security_code",
        "purchase",
        "checkout",
        "delete",
        "permission",
        "biometric",
    )
private val CONTACT_OR_TOKEN = Regex("""\S+@\S+\.\S+|\b(?:\d[ -]?){7,}\b|\b[A-Za-z0-9_/-]{25,}\b""")
private const val MAX_CLASSIFICATION_LENGTH = 256
