package com.agnoton.app.ui

internal enum class ChatCommand(
    val text: String,
    val description: String,
) {
    History("/history", "Chat history"),
    Canvas("/canvas", "Open Canvas"),
    New("/new", "New chat"),
    Stop("/stop", "Stop response"),
    Settings("/settings", "Settings"),
    Device("/device", "Device control"),
    Menu("/menu", "Open commands"),
}
