package com.example.notivib

import com.example.notivib.framework.service.ActiveAlarmService
import com.example.notivib.presentation.alarm.HANOI_SOLVED
import com.example.notivib.presentation.alarm.PuzzleKind
import com.example.notivib.presentation.alarm.hanoiMove
import com.example.notivib.presentation.alarm.buildPuzzle
import com.example.notivib.presentation.alarm.isPuzzleSolved
import com.example.notivib.presentation.alarm.puzzleTray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AlarmAndInterceptionFlowTest {

    @Test
    fun testAlarmModesConstants() {
        assertEquals(0, ActiveAlarmService.MODE_INTERCEPT)
        assertEquals(1, ActiveAlarmService.MODE_SCHEDULE_START)
        assertEquals(2, ActiveAlarmService.MODE_SCHEDULE_END)
        assertEquals(3, ActiveAlarmService.MODE_SCHEDULE_START_FOLLOWUP)
        assertEquals(4, ActiveAlarmService.MODE_SCHEDULE_END_FOLLOWUP)
    }

    @Test
    fun puzzleTrayHoldsEveryPieceOutOfOrderAndIsStablePerAlarm() {
        for (seed in 0L..50L) {
            val tray = puzzleTray(seed)
            assertEquals((0..5).toList(), tray.sorted())
            assertNotEquals((0..5).toList(), tray)
            assertEquals(tray, puzzleTray(seed))
        }
    }

    @Test
    fun everyTeaserAppearsAndHasOneRightAnswerPerPiece() {
        val puzzles = (0L..200L).map { buildPuzzle(it) }
        assertEquals(PuzzleKind.entries.toSet(), puzzles.map { it.kind }.toSet())
        for (puzzle in puzzles.filter { it.kind == PuzzleKind.SUMS || it.kind == PuzzleKind.ORDER }) {
            assertEquals(6, puzzle.slotLabels.size)
            assertEquals(6, puzzle.pieceLabels.toSet().size)
        }
        for (puzzle in puzzles.filter { it.kind == PuzzleKind.SUMS }) {
            puzzle.slotLabels.zip(puzzle.pieceLabels).forEach { (sum, answer) ->
                val (a, b) = sum.split(" + ")
                assertEquals((a.toInt() + b.toInt()).toString(), answer)
            }
        }
        for (puzzle in puzzles.filter { it.kind == PuzzleKind.SLIDE }) {
            assertTrue(puzzle.gap in 0.45f..0.9f)
        }
        for (puzzle in puzzles.filter { it.kind == PuzzleKind.ORDER }) {
            assertEquals(puzzle.pieceLabels.sortedBy { it.toInt() }, puzzle.pieceLabels)
        }
    }

    @Test
    fun towerOfHanoiFollowsItsRulesAndSolvesInSevenMoves() {
        // The smallest disc moved first leaves the next one unable to sit on it.
        val afterFirst = hanoiMove(0, 0, 2)!!
        assertEquals(null, hanoiMove(afterFirst, 0, 2))
        assertEquals(null, hanoiMove(afterFirst, 1, 0))
        val moves = listOf(0 to 2, 0 to 1, 2 to 1, 0 to 2, 1 to 0, 1 to 2, 0 to 2)
        val end = moves.fold(0) { position, (from, to) -> hanoiMove(position, from, to)!! }
        assertEquals(HANOI_SOLVED, end)
    }

    @Test
    fun puzzleIsSolvedOnlyWithEveryPiecePlaced() {
        assertFalse(isPuzzleSolved(0))
        assertFalse(isPuzzleSolved(0b011111))
        assertTrue(isPuzzleSolved(0b111111))
    }
}
