package com.example.notivib.presentation.components

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay

private const val ROW_MILLIS = 260
private const val STAGGER_MILLIS = 55
private const val STAGGERED_ROWS = 7

class Sweep {
    var isSweeping by mutableStateOf(false)
        private set

    fun start() {
        isSweeping = true
    }

    fun finish() {
        isSweeping = false
    }
}

/** A "mop" for lists: [Sweep.start] slides the rows away, then [clear] runs. */
@Composable
fun rememberSweep(clear: () -> Unit): Sweep {
    val sweep = remember { Sweep() }
    val currentClear by rememberUpdatedState(clear)
    LaunchedEffect(sweep.isSweeping) {
        if (sweep.isSweeping) {
            delay((ROW_MILLIS + STAGGERED_ROWS * STAGGER_MILLIS).toLong())
            currentClear()
            sweep.finish()
        }
    }
    // Leaving the screen mid-animation must not cancel the clear the user asked for.
    DisposableEffect(sweep) {
        onDispose { if (sweep.isSweeping) currentClear() }
    }
    return sweep
}

/** Slides a row off to the right; [position] is its place on screen, so rows leave top to bottom. */
@Composable
fun Modifier.sweepOut(sweep: Sweep, position: Int): Modifier {
    val progress by animateFloatAsState(
        targetValue = if (sweep.isSweeping) 1f else 0f,
        animationSpec = if (sweep.isSweeping) {
            tween(ROW_MILLIS, delayMillis = position.coerceIn(0, STAGGERED_ROWS) * STAGGER_MILLIS, easing = FastOutLinearInEasing)
        } else {
            snap()
        },
        label = "sweepOut"
    )
    return graphicsLayer {
        translationX = progress * size.width * 1.1f
        alpha = 1f - progress
    }
}
