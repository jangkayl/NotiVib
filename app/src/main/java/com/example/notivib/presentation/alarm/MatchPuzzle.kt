package com.example.notivib.presentation.alarm

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import com.example.notivib.presentation.components.vib.VibMood
import com.example.notivib.presentation.components.vib.VibNotificationBitmap
import com.example.notivib.presentation.theme.AlarmPink
import com.example.notivib.presentation.theme.AlarmTeal
import com.example.notivib.presentation.theme.AlarmYellow
import com.example.notivib.presentation.theme.Bricolage
import com.example.notivib.presentation.theme.LightBackground
import com.example.notivib.presentation.theme.VibInkDark
import com.example.notivib.presentation.theme.VibLime

private const val COLUMNS = 3
private const val ROWS = 2
private const val CELL_PX = 240
private const val ALL_PLACED = (1 shl PUZZLE_PIECES) - 1

/**
 * The teaser for this alarm. Apart from the slide and tower puzzles: six loose pieces under six slots, each dragged onto
 * the slot it belongs in; one dropped anywhere else goes back to the tray.
 */
@Composable
fun MatchPuzzle(
    seed: Long,
    placed: Int,
    onPlacedChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val puzzle = remember(seed) { buildPuzzle(seed) }
    val picture = remember(context) { puzzlePicture(context) }
    val textMeasurer = rememberTextMeasurer()
    val tray = remember(seed) { puzzleTray(seed) }
    var dragged by remember(seed) { mutableStateOf<Int?>(null) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    val currentPlaced by rememberUpdatedState(placed)
    val currentOnPlacedChange by rememberUpdatedState(onPlacedChange)

    if (puzzle.kind == PuzzleKind.SLIDE) {
        val solved = isPuzzleSolved(placed)
        SlidePuzzle(picture, puzzle.gap, solved, { onPlacedChange(ALL_PLACED) }, modifier)
        return
    }

    if (puzzle.kind == PuzzleKind.HANOI) {
        HanoiPuzzle(seed, isPuzzleSolved(placed), { onPlacedChange(ALL_PLACED) }, modifier)
        return
    }

    Canvas(
        modifier = modifier
            // Board rows, a gap of a tenth of a cell, then the tray at half size.
            .aspectRatio(COLUMNS / (ROWS + 0.1f + 0.5f))
            .semantics { contentDescription = "Puzzle: ${puzzle.kind.instruction}" }
            .pointerInput(seed) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val cell = size.width / COLUMNS.toFloat()
                    val slot = (down.position.x / (cell / 2)).toInt().coerceIn(0, PUZZLE_PIECES - 1)
                    val piece = tray[slot]
                    // Touches elsewhere are left alone so the screen can still scroll.
                    if (down.position.y < cell * (ROWS + 0.1f) || currentPlaced and (1 shl piece) != 0) {
                        return@awaitEachGesture
                    }
                    down.consume()
                    dragged = piece
                    finger = down.position
                    val released = drag(down.id) { change ->
                        change.consume()
                        finger = change.position
                    }
                    val centre = liftedCentre(finger, cell)
                    val column = (centre.x / cell).toInt()
                    val row = (centre.y / cell).toInt()
                    val onBoard = centre.x >= 0 && centre.y >= 0 && column < COLUMNS && row < ROWS
                    if (released && onBoard && row * COLUMNS + column == piece) {
                        currentOnPlacedChange(currentPlaced or (1 shl piece))
                    }
                    dragged = null
                }
            }
    ) {
        val cell = size.width / COLUMNS
        fun drawLoose(piece: Int, origin: Offset, side: Float) {
            if (puzzle.kind == PuzzleKind.PICTURE) {
                drawPiece(picture, piece, origin, side)
            } else {
                drawTile(origin, side, VibInkDark)
                drawLabel(textMeasurer, puzzle.pieceLabels[piece], origin, side, LightBackground)
            }
        }
        for (slot in 0 until PUZZLE_PIECES) {
            val origin = Offset(slot % COLUMNS * cell, slot / COLUMNS * cell)
            val isPlaced = placed and (1 shl slot) != 0
            // Cream under every slot, so the alarm colour does not tint the matching cues.
            drawTile(origin, cell, LightBackground)
            when {
                puzzle.kind == PuzzleKind.PICTURE -> drawPiece(picture, slot, origin, cell, alpha = if (isPlaced) 1f else 0.55f)
                isPlaced -> drawLoose(slot, origin, cell)
                else -> drawLabel(textMeasurer, puzzle.slotLabels[slot], origin, cell, VibInkDark)
            }
        }
        tray.forEachIndexed { index, piece ->
            if (piece != dragged && placed and (1 shl piece) == 0) {
                drawLoose(piece, Offset(index * cell / 2, cell * (ROWS + 0.1f)), cell / 2)
            }
        }
        dragged?.let { piece ->
            val centre = liftedCentre(finger, cell)
            drawLoose(piece, centre - Offset(cell / 2, cell / 2), cell)
        }
    }
}

private fun DrawScope.drawTile(origin: Offset, side: Float, color: Color) {
    val inset = 2.dp.toPx()
    val corner = CornerRadius(12.dp.toPx())
    val size = Size(side - inset * 2, side - inset * 2)
    drawRoundRect(color, origin + Offset(inset, inset), size, corner)
    drawRoundRect(VibInkDark, origin + Offset(inset, inset), size, corner, style = Stroke(width = 2.dp.toPx()))
}

private fun DrawScope.drawLabel(measurer: TextMeasurer, label: String, origin: Offset, side: Float, color: Color) {
    val layout = measurer.measure(
        label,
        TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = (side * 0.26f).toSp(), color = color)
    )
    drawText(layout, topLeft = origin + Offset((side - layout.size.width) / 2, (side - layout.size.height) / 2))
}

/** The held piece floats above the finger so it can be seen. */
private fun liftedCentre(finger: Offset, cell: Float) = Offset(finger.x, finger.y - cell * 0.4f)

private fun DrawScope.drawPiece(picture: ImageBitmap, piece: Int, origin: Offset, side: Float, alpha: Float = 1f) {
    val inset = 2.dp.toPx()
    val bounds = Rect(origin + Offset(inset, inset), Size(side - inset * 2, side - inset * 2))
    val corner = CornerRadius(12.dp.toPx())
    val outline = Path().apply { addRoundRect(RoundRect(bounds, corner)) }
    clipPath(outline) {
        drawImage(
            image = picture,
            srcOffset = IntOffset(piece % COLUMNS * CELL_PX, piece / COLUMNS * CELL_PX),
            srcSize = IntSize(CELL_PX, CELL_PX),
            dstOffset = IntOffset(origin.x.toInt(), origin.y.toInt()),
            dstSize = IntSize(side.toInt(), side.toInt()),
            alpha = alpha
        )
    }
    drawPath(outline, VibInkDark, style = Stroke(width = 2.dp.toPx()))
}

/** Vib over a wash with a different colour in each corner, so that no two pieces look alike. */
private fun puzzlePicture(context: Context): ImageBitmap {
    val width = COLUMNS * CELL_PX
    val height = ROWS * CELL_PX
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val pixels = IntArray(width * height) { index ->
        val x = (index % width) / (width - 1f)
        val y = (index / width) / (height - 1f)
        val top = ColorUtils.blendARGB(VibLime.toArgb(), AlarmTeal.toArgb(), x)
        val bottom = ColorUtils.blendARGB(AlarmYellow.toArgb(), AlarmPink.toArgb(), x)
        ColorUtils.blendARGB(top, bottom, y)
    }
    canvas.drawBitmap(pixels, 0, width, 0f, 0f, width, height, true, null)
    val vib = VibNotificationBitmap.render(context, VibMood.CALM, height)
    canvas.drawBitmap(vib, (width - height) / 2f, 0f, null)
    return bitmap.asImageBitmap()
}
