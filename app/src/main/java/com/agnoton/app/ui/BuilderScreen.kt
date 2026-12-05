package com.agnoton.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.agnoton.app.builder.BuilderLibrary
import com.agnoton.app.builder.BuilderProject
import com.agnoton.app.builder.FILE_LIMIT
import com.agnoton.app.builder.NAME_LIMIT
import com.agnoton.app.builder.PROJECT_FILES
import com.agnoton.app.builder.PROJECT_LIMIT
import com.agnoton.app.builder.TERMUX_PERMISSION
import com.agnoton.app.builder.Termux
import com.agnoton.app.builder.builderStore
import com.agnoton.app.builder.exportProject
import com.agnoton.app.builder.newProject
import com.agnoton.app.builder.previewMarkup
import com.agnoton.design.AgnotonSpacing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
@Suppress("LongMethod")
internal fun BuilderScreen(back: () -> Unit) {
    val context = LocalContext.current
    val library by context.builderStore.data.collectAsStateWithLifecycle(BuilderLibrary())
    val scope = rememberCoroutineScope()
    var project by remember { mutableStateOf<BuilderProject?>(null) }
    var title by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    ReadingColumn {
        TextButton(onClick = { if (project != null) project = null else back() }) { Text("Back") }
        Text("Builder", style = MaterialTheme.typography.headlineMedium)
        val draft = project
        if (draft == null) {
            OutlinedTextField(
                title,
                { title = it.take(NAME_LIMIT) },
                label = { Text("Project name") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Button(onClick = { project = newProject(title) }, enabled = library.projects.size < PROJECT_LIMIT) {
                Text("Create website project")
            }
            library.projects.forEach { saved ->
                OutlinedButton(onClick = { project = saved }) { Text(saved.name) }
            }
        } else {
            ProjectEditor(
                draft,
                onEdit = { project = it },
                onSave = {
                    scope.launch {
                        notice =
                            try {
                                context.builderStore.updateData { value ->
                                    val projects = listOf(draft) + value.projects.filterNot { it.id == draft.id }
                                    value.copy(projects = projects.take(PROJECT_LIMIT))
                                }
                                "Project saved."
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                "Could not save the project. Check device storage."
                            }
                    }
                },
                onExport = {
                    scope.launch {
                        notice =
                            try {
                                val share = exportProject(context, draft)
                                context.startActivity(Intent.createChooser(share, "Share project ZIP"))
                                ""
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                "Could not export the project."
                            }
                    }
                },
            )
        }
        if (notice.isNotBlank()) Text(notice, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun ProjectEditor(
    project: BuilderProject,
    onEdit: (BuilderProject) -> Unit,
    onSave: () -> Unit,
    onExport: () -> Unit,
) {
    var file by remember(project.id) { mutableStateOf("index.html") }
    var preview by remember(project.id) { mutableStateOf(false) }
    Text(project.name, style = MaterialTheme.typography.titleLarge)
    PROJECT_FILES.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(AgnotonSpacing.gap)) {
            pair.forEach { name ->
                FilterChip(
                    selected = !preview && file == name,
                    onClick = {
                        file = name
                        preview = false
                    },
                    label = { Text(name) },
                )
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(AgnotonSpacing.gap)) {
        Button(onClick = onSave) { Text("Save") }
        OutlinedButton(onClick = { preview = !preview }) { Text(if (preview) "Edit" else "Preview") }
        OutlinedButton(onClick = onExport) { Text("ZIP") }
    }
    if (preview) {
        OfflinePreview(project)
    } else {
        OutlinedTextField(
            value = project.files[file].orEmpty(),
            onValueChange = { onEdit(project.copy(files = project.files + (file to it.take(FILE_LIMIT)))) },
            label = { Text(file) },
            modifier = Modifier.fillMaxWidth(),
            minLines = EDITOR_LINES,
        )
    }
    TermuxControls(project.files["main.py"].orEmpty())
}

@Composable
private fun OfflinePreview(project: BuilderProject) {
    val context = LocalContext.current
    val web =
        remember(context) {
            WebView(context).apply {
                settings.blockNetworkLoads = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                webViewClient =
                    object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: WebResourceRequest,
                        ): Boolean = true
                    }
            }
        }
    DisposableEffect(web) { onDispose { web.destroy() } }
    AndroidView(
        factory = { web },
        modifier = Modifier.fillMaxWidth().height(PREVIEW_HEIGHT.dp),
        update = { it.loadDataWithBaseURL(null, previewMarkup(project.files), "text/html", "UTF-8", null) },
    )
    Text("Preview renders HTML and CSS offline. Export includes all source files.")
}

@Composable
private fun TermuxControls(source: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var notice by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val grant =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            notice = if (it) "Termux permission granted. Tap the command again." else "Termux permission was declined."
        }
    val run: (String?) -> Unit = { code ->
        if (!Termux.installed(context)) {
            notice = "Termux is unavailable. Install it from F-Droid or GitHub and its Python package."
        } else if (ContextCompat.checkSelfPermission(context, TERMUX_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            grant.launch(TERMUX_PERMISSION)
        } else {
            busy = true
            scope.launch {
                try {
                    notice = Termux.run(context, code)
                } catch (_: ActivityNotFoundException) {
                    notice = "Termux is unavailable."
                } finally {
                    busy = false
                }
            }
        }
    }
    Text("Termux", style = MaterialTheme.typography.titleLarge)
    Text("Enable allow-external-apps in Termux and install its Python package before running offline.")
    OutlinedButton(onClick = { run(null) }, enabled = !busy) { Text("Run offline Python demo") }
    OutlinedButton(onClick = { run(source) }, enabled = !busy) { Text("Check main.py syntax") }
    if (busy) {
        Text("Waiting for Termux…")
    } else if (notice.isNotBlank()) {
        Text(notice)
    }
}

private const val PREVIEW_HEIGHT = 320
private const val EDITOR_LINES = 8
