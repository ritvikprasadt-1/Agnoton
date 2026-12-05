package com.agnoton.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.agnoton.app.device.EditionDeviceBridge
import com.agnoton.design.AgnotonSize
import com.agnoton.design.AgnotonSpacing
import com.agnoton.design.CoreOrb

@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod")
internal fun GuideScreen(
    firstRun: Boolean,
    finish: () -> Unit,
) {
    val context = LocalContext.current
    var revision by remember { mutableIntStateOf(0) }
    var notice by remember { mutableStateOf("") }
    val request =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            revision++
            notice = if (granted) "Permission enabled." else "You can change this later in Android Settings."
        }

    val permissions =
        remember(revision) {
            buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.associateWith { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        }

    fun has(permission: String): Boolean = permissions[permission] == true

    fun open(action: String) {
        try {
            context.startActivity(Intent(action))
        } catch (_: android.content.ActivityNotFoundException) {
            notice = "This Android version does not have that settings page."
        }
    }
    Column(Modifier.fillMaxSize().let { if (firstRun) it.safeDrawingPadding() else it }) {
        Box(Modifier.weight(1f)) {
            ReadingColumn {
                if (!firstRun) TextButton(onClick = finish) { Text("Back") }
                CoreOrb(Modifier.size(AgnotonSize.narrowOrb), reduceMotion = true)
                Text(if (firstRun) "Meet Agnoton" else "Help & setup", style = MaterialTheme.typography.displaySmall)
                Text("Chat, make a visual board, and stay on top of tasks on this phone.")
                Text("Choose permissions", style = MaterialTheme.typography.titleLarge)
                Text("You can skip these and change them later.")
                GuideCard("Microphone", "Turn on when you want to dictate in Chat or Canvas.") {
                    val granted = has(Manifest.permission.RECORD_AUDIO)
                    OutlinedButton(onClick = { request.launch(Manifest.permission.RECORD_AUDIO) }, enabled = !granted) {
                        Text(if (granted) "Microphone enabled" else "Allow microphone")
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    GuideCard("Notifications", "Show due reminders and task activity with a Stop action.") {
                        val granted = has(Manifest.permission.POST_NOTIFICATIONS)
                        OutlinedButton(
                            onClick = { request.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            enabled = !granted,
                        ) {
                            Text(if (granted) "Notifications enabled" else "Allow notifications")
                        }
                    }
                }
                if (EditionDeviceBridge.SUPPORTS_ACCESSIBILITY) {
                    GuideCard("Accessibility", "Approve visible app actions in Power.") {
                        OutlinedButton(onClick = { open(Settings.ACTION_ACCESSIBILITY_SETTINGS) }) {
                            Text("Open Accessibility settings")
                        }
                    }
                } else {
                    GuideCard("Device control", "This edition opens apps and Android settings through shortcuts.") {}
                }
                GuideCard("Notification access", "Let Today count alerts by app.") {
                    OutlinedButton(onClick = { open(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }) {
                        Text("Open Notification access")
                    }
                }
                if (notice.isNotBlank()) Text(notice)
                Text("Explore the workspace", style = MaterialTheme.typography.titleLarge)
                GuideCard("Chat & history", "Dictate or type. Use the history arrow to switch chats.") {}
                GuideCard(
                    "Canvas",
                    "Describe a visual. Open saved boards from the drawer, and use playback to hear the lesson.",
                ) {
                }
                GuideCard(
                    "Today & Builder",
                    "Open the three-dot menu for briefings, routines, study cards, PDF text and the website editor.",
                ) {}
                GuideCard(
                    "Companion & device control",
                    "Use the orb for quick actions and Stop. View available modes in Device control.",
                ) {
                }
                GuideCard(
                    "Settings & Model Lab",
                    "Manage voice, privacy and local models. Reveal Model Lab under Developer tools.",
                ) {}
            }
        }
        if (firstRun) {
            Surface(color = MaterialTheme.colorScheme.background) {
                Box(Modifier.fillMaxWidth().padding(AgnotonSpacing.inset), contentAlignment = Alignment.Center) {
                    Button(onClick = finish, modifier = Modifier.fillMaxWidth()) { Text("Get started") }
                }
            }
        }
    }
}

@Composable
private fun GuideCard(
    title: String,
    description: String,
    content: @Composable () -> Unit,
) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(AgnotonSpacing.inset),
            verticalArrangement = Arrangement.spacedBy(AgnotonSpacing.small),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}
