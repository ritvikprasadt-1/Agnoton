package com.agnoton.app.extras

import android.content.Context
import androidx.datastore.dataStore
import com.agnoton.app.data.EncryptedData
import kotlinx.serialization.Serializable
import java.util.UUID
import java.util.concurrent.TimeUnit

@Serializable
internal data class StudyCard(
    val id: String,
    val question: String,
    val answer: String,
    val due: Long,
    val interval: Int = 0,
) {
    fun review(
        known: Boolean,
        now: Long,
    ): StudyCard {
        val next = if (known) (interval * 2).coerceIn(1, MAX_INTERVAL) else 0
        val delay = if (known) TimeUnit.DAYS.toMillis(next.toLong()) else TimeUnit.MINUTES.toMillis(RETRY_MINUTES)
        return copy(due = now + delay, interval = next)
    }
}

@Serializable
internal data class StudyLibrary(
    val cards: List<StudyCard> = emptyList(),
    val routines: List<DailyRoutine> = emptyList(),
)

internal val Context.studyStore by dataStore(
    fileName = "study.v1.enc",
    serializer = EncryptedData(StudyLibrary(), StudyLibrary.serializer(), "study", EXTRAS_BYTES),
)

internal fun makeCard(
    question: String,
    answer: String,
    now: Long,
): StudyCard? {
    val front = question.trim().take(CARD_PROMPT)
    val back = answer.trim().take(CARD_ANSWER)
    return if (front.isEmpty() || back.isEmpty()) null else StudyCard(UUID.randomUUID().toString(), front, back, now)
}

internal const val CARD_LIMIT = 80
internal const val CARD_PROMPT = 180
internal const val CARD_ANSWER = 900
private const val MAX_INTERVAL = 30
private const val RETRY_MINUTES = 10L
private const val EXTRAS_BYTES = 1_000_000
