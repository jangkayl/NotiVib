package com.example.notivib.presentation.components.vib

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.tooling.preview.Preview
import com.example.notivib.presentation.theme.AlarmBrightYellow
import com.example.notivib.presentation.theme.VibDanger
import com.example.notivib.presentation.theme.VibInkDark
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

enum class FaceMood {
    ALERT, ON, OFF, DOUBT, SUSPICIOUS
}

@Composable
fun BigFace(
    mood: FaceMood,
    modifier: Modifier = Modifier,
    animated: Boolean = false,
    answeredCorrectly: Boolean = false,
    cutoutColor: Color? = null,
    urgencyLevel: Int = 0
) {
    val runAnim = shouldAnimateMascot(animated)

    val alertBrowDropY = remember { Animatable(if (runAnim && mood == FaceMood.ALERT) -40f else 0f) }
    val onOpenScaleY = remember { Animatable(if (runAnim && mood == FaceMood.ON) 0.1f else 1f) }
    val blinkScaleY = remember { Animatable(1f) }

    LaunchedEffect(mood, runAnim) {
        if (runAnim && mood == FaceMood.ALERT) {
            alertBrowDropY.snapTo(-40f)
            alertBrowDropY.animateTo(
                0f,
                spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)
            )
        } else {
            alertBrowDropY.snapTo(0f)
        }
    }

    LaunchedEffect(mood, runAnim) {
        if (runAnim && mood == FaceMood.ON) {
            onOpenScaleY.snapTo(0.1f)
            onOpenScaleY.animateTo(1f, tween(400))
        } else {
            onOpenScaleY.snapTo(1f)
        }
    }

    // Blink (not OFF)
    LaunchedEffect(mood, runAnim) {
        if (!runAnim || mood == FaceMood.OFF) {
            blinkScaleY.snapTo(1f)
            return@LaunchedEffect
        }
        while (isActive) {
            delay(Random.nextLong(2500L, 4501L))
            blinkScaleY.animateTo(0.1f, tween(60))
            blinkScaleY.animateTo(1f, tween(60))
        }
    }

    // No transition on a still face: a running one wakes the screen every frame, even when nothing moves.
    val loop = if (runAnim) rememberInfiniteTransition(label = "bigFaceLoop") else null
    val alertPhaseMs by loop.floatOrRest(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing)),
        label = "faceAlertPhase"
    )
    val onPupilDrift by loop.floatOrRest(
        initialValue = -10f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(tween(2000), RepeatMode.Reverse),
        label = "faceOnPupil"
    )
    val offFloat by loop.floatOrRest(
        initialValue = -4f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(tween(2400), RepeatMode.Reverse),
        label = "faceOffFloat"
    )
    val offMouthScale by loop.floatOrRest(
        initialValue = 1f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(2400), RepeatMode.Reverse),
        label = "faceOffMouth"
    )
    val offZzProgress by loop.floatOrRest(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "faceOffZz"
    )
    val doubtPupilScan by loop.floatOrRest(
        initialValue = -12f,
        targetValue = 12f,
        animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse),
        label = "faceDoubtPupil"
    )
    val doubtBrowLift by loop.floatOrRest(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 2400
                0f at 0
                -10f at 500
                -10f at 1100
                0f at 1600
                0f at 2400
            }
        ),
        label = "faceDoubtBrow"
    )
    val suspSquint by loop.floatOrRest(
        initialValue = 1f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "faceSuspSquint"
    )

    Canvas(modifier = modifier.aspectRatio(402f / 400f)) {
        val s = size.width / 402f
        val blinkY = if (runAnim) blinkScaleY.value else 1f

        scale(scaleX = s, scaleY = s, pivot = Offset.Zero) {
            when (mood) {
                FaceMood.ALERT -> {
                    val active500 = runAnim && (alertPhaseMs < 500f || urgencyLevel >= 1)
                    val shakeAmp = when (urgencyLevel) {
                        2 -> 12f
                        1 -> 8f
                        else -> 8f
                    }
                    val shakeFreq = if (urgencyLevel >= 2) 85f else 120f
                    val shakeX = if (active500) shakeAmp * sin((alertPhaseMs / shakeFreq) * 2f * PI.toFloat()) else 0f
                    val impatientBrowDrop = if (runAnim && urgencyLevel >= 1) 12f * urgencyLevel else 0f
                    val dropY = (if (runAnim) alertBrowDropY.value else 0f) + impatientBrowDrop
                    val lidBg = cutoutColor ?: VibDanger
                    val shoutScale = if (runAnim && urgencyLevel >= 2) {
                        1f + 0.10f * ((sin((alertPhaseMs / 110f) * 2f * PI.toFloat()) + 1f) * 0.5f)
                    } else 1f

                    // face_alert.svg is 422x400 with -10px horizontal margin
                    translate(left = -10f) {
                        translate(left = shakeX) {
                            if (answeredCorrectly || blinkY < CLOSED_BELOW) {
                                drawClosedEyes(BigFacePaths.alertLeftEyeWhite, BigFacePaths.alertRightEyeWhite, if (answeredCorrectly) HAPPY_BEND else 0f)
                            } else scale(1f, blinkY, pivot = Offset(211f, 190f)) {
                                drawPath(BigFacePaths.alertLeftEyeWhite, Color.White)
                                drawPath(BigFacePaths.alertLeftPupil, VibInkDark)
                                drawPath(BigFacePaths.alertLeftLidCutout, lidBg)
                                drawPath(BigFacePaths.alertRightEyeWhite, Color.White)
                                drawPath(BigFacePaths.alertRightPupil, VibInkDark)
                                drawPath(BigFacePaths.alertRightLidCutout, lidBg)
                            }
                            translate(top = dropY) {
                                drawPath(
                                    BigFacePaths.alertLeftBrow,
                                    VibInkDark,
                                    style = Stroke(width = 26f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                                drawPath(
                                    BigFacePaths.alertRightBrow,
                                    VibInkDark,
                                    style = Stroke(width = 26f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }
                        if (runAnim && urgencyLevel >= 2) {
                            scale(shoutScale, shoutScale, pivot = Offset(211f, 342f)) {
                                drawPath(BigFacePaths.alertShoutMouth, VibInkDark)
                                drawPath(
                                    BigFacePaths.alertShoutMouth,
                                    VibInkDark,
                                    style = Stroke(width = 10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                                drawPath(BigFacePaths.alertShoutTeeth, Color.White)
                                drawPath(BigFacePaths.alertShoutTongue, VibDanger)
                            }
                        } else {
                            drawPath(
                                BigFacePaths.alertMouth,
                                VibInkDark,
                                style = Stroke(width = 22f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }
                }

                // On duty is Vib's own calm face: the lime screen is his body.
                FaceMood.ON -> {
                    val openY = if (runAnim) onOpenScaleY.value else 1f
                    val drift = if (runAnim) onPupilDrift / VIB_FACE_SCALE else 0f
                    val eyeScale = openY * blinkY
                    val line = Stroke(width = 22f / VIB_FACE_SCALE, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    translate(201f - 121f * VIB_FACE_SCALE, 190f - 130f * VIB_FACE_SCALE) {
                        scale(VIB_FACE_SCALE, VIB_FACE_SCALE, pivot = Offset.Zero) {
                            if (answeredCorrectly || eyeScale < CLOSED_BELOW) {
                                drawClosedEyes(VibPaths.calmLeftEyeWhite, VibPaths.calmRightEyeWhite, if (answeredCorrectly) HAPPY_BEND else CLOSED_BEND, line.width)
                            } else scale(1f, eyeScale, pivot = Offset(121f, 128f)) {
                                drawPath(VibPaths.calmLeftEyeWhite, Color.White)
                                drawPath(VibPaths.calmRightEyeWhite, Color.White)
                                translate(left = drift) {
                                    drawPath(VibPaths.calmLeftPupil, VibInkDark)
                                    drawPath(VibPaths.calmRightPupil, VibInkDark)
                                    drawPath(VibPaths.calmLeftGlint, Color.White)
                                    drawPath(VibPaths.calmRightGlint, Color.White)
                                }
                            }
                            drawPath(VibPaths.calmLeftBrow, VibInkDark, style = line)
                            drawPath(VibPaths.calmRightBrow, VibInkDark, style = line)
                            drawPath(VibPaths.calmMouth, VibInkDark, style = line)
                        }
                    }
                }

                FaceMood.OFF -> {
                    val floatY = if (runAnim) offFloat else 0f
                    val mScale = if (runAnim) offMouthScale else 1f
                    val zzY = if (runAnim) -14f * offZzProgress else 0f
                    val zzAlpha = if (!runAnim) 1f else sin(offZzProgress * PI.toFloat()).coerceIn(0f, 1f)

                    translate(top = floatY) {
                        drawPath(
                            BigFacePaths.offLeftLid,
                            VibInkDark,
                            style = Stroke(width = 26f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        drawPath(
                            BigFacePaths.offRightLid,
                            VibInkDark,
                            style = Stroke(width = 26f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        scale(mScale, mScale, pivot = Offset(202f, 304f)) {
                            drawPath(BigFacePaths.offMouth, VibInkDark)
                        }
                    }
                    translate(top = zzY) {
                        drawPath(
                            BigFacePaths.offZz,
                            Color.White.copy(alpha = zzAlpha),
                            style = Stroke(width = 11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }

                FaceMood.DOUBT -> {
                    val scan = if (runAnim) doubtPupilScan else 0f
                    val browY = if (runAnim) doubtBrowLift else 0f

                    if (answeredCorrectly || blinkY < CLOSED_BELOW) {
                        drawClosedEyes(BigFacePaths.doubtLeftEyeWhite, BigFacePaths.doubtRightEyeWhite, if (answeredCorrectly) HAPPY_BEND else CLOSED_BEND)
                    } else scale(1f, blinkY, pivot = Offset(201f, 196f)) {
                        drawPath(BigFacePaths.doubtLeftEyeWhite, Color.White)
                        drawPath(BigFacePaths.doubtRightEyeWhite, Color.White)
                        translate(left = scan) {
                            drawPath(BigFacePaths.doubtLeftPupil, VibInkDark)
                            drawPath(BigFacePaths.doubtRightPupil, VibInkDark)
                        }
                        drawPath(BigFacePaths.doubtRightLidCutout, cutoutColor ?: AlarmBrightYellow)
                    }
                    translate(top = browY) {
                        drawPath(
                            BigFacePaths.doubtLeftBrow,
                            VibInkDark,
                            style = Stroke(width = 24f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                    drawPath(
                        BigFacePaths.doubtRightBrow,
                        VibInkDark,
                        style = Stroke(width = 20f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        BigFacePaths.doubtMouth,
                        VibInkDark,
                        style = Stroke(width = 20f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                FaceMood.SUSPICIOUS -> {
                    val squint = if (runAnim) suspSquint else 1f
                    val scan = if (runAnim) doubtPupilScan else 0f

                    if (answeredCorrectly || blinkY < CLOSED_BELOW) {
                        drawClosedEyes(BigFacePaths.suspLeftEyeWhite, BigFacePaths.suspRightEyeWhite, if (answeredCorrectly) HAPPY_BEND else CLOSED_BEND)
                    } else scale(1f, squint * blinkY, pivot = Offset(201f, 160f)) {
                        drawPath(BigFacePaths.suspLeftEyeWhite, Color.White)
                        drawPath(BigFacePaths.suspRightEyeWhite, Color.White)
                        translate(left = scan) {
                            drawPath(BigFacePaths.suspLeftPupil, VibInkDark)
                            drawPath(BigFacePaths.suspRightPupil, VibInkDark)
                        }
                    }
                    // A correct answer turns the sceptical slant into a pleased smile.
                    drawPath(
                        if (answeredCorrectly) BigFacePaths.suspSmile else BigFacePaths.suspMouth,
                        VibInkDark,
                        style = Stroke(width = if (answeredCorrectly) 22f else 40f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }
    }
}

private const val LID_WIDTH = 23f

/** Lid bend as a share of half the lid width: positive droops (asleep, blinking), negative arches (smiling). */
private const val CLOSED_BEND = 0.6f
private const val VIB_FACE_SCALE = 2.6f
private const val HAPPY_BEND = -0.9f

/** Below this eye scale a lid stroke is drawn: squashed eyes read as slivers. */
private const val CLOSED_BELOW = 0.35f

private fun DrawScope.drawClosedEyes(left: Path, right: Path, bend: Float, width: Float = LID_WIDTH) {
    listOf(left, right).forEach { eye ->
        val bounds = eye.getBounds()
        val half = bounds.width * 0.38f
        val drop = half * bend
        val y = bounds.center.y - drop / 4f
        val lid = Path().apply {
            moveTo(bounds.center.x - half, y)
            quadraticTo(bounds.center.x, bounds.center.y + drop * 0.75f, bounds.center.x + half, y)
        }
        drawPath(lid, VibInkDark, style = Stroke(width = width, cap = StrokeCap.Round))
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFFF5043)
@Composable
private fun BigFaceAlertPreview() {
    Column {
        BigFace(mood = FaceMood.ALERT, modifier = Modifier.fillMaxWidth())
    }
}
