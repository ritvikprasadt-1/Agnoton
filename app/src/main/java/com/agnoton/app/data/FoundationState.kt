package com.agnoton.app.data

import kotlinx.serialization.Serializable

@Serializable
enum class Appearance { Dark, Light, System }

@Serializable
enum class BrainMode { Auto, Fast, Smart, Private }

@Serializable
enum class DictationLanguage(
    val tag: String,
    val label: String,
) {
    English("en-IN", "English"),
    Hindi("hi-IN", "Hindi"),
}

@Serializable
enum class Role { User, Assistant }

@Serializable
data class Message(
    val role: Role,
    val text: String,
    val brain: String = "",
    val interrupted: Boolean = false,
)

@Serializable
data class Conversation(
    val id: String,
    val title: String,
    val updatedAt: Long,
    val pinned: Boolean = false,
    val messages: List<Message> = emptyList(),
)

@Serializable
data class Preferences(
    val onboarded: Boolean = false,
    val appearance: Appearance = Appearance.Dark,
    val reduceMotion: Boolean = false,
    val mode: BrainMode = BrainMode.Auto,
    val gatewayUrl: String = "",
    val allowCloud: Boolean = false,
    val dictationLanguage: DictationLanguage = DictationLanguage.English,
    val systemDictation: Boolean = false,
)

@Serializable
data class DeviceSession(
    val gateway: String,
    val token: String,
    val expiresAt: Long,
)

@Serializable
data class SavedExplainer(
    val topic: String,
    val lines: List<String>,
)

@Serializable
data class FoundationState(
    val preferences: Preferences = Preferences(),
    val session: DeviceSession? = null,
    val conversations: List<Conversation> = emptyList(),
    val activeId: String? = null,
    val explainers: List<SavedExplainer> = emptyList(),
) {
    val active: Conversation?
        get() = conversations.firstOrNull { it.id == activeId }
}
