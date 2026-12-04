package com.agnoton.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

@Suppress("MagicNumber")
val ChatGlyph =
    ImageVector
        .Builder("Chat", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(6f, 4f)
                horizontalLineTo(18f)
                quadTo(21f, 4f, 21f, 7f)
                verticalLineTo(15f)
                quadTo(21f, 18f, 18f, 18f)
                horizontalLineTo(8f)
                lineTo(3f, 21f)
                verticalLineTo(7f)
                quadTo(3f, 4f, 6f, 4f)
                close()
            }
        }.build()

@Suppress("MagicNumber")
val MicGlyph =
    ImageVector
        .Builder("Microphone", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 2f)
                quadTo(9f, 2f, 9f, 5f)
                verticalLineTo(11f)
                quadTo(9f, 14f, 12f, 14f)
                quadTo(15f, 14f, 15f, 11f)
                verticalLineTo(5f)
                quadTo(15f, 2f, 12f, 2f)
                close()
                moveTo(5f, 10f)
                horizontalLineTo(7f)
                verticalLineTo(11f)
                quadTo(7f, 16f, 12f, 16f)
                quadTo(17f, 16f, 17f, 11f)
                verticalLineTo(10f)
                horizontalLineTo(19f)
                verticalLineTo(11f)
                quadTo(19f, 17f, 13f, 18f)
                verticalLineTo(21f)
                horizontalLineTo(11f)
                verticalLineTo(18f)
                quadTo(5f, 17f, 5f, 11f)
                close()
            }
        }.build()
