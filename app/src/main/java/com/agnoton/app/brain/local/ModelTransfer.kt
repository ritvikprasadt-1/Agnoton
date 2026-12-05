package com.agnoton.app.brain.local

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

internal class ModelTransfer(
    private val client: OkHttpClient,
    private val freeBytes: (File) -> Long = { it.usableSpace },
) {
    suspend fun download(
        file: ModelFile,
        stage: File,
        progress: suspend (Long) -> Unit,
    ) = withContext(Dispatchers.IO) {
        if (stage.length() > file.sizeBytes) stage.delete()
        val offset = stage.length()
        ensureSpace(file.sizeBytes - offset, stage.parentFile!!)
        if (offset == file.sizeBytes) {
            verify(file, stage)
            return@withContext
        }
        val request = Request.Builder().url(file.url).header("Accept-Encoding", "identity")
        if (offset > 0L) request.header("Range", "bytes=$offset-")
        client.newCall(request.build()).execute().use { response ->
            val contentRange = "bytes $offset-${file.sizeBytes - 1}/${file.sizeBytes}"
            if (response.code == HTTP_PARTIAL && response.header("Content-Range") != contentRange) {
                stage.delete()
                throw IOException("Server returned the wrong byte range.")
            }
            if (response.code !in setOf(HTTP_OK, HTTP_PARTIAL)) {
                throw IOException("Download server returned HTTP ${response.code}.")
            }
            if (!response.request.url.isHttps && request.build().url.isHttps) {
                throw IOException("Insecure download redirect.")
            }
            val start = if (response.code == HTTP_PARTIAL) offset else 0L
            if (start == 0L) ensureSpace(file.sizeBytes - offset, stage.parentFile!!)
            val body = response.body ?: throw IOException("The download had no data.")
            copy(body.byteStream(), stage, start, file.sizeBytes, progress)
        }
        verify(file, stage)
    }

    suspend fun importFile(
        file: ModelFile,
        source: InputStream,
        stage: File,
        progress: suspend (Long) -> Unit,
    ) = withContext(Dispatchers.IO) {
        ensureSpace(file.sizeBytes, stage.parentFile!!)
        source.use { copy(it, stage, 0, file.sizeBytes, progress) }
        verify(file, stage)
    }

    suspend fun verified(
        file: ModelFile,
        path: File,
    ): Boolean =
        withContext(Dispatchers.IO) {
            if (!path.isFile || path.length() != file.sizeBytes) return@withContext false
            val digest = MessageDigest.getInstance("SHA-256")
            path.inputStream().buffered().use { input ->
                val buffer = ByteArray(TRANSFER_BUFFER_BYTES)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) } == file.sha256
        }

    private fun ensureSpace(
        bytes: Long,
        directory: File,
    ) {
        if (freeBytes(directory) < bytes + bytes / STORAGE_MARGIN_DIVISOR) {
            throw ModelTransferFailure("Free at least 20% more storage than the model needs.")
        }
    }

    private suspend fun copy(
        source: InputStream,
        stage: File,
        offset: Long,
        size: Long,
        progress: suspend (Long) -> Unit,
    ) {
        var total = offset
        var reported = offset
        java.io.FileOutputStream(stage, offset > 0L).use { output ->
            val buffer = ByteArray(TRANSFER_BUFFER_BYTES)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = source.read(buffer)
                if (count < 0) break
                total += count
                if (total > size) throw ModelTransferFailure("The file is larger than the approved model.")
                output.write(buffer, 0, count)
                if (total - reported >= PROGRESS_INTERVAL_BYTES) {
                    reported = total
                    progress(total)
                }
            }
            output.fd.sync()
        }
        if (total != size) throw IOException("Incomplete model file. Retry to resume.")
        progress(total)
    }

    private suspend fun verify(
        file: ModelFile,
        stage: File,
    ) {
        if (!verified(file, stage)) {
            stage.delete()
            throw ModelTransferFailure("SHA-256 did not match the approved model file.")
        }
    }
}

internal class ModelTransferFailure(
    message: String,
) : IOException(message)

private const val HTTP_OK = 200
private const val HTTP_PARTIAL = 206
private const val TRANSFER_BUFFER_BYTES = 256 * 1024
private const val STORAGE_MARGIN_DIVISOR = 5
private const val PROGRESS_INTERVAL_BYTES = 4 * 1024 * 1024L
