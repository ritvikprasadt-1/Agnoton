package com.agnoton.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.agnoton.app.data.BrainMode
import com.agnoton.app.data.Preferences
import com.agnoton.app.extras.ConnectionKind
import com.agnoton.app.extras.McpDiscovery
import com.agnoton.app.extras.PrivacyHistory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun ConnectionTools(mode: BrainMode) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var tools by remember { mutableStateOf(emptyList<String>()) }
    var loading by remember { mutableStateOf(false) }
    Text("MCP connector", style = MaterialTheme.typography.titleLarge)
    Text("Connect to inspect the tools a public server advertises.")
    OutlinedTextField(
        url,
        { url = it.take(ENDPOINT_CHARS) },
        label = { Text("Public HTTPS MCP endpoint") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
    )
    Button(
        onClick = {
            loading = true
            scope.launch {
                try {
                    tools = McpDiscovery(context).inspect(url.trim())
                    status = if (tools.isEmpty()) "No tools advertised." else "${tools.size} advertised tools."
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    tools = emptyList()
                    status = "Could not list tools. Use a public endpoint that supports MCP Streamable HTTP."
                } finally {
                    loading = false
                }
            }
        },
        enabled = mode != BrainMode.Private && !loading && url.isNotBlank(),
    ) { Text("Connect and list tools") }
    if (mode == BrainMode.Private) Text("Private mode keeps connector discovery offline.")
    if (loading) {
        Text("Connecting…")
    } else if (status.isNotBlank()) {
        Text(status)
    }
    tools.forEach { Text(it) }
}

@Composable
internal fun PrivacyDashboard(prefs: Preferences) {
    val context = LocalContext.current
    Text("Privacy on this phone", style = MaterialTheme.typography.titleLarge)
    Text("Chats, projects, scheduled task payloads and study notes use Android Keystore encryption.")
    Text(if (prefs.mode == BrainMode.Private) "Private mode is on." else "Private mode is off.")
    Text("Connection attempts recorded locally")
    for ((kind, label) in CONNECTION_LABELS) {
        Text("$label · ${PrivacyHistory.count(context, kind)}")
    }
    Text("Counts omit prompts, source URLs, notification text and connector results.")
}

private const val ENDPOINT_CHARS = 1_500
private val CONNECTION_LABELS =
    listOf(
        ConnectionKind.Gateway to "Brain Gateway",
        ConnectionKind.PublicResearch to "Public research",
        ConnectionKind.Connector to "MCP discovery",
        ConnectionKind.ModelDownload to "Model download requests",
        ConnectionKind.SystemSpeech to "System speech requests",
    )
