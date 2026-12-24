package com.example.notivib.presentation.alarm

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.notivib.presentation.theme.AlarmTeal
import com.example.notivib.presentation.theme.AlarmYellow
import com.example.notivib.presentation.theme.LightBackground
import com.example.notivib.presentation.theme.VibInkDark
import com.example.notivib.presentation.theme.VibLime

private const val PEGS = 3
private const val DISCS = 3

/*
 * A position is one base-3 digit per disc, smallest disc first: the peg that disc is on. Discs on a peg can only
 * be stacked in size order, so that is enough to describe it.
 */
private val PLACE = intArrayOf(1, 3, 9)

/** Every disc on the right-hand peg. */
const val HANOI_SOLVED = 26

private fun pegOf(position: Int, disc: Int) = position / PLACE[disc] % PEGS

/** The smallest disc on [peg], or null when it is empty. */
private fun topDisc(position: Int, peg: Int): Int? = (0 until DISCS).firstOrNull { pegOf(position, it) == peg }

/** The position after moving the top disc of [from] onto [to], or null when the rules forbid it. */
fun hanoiMove(position: Int, from: Int, to: Int): Int? {
    val disc = topDisc(position, from) ?: return null
    val under = topDisc(position, to)
    if (from == to || (under != null && under < disc)) return null
    return position + (to - from) * PLACE[disc]
}

/** Tower of Hanoi: drag the top disc of a peg to another until the whole tower stands on the right. */
@Composable
fun HanoiPuzzle(
    seed: Long,
    solved: Boolean,
    onSolved: () -> Unit,
    modifier: Modifier = Modifier
) {
    var position by rememberSaveable(seed) { mutableIntStateOf(0) }
    var heldFrom by remember(seed) { mutableStateOf<Int?>(null) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    val currentSolved by rememberUpdatedState(solved)
    val currentOnSolved by rememberUpdatedState(onSolved)

    Canvas(
        modifier = modifier
            .aspectRatio(1.7f)
            .semantics { contentDescription = "Puzzle: move the tower to the right peg" }
            .pointerInput(seed) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val column = size.width / PEGS.toFloat()
                    val from = (down.position.x / column).toInt().coerceIn(0, PEGS - 1)
                    // An empty peg is left alone so the screen can still scroll.
                    if (currentSolved || topDisc(position, from) == null) return@awaitEachGesture
                    down.consume()
                    heldFrom = from
                    finger = down.position
                    val released = drag(down.id) { change ->
                        change.consume()
                        finger = change.position
                    }
                    val to = (finger.x / column).toInt().coerceIn(0, PEGS - 1)
                    val next = hanoiMove(position, from, to)
                    if (released && next != null) {
                        position = next
                        if (next == HANOI_SOLVED) currentOnSolved()
                    }
                    heldFrom = null
                }
            }
    ) {
        val frame = CornerRadius(16.dp.toPx())
        drawRoundRect(LightBackground, cornerRadius = frame)
        drawRoundRect(VibInkDark, cornerRadius = frame, style = Stroke(width = 2.dp.toPx()))

        val column = size.width / PEGS
        val base = size.height * 0.86f
        val discHeight = size.height * 0.17f
        for (peg in 0 until PEGS) {
            val x = column * (peg + 0.5f)
            drawLine(VibInkDark, Offset(x, size.height * 0.16f), Offset(x, base), 6.dp.toPx(), StrokeCap.Round)
            drawLine(
                // The goal peg has a lime foot.
                if (peg == PEGS - 1) VibLime else VibInkDark,
                Offset(x - column * 0.44f, base + 4.dp.toPx()),
                Offset(x + column * 0.44f, base + 4.dp.toPx()),
                8.dp.toPx(),
                StrokeCap.Round
            )
        }

        val held = heldFrom?.let { topDisc(position, it) }
        for (peg in 0 until PEGS) {
            (DISCS - 1 downTo 0).filter { pegOf(position, it) == peg }.forEachIndexed { level, disc ->
                if (disc != held) {
                    val centre = Offset(column * (peg + 0.5f), base - discHeight * (level + 0.5f))
                    drawDisc(disc, centre, column, discHeight)
                }
            }
        }
        held?.let { drawDisc(it, finger, column, discHeight) }
    }
}

private fun DrawScope.drawDisc(disc: Int, centre: Offset, column: Float, height: Float) {
    val width = column * (0.46f + 0.22f * disc)
    val color = listOf(VibLime, AlarmYellow, AlarmTeal)[disc]
    val origin = centre - Offset(width / 2, height / 2)
    val corner = CornerRadius(height / 2)
    drawRoundRect(color, origin, Size(width, height), corner)
    drawRoundRect(VibInkDark, origin, Size(width, height), corner, style = Stroke(width = 2.dp.toPx()))
}
