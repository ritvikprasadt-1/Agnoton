package com.agnoton.app.offline

import android.app.ActivityManager
import android.app.DownloadManager
import android.content.Context
import android.os.ParcelFileDescriptor.AutoCloseInputStream
import android.os.Process
import android.os.storage.StorageManager
import androidx.core.content.edit
import androidx.core.net.toUri
import com.agnoton.app.extras.ConnectionKind
import com.agnoton.app.extras.PrivacyHistory
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.security.DigestInputStream
import java.security.MessageDigest

internal class OfflineModel(
    private val context: Context,
) {
    private val manager = context.getSystemService(DownloadManager::class.java)
    private val journal = context.getSharedPreferences("offline-download", Context.MODE_PRIVATE)
    private val installed = File(context.filesDir, MODEL_FILE)
    private val partial = File(context.filesDir, MODEL_FILE + ".staging")
    private val downloadId get() = journal.getLong(DOWNLOAD_ID, -1)

    fun supported(): Boolean = Process.is64Bit() && memory().totalMem >= TOTAL_RAM

    fun available(): Boolean = supported() && installed.length() == MODEL_BYTES && memory().availMem >= AVAILABLE_RAM

    @Suppress("ReturnCount")
    fun snapshot(): String {
        if (installed.length() == MODEL_BYTES) {
            return if (available()) "Installed · ready on this phone" else "Installed · free memory to use it"
        }
        if (!supported()) return "Requires a 64-bit device with at least 4 GiB of usable RAM."
        return manager.query(DownloadManager.Query().setFilterById(downloadId))?.use { row ->
            if (!row.moveToFirst()) return@use "Not installed"
            val status = row.getInt(row.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> "Downloaded · verifying integrity"
                DownloadManager.STATUS_FAILED -> "Download failed · retry when ready"
                else -> {
                    val bytes = row.getLong(row.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    "Wi-Fi download · ${bytes.coerceAtLeast(0) / MIB} of ${MODEL_BYTES / MIB} MiB"
                }
            }
        } ?: "Not installed"
    }

    @Suppress("ReturnCount")
    fun request(): String {
        if (!supported()) return snapshot()
        val now = snapshot()
        if (installed.exists() || now.startsWith("Wi-Fi") || now.startsWith("Downloaded")) return now
        if (!hasRoomForModel()) {
            return "Free at least 800 MiB to download and verify the model."
        }
        if (downloadId >= 0) manager.remove(downloadId)
        val request =
            DownloadManager
                .Request(MODEL_URL.toUri())
                .setTitle("Agnoton offline model")
                .setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI)
                .setAllowedOverMetered(false)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalFilesDir(context, "models", MODEL_FILE)
        journal.edit { putLong(DOWNLOAD_ID, manager.enqueue(request)) }
        PrivacyHistory.add(context, ConnectionKind.ModelDownload)
        return snapshot()
    }

    suspend fun installIfReady(): String =
        withContext(Dispatchers.IO) {
            modelLock.withLock {
                if (installed.length() == MODEL_BYTES || downloadId < 0) return@withLock snapshot()
                val id = downloadId
                if (manager.getUriForDownloadedFile(id) == null) return@withLock snapshot()
                var cancelled = false
                try {
                    val digest = MessageDigest.getInstance("SHA-256")
                    val same =
                        DigestInputStream(AutoCloseInputStream(manager.openDownloadedFile(id)), digest).use { input ->
                            partial.outputStream().use { output ->
                                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                                var total = 0L
                                var count = input.read(buffer)
                                while (count >= 0 && total <= MODEL_BYTES) {
                                    ensureActive()
                                    output.write(buffer, 0, count)
                                    total += count
                                    count = input.read(buffer)
                                }
                                total == MODEL_BYTES
                            }
                        }
                    val checksum = digest.digest().joinToString("") { "%02x".format(it) }
                    if (same && checksum == MODEL_HASH && partial.renameTo(installed)) {
                        snapshot()
                    } else {
                        "Model verification failed. Download again over Wi-Fi."
                    }
                } catch (error: kotlinx.coroutines.CancellationException) {
                    cancelled = true
                    throw error
                } finally {
                    partial.delete()
                    if (!cancelled) {
                        manager.remove(id)
                        journal.edit { remove(DOWNLOAD_ID) }
                    }
                }
            }
        }

    suspend fun remove() =
        withContext(Dispatchers.IO) {
            modelLock.withLock {
                if (downloadId >= 0) manager.remove(downloadId)
                journal.edit { remove(DOWNLOAD_ID) }
                partial.delete()
                installed.delete()
            }
        }

    suspend fun answer(prompt: String): String? =
        withContext(Dispatchers.IO) {
            modelLock.withLock {
                if (!available()) return@withLock null
                try {
                    val config =
                        EngineConfig(
                            modelPath = installed.path,
                            backend = Backend.CPU(),
                            maxNumTokens = MODEL_CONTEXT,
                            cacheDir = context.cacheDir.path,
                        )
                    Engine(config).use { engine ->
                        engine.initialize()
                        engine.createConversation().use { chat ->
                            val text = StringBuilder()
                            withTimeoutOrNull(MODEL_TIMEOUT) {
                                chat.sendMessageAsync(prompt.take(MODEL_PROMPT_CHARS)).collect { token ->
                                    val remaining = MODEL_REPLY_CHARS - text.length
                                    if (remaining > 0) text.append(token.toString().take(remaining))
                                }
                            }
                            text.toString().trim().takeIf(String::isNotBlank)
                        }
                    }
                } catch (_: LinkageError) {
                    null
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            }
        }

    private fun hasRoomForModel(): Boolean {
        val storage = context.getSystemService(StorageManager::class.java)
        val staging = context.getExternalFilesDir("models") ?: return false
        val privateVolume = storage.getUuidForPath(context.filesDir)
        val stagingVolume = storage.getUuidForPath(staging)
        return if (privateVolume == stagingVolume) {
            storage.getAllocatableBytes(privateVolume) >= REQUIRED_DISK
        } else {
            storage.getAllocatableBytes(privateVolume) >= MODEL_BYTES &&
                storage.getAllocatableBytes(stagingVolume) >= MODEL_BYTES
        }
    }

    private fun memory() =
        ActivityManager.MemoryInfo().also {
            context.getSystemService(ActivityManager::class.java).getMemoryInfo(it)
        }
}

private val modelLock = Mutex()
private const val MIB = 1024L * 1024L
private const val TOTAL_RAM = 4096L * MIB
private const val AVAILABLE_RAM = 1350L * MIB
private const val REQUIRED_DISK = 800L * MIB
private const val MODEL_BYTES = 373_719_040L
private const val DOWNLOAD_ID = "download_id"
private const val MODEL_FILE = "smollm2-360m.litertlm"
private const val MODEL_TIMEOUT = 45_000L
private const val MODEL_CONTEXT = 768
private const val MODEL_PROMPT_CHARS = 1200
private const val MODEL_REPLY_CHARS = 2400
private const val MODEL_HASH = "8e2834da211b439751af968ed650febdde5a8cb8d88bc6c1a3059f049caa5c2e"
private const val MODEL_URL =
    "https://huggingface.co/litert-community/SmolLM2-360M-Instruct/resolve/" +
        "327625a06971d1333da38549f7680e30ced80a6e/SmolLM2_360M_instruct.litertlm"
