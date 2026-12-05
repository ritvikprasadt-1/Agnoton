package com.agnoton.app.brain.local

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

internal class RemoteEngineHost(
    private val context: Context,
) : EngineHost {
    private val waiting = ConcurrentHashMap<String, Channel<Wire>>()

    @Volatile
    private var peer: Messenger? = null

    @Volatile
    private var current: EngineInfo? = null
    private val connecting = Mutex()
    private var binding: CompletableDeferred<Messenger?>? = null
    private var bound = false
    private val callback = Messenger(Handler(Looper.getMainLooper(), ::receive))
    private val connection =
        object : ServiceConnection {
            override fun onServiceConnected(
                name: ComponentName,
                service: IBinder,
            ) {
                val messenger = Messenger(service)
                peer = messenger
                binding?.complete(messenger)
            }

            override fun onServiceDisconnected(name: ComponentName) = lost()

            override fun onBindingDied(name: ComponentName) {
                if (bound) context.unbindService(this)
                bound = false
                lost()
            }

            override fun onNullBinding(name: ComponentName) = onBindingDied(name)
        }

    override val capabilities = LITERT_CAPABILITIES
    override val structuredOutput = Structure.SCHEMA

    override fun info(): EngineInfo? = current

    override fun memoryEstimate(model: ModelManifest): Long = model.files.sumOf { it.sizeBytes } + GIB

    override suspend fun load(
        model: ModelManifest,
        options: LoadOptions,
    ): EngineInfo {
        val payload = Json.encodeToString(LoadCommand.serializer(), LoadCommand(model.id, options))
        return checkNotNull(command(LOAD, payload)?.info).also { current = it }
    }

    override suspend fun unload() {
        if (peer != null) command(UNLOAD, null)
        current = null
    }

    override suspend fun cancel(requestId: String) {
        val messenger = peer ?: return
        runCatching { send(messenger, CANCEL, requestId, null) }
        waiting[requestId]?.trySend(failure(EngineError.Cancelled, "Stopped."))
    }

    override fun generate(request: GenerationRequest): Flow<GenerationEvent> =
        channelFlow {
            val tag = request.requestId
            val file = requestFile(context, tag)
            val queue = Channel<Wire>(Channel.UNLIMITED)
            if (waiting.putIfAbsent(tag, queue) != null) {
                send(GenerationEvent.Error(EngineError.Busy, "That request is already queued."))
                return@channelFlow
            }
            try {
                withContext(Dispatchers.IO) {
                    file.writeText(Json.encodeToString(GenerationRequest.serializer(), request))
                    require(file.length() <= MAX_REQUEST_BYTES)
                }
                send(connect(), GENERATE, tag, null)
                val remaining = (request.deadlineMs - System.currentTimeMillis()).coerceIn(1L, MAX_DEADLINE_MS)
                val timeout = remaining + TRANSPORT_GRACE_MS
                val completed =
                    withTimeoutOrNull(timeout) {
                        while (true) {
                            val reply = queue.receive()
                            reply.event?.let { send(it) }
                            if (reply.end) break
                        }
                        true
                    }
                if (completed != true) {
                    send(GenerationEvent.Error(EngineError.Deadline, "The engine did not answer before its deadline."))
                }
            } catch (error: EngineFailure) {
                send(GenerationEvent.Error(error.code, error.message))
            } catch (_: RemoteException) {
                lost()
                send(GenerationEvent.Error(EngineError.EngineCrashed, "The on-device engine restarted."))
            } finally {
                cancel(request.requestId)
                waiting.remove(tag, queue)
                queue.cancel()
                file.delete()
            }
        }

    @Suppress("ThrowsCount")
    private suspend fun command(
        code: Int,
        payload: String?,
    ): Wire? {
        val tag = UUID.randomUUID().toString()
        val queue = Channel<Wire>(1)
        waiting[tag] = queue
        try {
            send(connect(), code, tag, payload)
            val reply =
                withTimeoutOrNull(LOAD_TIMEOUT_MS) { queue.receive() }
                    ?: throw EngineFailure(EngineError.Deadline, "The model did not load in time.")
            val error = reply.event as? GenerationEvent.Error
            if (error != null) throw EngineFailure(error.code, error.message)
            return reply
        } catch (_: RemoteException) {
            lost()
            throw EngineFailure(EngineError.EngineCrashed, "The on-device engine restarted.")
        } finally {
            waiting.remove(tag)
            queue.cancel()
        }
    }

    private suspend fun connect(): Messenger =
        connecting.withLock {
            peer?.let { return@withLock it }
            val pending =
                withContext(Dispatchers.Main.immediate) {
                    val inflight = binding?.takeUnless { it.isCompleted }
                    val next = inflight ?: CompletableDeferred<Messenger?>().also { binding = it }
                    if (!bound) {
                        bound =
                            context.bindService(
                                Intent(context, BrainService::class.java),
                                connection,
                                Context.BIND_AUTO_CREATE,
                            )
                        if (!bound) next.complete(null)
                    }
                    next
                }
            withTimeoutOrNull(CONNECTION_TIMEOUT_MS) { pending.await() }
                ?: throw EngineFailure(EngineError.EngineCrashed, "The on-device engine could not connect.")
        }

    private fun send(
        peer: Messenger,
        code: Int,
        tag: String,
        payload: String?,
    ) {
        peer.send(
            Message.obtain(null, code).apply {
                replyTo = this@RemoteEngineHost.callback
                data =
                    Bundle().apply {
                        putString(TAG, tag)
                        putString(PAYLOAD, payload)
                    }
            },
        )
    }

    @Suppress("ReturnCount")
    private fun receive(message: Message): Boolean {
        val tag = message.data.getString(TAG) ?: return false
        val payload = message.data.getString(PAYLOAD) ?: return false
        val channel = waiting[tag] ?: return true
        channel.trySend(Json.decodeFromString<Wire>(payload))
        return true
    }

    private fun lost() {
        peer = null
        current = null
        binding?.complete(null)
        waiting.values.forEach { it.trySend(failure(EngineError.EngineCrashed)) }
    }
}

private const val LOAD_TIMEOUT_MS = 110_000L
private const val CONNECTION_TIMEOUT_MS = 8_000L
private const val TRANSPORT_GRACE_MS = 2_000L
