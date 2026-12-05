package com.agnoton.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.agnoton.app.extras.CARD_ANSWER
import com.agnoton.app.extras.CARD_LIMIT
import com.agnoton.app.extras.CARD_PROMPT
import com.agnoton.app.extras.StudyLibrary
import com.agnoton.app.extras.makeCard
import com.agnoton.app.extras.studyStore
import com.agnoton.design.AgnotonSpacing
import kotlinx.coroutines.launch

@Composable
internal fun StudyCards(
    library: StudyLibrary,
    answerFromChat: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var question by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    val due = library.cards.firstOrNull { it.due <= System.currentTimeMillis() }
    var revealed by remember(due?.id, due?.due) { mutableStateOf(false) }
    Text("Study cards", style = MaterialTheme.typography.titleLarge)
    Text("${library.cards.size} saved")
    due?.let { card ->
        Text(card.question, style = MaterialTheme.typography.titleMedium)
        if (revealed) {
            Text(card.answer)
            Row(horizontalArrangement = Arrangement.spacedBy(AgnotonSpacing.gap)) {
                for ((label, known) in listOf("Again" to false, "Got it" to true)) {
                    OutlinedButton(onClick = {
                        scope.launch {
                            val review = card.review(known, System.currentTimeMillis())
                            context.studyStore.updateData { value ->
                                value.copy(cards = value.cards.map { if (it.id == review.id) review else it })
                            }
                        }
                    }) { Text(label) }
                }
            }
        } else {
            Button(onClick = { revealed = true }) { Text("Reveal answer") }
        }
    }
    if (answerFromChat.isNotBlank()) {
        OutlinedButton(onClick = { answer = answerFromChat.take(CARD_ANSWER) }) { Text("Use latest chat text") }
    }
    OutlinedTextField(
        question,
        { question = it.take(CARD_PROMPT) },
        label = { Text("Flashcard question") },
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        answer,
        { answer = it.take(CARD_ANSWER) },
        label = { Text("Flashcard answer") },
        modifier = Modifier.fillMaxWidth(),
    )
    Button(
        onClick = {
            val card = makeCard(question, answer, System.currentTimeMillis())
            if (card != null) {
                scope.launch {
                    context.studyStore.updateData { value -> value.copy(cards = (value.cards + card).take(CARD_LIMIT)) }
                    question = ""
                    answer = ""
                }
            }
        },
        enabled = question.isNotBlank() && answer.isNotBlank() && library.cards.size < CARD_LIMIT,
    ) { Text("Save flashcard") }
}
