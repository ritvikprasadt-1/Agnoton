package com.agnoton.app.canvas

internal data class BoardRequest(
    val boardId: String?,
    val action: String,
    val topic: String = "",
)
