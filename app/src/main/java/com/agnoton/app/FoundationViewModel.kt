package com.agnoton.app

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.ViewGroup
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.agnoton.app.agent.AgentIntent
import com.agnoton.app.agent.AgentTasks
import com.agnoton.app.agent.Approvals
import com.agnoton.app.agent.HeadlessPageObserver
import com.agnoton.app.agent.PublicWeb
import com.agnoton.app.agent.ResearchLoop
import com.agnoton.app.agent.ResearchSources
import com.agnoton.app.agent.TaskAnswer
import com.agnoton.app.agent.agentIntent
import com.agnoton.app.brain.BrainGateway
import com.agnoton.app.brain.GatewayException
import com.agnoton.app.brain.LocalBrain
import com.agnoton.app.brain.Route
import com.agnoton.app.brain.STATUS_UNAUTHORIZED
import com.agnoton.app.brain.StreamChunk
import com.agnoton.app.brain.local.EngineFailure
import com.agnoton.app.brain.local.GenerationEvent
import com.agnoton.app.brain.local.LocalBrainController
import com.agnoton.app.brain.local.ModelManifest
import com.agnoton.app.brain.pickRoute
import com.agnoton.app.canvas.Explainers
import com.agnoton.app.companion.CompanionLive
import com.agnoton.app.companion.CompanionQueue
import com.agnoton.app.companion.CompanionStatus
import com.agnoton.app.companion.MAX_DELAY_MINUTES
import com.agnoton.app.companion.StopAll
import com.agnoton.app.companion.TaskKind
import com.agnoton.app.companion.scheduledResearch
import com.agnoton.app.data.Boards
import com.agnoton.app.data.BrainMode
import com.agnoton.app.data.Conversation
import com.agnoton.app.data.DeviceSession
import com.agnoton.app.data.FoundationState
import com.agnoton.app.data.Message
import com.agnoton.app.data.Preferences
import com.agnoton.app.data.Role
import com.agnoton.app.data.WebSource
import com.agnoton.app.data.boardStore
import com.agnoton.app.data.foundationStore
import com.agnoton.app.device.DeviceControl
import com.agnoton.app.device.DeviceRequest
import com.agnoton.app.device.DeviceSkill
import com.agnoton.app.extras.ConnectionKind
import com.agnoton.app.extras.PrivacyHistory
import com.agnoton.app.offline.OfflineModel
import com.agnoton.app.offline.localReminder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.IOException
import java.lang.ref.WeakReference
import java.util.UUID
import java.util.concurrent.TimeUnit

data class Reply(
    val id: String,
    val text: String = "",
    val brain: String,
    val sources: List<WebSource> = emptyList(),
    val steps: List<String> = emptyList(),
    val localOnly: Boolean = false,
)

internal sealed interface AgentEffect {
    data class Open(
        val source: WebSource,
        val automatic: Boolean = false,
    ) : AgentEffect

    data class Share(
        val url: String,
    ) : AgentEffect

    data class UndoMemory(
        val id: String,
    ) : AgentEffect
}

@Suppress("TooManyFunctions")
class FoundationViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val store = application.foundationStore
    internal val brain by lazy { LocalBrainController(application) }
    internal val explainers by lazy { Explainers(store, viewModelScope, brain) }
    internal val boards by lazy { Boards(application.boardStore) }
    internal val device by lazy { DeviceControl(application, viewModelScope) }
    private val offline by lazy { OfflineModel(application) }
    private val gateway by lazy(LazyThreadSafetyMode.NONE) { BrainGateway() }
    private val connectivity = application.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    internal val approvals = Approvals()
    private var readerHost = WeakReference<ViewGroup>(null)
    private val tasks by lazy {
        val fixture =
            "http://127.0.0.1:8788/research/".toHttpUrl().takeIf {
                BuildConfig.DEBUG && BuildConfig.GATEWAY_URL == "http://127.0.0.1:8788"
            }
        val transport = PublicWeb(fixture)
        val sources = if (fixture == null) ResearchSources(transport) else ResearchSources(transport, fixture)
        val observer = HeadlessPageObserver(application) { readerHost.get() }
        AgentTasks(store, ResearchLoop(sources, observer), approvals)
    }
    private val effectValue = MutableStateFlow<AgentEffect?>(null)
    internal val effect = effectValue.asStateFlow()

    private val noticeValue = MutableStateFlow<String?>(null)
    val notice = noticeValue.asStateFlow()
    private val lockedValue = MutableStateFlow(false)
    val locked = lockedValue.asStateFlow()
    private val replyValue = MutableStateFlow<Reply?>(null)
    val reply = replyValue.asStateFlow()
    private val doctorValue = MutableStateFlow<String?>(null)
    val doctor = doctorValue.asStateFlow()
    private var running: Job? = null
    private var memoryChange: Job? = null
    internal val queue by lazy { CompanionQueue.from(application) }

    init {
        viewModelScope.launch {
            StopAll.events.collect {
                stop()
                memoryChange?.cancel()
                device.stop()
                explainers.stop()
                effectValue.value = null
                noticeValue.value = "Stopped active and scheduled tasks."
            }
        }
        viewModelScope.launch {
            combine(reply, device.state, approvals.pending, explainers.state) { answer, action, approval, canvas ->
                when {
                    approval != null -> CompanionStatus.Approval
                    action.running -> CompanionStatus.Acting
                    answer != null || canvas.loading -> CompanionStatus.Thinking
                    else -> CompanionStatus.Idle
                }
            }.collect { CompanionLive.publish(application, it) }
        }
    }

    internal suspend fun scheduleCompanion(
        kind: TaskKind,
        content: String,
        minutes: Int,
    ): String {
        val prompt = content.trim()
        val prefs = data.value?.preferences ?: Preferences()
        val problem =
            when {
                prompt.isEmpty() || prompt.length > MAX_PROMPT_CHARS -> "Enter a short task first."
                minutes !in 0..MAX_DELAY_MINUTES -> "Enter a task delay in minutes."
                kind == TaskKind.Chat && !queuedCloudReady(prefs) ->
                    "Enable cloud chat in Settings before queueing this prompt."
                kind == TaskKind.Research && scheduledResearch(prompt) == null ->
                    "Enter a Background lookup such as “Search for Saturn” or “Who is Ada Lovelace?”"
                else -> null
            }
        if (problem != null) return problem
        return try {
            if (queue.add(kind, prompt, minutes)) "Task added to the queue." else "The queue is full."
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            "Agnoton could not schedule the task."
        }
    }

    internal fun stopAll() {
        viewModelScope.launch {
            try {
                StopAll.run(getApplication())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                noticeValue.value = "Could not clear the scheduled tasks. Check the companion queue."
            }
        }
    }

    val data =
        store.data
            .catch {
                lockedValue.value = true
                noticeValue.value = "Agnoton could not read its local storage. Reopen the app to try again."
            }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    override fun onCleared() {
        CompanionLive.publish(getApplication(), CompanionStatus.Idle)
        super.onCleared()
    }

    internal fun bindReaderHost(host: ViewGroup) {
        readerHost = WeakReference(host)
    }

    fun dismissNotice() {
        noticeValue.value = null
    }

    internal fun consumeEffect(action: AgentEffect) {
        effectValue.compareAndSet(action, null)
    }

    internal fun openSource(source: WebSource) {
        effectValue.value = AgentEffect.Open(source)
    }

    internal fun undoMemory(id: String) =
        save { state ->
            state.copy(memories = state.memories.filterNot { it.id == id })
        }

    internal fun clearShareGrants() = save { it.copy(trustedShares = emptyList()) }

    internal fun saveDeviceSkill(
        request: DeviceRequest,
        name: String,
    ) {
        val label = name.trim().take(TITLE_CHARS)
        if (label.isEmpty() || device.state.value.recorded != request) return
        val skill = DeviceSkill(UUID.randomUUID().toString(), label, request.target, request.steps)
        save { it.copy(deviceSkills = (listOf(skill) + it.deviceSkills).take(MAX_DEVICE_SKILLS)) }
    }

    internal fun removeDeviceSkill(id: String) =
        save { state ->
            state.copy(deviceSkills = state.deviceSkills.filterNot { it.id == id })
        }

    internal fun forgetMemory(id: String) {
        if (running?.isActive == true || memoryChange?.isActive == true || approvals.pending.value != null) return
        memoryChange =
            viewModelScope.launch {
                val state = data.value ?: return@launch
                try {
                    noticeValue.value = tasks.run(AgentIntent.Forget(id), state) {}.text
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    noticeValue.value = "Agnoton could not change that memory."
                }
            }
    }

    internal fun writeBoard(action: suspend Boards.() -> Unit) {
        viewModelScope.launch {
            try {
                boards.action()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                noticeValue.value = "Could not save the board. Check available phone storage and try again."
            }
        }
    }

    fun updatePreferences(change: (Preferences) -> Preferences) {
        save { state -> state.copy(preferences = change(state.preferences)) }
    }

    fun saveGateway(input: String) {
        val url = if (input.isBlank()) "" else gateway.normalize(input)
        if (url == null) {
            noticeValue.value = "Enter an HTTPS gateway address with no path, like https://brain.example.com."
            return
        }
        save { state ->
            state.copy(
                preferences =
                    state.preferences.copy(
                        gatewayUrl = url,
                        allowCloud =
                            state.preferences.allowCloud && url == state.preferences.gatewayUrl,
                    ),
                session = state.session?.takeIf { it.gateway == url },
            )
        }
    }

    fun newChat() {
        save { it.copy(activeId = null) }
    }

    fun openChat(id: String) {
        save { it.copy(activeId = id) }
    }

    fun renameChat(
        id: String,
        title: String,
    ) {
        val name = title.trim().take(TITLE_CHARS)
        if (name.isNotEmpty()) save { it.changeChat(id) { chat -> chat.copy(title = name) } }
    }

    fun pinChat(id: String) {
        save { it.changeChat(id) { chat -> chat.copy(pinned = !chat.pinned) } }
    }

    fun deleteChat(id: String) {
        save {
            it.copy(
                conversations = it.conversations.filterNot { chat -> chat.id == id },
                activeId = it.activeId?.takeUnless { current -> current == id },
            )
        }
    }

    fun checkGateway() {
        if (doctorValue.value == CHECKING) return
        val url =
            data.value
                ?.preferences
                ?.let(::effectiveGateway)
                .orEmpty()
        if (url.isBlank()) {
            doctorValue.value = "Add the Brain Gateway address in Settings."
            return
        }
        doctorValue.value = CHECKING
        viewModelScope.launch {
            doctorValue.value =
                try {
                    val config = gateway.check(url)
                    if (data.value?.preferences?.allowCloud == true) brain.catalogOrder(config.preferredLocalModels)
                    if (config.available) {
                        "Connected · " + config.dailyEnergy + " replies per day"
                    } else {
                        "Connected · provider setup is pending"
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    "Unable to reach the gateway. Check its address and your connection."
                }
        }
    }

    fun send(input: String) {
        val prompt = input.trim().take(MAX_PROMPT_CHARS)
        if (prompt.isEmpty() || running?.isActive == true || data.value == null) return
        running = viewModelScope.launch { respond(prompt) }
    }

    fun stop() {
        running?.cancel()
    }

    @Suppress("CyclomaticComplexMethod", "LongMethod")
    private suspend fun respond(prompt: String) {
        var progress: Reply? = null
        var completed = false
        try {
            val prefs = data.value?.preferences ?: Preferences()
            val network = hasNetwork()
            val installed = if (prefs.localBrain.enabled) brain.ready() else null
            val intent =
                agentIntent(prompt, prefs.researchMode).takeUnless {
                    offlineIdentity(it, prefs, network) ||
                        (
                            it is AgentIntent.Search &&
                                it.identify &&
                                installed != null &&
                                !prompt.contains(Regex("in (visible|background) mode", RegexOption.IGNORE_CASE))
                        )
                }
            val reminder = localReminder(prompt)
            val localAnswer = LocalBrain.answer(prompt)
            val url = effectiveGateway(prefs)
            val route =
                pickRoute(
                    prefs.mode,
                    prefs.allowCloud,
                    url.isNotBlank(),
                    network,
                    localAnswer != null || installed != null,
                )
            val localOnly = intent != null || reminder != null || route == Route.Local
            val state = addTurn(prompt, localOnly = localOnly)
            val chat = checkNotNull(state.active)
            if (intent != null) {
                progress = Reply(chat.id, brain = agentLabel(intent), localOnly = true)
                replyValue.value = progress
                val initial = progress
                trackPublicResearch(intent, prefs)
                val result = tasks.run(intent, state) { status -> replyValue.value = initial.copy(text = status) }
                progress = initial.copy(text = result.text, sources = result.sources, steps = result.steps)
                completed = true
                taskEffect(result, chat.id)
                return
            }
            progress = Reply(chat.id, brain = if (localOnly) "Local" else "Gateway", localOnly = localOnly)
            replyValue.value = progress
            if (reminder != null) {
                val answer = scheduleCompanion(TaskKind.Reminder, reminder.subject, reminder.delayMinutes)
                progress = progress.copy(text = answer)
            } else if (route == Route.Local) {
                progress =
                    if (localAnswer == null && installed != null) {
                        streamLocal(progress, installed, chat.messages) { token ->
                            progress = token
                            replyValue.value = token
                        }
                    } else if (prefs.localBrain.enabled && localAnswer == null) {
                        progress.copy(text = "Install a model in Settings → Model Lab or enable a Brain Gateway.")
                    } else {
                        localReply(progress, prompt, localAnswer)
                    }
            } else {
                PrivacyHistory.add(getApplication(), ConnectionKind.Gateway)
                callGateway(state, url, chat.messages) { token ->
                    val current = checkNotNull(progress)
                    val text = current.text + token.text
                    if (text.length > MAX_REPLY_CHARS) throw IOException("The reply exceeded the display limit.")
                    progress = current.copy(text = text, brain = token.brain)
                    replyValue.value = progress
                }
            }
            completed = true
        } catch (error: CancellationException) {
            throw error
        } catch (error: FriendlyError) {
            noticeValue.value = error.message
        } catch (error: EngineFailure) {
            noticeValue.value = error.message
        } catch (error: GatewayException) {
            noticeValue.value = error.message
        } catch (_: Exception) {
            noticeValue.value = "Agnoton couldn't finish this reply. Check Doctor and try again."
        } finally {
            finishReply(progress, completed)
        }
    }

    private suspend fun streamLocal(
        initial: Reply,
        model: ModelManifest,
        messages: List<Message>,
        onUpdate: (Reply) -> Unit,
    ): Reply {
        var current = initial.copy(brain = model.displayName)
        onUpdate(current)
        brain.chat(model, messages).collect { event ->
            when (event) {
                is GenerationEvent.Token -> {
                    val text = current.text + event.text
                    if (text.length > MAX_REPLY_CHARS) throw IOException("The local reply exceeded the display limit.")
                    current = current.copy(text = text)
                    onUpdate(current)
                }
                is GenerationEvent.Error -> throw EngineFailure(event.code, event.message)
                else -> Unit
            }
        }
        return current
    }

    private fun offlineIdentity(
        intent: AgentIntent?,
        prefs: Preferences,
        network: Boolean,
    ): Boolean =
        intent is AgentIntent.Search &&
            intent.identify &&
            (!network || prefs.mode == BrainMode.Private) &&
            offline.available()

    private fun trackPublicResearch(
        intent: AgentIntent,
        prefs: Preferences,
    ) {
        val research = intent is AgentIntent.Search || intent is AgentIntent.Browse || intent == AgentIntent.ReadMore
        if (research && prefs.allowWeb && prefs.mode != BrainMode.Private) {
            PrivacyHistory.add(getApplication(), ConnectionKind.PublicResearch)
        }
    }

    private suspend fun localReply(
        reply: Reply,
        prompt: String,
        deterministic: String?,
    ): Reply {
        if (deterministic != null) return reply.copy(text = deterministic)
        val generated = offline.answer(prompt)
        val fallback = "Try time, arithmetic, or a reminder. Download a model in Settings → Offline for chat."
        return reply.copy(text = generated ?: fallback, brain = if (generated == null) "Local" else "On-device model")
    }

    private suspend fun taskEffect(
        result: TaskAnswer,
        chatId: String,
    ) {
        if (store.data.first().activeId != chatId) return
        effectValue.value =
            when {
                result.reader != null -> AgentEffect.Open(result.reader, automatic = true)
                result.shareUrl != null -> AgentEffect.Share(result.shareUrl)
                result.undoMemoryId != null -> AgentEffect.UndoMemory(result.undoMemoryId)
                else -> return
            }
    }

    private suspend fun callGateway(
        state: FoundationState,
        url: String,
        messages: List<Message>,
        onToken: suspend (StreamChunk) -> Unit,
    ) {
        val previous = state.session?.takeIf { it.gateway == url && it.expiresAt > nowSeconds() }
        val session = previous ?: createSession(url)
        try {
            gateway.stream(session, state.preferences.mode, messages).collect(onToken)
        } catch (error: GatewayException) {
            if (error.status != STATUS_UNAUTHORIZED || previous == null) throw error
            gateway.stream(createSession(url), state.preferences.mode, messages).collect(onToken)
        }
    }

    private suspend fun createSession(url: String): DeviceSession {
        val session = gateway.openSession(url)
        store.updateData {
            if (effectiveGateway(it.preferences) == url) it.copy(session = session) else it
        }
        return session
    }

    private suspend fun addTurn(
        prompt: String,
        localOnly: Boolean,
    ): FoundationState =
        store.updateData { state ->
            val time = System.currentTimeMillis()
            val current = state.active
            if (current == null && state.conversations.size >= MAX_CONVERSATIONS) {
                throw FriendlyError("History is full. Open or delete a chat before starting another.")
            }
            val chat = current ?: Conversation(UUID.randomUUID().toString(), prompt.take(TITLE_CHARS), time)
            if (chat.messages.size > MAX_MESSAGES - 2) {
                throw FriendlyError("This chat is full. Start a new chat to continue.")
            }
            val turn = Message(Role.User, prompt, localOnly = localOnly)
            val updated = chat.copy(messages = chat.messages + turn, updatedAt = time)
            val chats = listOf(updated) + state.conversations.filterNot { it.id == chat.id }
            state.copy(activeId = chat.id, conversations = chats)
        }

    private suspend fun finishReply(
        reply: Reply?,
        completed: Boolean,
    ) {
        withContext(NonCancellable) {
            try {
                if (reply != null && reply.text.isNotBlank()) {
                    store.updateData {
                        it.changeChat(reply.id) { chat ->
                            val entry =
                                Message(
                                    Role.Assistant,
                                    reply.text,
                                    reply.brain,
                                    interrupted = !completed,
                                    sources = reply.sources,
                                    steps = reply.steps,
                                    localOnly = reply.localOnly,
                                )
                            chat.copy(messages = chat.messages + entry, updatedAt = System.currentTimeMillis())
                        }
                    }
                }
            } catch (_: Exception) {
                noticeValue.value = "The reply could not be saved on this phone."
            } finally {
                replyValue.value = null
            }
        }
    }

    private fun save(change: (FoundationState) -> FoundationState) {
        viewModelScope.launch {
            try {
                store.updateData(change)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                noticeValue.value = "Agnoton couldn't save this change. Try again."
            }
        }
    }

    private fun hasNetwork(): Boolean =
        connectivity
            .getNetworkCapabilities(connectivity.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}

private fun agentLabel(intent: AgentIntent): String =
    when (intent) {
        is AgentIntent.Search -> "Web · ${intent.mode.name}"
        is AgentIntent.Browse -> "Web · ${intent.mode.name}"
        AgentIntent.ReadMore, AgentIntent.Share -> "Web"
        else -> "Memory · Local"
    }

internal fun effectiveGateway(settings: Preferences): String = settings.gatewayUrl.ifBlank { BuildConfig.GATEWAY_URL }

private fun nowSeconds(): Long = TimeUnit.MILLISECONDS.toSeconds(System.currentTimeMillis())

private fun FoundationState.changeChat(
    id: String,
    edit: (Conversation) -> Conversation,
): FoundationState = copy(conversations = conversations.map { if (it.id == id) edit(it) else it })

private class FriendlyError(
    message: String,
) : IOException(message)

internal const val MAX_PROMPT_CHARS = 1500
internal const val TITLE_CHARS = 64
private const val MAX_REPLY_CHARS = 2400
private const val MAX_MESSAGES = 16
private const val MAX_CONVERSATIONS = 12
private const val MAX_DEVICE_SKILLS = 24
private const val CHECKING = "Checking gateway…"

private fun queuedCloudReady(prefs: Preferences): Boolean =
    prefs.allowCloud && prefs.mode != BrainMode.Private && effectiveGateway(prefs).isNotBlank()
