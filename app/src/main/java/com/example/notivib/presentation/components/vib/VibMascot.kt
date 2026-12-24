package com.example.notivib.presentation.components.vib

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.State
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.InfiniteRepeatableSpec
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.notivib.presentation.theme.VibDanger
import com.example.notivib.presentation.theme.VibInkDark
import com.example.notivib.presentation.theme.VibMascotViolet
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

enum class VibMood {
    CALM, ALERT, DOUBT, HAPPY, SLEEP
}

private val VibShadowColor = Color(0xFF141118).copy(alpha = 0.14f)

@Composable
internal fun shouldAnimateMascot(animated: Boolean): Boolean {
    if (!animated || LocalInspectionMode.current) return false
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) != 0f
        } catch (_: Exception) {
            true
        }
    }
}

/** The looping value while there is a transition, otherwise its starting value. */
@Composable
internal fun InfiniteTransition?.floatOrRest(
    initialValue: Float,
    targetValue: Float,
    animationSpec: InfiniteRepeatableSpec<Float>,
    label: String
): State<Float> = this?.animateFloat(initialValue, targetValue, animationSpec, label)
    ?: remember { mutableFloatStateOf(initialValue) }

@Composable
fun VibMascot(
    mood: VibMood,
    modifier: Modifier = Modifier,
    animated: Boolean = false,
    zzColor: Color = VibInkDark,
    urgencyLevel: Int = 0,
    idleTick: Boolean = false,
    idleBreath: Boolean = false
) {
    val runAnim = shouldAnimateMascot(animated)

    val entranceScale = remember { Animatable(if (runAnim) 0.6f else 1f) }
    val entranceAlpha = remember { Animatable(if (runAnim) 0f else 1f) }
    val jumpY = remember { Animatable(0f) }
    val blinkScaleY = remember { Animatable(1f) }

    LaunchedEffect(runAnim) {
        if (runAnim) {
            entranceScale.snapTo(0.6f)
            entranceAlpha.snapTo(0f)
            entranceScale.animateTo(
                1f,
                spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)
            )
        } else {
            entranceScale.snapTo(1f)
        }
    }
    LaunchedEffect(runAnim) {
        if (runAnim) {
            entranceAlpha.animateTo(1f, tween(180))
        } else {
            entranceAlpha.snapTo(1f)
        }
    }

    // Idle tick: a small buzz every few seconds, for a mascot that is otherwise at rest.
    val tickTilt = remember { Animatable(0f) }
    val ticking = shouldAnimateMascot(idleTick)
    LaunchedEffect(ticking) {
        tickTilt.snapTo(0f)
        while (ticking) {
            delay(Random.nextLong(3000L, 6001L))
            listOf(-11f, 10f, -7f, 5f, 0f).forEach { tickTilt.animateTo(it, tween(70)) }
        }
    }

    // A barely-there breath for pop-ups, which are only on screen until dismissed.
    val breathing = shouldAnimateMascot(idleBreath)
    val breath by (if (breathing) rememberInfiniteTransition(label = "vibBreath") else null).floatOrRest(
        initialValue = 1f,
        targetValue = 1.035f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "idleBreath"
    )

    // Mood-specific one-shot hop/jump
    LaunchedEffect(mood, runAnim) {
        if (!runAnim) {
            jumpY.snapTo(0f)
            return@LaunchedEffect
        }
        when (mood) {
            VibMood.ALERT -> {
                jumpY.snapTo(0f)
                jumpY.animateTo(-24f, tween(180))
                jumpY.animateTo(0f, tween(180))
            }
            VibMood.CALM -> {
                jumpY.snapTo(0f)
                jumpY.animateTo(-20f, tween(160))
                jumpY.animateTo(0f, tween(160))
            }
            VibMood.HAPPY -> {
                jumpY.snapTo(0f)
                jumpY.animateTo(-28f, tween(180))
                jumpY.animateTo(0f, tween(180))
            }
            VibMood.DOUBT, VibMood.SLEEP -> jumpY.snapTo(0f)
        }
    }

    // Random blink (not SLEEP, not HAPPY)
    LaunchedEffect(mood, runAnim) {
        if (!runAnim || mood == VibMood.SLEEP || mood == VibMood.HAPPY) {
            blinkScaleY.snapTo(1f)
            return@LaunchedEffect
        }
        while (isActive) {
            delay(Random.nextLong(2500L, 4501L))
            blinkScaleY.animateTo(0.1f, tween(60))
            blinkScaleY.animateTo(1f, tween(60))
        }
    }

    // Continuous mood loops
    // No transition on a still face: a running one wakes the screen every frame, even when nothing moves.
    val loop = if (runAnim) rememberInfiniteTransition(label = "vibLoop") else null
    val alertPhaseMs by loop.floatOrRest(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing)),
        label = "alertPhase"
    )
    val calmBreath by loop.floatOrRest(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Reverse),
        label = "calmBreath"
    )
    val calmGlanceX by loop.floatOrRest(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 3000
                0f at 0
                -5f at 300
                -5f at 900
                5f at 1400
                5f at 2000
                0f at 2400
                0f at 3000
            }
        ),
        label = "calmGlance"
    )
    val sleepBreath by loop.floatOrRest(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400), RepeatMode.Reverse),
        label = "sleepBreath"
    )
    val sleepZzProgress by loop.floatOrRest(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "sleepZz"
    )
    val doubtTilt by loop.floatOrRest(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "doubtTilt"
    )
    val doubtPupilX by loop.floatOrRest(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse),
        label = "doubtPupil"
    )
    val doubtBrowLift by loop.floatOrRest(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 2400
                0f at 0
                -6f at 500
                -6f at 1100
                0f at 1600
                0f at 2400
            }
        ),
        label = "doubtBrow"
    )

    Canvas(
        modifier = modifier.graphicsLayer {
            if (runAnim) {
                scaleX = entranceScale.value
                scaleY = entranceScale.value
                alpha = entranceAlpha.value
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
            if (breathing) {
                scaleY = breath
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
            if (ticking) {
                rotationZ = tickTilt.value
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
        }
    ) {
        val s = size.minDimension / 240f
        val dx = (size.width - 240f * s) / 2f
        val dy = (size.height - 240f * s) / 2f

        translate(left = dx, top = dy) {
            scale(scaleX = s, scaleY = s, pivot = Offset.Zero) {
                val curJump = if (runAnim) jumpY.value else 0f
                val blinkY = if (runAnim) blinkScaleY.value else 1f

                // 1. Ground shadow (stays on ground)
                val shadowPath = when (mood) {
                    VibMood.CALM, VibMood.DOUBT -> VibPaths.calmShadow
                    VibMood.ALERT -> VibPaths.alertShadow
                    VibMood.HAPPY -> VibPaths.happyShadow
                    VibMood.SLEEP -> VibPaths.sleepShadow
                }
                drawPath(shadowPath, color = VibShadowColor)

                when (mood) {
                    VibMood.CALM -> {
                        val bScaleY = if (runAnim) 1f + 0.03f * calmBreath else 1f
                        val bScaleX = if (runAnim) 1f - 0.015f * calmBreath else 1f
                        val tuftAngle = if (runAnim) 6f * sin(calmBreath * PI.toFloat()) else 0f
                        val glance = if (runAnim) calmGlanceX else 0f

                        withTransform({
                            translate(top = curJump)
                            scale(bScaleX, bScaleY, pivot = Offset(120f, 220f))
                        }) {
                            drawPath(VibPaths.calmLeftFoot, VibMascotViolet)
                            drawPath(VibPaths.calmRightFoot, VibMascotViolet)
                            rotate(tuftAngle, pivot = Offset(125f, 75f)) {
                                drawPath(VibPaths.calmTuft, VibMascotViolet)
                                drawPath(
                                    VibPaths.calmTuft,
                                    VibMascotViolet,
                                    style = Stroke(width = 12f, join = StrokeJoin.Round)
                                )
                            }
                            drawPath(VibPaths.calmBody, VibMascotViolet)

                            // Eyes + blink
                            if (blinkY < CLOSED_BELOW) {
                                drawClosedLids(VibPaths.calmLeftEyeWhite, VibPaths.calmRightEyeWhite)
                            } else scale(1f, blinkY, pivot = Offset(120f, 128f)) {
                                drawPath(VibPaths.calmLeftEyeWhite, Color.White)
                                drawPath(VibPaths.calmRightEyeWhite, Color.White)
                                translate(left = glance) {
                                    drawPath(VibPaths.calmLeftPupil, VibInkDark)
                                    drawPath(VibPaths.calmLeftGlint, Color.White)
                                    drawPath(VibPaths.calmRightPupil, VibInkDark)
                                    drawPath(VibPaths.calmRightGlint, Color.White)
                                }
                            }
                            drawPath(
                                VibPaths.calmLeftBrow,
                                VibInkDark,
                                style = Stroke(width = 10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                            drawPath(
                                VibPaths.calmRightBrow,
                                VibInkDark,
                                style = Stroke(width = 10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                            drawPath(
                                VibPaths.calmMouth,
                                VibInkDark,
                                style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }

                    VibMood.ALERT -> {
                        val active500 = runAnim && (alertPhaseMs < 500f || urgencyLevel >= 1)
                        val periodMs = if (urgencyLevel >= 2) 85f else 120f
                        val swing = if (active500) sin((alertPhaseMs / periodMs) * 2f * PI.toFloat()) else 0f
                        val lagSwing = if (active500) sin(((alertPhaseMs - 40f).coerceAtLeast(0f) / periodMs) * 2f * PI.toFloat()) else 0f
                        val bodyRot = if (active500) (4f + urgencyLevel * 2f) * swing else 0f
                        val bodyTx = if (active500) (6f + urgencyLevel * 2f) * swing else 0f
                        val tuftRot = if (active500) 10f * lagSwing else 0f
                        val pupilJitter = if (active500) 2f * sin((alertPhaseMs / 45f) * 2f * PI.toFloat()) else 0f
                        val shakeAlpha = 1f
                        val shakeScale = if (active500) 0.9f + 0.25f * ((alertPhaseMs % 500f) / 500f) else 1f
                        val mouthScale = if (active500) (1f + urgencyLevel * 0.12f) + 0.12f * ((swing + 1f) * 0.5f) else 1f

                        // Shake marks behind body
                        if (shakeAlpha > 0f) {
                            scale(shakeScale, shakeScale, pivot = Offset(120f, 104f)) {
                                drawPath(
                                    VibPaths.alertShakeMarks,
                                    VibInkDark.copy(alpha = shakeAlpha),
                                    style = Stroke(width = 8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }

                        withTransform({
                            translate(left = bodyTx, top = curJump)
                            rotate(bodyRot, pivot = Offset(120f, 204f))
                        }) {
                            drawPath(VibPaths.calmLeftFoot, VibMascotViolet)
                            drawPath(VibPaths.calmRightFoot, VibMascotViolet)
                            rotate(tuftRot, pivot = Offset(125f, 54f)) {
                                drawPath(VibPaths.alertTuft, VibMascotViolet)
                                drawPath(
                                    VibPaths.alertTuft,
                                    VibMascotViolet,
                                    style = Stroke(width = 12f, join = StrokeJoin.Round)
                                )
                            }
                            drawPath(VibPaths.alertBody, VibMascotViolet)

                            if (blinkY < CLOSED_BELOW) {
                                drawClosedLids(VibPaths.alertLeftEyeWhite, VibPaths.alertRightEyeWhite)
                            } else scale(1f, blinkY, pivot = Offset(120f, 106f)) {
                                drawPath(VibPaths.alertLeftEyeWhite, Color.White)
                                drawPath(VibPaths.alertRightEyeWhite, Color.White)
                                translate(left = pupilJitter) {
                                    drawPath(VibPaths.alertLeftPupil, VibInkDark)
                                    drawPath(VibPaths.alertLeftGlint, Color.White)
                                    drawPath(VibPaths.alertRightPupil, VibInkDark)
                                    drawPath(VibPaths.alertRightGlint, Color.White)
                                }
                            }
                            drawPath(
                                VibPaths.alertLeftBrow,
                                VibInkDark,
                                style = Stroke(width = 12f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                            drawPath(
                                VibPaths.alertRightBrow,
                                VibInkDark,
                                style = Stroke(width = 12f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                            scale(mouthScale, mouthScale, pivot = Offset(121f, 163f)) {
                                drawPath(VibPaths.alertMouth, VibInkDark)
                                drawPath(VibPaths.alertTongue, VibDanger)
                            }
                        }
                    }

                    VibMood.DOUBT -> {
                        val tilt = if (runAnim) doubtTilt else 0f
                        val scanX = if (runAnim) doubtPupilX else 0f
                        val browY = if (runAnim) doubtBrowLift else 0f

                        rotate(tilt, pivot = Offset(120f, 204f)) {
                            drawPath(VibPaths.calmLeftFoot, VibMascotViolet)
                            drawPath(VibPaths.calmRightFoot, VibMascotViolet)
                            drawPath(VibPaths.doubtTuft, VibMascotViolet)
                            drawPath(
                                VibPaths.doubtTuft,
                                VibMascotViolet,
                                style = Stroke(width = 12f, join = StrokeJoin.Round)
                            )
                            drawPath(VibPaths.doubtBody, VibMascotViolet)

                            if (blinkY < CLOSED_BELOW) {
                                drawClosedLids(VibPaths.doubtLeftEyeWhite, VibPaths.doubtRightEyeWhite)
                            } else scale(1f, blinkY, pivot = Offset(120f, 128f)) {
                                drawPath(VibPaths.doubtLeftEyeWhite, Color.White)
                                drawPath(VibPaths.doubtRightEyeWhite, Color.White)
                                translate(left = scanX) {
                                    drawPath(VibPaths.doubtLeftPupil, VibInkDark)
                                    drawPath(VibPaths.doubtRightPupil, VibInkDark)
                                    drawPath(VibPaths.doubtRightGlint, Color.White)
                                }
                            }
                            drawPath(
                                VibPaths.doubtLeftBrow,
                                VibInkDark,
                                style = Stroke(width = 11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                            translate(top = browY) {
                                drawPath(
                                    VibPaths.doubtRightBrow,
                                    VibInkDark,
                                    style = Stroke(width = 11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                            drawPath(
                                VibPaths.doubtMouth,
                                VibInkDark,
                                style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }

                    VibMood.HAPPY -> {
                        translate(top = curJump) {
                            drawPath(VibPaths.calmLeftFoot, VibMascotViolet)
                            drawPath(VibPaths.calmRightFoot, VibMascotViolet)
                            drawPath(VibPaths.happyTuft, VibMascotViolet)
                            drawPath(
                                VibPaths.happyTuft,
                                VibMascotViolet,
                                style = Stroke(width = 12f, join = StrokeJoin.Round)
                            )
                            drawPath(VibPaths.happyBody, VibMascotViolet)
                            drawPath(
                                VibPaths.happyLeftEye,
                                VibInkDark,
                                style = Stroke(width = 13f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                            drawPath(
                                VibPaths.happyRightEye,
                                VibInkDark,
                                style = Stroke(width = 13f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                            drawPath(VibPaths.happyMouth, VibInkDark)
                            drawPath(
                                VibPaths.happyMouth,
                                VibInkDark,
                                style = Stroke(width = 6f, join = StrokeJoin.Round)
                            )
                            drawPath(VibPaths.happyTongue, VibDanger)
                        }
                    }

                    VibMood.SLEEP -> {
                        val sScaleY = if (runAnim) 1f + 0.06f * sleepBreath else 1f
                        val zzY = if (runAnim) -14f * sleepZzProgress else 0f
                        val zzAlpha = if (!runAnim) 1f else sin(sleepZzProgress * PI.toFloat()).coerceIn(0f, 1f)

                        scale(1f, sScaleY, pivot = Offset(120f, 220f)) {
                            drawPath(VibPaths.sleepTuft, VibMascotViolet)
                            drawPath(
                                VibPaths.sleepTuft,
                                VibMascotViolet,
                                style = Stroke(width = 12f, join = StrokeJoin.Round)
                            )
                            drawPath(VibPaths.sleepBody, VibMascotViolet)
                            drawPath(
                                VibPaths.sleepLeftLid,
                                VibInkDark,
                                style = Stroke(width = 11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                            drawPath(
                                VibPaths.sleepRightLid,
                                VibInkDark,
                                style = Stroke(width = 11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                            drawPath(VibPaths.sleepMouth, VibInkDark)
                        }
                        translate(top = zzY) {
                            drawPath(
                                VibPaths.sleepZz,
                                zzColor.copy(alpha = zzAlpha),
                                style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Below this blink scale a lid stroke is drawn: squashed eyes read as slivers. */
private const val CLOSED_BELOW = 0.35f

private fun DrawScope.drawClosedLids(left: Path, right: Path) {
    listOf(left, right).forEach { eye ->
        val bounds = eye.getBounds()
        val half = bounds.width * 0.38f
        val y = bounds.center.y - half * 0.15f
        val lid = Path().apply {
            moveTo(bounds.center.x - half, y)
            quadraticTo(bounds.center.x, bounds.center.y + half * 0.45f, bounds.center.x + half, y)
        }
        drawPath(lid, VibInkDark, style = Stroke(width = 8f, cap = StrokeCap.Round))
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFD9FF0B)
@Composable
private fun VibMascotAllMoodsPreview() {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VibMood.entries.forEach { mood ->
            VibMascot(mood = mood, modifier = Modifier.size(96.dp))
        }
    }
}
