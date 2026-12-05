package com.agnoton.app.companion

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.agnoton.app.data.EncryptedData
import com.agnoton.app.data.WebSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

@Serializable
internal data class TaskContent(
    val request: String = "",
    val answer: String = "",
    val sources: List<WebSource> = emptyList(),
)

internal enum class TaskKind(
    val label: String,
) {
    Reminder("Reminder"),
    Research("Public research"),
    Chat("Cloud chat"),
}

internal enum class TaskState { Waiting, Running, Done, Stopped, Failed }

@Entity(tableName = "companion_tasks")
internal data class CompanionTask(
    @PrimaryKey val id: String,
    val kind: String,
    val due: Long,
    val state: String,
    val payload: ByteArray,
)

@Dao
internal abstract class TaskDao {
    @Query("SELECT * FROM companion_tasks ORDER BY due DESC LIMIT 32")
    abstract fun observe(): kotlinx.coroutines.flow.Flow<List<CompanionTask>>

    @Query("SELECT * FROM companion_tasks WHERE id = :id")
    abstract suspend fun get(id: String): CompanionTask?

    @Query("SELECT * FROM companion_tasks WHERE state IN ('Waiting','Running')")
    abstract suspend fun unfinished(): List<CompanionTask>

    @Query("SELECT count(*) FROM companion_tasks WHERE state IN ('Waiting','Running')")
    abstract suspend fun pendingCount(): Int

    @Insert
    abstract suspend fun insert(task: CompanionTask)

    @Query(
        "DELETE FROM companion_tasks WHERE id IN (SELECT id FROM companion_tasks " +
            "WHERE state NOT IN ('Waiting','Running') ORDER BY due DESC LIMIT -1 OFFSET 16)",
    )
    abstract suspend fun prune()

    @Transaction
    open suspend fun enqueue(task: CompanionTask): Boolean {
        if (pendingCount() >= MAX_PENDING) return false
        prune()
        insert(task)
        return true
    }

    @Query("UPDATE companion_tasks SET state = 'Running' WHERE id = :id AND state IN ('Waiting','Running')")
    abstract suspend fun start(id: String): Int

    @Query("UPDATE companion_tasks SET state = :state, payload = :payload WHERE id = :id AND state = 'Running'")
    abstract suspend fun finish(
        id: String,
        state: String,
        payload: ByteArray,
    ): Int

    @Query("UPDATE companion_tasks SET state = 'Stopped' WHERE id = :id AND state IN ('Waiting','Running')")
    abstract suspend fun stop(id: String): Int

    @Transaction
    open suspend fun stopAll(): List<String> = unfinished().map { it.id }.also { ids -> ids.forEach { stop(it) } }
}

@Database(entities = [CompanionTask::class], version = 1)
internal abstract class CompanionDatabase : RoomDatabase() {
    abstract fun tasks(): TaskDao
}

internal class CompanionQueue private constructor(
    context: Context,
) {
    val dao = Room.databaseBuilder(context, CompanionDatabase::class.java, "companion.db").build().tasks()
    private val work = WorkManager.getInstance(context)

    suspend fun add(
        kind: TaskKind,
        prompt: String,
        delayMinutes: Int,
    ): Boolean {
        enableRecovery()
        val task =
            CompanionTask(
                UUID.randomUUID().toString(),
                kind.name,
                System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(delayMinutes.toLong()),
                TaskState.Waiting.name,
                encodeTask(TaskContent(prompt)),
            )
        val inserted = dao.enqueue(task)
        if (inserted) schedule(task)
        return inserted
    }

    fun enableRecovery() {
        val repair = PeriodicWorkRequestBuilder<QueueRecoveryWorker>(RECOVERY_MINUTES, TimeUnit.MINUTES).build()
        work.enqueueUniquePeriodicWork("companion-recovery", ExistingPeriodicWorkPolicy.KEEP, repair)
    }

    suspend fun recover() = dao.unfinished().forEach(::schedule)

    suspend fun stop(id: String) {
        if (dao.stop(id) > 0) work.cancelUniqueWork(workName(id))
    }

    suspend fun stopAll() {
        dao.stopAll().forEach { work.cancelUniqueWork(workName(it)) }
    }

    private fun schedule(task: CompanionTask) {
        val delay = (task.due - System.currentTimeMillis()).coerceAtLeast(0)
        val request =
            OneTimeWorkRequestBuilder<CompanionWorker>()
                .setInputData(workDataOf(TASK_ID to task.id))
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
        if (task.kind != TaskKind.Reminder.name) {
            request.setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        }
        work.enqueueUniqueWork(workName(task.id), ExistingWorkPolicy.KEEP, request.build())
    }

    companion object {
        @Volatile private var instance: CompanionQueue? = null

        fun from(context: Context): CompanionQueue =
            instance ?: synchronized(this) {
                instance ?: CompanionQueue(context.applicationContext).also { instance = it }
            }
    }
}

internal suspend fun encodeTask(content: TaskContent): ByteArray =
    withContext(Dispatchers.IO) {
        ByteArrayOutputStream().use { output ->
            queueCipher.writeTo(content, output)
            output.toByteArray()
        }
    }

internal suspend fun decodeTask(payload: ByteArray): TaskContent =
    withContext(Dispatchers.IO) { queueCipher.readFrom(payload.inputStream()) }

private val queueCipher = EncryptedData(TaskContent(), TaskContent.serializer(), "companion", MAX_ENVELOPE_BYTES)
internal const val MAX_DELAY_MINUTES = 1_440
internal const val TASK_ID = "task-id"
private const val MAX_PENDING = 16
private const val MAX_ENVELOPE_BYTES = 256_000
private const val RECOVERY_MINUTES = 15L

private fun workName(id: String) = "companion-$id"
