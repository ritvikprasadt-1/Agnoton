package com.agnoton.app.builder

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID

internal object Termux {
    private val pending = mutableMapOf<String, CompletableDeferred<String>>()

    fun installed(context: Context): Boolean = context.packageManager.resolveService(commandIntent(), 0) != null

    @Suppress("ReturnCount")
    suspend fun run(
        context: Context,
        pythonSource: String? = null,
    ): String {
        if (!installed(context)) return "Install the supported F-Droid or GitHub edition of Termux."
        if (ContextCompat.checkSelfPermission(context, TERMUX_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            return "Grant Agnoton the Termux Run Command permission."
        }
        val dataDir =
            runCatching { context.packageManager.getApplicationInfo("com.termux", 0).dataDir }.getOrNull()
                ?: return "Termux is no longer available."
        val python = File(dataDir, "files/usr/bin/python").absolutePath
        val id = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<String>()
        pending[id] = deferred
        try {
            val callback =
                PendingIntent.getBroadcast(
                    context,
                    0,
                    Intent(context, TermuxResultReceiver::class.java).setAction(RESULT_PREFIX + id),
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_ONE_SHOT,
                )
            val command =
                commandIntent()
                    .putExtra("com.termux.RUN_COMMAND_PATH", python)
                    .putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arguments(pythonSource))
                    .putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
                    .putExtra("com.termux.RUN_COMMAND_PENDING_INTENT", callback)
            context.startService(command)
            return withTimeoutOrNull(RESULT_TIMEOUT) { deferred.await() }
                ?: "Termux did not return a result. Check allow-external-apps and that Python is installed."
        } catch (_: SecurityException) {
            return "Termux denied the request. Check permissions in Android Settings."
        } catch (_: IllegalStateException) {
            return "Open Agnoton in the foreground to run this command."
        } finally {
            pending.remove(id)
        }
    }

    fun complete(intent: Intent) {
        val id = intent.action?.removePrefix(RESULT_PREFIX) ?: return
        val result = intent.getBundleExtra("result") ?: return
        val output = result.getString("stdout").orEmpty().take(RESULT_LIMIT)
        val error = (result.getString("stderr").orEmpty() + result.getString("errmsg").orEmpty()).take(RESULT_LIMIT)
        val code = result.getInt("exitCode", -1)
        pending[id]?.complete(listOf("Exit code $code", output, error).filter(String::isNotBlank).joinToString("\n"))
    }

    private fun commandIntent() =
        Intent("com.termux.RUN_COMMAND")
            .setComponent(ComponentName("com.termux", "com.termux.app.RunCommandService"))

    internal fun arguments(source: String?): Array<String> =
        if (source == null) {
            arrayOf("-I", "-S", "-c", "print(sum([12, 18, 6]))")
        } else {
            arrayOf("-I", "-S", "-c", PYTHON_CHECK, source.take(FILE_LIMIT))
        }
}

class TermuxResultReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) = Termux.complete(intent)
}

internal const val TERMUX_PERMISSION = "com.termux.permission.RUN_COMMAND"
private const val RESULT_PREFIX = "com.agnoton.termux.RESULT."
private const val RESULT_TIMEOUT = 20_000L
private const val RESULT_LIMIT = 2_000
private const val PYTHON_CHECK = "import ast,sys; ast.parse(sys.argv[1]); print('Python syntax OK')"
