package com.agnoton.app.extras

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.agnoton.app.companion.CompanionNotifications
import com.agnoton.app.companion.CompanionTask
import com.agnoton.app.companion.TaskState
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.TimeUnit

@Serializable
internal data class DailyRoutine(
    val id: String,
    val time: String,
    val title: String,
    val charging: Boolean,
)

internal fun parseRoutine(
    input: String,
    charging: Boolean,
): DailyRoutine? {
    val match = ROUTINE.matchEntire(input.trim()) ?: return null
    val (clock, title) = match.destructured
    return runCatching { LocalTime.parse(clock) }.getOrNull()?.let {
        DailyRoutine(UUID.randomUUID().toString(), clock, title.trim().take(TITLE_LIMIT), charging)
    }
}

internal fun nextRoutine(
    routine: DailyRoutine,
    now: Instant,
    zone: ZoneId,
): Instant {
    val local = now.atZone(zone)
    val desired = LocalTime.parse(routine.time)
    val today =
        local
            .toLocalDate()
            .atTime(desired)
            .atZone(zone)
            .toInstant()
    return if (today > now) {
        today
    } else {
        local
            .toLocalDate()
            .plusDays(1)
            .atTime(desired)
            .atZone(zone)
            .toInstant()
    }
}

internal suspend fun saveRoutine(
    context: Context,
    routine: DailyRoutine,
): Boolean {
    val state =
        context.studyStore.updateData { library ->
            if (library.routines.size >= ROUTINE_LIMIT) library else library.copy(routines = library.routines + routine)
        }
    if (routine !in state.routines) return false
    scheduleRoutine(context, routine)
    return true
}

internal suspend fun stopRoutine(
    context: Context,
    id: String,
) {
    context.studyStore.updateData { it.copy(routines = it.routines.filterNot { routine -> routine.id == id }) }
    WorkManager.getInstance(context).cancelAllWorkByTag("routine-$id")
}

internal fun scheduleRoutine(
    context: Context,
    routine: DailyRoutine,
) {
    val now = Instant.now()
    val at = nextRoutine(routine, now, ZoneId.systemDefault()).toEpochMilli()
    val request =
        OneTimeWorkRequestBuilder<DailyRoutineWorker>()
            .setInputData(workDataOf(ROUTINE_KEY to routine.id))
            .setInitialDelay((at - now.toEpochMilli()).coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiresCharging(routine.charging).build())
            .addTag("routine-${routine.id}")
            .build()
    WorkManager.getInstance(context).enqueueUniqueWork("routine-${routine.id}-$at", ExistingWorkPolicy.KEEP, request)
}

class DailyRoutineWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val id = inputData.getString(ROUTINE_KEY) ?: return Result.failure()
        applicationContext.studyStore.data.first().routines.firstOrNull { it.id == id }?.let { routine ->
            scheduleRoutine(applicationContext, routine)
            val now = System.currentTimeMillis()
            val task = CompanionTask(routine.id, "Routine", now, TaskState.Done.name, byteArrayOf())
            CompanionNotifications.completed(applicationContext, task)
        }
        return Result.success()
    }
}

private val ROUTINE = Regex("""(?i)^every day at ([0-9]{2}:[0-9]{2}) (?:to |for )?(.{1,100})$""")
private const val ROUTINE_KEY = "routine-id"
private const val ROUTINE_LIMIT = 8
private const val TITLE_LIMIT = 100
