package com.agnoton.app.brain.local

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

internal class ModelManager(
    private val context: Context,
) {
    private val folder = File(context.filesDir, "local-brain")
    private val transfer = ModelTransfer(downloadClient) { allocatableBytes(context, it) }
    val catalog: ModelCatalog by lazy { ModelCatalog.read(context) }

    fun installed(model: ModelManifest): Boolean =
        model.supported && model.files.all { File(File(folder, model.id), it.name).length() == it.sizeBytes }

    fun list(): List<ModelManifest> = catalog.models.filter(::installed)

    fun progress(model: ModelManifest): Flow<WorkInfo?> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(workName(model)).let { entries ->
            kotlinx.coroutines.flow.flow {
                entries.collect { info -> emit(info.lastOrNull { !it.state.isFinished } ?: info.lastOrNull()) }
            }
        }

    fun enqueue(
        model: ModelManifest,
        wifiOnly: Boolean = true,
    ) {
        require(model.supported)
        val job =
            OneTimeWorkRequestBuilder<ModelDownloadWorker>()
                .setConstraints(
                    Constraints
                        .Builder()
                        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                        .build(),
                ).setInputData(workDataOf(MODEL_ID to model.id, WIFI_ONLY to wifiOnly))
                .build()
        WorkManager.getInstance(context).enqueueUniqueWork(workName(model), ExistingWorkPolicy.KEEP, job)
    }

    suspend fun download(
        model: ModelManifest,
        progress: suspend (Long) -> Unit,
    ) = prepare(model) { file, stage -> transfer.download(file, stage, progress) }

    @Suppress("TooGenericExceptionCaught")
    suspend fun importFile(
        model: ModelManifest,
        uri: Uri,
        progress: suspend (Long) -> Unit,
    ) = prepare(model, suffix = "import") { file, stage ->
        try {
            val input =
                context.contentResolver.openInputStream(uri)
                    ?: throw IOException("Couldn't open the selected file.")
            transfer.importFile(file, input, stage, progress)
        } catch (error: Exception) {
            stage.delete()
            throw error
        }
    }

    suspend fun delete(model: ModelManifest) =
        withContext(Dispatchers.IO) {
            WorkManager
                .getInstance(context)
                .cancelUniqueWork(workName(model))
                .result
                .get(CANCEL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            modelFilesLock.withLock {
                File(folder, model.id).deleteRecursively()
                File(folder, "${model.id}.part").deleteRecursively()
                File(folder, "${model.id}.import").deleteRecursively()
            }
        }

    suspend fun checkedFile(model: ModelManifest): File {
        require(model.supported)
        val file = model.files.single()
        val path = File(File(folder, model.id), file.name)
        if (!transfer.verified(file, path)) {
            throw EngineFailure(EngineError.LoadFailed, "Reinstall the model to repair its integrity.")
        }
        return path
    }

    private suspend fun prepare(
        model: ModelManifest,
        suffix: String = "part",
        copy: suspend (ModelFile, File) -> Unit,
    ) = withContext(Dispatchers.IO) {
        require(model.supported)
        modelFilesLock.withLock {
            if (installed(model)) return@withLock
            val staging = File(folder, "${model.id}.$suffix").apply { mkdirs() }
            val target = File(folder, model.id)
            val file = model.files.single()
            copy(file, File(staging, file.name))
            if (target.exists() && !target.deleteRecursively()) throw IOException("Couldn't replace the model.")
            if (!staging.renameTo(target)) throw IOException("Couldn't install the verified model.")
        }
    }
}

internal class ModelDownloadWorker(
    context: Context,
    work: WorkerParameters,
) : CoroutineWorker(context, work) {
    @Suppress("ReturnCount")
    override suspend fun doWork(): Result {
        if (inputData.getBoolean(WIFI_ONLY, true)) {
            val network = applicationContext.getSystemService(ConnectivityManager::class.java)
            val wifi =
                network
                    .getNetworkCapabilities(network.activeNetwork)
                    ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            if (!wifi) return Result.retry()
        }
        val manager = ModelManager(applicationContext)
        val model =
            manager.catalog.models.firstOrNull { it.id == inputData.getString(MODEL_ID) && it.supported }
                ?: return Result.failure()
        return try {
            manager.download(model) { setProgress(workDataOf(DOWNLOAD_BYTES to it)) }
            Result.success()
        } catch (error: ModelTransferFailure) {
            Result.failure(workDataOf(DOWNLOAD_MESSAGE to error.message))
        } catch (error: IOException) {
            if (runAttemptCount < DOWNLOAD_RETRIES) {
                Result.retry()
            } else {
                Result.failure(workDataOf(DOWNLOAD_MESSAGE to error.message))
            }
        }
    }
}

private val modelFilesLock = Mutex()
private val downloadClient = OkHttpClient.Builder().readTimeout(DOWNLOAD_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS).build()

private fun workName(model: ModelManifest): String = "model-${model.id}"

private const val WIFI_ONLY = "wifiOnly"
private const val MODEL_ID = "modelId"
internal const val DOWNLOAD_MESSAGE = "message"
internal const val DOWNLOAD_BYTES = "bytes"

private const val CANCEL_TIMEOUT_SECONDS = 10L
private const val DOWNLOAD_READ_TIMEOUT_SECONDS = 20L
private const val DOWNLOAD_RETRIES = 5
