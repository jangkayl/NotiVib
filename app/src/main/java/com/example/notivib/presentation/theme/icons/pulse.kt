package com.example.notivib.presentation.theme.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

val pulse_line: ImageVector
    get() {
        if (_pulse_line != null) return _pulse_line!!
        _pulse_line = ImageVector.Builder(
            name = "pulse_line",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 12f)
                lineTo(7f, 12f)
                lineTo(10f, 5f)
                lineTo(14f, 19f)
                lineTo(17f, 12f)
                lineTo(21f, 12f)
            }
        }.build()
        return _pulse_line!!
    }

private var _pulse_line: ImageVector? = null
