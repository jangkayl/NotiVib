package com.example.notivib.presentation.alarm

import android.os.Build
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.notivib.framework.service.ActiveAlarmService
import com.example.notivib.framework.utils.AlarmFallbackNotifier
import com.example.notivib.framework.utils.AlarmState
import com.example.notivib.framework.utils.EngineState
import com.example.notivib.framework.utils.alarmScreenRemainingMillis
import com.example.notivib.framework.utils.shouldCloseAlarmScreen
import com.example.notivib.presentation.components.SimpleFlowRow
import com.example.notivib.presentation.components.vib.BigFace
import com.example.notivib.presentation.components.vib.FaceMood
import com.example.notivib.presentation.components.vib.VibMascot
import com.example.notivib.presentation.components.vib.VibMood
import com.example.notivib.presentation.components.vib.shouldAnimateMascot
import com.example.notivib.presentation.theme.AlarmBrightYellow
import com.example.notivib.presentation.theme.AlarmDisabledBg
import com.example.notivib.presentation.theme.AlarmPink
import com.example.notivib.presentation.theme.AlarmTeal
import com.example.notivib.presentation.theme.AlarmYellow
import com.example.notivib.presentation.theme.Bricolage
import com.example.notivib.presentation.theme.InstrumentSans
import com.example.notivib.presentation.theme.LightBackground
import com.example.notivib.presentation.theme.LightText
import com.example.notivib.presentation.theme.LightTextMuted
import com.example.notivib.presentation.theme.NotiVibTheme
import com.example.notivib.presentation.theme.VibDanger
import com.example.notivib.presentation.theme.VibInkDark
import com.example.notivib.presentation.theme.VibLime
import com.example.notivib.presentation.theme.VibMascotViolet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class AlarmActivity : ComponentActivity() {

    override fun onResume() {
        super.onResume()
        tellAlarm(ActiveAlarmService.ACTION_SCREEN_SHOWN)
    }

    // Home or recents, not the screen turning off: bring the banner back so the alarm stays reachable.
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        tellAlarm(ActiveAlarmService.ACTION_SCREEN_LEFT)
    }

    private fun tellAlarm(action: String) {
        startService(Intent(this, ActiveAlarmService::class.java).setAction(action))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        setContent {
            BackHandler {
                // Ignore back presses to prevent dismissing the alarm
            }
            val context = LocalContext.current
            val look = remember { EngineState.getAlarmLook(context) }

            // The screen shows whatever alarm is ringing now and closes itself the moment none is, including
            // when it was created or restored after the alarm already ended.
            val snapshot by AlarmState.snapshot.collectAsState()
            LaunchedEffect(snapshot) {
                val current = snapshot
                if (shouldCloseAlarmScreen(current, System.currentTimeMillis())) {
                    finishAndRemoveTask()
                } else if (current != null) {
                    delay(alarmScreenRemainingMillis(current, System.currentTimeMillis()))
                    finishAndRemoveTask()
                }
            }

            snapshot?.let { current ->
                val entry = current.primary
                val rawPackage = entry.packageName.ifBlank { entry.appName }
                var resolvedLabel by remember(rawPackage) {
                    mutableStateOf(
                        if (rawPackage.isBlank() || rawPackage.equals("ANY", true) || rawPackage.equals("Any App", true)) {
                            "All apps"
                        } else {
                            rawPackage
                        }
                    )
                }
                var appIcon by remember(rawPackage) { mutableStateOf<ImageBitmap?>(null) }

                LaunchedEffect(rawPackage) {
                    if (rawPackage.isBlank() || rawPackage.equals("ANY", true) || rawPackage.equals("Any App", true)) {
                        resolvedLabel = "All apps"
                        appIcon = null
                    } else {
                        withContext(Dispatchers.IO) {
                            val pm = context.packageManager
                            try {
                                val appInfo = pm.getApplicationInfo(rawPackage, 0)
                                resolvedLabel = pm.getApplicationLabel(appInfo).toString()
                                appIcon = pm.getApplicationIcon(appInfo).toBitmap().asImageBitmap()
                            } catch (_: Exception) {
                                resolvedLabel = "All apps"
                                appIcon = null
                            }
                        }
                    }
                }

                val data = AlarmUiData.fromEntry(
                    entry = entry,
                    resolvedAppLabel = resolvedLabel,
                    moreCount = current.moreCount,
                    captchaKey = current.startedAt
                )
                AlarmScreen(
                    data = data,
                    look = look,
                    appIcon = appIcon,
                    animated = true,
                    onAcknowledge = {
                        startService(AlarmFallbackNotifier.stopIntent(this@AlarmActivity, entry))
                        finishAndRemoveTask()
                    }
                )
            }
        }
    }
}

@Composable
fun AlarmScreen(
    data: AlarmUiData,
    look: String,
    appIcon: ImageBitmap? = null,
    animated: Boolean = false,
    onAcknowledge: () -> Unit
) {
    val copy = remember(data) { buildAlarmCopy(data) }
    var urgencyLevel by remember(data.captchaKey) { mutableStateOf(if (data.moreCount > 0) 2 else 0) }
    LaunchedEffect(animated, data.captchaKey, data.moreCount) {
        if (!animated) {
            urgencyLevel = if (data.moreCount > 0) 2 else 0
            return@LaunchedEffect
        }
        if (data.moreCount > 0) {
            urgencyLevel = 2
            return@LaunchedEffect
        }
        urgencyLevel = 0
        delay(4000L)
        urgencyLevel = 1
        delay(4000L)
        urgencyLevel = 2
    }
    var placedPieces by rememberSaveable(data.captchaKey) { mutableIntStateOf(0) }
    val isCaptchaSolved = !copy.isFollowUp || isPuzzleSolved(placedPieces)

    if (look == EngineState.LOOK_BIG_FACE) {
        BigFaceAlarmScreen(
            data = data,
            copy = copy,
            appIcon = appIcon,
            placedPieces = placedPieces,
            onPlacedChange = { placedPieces = it },
            isCaptchaSolved = isCaptchaSolved,
            animated = animated,
            urgencyLevel = urgencyLevel,
            onAcknowledge = onAcknowledge
        )
    } else {
        BuddyAlarmScreen(
            data = data,
            copy = copy,
            appIcon = appIcon,
            placedPieces = placedPieces,
            onPlacedChange = { placedPieces = it },
            isCaptchaSolved = isCaptchaSolved,
            animated = animated,
            urgencyLevel = urgencyLevel,
            onAcknowledge = onAcknowledge
        )
    }
}

@Composable
private fun rememberPulsedBgColor(baseColor: Color, animated: Boolean): Color {
    if (!shouldAnimateMascot(animated)) return baseColor
    val transition = rememberInfiniteTransition(label = "alarmBgPulse")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alarmBgPulseFraction"
    )
    return if (baseColor == VibDanger) {
        lerp(VibDanger, Color(0xFFFF1717), pulse)
    } else {
        lerp(baseColor, Color.White, 0.12f * pulse)
    }
}

@Composable
private fun BuddyAlarmScreen(
    data: AlarmUiData,
    copy: AlarmCopy,
    appIcon: ImageBitmap?,
    placedPieces: Int,
    onPlacedChange: (Int) -> Unit,
    isCaptchaSolved: Boolean,
    animated: Boolean,
    urgencyLevel: Int = 0,
    onAcknowledge: () -> Unit
) {
    val (bgColor, titleColor, buttonTextColor, baseMood) = when (data.mode) {
        ActiveAlarmService.MODE_SCHEDULE_START -> Quad(VibLime, LightText, VibLime, VibMood.CALM)
        ActiveAlarmService.MODE_SCHEDULE_END -> Quad(AlarmYellow, LightText, AlarmYellow, VibMood.SLEEP)
        ActiveAlarmService.MODE_SCHEDULE_START_FOLLOWUP -> Quad(AlarmPink, LightBackground, AlarmPink, VibMood.DOUBT)
        ActiveAlarmService.MODE_SCHEDULE_END_FOLLOWUP -> Quad(AlarmTeal, LightBackground, LightBackground, VibMood.DOUBT)
        else -> Quad(VibDanger, Color.White, VibLime, VibMood.ALERT)
    }
    val mood = if (copy.isFollowUp && isCaptchaSolved) VibMood.HAPPY else baseMood
    val pulsedBgColor = rememberPulsedBgColor(bgColor, animated)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(pulsedBgColor)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val screenHeight = maxHeight
        val compact = screenHeight < 560.dp
        // Smaller while a puzzle is on screen, so it has the room.
        val mascotSize = if (compact) 132.dp else if (copy.isFollowUp) 160.dp else 280.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val scrollState = rememberScrollState()
            // On a short screen, keep the puzzle, which sits at the end, in view.
            LaunchedEffect(scrollState.maxValue) {
                if (copy.isFollowUp) scrollState.animateScrollTo(scrollState.maxValue)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .fadeScrollEdges(scrollState)
                    .verticalScroll(scrollState),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(if (compact) 4.dp else 16.dp))
                Text(
                    text = copy.buddyTitle,
                    fontFamily = Bricolage,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = if (compact) 36.sp else 54.sp,
                    lineHeight = if (compact) 40.sp else 58.sp,
                    color = titleColor,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = copy.subtitle,
                    fontFamily = InstrumentSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = titleColor.copy(alpha = 0.9f),
                    textAlign = TextAlign.Center
                )
                if (data.moreCount > 0) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = VibInkDark.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = "+${data.moreCount} more",
                            fontFamily = InstrumentSans,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = titleColor,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(Modifier.height(if (compact || copy.isFollowUp) 12.dp else 32.dp))
                VibMascot(
                    mood = mood,
                    modifier = Modifier.size(mascotSize),
                    animated = animated,
                    urgencyLevel = urgencyLevel
                )
                Spacer(Modifier.height(if (compact) 8.dp else 16.dp))
            }

            // Bottom card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp, bottomStart = 28.dp, bottomEnd = 28.dp),
                color = LightBackground
            ) {
                Column(modifier = Modifier.padding(start = 22.dp, top = 22.dp, end = 22.dp, bottom = 14.dp)) {
                    if (copy.isFollowUp) {
                        Text(
                            text = copy.cardText,
                            fontFamily = InstrumentSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = LightTextMuted
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = buildPuzzle(data.captchaKey).kind.instruction,
                            fontFamily = Bricolage,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = LightText
                        )
                        Spacer(Modifier.height(12.dp))
                        MatchPuzzle(
                            seed = data.captchaKey,
                            placed = placedPieces,
                            onPlacedChange = onPlacedChange,
                            // Narrower, so shorter: the card and its puzzle start lower.
                            modifier = Modifier.fillMaxWidth(0.86f).align(Alignment.CenterHorizontally)
                        )
                    } else {
                        InterceptMessageContent(data = data, copy = copy, appIcon = appIcon)
                    }

                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onAcknowledge,
                        enabled = isCaptchaSolved,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        shape = RoundedCornerShape(27.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VibInkDark,
                            contentColor = buttonTextColor,
                            disabledContainerColor = AlarmDisabledBg,
                            disabledContentColor = LightTextMuted
                        )
                    ) {
                        Text(
                            text = copy.buttonLabel,
                            fontFamily = InstrumentSans,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                    }
                }
            }
            // The puzzle belongs just below the middle of the screen, not on the bottom edge.
            if (copy.isFollowUp && !compact) Spacer(Modifier.height(screenHeight * 0.1f))
        }
    }
}

@Composable
private fun InterceptMessageContent(
    data: AlarmUiData,
    copy: AlarmCopy,
    appIcon: ImageBitmap?
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (appIcon != null) {
            Image(
                bitmap = appIcon,
                contentDescription = data.appLabel,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(VibInkDark),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = data.appLabel.firstOrNull()?.uppercase() ?: "A",
                    fontFamily = Bricolage,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = LightBackground
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = data.appLabel,
                fontFamily = InstrumentSans,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = LightText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = copy.senderLine,
                fontFamily = InstrumentSans,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = LightTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    Text(
        text = copy.cardText,
        fontFamily = InstrumentSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 23.sp,
        color = LightText,
        maxLines = 5,
        overflow = TextOverflow.Ellipsis
    )
    if (copy.chips.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        SimpleFlowRow(
            horizontalSpacing = 6.dp,
            verticalSpacing = 6.dp
        ) {
            copy.chips.forEach { kw ->
                Surface(
                    color = VibLime,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = kw,
                        fontFamily = InstrumentSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = LightText,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BigFaceAlarmScreen(
    data: AlarmUiData,
    copy: AlarmCopy,
    appIcon: ImageBitmap?,
    placedPieces: Int,
    onPlacedChange: (Int) -> Unit,
    isCaptchaSolved: Boolean,
    animated: Boolean,
    urgencyLevel: Int = 0,
    onAcknowledge: () -> Unit
) {
    val isOff = data.mode == ActiveAlarmService.MODE_SCHEDULE_END
    val bgColor = when (data.mode) {
        ActiveAlarmService.MODE_SCHEDULE_START -> VibLime
        ActiveAlarmService.MODE_SCHEDULE_END -> VibMascotViolet
        ActiveAlarmService.MODE_SCHEDULE_START_FOLLOWUP -> AlarmBrightYellow
        ActiveAlarmService.MODE_SCHEDULE_END_FOLLOWUP -> AlarmPink
        else -> VibDanger
    }
    val fgColor = if (isOff) Color.White else VibInkDark
    val faceMood = when (data.mode) {
        ActiveAlarmService.MODE_SCHEDULE_START -> FaceMood.ON
        ActiveAlarmService.MODE_SCHEDULE_END -> FaceMood.OFF
        ActiveAlarmService.MODE_SCHEDULE_START_FOLLOWUP -> FaceMood.DOUBT
        ActiveAlarmService.MODE_SCHEDULE_END_FOLLOWUP -> FaceMood.SUSPICIOUS
        else -> FaceMood.ALERT
    }
    val buttonBg = if (isOff) Color.White else VibInkDark
    val buttonFg = when (data.mode) {
        ActiveAlarmService.MODE_SCHEDULE_START -> VibLime
        ActiveAlarmService.MODE_SCHEDULE_END -> VibInkDark
        ActiveAlarmService.MODE_SCHEDULE_END_FOLLOWUP -> AlarmPink
        else -> VibLime
    }
    val pulsedBgColor = rememberPulsedBgColor(bgColor, animated)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(pulsedBgColor)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val compact = maxHeight < 560.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val scrollState = rememberScrollState()
            // On a short screen, keep the puzzle, which sits at the end, in view.
            LaunchedEffect(scrollState.maxValue) {
                if (copy.isFollowUp) scrollState.animateScrollTo(scrollState.maxValue)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .fadeScrollEdges(scrollState)
                    .verticalScroll(scrollState),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                BigFace(
                    mood = faceMood,
                    modifier = Modifier
                        // Smaller on follow-ups to leave room for the puzzle.
                        .fillMaxWidth(if (copy.isFollowUp) 0.5f else if (compact) 0.58f else 1f),
                    animated = animated,
                    answeredCorrectly = copy.isFollowUp && isCaptchaSolved,
                    cutoutColor = pulsedBgColor,
                    urgencyLevel = urgencyLevel
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = if (data.mode == ActiveAlarmService.MODE_INTERCEPT) Alignment.Start else Alignment.CenterHorizontally
                ) {
                    if (data.mode == ActiveAlarmService.MODE_INTERCEPT) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = copy.buddyTitle,
                                fontFamily = Bricolage,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = if (compact) 32.sp else 46.sp,
                                lineHeight = if (compact) 36.sp else 50.sp,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = copy.subtitle,
                                fontFamily = InstrumentSans,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = Color.White.copy(alpha = 0.9f),
                                textAlign = TextAlign.Center
                            )
                            if (data.moreCount > 0) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "+${data.moreCount} more",
                                    fontFamily = InstrumentSans,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = Color.White
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(28.dp),
                            color = LightBackground
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                InterceptMessageContent(data = data, copy = copy, appIcon = appIcon)
                            }
                        }
                    } else if (copy.isFollowUp) {
                        Text(
                            text = copy.bigFaceTitle,
                            fontFamily = Bricolage,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = if (compact) 36.sp else 50.sp,
                            lineHeight = if (compact) 38.sp else 52.sp,
                            color = VibInkDark,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "${buildPuzzle(data.captchaKey).kind.instruction}.",
                            fontFamily = InstrumentSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                            color = VibInkDark,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(16.dp))
                        MatchPuzzle(
                            seed = data.captchaKey,
                            placed = placedPieces,
                            onPlacedChange = onPlacedChange,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            text = copy.bigFaceTitle,
                            fontFamily = Bricolage,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = if (compact) 44.sp else 64.sp,
                            lineHeight = if (compact) 46.sp else 66.sp,
                            color = fgColor,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = copy.cardText,
                            fontFamily = InstrumentSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 22.sp,
                            lineHeight = 28.sp,
                            color = fgColor,
                            textAlign = TextAlign.Center
                        )
                    }

                    if (data.moreCount > 0 && data.mode != ActiveAlarmService.MODE_INTERCEPT) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "+${data.moreCount} more",
                            fontFamily = InstrumentSans,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = fgColor
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!copy.isFollowUp && data.mode != ActiveAlarmService.MODE_INTERCEPT && data.ruleName.isNotBlank()) {
                    Text(
                        text = "Rule: ${data.ruleName}",
                        fontFamily = InstrumentSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = fgColor,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                }
                Button(
                    onClick = onAcknowledge,
                    enabled = isCaptchaSolved,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp),
                    shape = RoundedCornerShape(34.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = buttonBg,
                        contentColor = buttonFg,
                        disabledContainerColor = VibInkDark.copy(alpha = 0.35f),
                        disabledContentColor = Color.White
                    )
                ) {
                    Text(
                        text = copy.buttonLabel,
                        fontFamily = InstrumentSans,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp
                    )
                }
            }
        }
    }
}

/** Fades whatever is cut off above or below, so scrolled content never ends on a hard line. */
private fun Modifier.fadeScrollEdges(state: ScrollState): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val fade = 32.dp.toPx()
        if (state.canScrollBackward) {
            drawRect(
                brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = 0f, endY = fade),
                size = Size(size.width, fade),
                blendMode = BlendMode.DstIn
            )
        }
        if (state.canScrollForward) {
            drawRect(
                brush = Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - fade, endY = size.height),
                topLeft = Offset(0f, size.height - fade),
                size = Size(size.width, fade),
                blendMode = BlendMode.DstIn
            )
        }
    }

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

private fun previewData(mode: Int) = AlarmUiData(
    mode = mode,
    appLabel = "Slack",
    packageName = "com.slack",
    ruleName = "Boss",
    keyword = "urgent|||deck",
    messageText = "Need that Q4 deck before 3 PM. Can you send it over now?",
    messageSender = "Boss · #urgent",
    boundaryMinute = 1080,
    endMinute = 1080,
    ruleKeywords = "urgent, boss, deck",
    moreCount = 0,
    captchaKey = 1L
)

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun BuddyInterceptPreview() {
    NotiVibTheme { AlarmScreen(previewData(ActiveAlarmService.MODE_INTERCEPT), EngineState.LOOK_BUDDY) {} }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun BuddyStartPreview() {
    NotiVibTheme { AlarmScreen(previewData(ActiveAlarmService.MODE_SCHEDULE_START), EngineState.LOOK_BUDDY) {} }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun BuddyEndPreview() {
    NotiVibTheme { AlarmScreen(previewData(ActiveAlarmService.MODE_SCHEDULE_END), EngineState.LOOK_BUDDY) {} }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun BuddyFollowUpStartPreview() {
    NotiVibTheme { AlarmScreen(previewData(ActiveAlarmService.MODE_SCHEDULE_START_FOLLOWUP), EngineState.LOOK_BUDDY) {} }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun BuddyFollowUpEndPreview() {
    NotiVibTheme { AlarmScreen(previewData(ActiveAlarmService.MODE_SCHEDULE_END_FOLLOWUP), EngineState.LOOK_BUDDY) {} }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun BigFaceInterceptPreview() {
    NotiVibTheme { AlarmScreen(previewData(ActiveAlarmService.MODE_INTERCEPT), EngineState.LOOK_BIG_FACE) {} }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun BigFaceStartPreview() {
    NotiVibTheme { AlarmScreen(previewData(ActiveAlarmService.MODE_SCHEDULE_START), EngineState.LOOK_BIG_FACE) {} }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun BigFaceEndPreview() {
    NotiVibTheme { AlarmScreen(previewData(ActiveAlarmService.MODE_SCHEDULE_END), EngineState.LOOK_BIG_FACE) {} }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun BigFaceFollowUpStartPreview() {
    NotiVibTheme { AlarmScreen(previewData(ActiveAlarmService.MODE_SCHEDULE_START_FOLLOWUP), EngineState.LOOK_BIG_FACE) {} }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun BigFaceFollowUpEndPreview() {
    NotiVibTheme { AlarmScreen(previewData(ActiveAlarmService.MODE_SCHEDULE_END_FOLLOWUP), EngineState.LOOK_BIG_FACE) {} }
}
