package com.example.notivib.presentation.alarm

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.notivib.presentation.theme.LightBackground
import com.example.notivib.presentation.theme.VibInkDark
import com.example.notivib.presentation.theme.VibLime
import kotlin.math.abs

/** Side of the jigsaw piece as a share of the picture's width. */
private const val PIECE_SHARE = 0.24f

/** How far off, as a share of the picture's width, still counts as fitted. */
private const val TOLERANCE_SHARE = 0.05f

private val HANDLE_WIDTH = 88.dp

/**
 * A picture with a jigsaw-shaped hole: the slider underneath carries the missing piece across to it.
 * Letting go anywhere else sends the piece back to the start.
 */
@Composable
fun SlidePuzzle(
    picture: ImageBitmap,
    gap: Float,
    solved: Boolean,
    onSolved: () -> Unit,
    modifier: Modifier = Modifier
) {
    // How far along the slider is, from 0 to 1.
    var progress by remember(gap) { mutableFloatStateOf(0f) }
    val currentSolved by rememberUpdatedState(solved)
    val currentOnSolved by rememberUpdatedState(onSolved)

    Column(modifier.semantics { contentDescription = "Puzzle: slide the piece into the gap" }) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .aspectRatio(picture.width / picture.height.toFloat())
        ) {
            val frame = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(16.dp.toPx()))) }
            val side = size.width * PIECE_SHARE
            val hole = Offset(gap * (size.width - side), (size.height - side) * 0.55f)
            val shape = jigsawPath(side).apply { translate(hole) }
            clipPath(frame) {
                drawPicture(picture)
                if (!solved) {
                    drawPath(shape, VibInkDark.copy(alpha = 0.65f))
                    drawPath(shape, LightBackground, style = Stroke(width = 2.dp.toPx()))
                    val x = progress * (size.width - side)
                    translate(left = x - hole.x) {
                        // Inside the shift, the picture under the outline is the part missing from the hole.
                        clipPath(shape) { drawPicture(picture) }
                        drawPath(shape, Color.White, style = Stroke(width = 3.dp.toPx()))
                    }
                }
            }
            drawPath(frame, VibInkDark, style = Stroke(width = 2.dp.toPx()))
        }
        Spacer(Modifier.height(12.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .pointerInput(gap) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val handle = HANDLE_WIDTH.toPx()
                        // Only the handle drags; a touch elsewhere can still scroll the screen.
                        if (currentSolved || down.position.x > handle) return@awaitEachGesture
                        down.consume()
                        val grab = down.position.x
                        val travel = size.width - handle
                        val released = drag(down.id) { change ->
                            change.consume()
                            progress = ((change.position.x - grab) / travel).coerceIn(0f, 1f)
                        }
                        val side = size.width * PIECE_SHARE
                        val off = abs(progress - gap) * (size.width - side)
                        if (released && off <= size.width * TOLERANCE_SHARE) currentOnSolved() else progress = 0f
                    }
                }
        ) {
            val corner = CornerRadius(size.height / 2)
            drawRoundRect(VibInkDark.copy(alpha = 0.18f), cornerRadius = corner)
            val handle = HANDLE_WIDTH.toPx()
            val left = (if (solved) gap else progress) * (size.width - handle)
            drawRoundRect(VibInkDark, Offset(left, 0f), Size(handle, size.height), corner)
            drawArrow(Offset(left + handle / 2, size.height / 2))
        }
    }
}

private fun DrawScope.drawPicture(picture: ImageBitmap) {
    drawImage(picture, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
}

private fun DrawScope.drawArrow(centre: Offset) {
    val arm = 9.dp.toPx()
    val width = 3.dp.toPx()
    val tip = centre + Offset(arm, 0f)
    drawLine(VibLime, centre - Offset(arm, 0f), tip, width, StrokeCap.Round)
    drawLine(VibLime, tip, tip + Offset(-arm * 0.8f, -arm * 0.8f), width, StrokeCap.Round)
    drawLine(VibLime, tip, tip + Offset(-arm * 0.8f, arm * 0.8f), width, StrokeCap.Round)
}

/** A square with a knob on top and a bite out of its left side, inside a `side` by `side` box. */
private fun jigsawPath(side: Float): Path {
    val knob = side * 0.16f
    val body = Path().apply {
        addRoundRect(RoundRect(Rect(0f, knob, side - knob, side), CornerRadius(side * 0.06f)))
    }
    val top = Path().apply { addOval(Rect(Offset((side - knob) / 2, knob), knob)) }
    val bite = Path().apply { addOval(Rect(Offset(0f, (side + knob) / 2), knob)) }
    val withKnob = Path.combine(PathOperation.Union, body, top)
    return Path.combine(PathOperation.Difference, withKnob, bite)
}
