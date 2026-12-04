package com.agnoton.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.agnoton.app.FoundationViewModel
import com.agnoton.app.R
import com.agnoton.app.canvas.CanvasScreen
import com.agnoton.app.data.Appearance
import com.agnoton.app.data.FoundationState
import com.agnoton.design.AgnotonSize
import com.agnoton.design.AgnotonSpacing
import com.agnoton.design.AgnotonTheme
import com.agnoton.design.ChatGlyph
import com.agnoton.design.CoreOrb

private enum class Tab(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    Chat("chat", "Chat", ChatGlyph),
    Canvas("canvas", "Canvas", Icons.Filled.Create),
    History("history", "History", Icons.Filled.DateRange),
    Settings("settings", "Settings", Icons.Filled.Settings),
}

private const val DOCTOR = "doctor"

@Composable
fun AgnotonApp(
    model: FoundationViewModel,
    onTheme: (Boolean) -> Unit,
) {
    val state by model.data.collectAsStateWithLifecycle()
    val locked by model.locked.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val messages = remember { SnackbarHostState() }
    val dark =
        when (state?.preferences?.appearance) {
            Appearance.Light -> false
            Appearance.System -> isSystemInDarkTheme()
            else -> true
        }

    LaunchedEffect(dark) { onTheme(dark) }
    LaunchedEffect(notice) {
        notice?.let {
            messages.showSnackbar(it)
            model.dismissNotice()
        }
    }

    AgnotonTheme(dark) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val current = state
            when {
                current == null -> Opening(locked)
                !current.preferences.onboarded -> {
                    Box {
                        Onboarding { model.updatePreferences { it.copy(onboarded = true) } }
                        SnackbarHost(messages, Modifier.align(Alignment.BottomCenter).safeDrawingPadding())
                    }
                }
                else -> Workspace(current, model, messages)
            }
        }
    }
}

@Composable
private fun Opening(locked: Boolean) {
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(AgnotonSpacing.medium),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CoreOrb(Modifier.size(AgnotonSize.orb), reduceMotion = locked)
        Text(if (locked) "Local storage unavailable" else "Agnoton", style = MaterialTheme.typography.headlineMedium)
        if (locked) Text("Close and reopen Agnoton to try again.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Onboarding(onContinue: () -> Unit) {
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = AgnotonSize.readingWidth)
                    .fillMaxSize()
                    .padding(horizontal = AgnotonSpacing.large, vertical = AgnotonSpacing.inset),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WelcomeContent(Modifier.weight(1f))
            Spacer(Modifier.height(AgnotonSpacing.gap))
            Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) { Text("Get started") }
        }
    }
}

@Composable
private fun WelcomeContent(modifier: Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CoreOrb(Modifier.size(AgnotonSize.orb))
        Text(
            stringResource(R.string.name_agnoton),
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(AgnotonSpacing.small))
        Text(
            "A personal assistant for your phone.",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(AgnotonSpacing.medium))
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large) {
            Column(
                Modifier.fillMaxWidth().padding(AgnotonSpacing.inset),
                verticalArrangement = Arrangement.spacedBy(AgnotonSpacing.gap),
            ) {
                Text("Local by default", style = MaterialTheme.typography.titleMedium)
                Text("Your chats stay encrypted on this phone. Enable cloud chat in Settings when you need it.")
            }
        }
    }
}

@Composable
private fun Workspace(
    state: FoundationState,
    model: FoundationViewModel,
    messages: SnackbarHostState,
) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: Tab.Chat.route
    var question by rememberSaveable { mutableStateOf<String?>(null) }
    var topic by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = route == Tab.Chat.route && state.active?.messages?.isNotEmpty() == true) {
        nav.open(Tab.History)
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(messages) },
        bottomBar = { if (route != DOCTOR) WorkspaceBar(route, nav::open) },
    ) { padding ->
        NavHost(
            nav,
            startDestination = Tab.Chat.route,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable(Tab.Chat.route) {
                val reply by model.reply.collectAsStateWithLifecycle()
                ChatScreen(state, reply, model, question, { question = null }, { command ->
                    openCommand(command, nav, model)
                }) {
                    topic = it
                    nav.open(Tab.Canvas)
                }
            }
            composable(Tab.Canvas.route) {
                CanvasScreen(state, model.explainers, topic, { topic = null }, { nav.popBackStack() }) {
                    question = it
                    nav.open(Tab.Chat)
                }
            }
            composable(Tab.History.route) {
                HistoryScreen(state.conversations, model) { id ->
                    model.openChat(id)
                    nav.open(Tab.Chat)
                }
            }
            composable(Tab.Settings.route) {
                SettingsScreen(state.preferences, model) { nav.navigate(DOCTOR) }
            }
            composable(DOCTOR) {
                DoctorScreen(state, model) { nav.popBackStack() }
            }
        }
    }
}

@Composable
private fun WorkspaceBar(
    route: String,
    onOpen: (Tab) -> Unit,
) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        for (tab in Tab.entries) {
            NavigationBarItem(
                selected = route == tab.route,
                onClick = { onOpen(tab) },
                icon = { Icon(tab.icon, null) },
                label = { Text(tab.label) },
            )
        }
    }
}

private fun openCommand(
    command: ChatCommand,
    nav: NavHostController,
    model: FoundationViewModel,
) {
    when (command) {
        ChatCommand.History -> nav.open(Tab.History)
        ChatCommand.Canvas -> nav.open(Tab.Canvas)
        ChatCommand.New -> model.newChat()
        ChatCommand.Stop -> model.stop()
        ChatCommand.Settings -> nav.open(Tab.Settings)
        ChatCommand.Menu -> Unit
    }
}

private fun NavHostController.open(tab: Tab) {
    navigate(tab.route) {
        launchSingleTop = true
        popUpTo(graph.findStartDestination().id) { saveState = true }
        restoreState = true
    }
}
