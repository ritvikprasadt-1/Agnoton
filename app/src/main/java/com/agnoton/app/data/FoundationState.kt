package com.agnoton.app.data

import com.agnoton.app.brain.local.LocalBrainFlags
import com.agnoton.app.device.DeviceSkill
import kotlinx.serialization.Serializable

@Serializable
enum class Appearance { Dark, Light, System }

@Serializable
enum class BrainMode { Auto, Fast, Smart, Private }

@Serializable
enum class ResearchMode { Background, Visible }

@Serializable
enum class TrustLevel { Cautious, Balanced, Autonomous }

@Serializable
data class WebSource(
    val title: String,
    val url: String,
    val text: String = "",
)

@Serializable
data class MemoryNote(
    val id: String,
    val text: String,
)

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
    val sources: List<WebSource> = emptyList(),
    val steps: List<String> = emptyList(),
    val localOnly: Boolean = false,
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
    val localBrain: LocalBrainFlags = LocalBrainFlags(),
    val appearance: Appearance = Appearance.Dark,
    val reduceMotion: Boolean = false,
    val mode: BrainMode = BrainMode.Auto,
    val gatewayUrl: String = "",
    val allowCloud: Boolean = false,
    val dictationLanguage: DictationLanguage = DictationLanguage.English,
    val systemDictation: Boolean = false,
    val researchMode: ResearchMode = ResearchMode.Background,
    val allowWeb: Boolean = true,
    val companionEnabled: Boolean = true,
    val trust: TrustLevel = TrustLevel.Balanced,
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
    val memories: List<MemoryNote> = emptyList(),
    val trustedShares: List<String> = emptyList(),
    val deviceSkills: List<DeviceSkill> = emptyList(),
) {
    val active: Conversation?
        get() = conversations.firstOrNull { it.id == activeId }
}
