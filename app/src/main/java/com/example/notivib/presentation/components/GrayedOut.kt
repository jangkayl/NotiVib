package com.example.notivib.presentation.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas

private const val GRAYED_ALPHA = 0.45f

/** Draws the content without colour and faded, to show it is switched off; it stays clickable. */
fun Modifier.grayedOut(grayed: Boolean): Modifier = if (!grayed) this else drawWithContent {
    val paint = Paint().apply {
        alpha = GRAYED_ALPHA
        colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    }
    drawIntoCanvas { canvas ->
        canvas.saveLayer(Rect(0f, 0f, size.width, size.height), paint)
        drawContent()
        canvas.restore()
    }
}
