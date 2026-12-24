package com.example.notivib.presentation.alarm

import kotlin.random.Random

const val PUZZLE_PIECES = 6

enum class PuzzleKind(val instruction: String) {
    PICTURE("Drag the pieces to finish Vib"),
    SUMS("Drag each answer onto its sum"),
    ORDER("Drag the numbers from smallest to largest"),
    SLIDE("Slide the piece into the gap"),
    HANOI("Move the tower to the right. No big disc on a small one")
}

/**
 * Piece `i` belongs in slot `i`; the labels are empty for the picture puzzle. [gap] is where the hole of the
 * slide puzzle is, as the slider position (0 to 1) that fills it.
 */
data class Puzzle(
    val kind: PuzzleKind,
    val slotLabels: List<String> = emptyList(),
    val pieceLabels: List<String> = emptyList(),
    val gap: Float = 0f
)

/** Seeded by the alarm, so the same puzzle comes back when the screen is recreated. */
fun buildPuzzle(seed: Long): Puzzle {
    val random = Random(seed)
    return when (PuzzleKind.entries.random(random)) {
        PuzzleKind.PICTURE -> Puzzle(PuzzleKind.PICTURE)
        PuzzleKind.SUMS -> sumsPuzzle(random)
        PuzzleKind.ORDER -> orderPuzzle(random)
        PuzzleKind.HANOI -> Puzzle(PuzzleKind.HANOI)
        // Away from the start, so it cannot be solved by a nudge.
        PuzzleKind.SLIDE -> Puzzle(PuzzleKind.SLIDE, gap = 0.45f + random.nextFloat() * 0.45f)
    }
}

private fun sumsPuzzle(random: Random): Puzzle {
    // Keyed by answer: two sums with the same answer could not be told apart.
    val sums = linkedMapOf<Int, String>()
    while (sums.size < PUZZLE_PIECES) {
        val a = random.nextInt(1, 10)
        val b = random.nextInt(1, 10)
        sums[a + b] = "$a + $b"
    }
    return Puzzle(PuzzleKind.SUMS, sums.values.toList(), sums.keys.map { it.toString() })
}

private fun orderPuzzle(random: Random): Puzzle {
    val numbers = (10..99).shuffled(random).take(PUZZLE_PIECES).sorted().map { it.toString() }
    val places = listOf("1st", "2nd", "3rd", "4th", "5th", "6th")
    return Puzzle(PuzzleKind.ORDER, places, numbers)
}

/** Order of the loose pieces in the tray. */
fun puzzleTray(seed: Long): List<Int> {
    val random = Random(seed + 1)
    val solved = (0 until PUZZLE_PIECES).toList()
    var order = solved.shuffled(random)
    // A tray already in order would hand over the answer.
    while (order == solved) order = solved.shuffled(random)
    return order
}

/** [placed] has one bit per piece that sits in its slot. */
fun isPuzzleSolved(placed: Int): Boolean = placed == (1 shl PUZZLE_PIECES) - 1
