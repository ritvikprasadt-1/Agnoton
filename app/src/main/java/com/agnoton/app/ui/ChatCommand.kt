package com.agnoton.app.ui

internal enum class ChatCommand(
    val text: String,
    val description: String,
) {
    History("/history", "Chat history"),
    Canvas("/canvas", "Open Canvas"),
    New("/new", "New chat"),
    Stop("/stop", "Stop all tasks"),
    Settings("/settings", "Settings"),
    Device("/device", "Device control"),
    Companion("/companion", "Companion"),
    Builder("/builder", "Builder"),
    Today("/today", "Today tools"),
    Help("/help", "Help & setup"),
    Menu("/menu", "Open commands"),
}
