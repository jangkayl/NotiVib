package com.example.notivib.presentation.navigation

import com.example.notivib.presentation.components.Explanations
import com.example.notivib.presentation.components.Explanation
import com.example.notivib.presentation.components.ExplainFirstDialog
import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.notivib.framework.service.InterceptorService
import com.example.notivib.framework.utils.BatteryOptimizationHelper
import com.example.notivib.framework.utils.EngineState
import com.example.notivib.presentation.rules_list.EditorTarget
import com.example.notivib.presentation.rules_list.NotificationLogScreen
import com.example.notivib.presentation.rules_list.RulesListScreen
import com.example.notivib.presentation.rules_list.shouldOpenNotificationSettings
import com.example.notivib.presentation.components.vib.VibMascot
import com.example.notivib.presentation.components.vib.VibMood
import com.example.notivib.presentation.theme.Bricolage
import com.example.notivib.presentation.theme.VibInkDark
import com.example.notivib.presentation.theme.VibLime
import com.example.notivib.presentation.theme.icons.arrow_forward_ios

import com.example.notivib.MainActivity
import com.example.notivib.presentation.rules_list.ProtectedNoticesScreen

enum class Destination {
    RulesList,
    Logs,
    Settings,
    EditRule,
    ProtectedNotices
}

fun checkNotificationAccess(context: Context): Boolean {
    return try {
        val componentName = ComponentName(context, InterceptorService::class.java)
        val enabledListeners = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        enabledListeners != null && enabledListeners.contains(componentName.flattenToString())
    } catch (e: Exception) {
        false
    }
}

private tailrec fun Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun AppNavigation(
    navTarget: String? = null,
    onClearNavTarget: () -> Unit = {}
) {
    val context = LocalContext.current
    var hasNotificationAccess by remember { mutableStateOf(checkNotificationAccess(context)) }
    var hasPostNotificationPermission by remember { 
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }
    var isIgnoringBatteryOptimizations by remember { mutableStateOf(BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationAccess = checkNotificationAccess(context)
                isIgnoringBatteryOptimizations = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    hasPostNotificationPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (hasNotificationAccess && hasPostNotificationPermission) {
        var currentDestination by rememberSaveable { mutableStateOf(Destination.RulesList) }
        var editorTargetJson: String? by rememberSaveable { mutableStateOf(null) }
        val editorTarget = remember(editorTargetJson) { editorTargetJson?.let { EditorTarget.fromJson(it) } }
        var pendingDestination: Destination? by rememberSaveable { mutableStateOf(null) }
        var leaveRequest by rememberSaveable { mutableIntStateOf(0) }

        // A notification tap while editing must not silently discard the edit: the editor decides.
        LaunchedEffect(navTarget) {
            if (navTarget == MainActivity.DESTINATION_PROTECTED_NOTICES) {
                if (currentDestination == Destination.EditRule) {
                    pendingDestination = Destination.ProtectedNotices
                    leaveRequest++
                } else {
                    currentDestination = Destination.ProtectedNotices
                }
                onClearNavTarget()
            }
        }

        BackHandler(enabled = currentDestination != Destination.RulesList && currentDestination != Destination.EditRule) {
            currentDestination = Destination.RulesList
        }

        when (currentDestination) {
            Destination.RulesList -> RulesListScreen(
                onNavigateToLogs = { currentDestination = Destination.Logs },
                onNavigateToSettings = { currentDestination = Destination.Settings },
                onNavigateToEditRule = { rule, isNew ->
                    editorTargetJson = EditorTarget(rule, isNew).toJson()
                    currentDestination = Destination.EditRule
                },
                onNavigateToProtectedNotices = { currentDestination = Destination.ProtectedNotices },
                currentDestination = currentDestination,
                onSelectDestination = { currentDestination = it }
            )
            Destination.Logs -> NotificationLogScreen(
                onNavigateBack = { currentDestination = Destination.RulesList },
                currentDestination = currentDestination,
                onSelectDestination = { currentDestination = it },
                onAddRuleClick = {
                    editorTargetJson = EditorTarget(null, isNew = true).toJson()
                    currentDestination = Destination.EditRule
                }
            )
            Destination.Settings -> com.example.notivib.presentation.settings.SettingsScreen(
                onNavigateBack = { currentDestination = Destination.RulesList },
                currentDestination = currentDestination,
                onSelectDestination = { currentDestination = it },
                onAddRuleClick = {
                    editorTargetJson = EditorTarget(null, isNew = true).toJson()
                    currentDestination = Destination.EditRule
                }
            )
            Destination.EditRule -> com.example.notivib.presentation.rules_list.EditRuleScreen(
                rule = editorTarget?.rule,
                isNew = editorTarget?.isNew ?: true,
                leaveRequest = leaveRequest,
                onLeaveCancelled = { pendingDestination = null },
                onNavigateBack = {
                    currentDestination = pendingDestination ?: Destination.RulesList
                    pendingDestination = null
                }
            )
            Destination.ProtectedNotices -> ProtectedNoticesScreen(
                onNavigateBack = { currentDestination = Destination.RulesList }
            )
        }
    } else {
        PermissionsScreen(
            hasNotificationAccess = hasNotificationAccess,
            hasPostNotificationPermission = hasPostNotificationPermission,
            isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
            onPostNotificationResult = { hasPostNotificationPermission = it }
        )
    }
}

@Composable
fun PermissionsScreen(
    hasNotificationAccess: Boolean,
    hasPostNotificationPermission: Boolean,
    isIgnoringBatteryOptimizations: Boolean,
    onPostNotificationResult: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var localIsIgnoringBatteryOptimizations by remember(isIgnoringBatteryOptimizations) {
        mutableStateOf(isIgnoringBatteryOptimizations)
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        onPostNotificationResult(isGranted)
        val activity = context.findActivity()
        val canShowRationale = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)
        if (shouldOpenNotificationSettings(isGranted, canShowRationale)) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                )
            } catch (e: Exception) {}
        }
    }
    val scrollState = rememberScrollState()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenHeight = maxHeight
        
        // Dynamic Layout Math based on screen height
        val isCompact = screenHeight < 720.dp
        val isUltraCompact = screenHeight < 640.dp
        
        val logoSize = when {
            isUltraCompact -> 64.dp
            isCompact -> 72.dp
            else -> 84.dp
        }
        
        val screenPadding = when {
            isUltraCompact -> 14.dp
            isCompact -> 18.dp
            else -> 24.dp
        }
        
        val sectionSpacing = when {
            isUltraCompact -> 10.dp
            isCompact -> 14.dp
            else -> 20.dp
        }
        
        val cardInnerPadding = when {
            isUltraCompact -> 14.dp
            isCompact -> 16.dp
            else -> 20.dp
        }
        
        val cardSpacing = when {
            isUltraCompact -> 8.dp
            isCompact -> 12.dp
            else -> 16.dp
        }

        // Subtitle dynamic sizing & line height
        val subtitleFontSize = when {
            isUltraCompact -> 12.5.sp
            isCompact -> 14.sp
            else -> 15.5.sp
        }
        val subtitleLineHeight = when {
            isUltraCompact -> 16.sp
            isCompact -> 18.sp
            else -> 21.sp
        }

        // Privacy Card dynamic typography & icon sizing
        val privacyHeaderIconSize = when {
            isUltraCompact -> 18.dp
            isCompact -> 20.dp
            else -> 22.dp
        }
        val privacyHeaderFontSize = when {
            isUltraCompact -> 14.sp
            isCompact -> 15.5.sp
            else -> 17.sp
        }
        val privacyBulletFontSize = when {
            isUltraCompact -> 11.sp
            isCompact -> 12.sp
            else -> 13.5.sp
        }
        val privacyBulletLineHeight = when {
            isUltraCompact -> 15.sp
            isCompact -> 17.sp
            else -> 19.sp
        }
        val privacyInnerSpacing = when {
            isUltraCompact -> 6.dp
            isCompact -> 8.dp
            else -> 10.dp
        }

        var explanation by remember { mutableStateOf<Explanation?>(null) }
        ExplainFirstDialog(explanation) { explanation = null }

        Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                VibMascot(
                    mood = VibMood.HAPPY,
                    modifier = Modifier.size(if (isUltraCompact) 80.dp else if (isCompact) 92.dp else 104.dp)
                )

                Spacer(Modifier.height(if (isCompact) 12.dp else 18.dp))
                Text(
                    "Meet Vib. He needs\nthree things.",
                    fontFamily = Bricolage,
                    fontSize = if (isCompact) 26.sp else 30.sp,
                    lineHeight = if (isCompact) 29.sp else 33.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(if (isCompact) 16.dp else 22.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (com.example.notivib.presentation.theme.LocalIsDarkTheme.current) {
                            MaterialTheme.colorScheme.surface
                        } else {
                            VibInkDark
                        }
                    )
                ) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                        Text(
                            "Your privacy comes first",
                            fontFamily = Bricolage,
                            fontWeight = FontWeight.Bold,
                            fontSize = privacyHeaderFontSize,
                            color = VibLime
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "100% private. Works offline, no internet access. Rules, logs and preferences stay on your device.",
                            fontSize = privacyBulletFontSize,
                            lineHeight = privacyBulletLineHeight,
                            fontWeight = FontWeight.Medium,
                            color = androidx.compose.ui.graphics.Color(0xFFD6CFC5)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                // 1. System Notifications Card
                if (!hasPostNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    PermissionCard(
                        stepNumber = "1",
                        title = "Send notifications",
                        description = "Shows monitoring status and rings your alarms.",
                        cardPadding = cardInnerPadding,
                        onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    )
                    Spacer(Modifier.height(14.dp))
                }

                // 2. Allow Background Activity Card
                if (!localIsIgnoringBatteryOptimizations) {
                    PermissionCard(
                        stepNumber = "2",
                        title = "Background activity",
                        description = "Recommended. Stops the battery saver closing NotiVib.",
                        cardPadding = cardInnerPadding,
                        secondaryText = "Already enabled / Skip",
                        onSecondaryClick = {
                            EngineState.setBatteryOptimizationDismissed(context, true)
                            localIsIgnoringBatteryOptimizations = true
                        },
                        onClick = { explanation = Explanations.unrestrictedBattery {
                            try {
                                context.startActivity(BatteryOptimizationHelper.getIgnoreBatteryOptimizationIntent(context))
                            } catch (e: Exception) {
                                try {
                                    context.startActivity(BatteryOptimizationHelper.getAppInfoIntent(context))
                                } catch (e2: Exception) {}
                            }
                        } }
                    )
                    Spacer(Modifier.height(14.dp))
                }

                // 3. Notification Interception Card
                if (!hasNotificationAccess) {
                    PermissionCard(
                        stepNumber = "3",
                        title = "Notification interception",
                        description = "Reads notifications from your apps so rules can run.",
                        cardPadding = cardInnerPadding,
                        onClick = { explanation = Explanations.notificationAccess {
                            try {
                                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            } catch (e: Exception) {}
                        } }
                    )
                }
                Spacer(Modifier.height(sectionSpacing / 2))
            }
        }
    }
}

@Composable
fun PermissionCard(
    stepNumber: String,
    title: String,
    description: String,
    cardPadding: Dp = 18.dp,
    secondaryText: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val isDark = com.example.notivib.presentation.theme.LocalIsDarkTheme.current
    val badgeBg = if (isDark) androidx.compose.ui.graphics.Color(0xFFF5F0E8) else VibInkDark
    val badgeFg = if (isDark) VibInkDark else VibLime
    val secondaryColor = if (isDark) VibLime else VibInkDark

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(badgeBg, RoundedCornerShape(11.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stepNumber,
                        fontFamily = Bricolage,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = badgeFg
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        title,
                        fontFamily = Bricolage,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        description,
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth().height(38.dp),
                shape = RoundedCornerShape(99.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDark) VibLime else VibInkDark,
                    contentColor = if (isDark) VibInkDark else VibLime
                )
            ) {
                Text("Activate", fontFamily = Bricolage, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            if (secondaryText != null && onSecondaryClick != null) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = secondaryText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = secondaryColor,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onSecondaryClick)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun PermissionsScreenPreview() {
    MaterialTheme {
        PermissionsScreen(
            hasNotificationAccess = false,
            hasPostNotificationPermission = false,
            isIgnoringBatteryOptimizations = false,
            onPostNotificationResult = {}
        )
    }
}
