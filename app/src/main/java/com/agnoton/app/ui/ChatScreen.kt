package com.agnoton.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.agnoton.app.FoundationViewModel
import com.agnoton.app.MAX_PROMPT_CHARS
import com.agnoton.app.Reply
import com.agnoton.app.data.BrainMode
import com.agnoton.app.data.FoundationState
import com.agnoton.app.data.Message
import com.agnoton.app.data.Preferences
import com.agnoton.app.data.Role
import com.agnoton.app.data.WebSource
import com.agnoton.app.voice.DictationButton
import com.agnoton.design.AgnotonSize
import com.agnoton.design.AgnotonSpacing
import com.agnoton.design.CoreOrb

@Composable
@Suppress("LongMethod")
internal fun ChatScreen(
    data: FoundationState,
    reply: Reply?,
    model: FoundationViewModel,
    incomingQuestion: String?,
    onQuestionUsed: () -> Unit,
    companionSafe: Boolean,
    onCommand: (ChatCommand) -> Unit,
    onVisualize: (String) -> Unit,
) {
    val chat = data.active
    val messages = chat?.messages.orEmpty()
    val currentReply = reply?.takeIf { it.id == chat?.id }
    var draft by rememberSaveable { mutableStateOf("") }
    var menu by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(incomingQuestion) {
        if (incomingQuestion != null) {
            draft = incomingQuestion
            onQuestionUsed()
        }
    }
    val list = rememberLazyListState()
    LaunchedEffect(chat?.id, messages.size, currentReply?.text?.length) {
        if (messages.isNotEmpty()) {
            list.scrollToItem(if (currentReply == null) messages.lastIndex else messages.size)
        }
    }
    Box(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = AgnotonSize.readingWidth).fillMaxSize()) {
            val local = data.preferences.mode == BrainMode.Private || !data.preferences.allowCloud
            ChatHeader(
                if (local) "Local" else "Cloud",
                menu,
                data.preferences.takeIf { companionSafe && it.companionEnabled },
                onMenu = { menu = it },
                onCommand = onCommand,
            )
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = AgnotonSpacing.inset),
                state = list,
                verticalArrangement = Arrangement.spacedBy(AgnotonSpacing.gap),
            ) {
                if (messages.isEmpty()) {
                    item {
                        Starter(data.preferences.reduceMotion, onVisualize) { if (reply == null) model.send(it) }
                    }
                }
                items(messages) { MessageBubble(it, onSource = model::openSource) }
                val last = messages.lastOrNull()
                if (currentReply == null && last?.role == Role.Assistant) {
                    item {
                        SpeakLocal(
                            last.text,
                            data.preferences.dictationLanguage.tag
                                .substringBefore('-'),
                        )
                    }
                }
                if (currentReply != null) {
                    item {
                        val pending = currentReply.text.ifBlank { "Preparing reply…" }
                        MessageBubble(
                            Message(Role.Assistant, pending, currentReply.brain, localOnly = currentReply.localOnly),
                            streaming = true,
                        )
                    }
                }
            }
            Composer(
                draft,
                onDraft = { draft = it.take(MAX_PROMPT_CHARS) },
                busy = reply != null,
                prefs = data.preferences,
                onSend = {
                    routeDraft(draft, { menu = true }, onCommand, onVisualize, model::send)
                    draft = ""
                },
                onStop = model::stop,
            )
        }
    }
}

private fun routeDraft(
    draft: String,
    openMenu: () -> Unit,
    runCommand: (ChatCommand) -> Unit,
    visualize: (String) -> Unit,
    chat: (String) -> Unit,
) {
    val input = draft.trim()
    val command = ChatCommand.entries.firstOrNull { it.text == input.lowercase() }
    val topic = visualRequest.matchEntire(input)?.groupValues?.get(1)
    when {
        command == ChatCommand.Menu -> openMenu()
        command != null -> runCommand(command)
        topic != null -> visualize(topic)
        directVisual.containsMatchIn(input) -> visualize(input)
        else -> chat(draft)
    }
}

@Composable
private fun ChatHeader(
    status: String,
    menuOpen: Boolean,
    companion: Preferences?,
    onMenu: (Boolean) -> Unit,
    onCommand: (ChatCommand) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = AgnotonSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AgnotonSpacing.small),
    ) {
        IconButton(onClick = { onCommand(ChatCommand.History) }) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to history")
        }
        Text(
            "Agnoton",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BrainLabel(status)
        companion?.let { CompanionOrb(it.reduceMotion) { onCommand(ChatCommand.Companion) } }
        Box {
            IconButton(onClick = { onMenu(true) }) { Icon(Icons.Filled.MoreVert, "Commands") }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { onMenu(false) }) {
                for (command in ChatCommand.entries.filter { it != ChatCommand.Menu }) {
                    DropdownMenuItem(
                        text = { Text(command.description) },
                        trailingIcon = { Text(command.text, style = MaterialTheme.typography.labelMedium) },
                        onClick = {
                            onMenu(false)
                            onCommand(command)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun Starter(
    reduceMotion: Boolean,
    onVisualize: (String) -> Unit,
    onPrompt: (String) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        val orbSize = if (maxWidth < AgnotonSize.narrowScreen) AgnotonSize.narrowOrb else AgnotonSize.orb
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = AgnotonSpacing.small),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AgnotonSpacing.gap),
        ) {
            CoreOrb(Modifier.size(orbSize), reduceMotion = reduceMotion)
            Text("What’s on your mind?", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Text(
                "Try a prompt or write your own.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AgnotonSpacing.small)) {
                StarterRow("Animate a pulsar in 3D", onVisualize)
                StarterRow("Calculate 24 × 18", onPrompt)
                StarterRow("Who is Ada Lovelace?", onPrompt)
            }
        }
    }
}

@Composable
private fun StarterRow(
    prompt: String,
    onPrompt: (String) -> Unit,
) {
    Surface(
        onClick = { onPrompt(prompt) },
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            Modifier.heightIn(min = AgnotonSize.tap).padding(horizontal = AgnotonSpacing.inset),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AgnotonSpacing.small),
        ) {
            Text(prompt, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                "↗",
                modifier = Modifier.clearAndSetSemantics {},
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun Composer(
    draft: String,
    onDraft: (String) -> Unit,
    busy: Boolean,
    prefs: Preferences,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    var voiceStatus by remember { mutableStateOf("") }
    Row(
        modifier = Modifier.fillMaxWidth().padding(AgnotonSpacing.inset),
        horizontalArrangement = Arrangement.spacedBy(AgnotonSpacing.small),
        verticalAlignment = Alignment.Bottom,
    ) {
        OutlinedTextField(
            value = draft,
            onValueChange = onDraft,
            modifier = Modifier.weight(1f),
            placeholder = { Text("Message Agnoton") },
            label = { Text("Message") },
            shape = MaterialTheme.shapes.large,
            maxLines = 4,
            leadingIcon = {
                DictationButton(prefs, !busy, { voiceStatus = it }) { text -> onDraft("$draft $text".trim()) }
            },
            supportingText =
                if (voiceStatus.isBlank()) {
                    null
                } else {
                    { Text(voiceStatus) }
                },
        )
        if (busy) {
            Button(onClick = onStop) { Text("Stop") }
        } else {
            FilledIconButton(
                onClick = onSend,
                enabled = draft.isNotBlank(),
                modifier = Modifier.size(AgnotonSize.tap),
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, "Send message")
            }
        }
    }
}

@Composable
private fun MessageBubble(
    message: Message,
    streaming: Boolean = false,
    onSource: (WebSource) -> Unit = {},
) {
    val user = message.role == Role.User
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth(), contentAlignment = if (user) Alignment.CenterEnd else Alignment.CenterStart) {
        Surface(
            modifier = Modifier.widthIn(max = AgnotonSize.bubbleWidth),
            color = if (user) colors.primaryContainer else colors.surfaceContainer,
            contentColor = if (user) colors.onPrimaryContainer else colors.onSurface,
            shape = MaterialTheme.shapes.large,
        ) {
            Column(
                Modifier.padding(AgnotonSpacing.inset),
                verticalArrangement = Arrangement.spacedBy(AgnotonSpacing.small),
            ) {
                if (!user && message.brain.isNotEmpty()) BrainLabel(message.brain)
                val plainLocal = message.localOnly && message.brain != "Local"
                if (user || streaming || plainLocal) {
                    Text(message.text, style = MaterialTheme.typography.bodyLarge)
                } else {
                    RichReply(message.text)
                }
                if (message.interrupted) Text("Reply interrupted", style = MaterialTheme.typography.labelMedium)
                if (!user) ResearchEvidence(message, onSource)
            }
        }
    }
}

@Composable
private fun BrainLabel(label: String) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = MaterialTheme.shapes.small,
    ) {
        Text(
            label,
            Modifier.padding(horizontal = AgnotonSpacing.small, vertical = AgnotonSpacing.tiny),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun RichReply(text: String) {
    val sections = remember(text) { text.split(codeFence) }
    for ((index, section) in sections.withIndex()) {
        if (index % 2 == 0) {
            if (section.isNotBlank()) FormattedText(section.trim())
        } else {
            val lines = section.trimStart('\n')
            val first = lines.substringBefore('\n')
            val code = if (first.matches(languageName) && '\n' in lines) lines.substringAfter('\n') else lines
            CodeBlock(code.trimEnd())
        }
    }
}

@Composable
private fun FormattedText(text: String) {
    val formatted =
        remember(text) {
            buildAnnotatedString {
                val words = text.replace(Regex("(?m)^- "), "• ").split("**")
                for ((index, value) in words.withIndex()) {
                    if (index % 2 == 1) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(value) }
                    } else {
                        append(value)
                    }
                }
            }
        }
    Text(formatted, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun CodeBlock(code: String) {
    val context = LocalContext.current
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(AgnotonSpacing.gap)) {
            Text(code, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = {
                val clip = ClipData.newPlainText("Agnoton code", code)
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
            }) { Text("Copy code") }
        }
    }
}

private const val GRAVE_ACCENT = 96
private const val FENCE_WIDTH = 3
private val codeFence = GRAVE_ACCENT.toChar().toString().repeat(FENCE_WIDTH)
private val languageName = Regex("[A-Za-z0-9_+-]{1,24}")

private val visualRequest = Regex("""(?:explain visually|visualize)\s+(.+)""", RegexOption.IGNORE_CASE)

private val directVisual =
    Regex(
        """^(plot|graph|illustrate|paint|animate)\s|\banimated\b|""" +
            """\b(make|build|generate|render|rotate)\b.*\b(3d|model|illustration)\b""",
        RegexOption.IGNORE_CASE,
    )
