package com.agnoton.app.device

import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

internal class AccessibilityPort(
    private val service: VisibleControlService,
) : VisibleDevicePort {
    private var sequence = 0L

    override fun observe(target: DeviceTarget): DeviceSnapshot? = capture(target)?.snapshot

    override suspend fun click(
        request: DeviceRequest,
        frame: DeviceSnapshot,
        resource: String,
    ): Boolean {
        val live = resolve(request, frame, resource) ?: return false
        val action = AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK
        if (action in live.node.actionList) return live.node.performAction(action.id)
        val bounds = live.outline.bounds
        return bounds.isWithin(live.window) && touch(bounds.left + bounds.width / 2, bounds.top + bounds.height / 2)
    }

    override suspend fun enterText(
        request: DeviceRequest,
        frame: DeviceSnapshot,
        resource: String,
    ): Boolean {
        val live = resolve(request, frame, resource) ?: return false
        val bundle =
            Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, request.input)
            }
        return live.node.isEditable &&
            !live.node.isPassword &&
            live.node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, bundle)
    }

    override fun readBack(
        request: DeviceRequest,
        frame: DeviceSnapshot,
        resource: String,
    ): Boolean {
        val live = resolve(request, frame, resource) ?: return false
        return live.node.isEditable && !live.node.isPassword && live.node.text?.toString() == request.input
    }

    override suspend fun visionTap(
        request: DeviceRequest,
        frame: DeviceSnapshot,
        step: DeviceStep,
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        val live = capture(request.target) ?: return false
        if (live.snapshot.blockReason() != null || live.snapshot.windowId != frame.windowId) return false
        val point = WindowPoint(step.horizontalPercent, step.verticalPercent)
        val before = observePixels(service, frame.windowId, point) ?: return false
        val x = live.bounds.left + live.bounds.width * point.x / PERCENT
        val y = live.bounds.top + live.bounds.height * point.y / PERCENT
        val fresh = capture(request.target) ?: return false
        if (fresh.snapshot.blockReason() != null || fresh.snapshot.windowId != frame.windowId || fresh.bounds != live.bounds) return false
        if (!touch(x, y)) return false
        return waitForPixelChange(service, frame.windowId, point, before) {
            val next = capture(request.target)
            next?.bounds == live.bounds && next.snapshot.windowId == frame.windowId && next.snapshot.blockReason() == null
        }
    }

    private fun resolve(
        request: DeviceRequest,
        frame: DeviceSnapshot,
        resource: String,
    ): LiveNode? {
        val expected = frame.find(resource) ?: return null
        val current = capture(request.target) ?: return null
        if (current.snapshot.windowId != frame.windowId || current.snapshot.blockReason() != null) return null
        val updated = current.snapshot.find(resource) ?: return null
        if (updated.copy(id = expected.id) != expected) return null
        return current.native.entries
            .singleOrNull { current.snapshot.nodes[it.key]?.id == updated.id }
            ?.let { LiveNode(it.value, updated, current.bounds) }
    }

    private fun capture(target: DeviceTarget): Capture? {
        val windows =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                service.windowsOnAllDisplays[Display.DEFAULT_DISPLAY].orEmpty()
            } else {
                service.windows
            }
        val window = windows.singleOrNull { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isActive } ?: return null
        val root = window.root ?: return null
        if (root.packageName?.toString() != target.packageName) return null
        val raw = RawTree(root, target.packageName)
        if (target.packageName == service.packageName &&
            raw.nodes.none { it.resource == "agnoton_test_screen" && !it.hidden }
        ) {
            return null
        }
        val bounds = Rect().apply(window::getBoundsInScreen).toBounds()
        val snapshot = pruneSnapshot(++sequence, window.id, raw.nodes, raw.fullScan)
        return Capture(snapshot, bounds, raw.native)
    }

    private suspend fun touch(
        x: Int,
        y: Int,
    ): Boolean =
        suspendCancellableCoroutine { result ->
            val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
            val builder = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, TAP_MS))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) builder.setDisplayId(Display.DEFAULT_DISPLAY)
            val accepted =
                service.dispatchGesture(
                    builder.build(),
                    object : android.accessibilityservice.AccessibilityService.GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            if (result.isActive) result.resume(true)
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            if (result.isActive) result.resume(false)
                        }
                    },
                    null,
                )
            if (!accepted && result.isActive) result.resume(false)
        }

    private data class Capture(
        val snapshot: DeviceSnapshot,
        val bounds: ScreenBounds,
        val native: Map<String, AccessibilityNodeInfo>,
    )

    private data class LiveNode(
        val node: AccessibilityNodeInfo,
        val outline: DeviceNode,
        val window: ScreenBounds,
    )
}

private class RawTree(
    root: AccessibilityNodeInfo,
    packageName: String,
) {
    val nodes = mutableListOf<RawDeviceNode>()
    val native = mutableMapOf<String, AccessibilityNodeInfo>()
    val fullScan: Boolean

    init {
        val pending = ArrayDeque<Pair<String, AccessibilityNodeInfo>>()
        pending.add("0" to root)
        var complete = true
        while (pending.isNotEmpty()) {
            val (path, node) = pending.removeFirst()
            native[path] = node
            nodes += node.describe(path, packageName)
            val remaining = SCAN_LIMIT - nodes.size - pending.size
            if (node.childCount > remaining) complete = false
            repeat(node.childCount.coerceAtMost(remaining)) { index ->
                val child = node.getChild(index)
                if (child == null) complete = false else pending.addLast("$path.$index" to child)
            }
        }
        fullScan = complete
    }
}

private fun AccessibilityNodeInfo.describe(
    path: String,
    packageName: String,
): RawDeviceNode {
    val id = viewIdResourceName.orEmpty()
    val prefix = "$packageName:id/"
    val bounds = Rect().apply(::getBoundsInScreen).toBounds()
    val privateField = isPassword || Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && isAccessibilityDataSensitive
    return RawDeviceNode(
        path = path,
        role = className?.toString()?.substringAfterLast('.').orEmpty(),
        resource = id.takeIf { it.startsWith(prefix) }?.removePrefix(prefix).orEmpty(),
        bounds = bounds,
        label = if (isEditable || privateField) "" else (contentDescription ?: text)?.toString().orEmpty(),
        editable = isEditable,
        clickable = isClickable,
        enabled = isEnabled,
        hidden = !isVisibleToUser,
        password = privateField,
    )
}

private fun Rect.toBounds() = ScreenBounds(left, top, right, bottom)

internal const val PERCENT = 100
private const val SCAN_LIMIT = 240
private const val TAP_MS = 60L
