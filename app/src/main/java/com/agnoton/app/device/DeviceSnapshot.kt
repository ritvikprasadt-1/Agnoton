package com.agnoton.app.device

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class ScreenBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width get() = right - left
    val height get() = bottom - top

    fun isWithin(other: ScreenBounds) =
        width > 0 &&
            height > 0 &&
            left >= other.left &&
            top >= other.top &&
            right <= other.right &&
            bottom <= other.bottom
}

internal data class RawDeviceNode(
    val path: String,
    val role: String,
    val resource: String,
    val bounds: ScreenBounds,
    val label: String,
    val editable: Boolean,
    val clickable: Boolean,
    val enabled: Boolean,
    val hidden: Boolean = false,
    val password: Boolean = false,
)

@Serializable
internal data class DeviceNode(
    val id: String,
    val role: String,
    val text: String,
    val resId: String,
    val bounds: ScreenBounds,
    val flags: List<String>,
)

internal data class DeviceSnapshot(
    val windowId: Int,
    val nodes: Map<String, DeviceNode>,
    val sensitive: Boolean,
    val complete: Boolean,
) {
    fun find(resource: String): DeviceNode? = nodes.values.singleOrNull { it.resId == resource && "enabled" in it.flags }
}

internal data class SnapshotDiff(
    val added: List<DeviceNode>,
    val updated: List<DeviceNode>,
    val removed: List<String>,
)

internal fun DeviceSnapshot.diff(previous: DeviceSnapshot): SnapshotDiff {
    val baseline = previous.nodes.takeIf { previous.windowId == windowId }.orEmpty()
    val current = nodes
    return SnapshotDiff(
        added = current.filterKeys { it !in baseline }.values.toList(),
        updated =
            current.mapNotNull { (path, node) ->
                baseline[path]?.let { old -> node.takeUnless { old.copy(id = node.id) == node } }
            },
        removed =
            (previous.nodes.keys - current.keys.takeIf { previous.windowId == windowId }.orEmpty())
                .mapNotNull { previous.nodes[it]?.id },
    )
}

internal fun pruneSnapshot(
    sequence: Long,
    windowId: Int,
    nodes: List<RawDeviceNode>,
    completeScan: Boolean,
): DeviceSnapshot {
    var bytes = 2
    var complete = completeScan
    val result = linkedMapOf<String, DeviceNode>()
    val sensitive = nodes.any { it.password || it.resource.isSensitive() || !it.editable && it.label.isSensitive() }
    for (node in nodes.filterNot { it.hidden || it.password }) {
        val resource = node.resource.takeIf { it.validResource() && !it.isSensitive() }.orEmpty()
        if (resource.isEmpty() && !node.clickable && !node.editable) continue
        val snapshot = node.summarize("$sequence:${result.size}", resource, sensitive)
        val size = Json.encodeToString(snapshot).encodeToByteArray().size + 1
        if (bytes + size > SNAPSHOT_BYTES) {
            complete = false
        } else {
            bytes += size
            result[node.path] = snapshot
        }
    }
    return DeviceSnapshot(windowId, result, sensitive, complete)
}

private fun RawDeviceNode.summarize(
    id: String,
    resource: String,
    sensitive: Boolean,
): DeviceNode =
    DeviceNode(
        id,
        role.take(MAX_ROLE),
        label.take(MAX_LABEL).takeUnless { sensitive || editable || label.isSensitive() }.orEmpty(),
        resource,
        bounds,
        buildList {
            if (enabled) add("enabled")
            if (editable) add("editable")
            if (clickable) add("clickable")
        },
    )

internal const val SNAPSHOT_BYTES = 3_800
private const val MAX_ROLE = 32
private const val MAX_LABEL = 64
