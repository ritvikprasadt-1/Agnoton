package com.agnoton.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.agnoton.app.extras.Passage
import com.agnoton.app.extras.SHARED_TEXT_LIMIT
import com.agnoton.app.extras.SharedMaterial
import com.agnoton.app.extras.evidenceFor
import com.agnoton.app.extras.readLocalPdf
import kotlinx.coroutines.CancellationException

@Composable
internal fun ReadLocally(shared: SharedMaterial?) {
    val context = LocalContext.current
    var selected by remember(shared) { mutableStateOf(shared?.pdf) }
    var excerpt by remember(shared) { mutableStateOf(shared?.text.orEmpty()) }
    var quote by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var pages by remember { mutableStateOf(emptyList<Passage>()) }
    var hits by remember { mutableStateOf(emptyList<Passage>()) }
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> selected = uri }
    LaunchedEffect(selected) {
        val file = selected ?: return@LaunchedEffect
        pages = emptyList()
        hits = emptyList()
        notice = "Reading local PDF…"
        try {
            pages = readLocalPdf(context, file)
            notice = if (pages.isEmpty()) "This PDF has no readable text layer." else "Loaded ${pages.size} text pages."
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: IllegalArgumentException) {
            notice = error.message ?: "Agnoton could not read that PDF."
        } catch (_: Exception) {
            notice = "Agnoton could not read that PDF."
        }
    }
    Text("Ask about selected text or a PDF", style = MaterialTheme.typography.titleLarge)
    OutlinedButton(onClick = { chooser.launch(arrayOf("application/pdf")) }) { Text("Choose PDF") }
    OutlinedTextField(
        excerpt,
        { excerpt = it.take(SHARED_TEXT_LIMIT) },
        label = { Text("Selected or pasted text") },
        modifier = Modifier.fillMaxWidth(),
        maxLines = EXCERPT_LINES,
    )
    OutlinedTextField(
        quote,
        { quote = it.take(QUESTION_CHARS) },
        label = { Text("Question") },
        modifier = Modifier.fillMaxWidth(),
    )
    Button(
        onClick = {
            hits = evidenceFor(quote, pages + Passage("Shared text", excerpt))
            notice = if (hits.isEmpty()) "No matching passages. Try a word that appears in the source." else ""
        },
        enabled = quote.isNotBlank() && (excerpt.isNotBlank() || pages.isNotEmpty()),
    ) { Text("Find local evidence") }
    if (notice.isNotBlank()) Text(notice)
    hits.forEach { passage ->
        Text(passage.label, style = MaterialTheme.typography.titleSmall)
        Text(passage.text)
    }
}

private const val EXCERPT_LINES = 7
private const val QUESTION_CHARS = 240
