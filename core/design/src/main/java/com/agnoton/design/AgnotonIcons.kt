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
