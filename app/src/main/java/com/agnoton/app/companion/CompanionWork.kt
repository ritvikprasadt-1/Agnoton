package com.agnoton.app.companion

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.agnoton.app.agent.AgentIntent
import com.agnoton.app.agent.AgentTasks
import com.agnoton.app.agent.Approvals
import com.agnoton.app.agent.PageObservation
import com.agnoton.app.agent.PublicWeb
import com.agnoton.app.agent.ResearchLoop
import com.agnoton.app.agent.ResearchSources
import com.agnoton.app.agent.agentIntent
import com.agnoton.app.brain.BrainGateway
import com.agnoton.app.data.BrainMode
import com.agnoton.app.data.Message
import com.agnoton.app.data.ResearchMode
import com.agnoton.app.data.Role
import com.agnoton.app.data.foundationStore
import com.agnoton.app.effectiveGateway
import com.agnoton.app.extras.ConnectionKind
import com.agnoton.app.extras.PrivacyHistory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

class CompanionWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val id = inputData.getString(TASK_ID) ?: return Result.failure()
        val dao = CompanionQueue.from(applicationContext).dao
        dao.get(id)?.let { task ->
            when {
                task.state == TaskState.Done.name -> CompanionNotifications.completed(applicationContext, task)
                dao.start(id) == 1 -> runTask(task, dao)
                else -> Unit
            }
        }
        return Result.success()
    }

    private suspend fun runTask(
        task: CompanionTask,
        dao: TaskDao,
    ) {
        val id = task.id
        if (task.kind != TaskKind.Reminder.name) CompanionNotifications.progressing(applicationContext, task)
        val outcome =
            try {
                execute(task, decodeTask(task.payload))
            } catch (cancelled: CancellationException) {
                CompanionNotifications.clearProgress(applicationContext, id)
                throw cancelled
            } catch (_: Exception) {
                TaskState.Failed to TaskContent(answer = "Agnoton could not complete this scheduled task.")
            }
        CompanionNotifications.clearProgress(applicationContext, id)
        if (dao.finish(id, outcome.first.name, encodeTask(outcome.second)) == 1) {
            CompanionNotifications.completed(applicationContext, task.copy(state = outcome.first.name))
        }
    }

    private suspend fun execute(
        task: CompanionTask,
        content: TaskContent,
    ): Pair<TaskState, TaskContent> =
        when (task.kind) {
            TaskKind.Reminder.name -> TaskState.Done to content.copy(answer = "Reminder due")
            TaskKind.Chat.name -> runCloudChat(content)
            else -> runResearch(content)
        }

    private suspend fun runCloudChat(content: TaskContent): Pair<TaskState, TaskContent> {
        val prefs =
            applicationContext.foundationStore.data
                .first()
                .preferences
        val url = effectiveGateway(prefs)
        if (prefs.mode == BrainMode.Private || !prefs.allowCloud || url.isBlank()) {
            return TaskState.Failed to content.copy(answer = "Cloud chat is off. Review Settings before sending again.")
        }
        val gateway = BrainGateway()
        PrivacyHistory.add(applicationContext, ConnectionKind.Gateway)
        val session = gateway.openSession(url)
        val result = StringBuilder()
        gateway.stream(session, prefs.mode, listOf(Message(Role.User, content.request))).collect {
            result.append(it.text)
            require(result.length <= MAX_TASK_REPLY)
        }
        val text = result.toString()
        val status = if (text.isBlank()) TaskState.Failed else TaskState.Done
        return status to content.copy(answer = text.ifBlank { "The gateway returned no text." })
    }

    private suspend fun runResearch(content: TaskContent): Pair<TaskState, TaskContent> {
        val store = applicationContext.foundationStore
        val snapshot = store.data.first()
        val intent = scheduledResearch(content.request)
        if (intent == null || snapshot.preferences.mode == BrainMode.Private || !snapshot.preferences.allowWeb) {
            val message = "Public research is unavailable. Check your web and privacy settings."
            return TaskState.Failed to content.copy(answer = message)
        }
        PrivacyHistory.add(applicationContext, ConnectionKind.PublicResearch)
        val web = ResearchLoop(ResearchSources(PublicWeb())) { PageObservation(it, headless = false) }
        val result = AgentTasks(store, web, Approvals()).run(intent, snapshot) {}
        val status = if (result.sources.isEmpty()) TaskState.Failed else TaskState.Done
        return status to content.copy(answer = result.text, sources = result.sources)
    }
}

class QueueRecoveryWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        CompanionQueue.from(applicationContext).recover()
        return Result.success()
    }
}

internal fun scheduledResearch(prompt: String): AgentIntent? =
    when (val intent = agentIntent(prompt, ResearchMode.Background)) {
        is AgentIntent.Search -> intent.takeIf { it.mode == ResearchMode.Background }
        is AgentIntent.Browse -> intent.takeIf { it.mode == ResearchMode.Background }
        else -> null
    }

private const val MAX_TASK_REPLY = 2_400
