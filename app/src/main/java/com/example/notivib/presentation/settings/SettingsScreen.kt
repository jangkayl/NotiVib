package com.example.notivib.presentation.settings
import com.example.notivib.presentation.components.Explanations
import com.example.notivib.presentation.components.Explanation
import com.example.notivib.presentation.components.ExplainFirstDialog
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.Crossfade
import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.notivib.domain.usecase.ImportPreview
import com.example.notivib.framework.service.InterceptorService
import com.example.notivib.framework.utils.BatteryOptimizationHelper
import com.example.notivib.framework.utils.XiaomiDeviceHelper
import com.example.notivib.presentation.rules_list.RulesListViewModel
import androidx.compose.foundation.BorderStroke
import com.example.notivib.presentation.theme.Bricolage
import com.example.notivib.presentation.theme.InstrumentSans
import com.example.notivib.presentation.theme.LightBackground
import com.example.notivib.presentation.theme.LightText
import com.example.notivib.presentation.theme.LocalIsDarkTheme
import com.example.notivib.presentation.theme.VibDanger
import com.example.notivib.presentation.theme.VibInkDark
import com.example.notivib.presentation.theme.VibLime
import com.example.notivib.presentation.theme.notiVibSwitchColors
import com.example.notivib.presentation.components.NotiVibBottomBar
import com.example.notivib.presentation.components.VibConfirmDialog
import com.example.notivib.presentation.components.vib.BigFace
import com.example.notivib.presentation.components.vib.FaceMood
import com.example.notivib.presentation.components.vib.VibMascot
import com.example.notivib.presentation.components.vib.VibMood
import com.example.notivib.presentation.navigation.Destination
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter

fun checkNotificationAccess(context: android.content.Context): Boolean {
    return try {
        val componentName = ComponentName(context, InterceptorService::class.java)
        val enabledListeners = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        enabledListeners != null && enabledListeners.contains(componentName.flattenToString())
    } catch (e: Exception) {
        false
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    currentDestination: Destination = Destination.Settings,
    onSelectDestination: (Destination) -> Unit = {},
    onAddRuleClick: () -> Unit = {},
    rulesViewModel: RulesListViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val systemLogs by rulesViewModel.systemLogs.collectAsState()
    val interceptLogs by rulesViewModel.logs.collectAsState()
    val connectionLogs by rulesViewModel.connectionLogs.collectAsState()
    var importPreview by remember { mutableStateOf<ImportPreview?>(null) }
    var showSuspendEngineDialog by remember { mutableStateOf(false) }
    var isStorageClearedManually by remember { mutableStateOf(false) }

    fun checkHasCacheFiles(ctx: android.content.Context): Boolean {
        return try {
            val f1 = ctx.cacheDir?.listFiles()
            val f2 = ctx.codeCacheDir?.listFiles()
            (f1 != null && f1.isNotEmpty()) || (f2 != null && f2.isNotEmpty())
        } catch (e: Exception) {
            false
        }
    }

    val hasDataToClear = !isStorageClearedManually && (systemLogs.isNotEmpty() || interceptLogs.isNotEmpty() || connectionLogs.isNotEmpty() || checkHasCacheFiles(context))
    var hasNotificationAccess by remember { mutableStateOf(checkNotificationAccess(context)) }
    var isServiceEnabled by remember {
        mutableStateOf(com.example.notivib.framework.utils.EngineState.isGloballyEnabled(context))
    }
    var isIgnoringBatteryOptimizations by remember { mutableStateOf(BatteryOptimizationHelper.isReallyIgnoring(context)) }
    var canDrawOverlays by remember { mutableStateOf(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(context) else true) }
    var canUseFullScreenIntent by remember { mutableStateOf(canUseFullScreenIntent(context)) }
    
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationAccess = checkNotificationAccess(context)
                isIgnoringBatteryOptimizations = BatteryOptimizationHelper.isReallyIgnoring(context)
                isServiceEnabled = com.example.notivib.framework.utils.EngineState.isGloballyEnabled(context)
                canDrawOverlays = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(context) else true
                canUseFullScreenIntent = canUseFullScreenIntent(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    
    val batteryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        isIgnoringBatteryOptimizations = BatteryOptimizationHelper.isReallyIgnoring(context)
    }
    
    var permissionGrantedState by remember { 
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        permissionGrantedState = isGranted
    }

    val exportRulesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        rulesViewModel.exportRules { json ->
            try {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    OutputStreamWriter(stream).use { it.write(json) }
                }
                Toast.makeText(context, "Rules exported", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Failed to export rules", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importRulesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val json = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream)).readText()
            }
        } catch (e: Exception) {
            null
        }
        if (json == null) {
            Toast.makeText(context, "Failed to read file", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        rulesViewModel.previewImport(json) { result ->
            result.onSuccess { importPreview = it }.onFailure {
                Toast.makeText(context, "Can't import: ${it.message ?: "invalid file"}", Toast.LENGTH_LONG).show()
            }
        }
    }

    importPreview?.let { preview ->
        ImportPreviewDialog(
            preview = preview,
            onDismiss = { importPreview = null },
            onConfirm = {
                importPreview = null
                rulesViewModel.commitImport(preview) { result ->
                    result.onSuccess { count ->
                        Toast.makeText(context, "Imported $count rule(s)", Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(context, "Failed to import rules", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    var explanation by remember { mutableStateOf<Explanation?>(null) }
    ExplainFirstDialog(explanation) { explanation = null }

    if (showSuspendEngineDialog) {
        VibConfirmDialog(
            title = "Turn off engine?",
            body = "All rules, alarms, and schedule reminders will be paused until you turn the engine back on.",
            primaryLabel = "Turn off",
            onPrimaryClick = {
                showSuspendEngineDialog = false
                isServiceEnabled = false
                com.example.notivib.framework.utils.EngineState.setGloballyEnabled(context, false)
                Toast.makeText(context, "Engine suspended.", Toast.LENGTH_SHORT).show()
                context.sendBroadcast(Intent(context, com.example.notivib.framework.receiver.ScheduleReceiver::class.java))
            },
            secondaryLabel = "Cancel",
            onSecondaryClick = { showSuspendEngineDialog = false },
            onDismissRequest = { showSuspendEngineDialog = false },
            primaryIsDestructive = true
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontFamily = Bricolage, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(com.example.notivib.presentation.theme.icons.arrow_back_ios_new, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        bottomBar = {
            NotiVibBottomBar(
                currentDestination = currentDestination,
                onSelectDestination = onSelectDestination,
                onAddClick = onAddRuleClick
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = padding.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            
            val isDark = LocalIsDarkTheme.current
            val primaryBtnTextColor = if (isDark) MaterialTheme.colorScheme.onPrimary else VibLime

            EngineStatusCard(
                isActive = hasNotificationAccess && isServiceEnabled,
                onToggle = { enable ->
                    if (enable) {
                        isServiceEnabled = true
                        com.example.notivib.framework.utils.EngineState.setGloballyEnabled(context, true)
                        context.sendBroadcast(Intent(context, com.example.notivib.framework.receiver.ScheduleReceiver::class.java))
                    } else {
                        showSuspendEngineDialog = true
                    }
                }
            )
            
            var showForegroundNotification by remember { mutableStateOf(com.example.notivib.framework.utils.EngineState.isShowForegroundNotification(context)) }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.padding(20.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Persistent notification", fontFamily = Bricolage, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            "Keep NotiVib alive in the background.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    Switch(
                        checked = showForegroundNotification,
                        onCheckedChange = { on ->
                            val apply = {
                                showForegroundNotification = on
                                com.example.notivib.framework.utils.EngineState.setShowForegroundNotification(context, on)
                                context.sendBroadcast(Intent(context, com.example.notivib.framework.receiver.ScheduleReceiver::class.java))
                            }
                            if (on) explanation = Explanations.persistentNotification(apply) else apply()
                        },
                        colors = notiVibSwitchColors(isDark)
                    )
                }
            }

            var selectedTheme by remember { mutableStateOf(com.example.notivib.framework.utils.EngineState.getThemeMode(context)) }
            AppearanceCard(
                selectedTheme = selectedTheme,
                onSelectTheme = { mode ->
                    selectedTheme = mode
                    com.example.notivib.framework.utils.EngineState.setThemeMode(context, mode)
                }
            )

            var selectedLook by remember { mutableStateOf(com.example.notivib.framework.utils.EngineState.getAlarmLook(context)) }
            InterceptionLookCard(
                selectedLook = selectedLook,
                onSelectLook = { look ->
                    selectedLook = look
                    com.example.notivib.framework.utils.EngineState.setAlarmLook(context, look)
                }
            )

            if (!canDrawOverlays && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("Display over other apps required", fontFamily = Bricolage, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(4.dp))
                        Text("Required to display full screen interception alerts.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { explanation = Explanations.drawOverApps { 
                                try {
                                    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${context.packageName}"))
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Unable to open settings.", Toast.LENGTH_LONG).show()
                                }
                            } },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = primaryBtnTextColor),
                            shape = RoundedCornerShape(99.dp)
                        ) {
                            Text("Grant permission", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp)
                        }
                    }
                }
            }

            if (shouldShowFullScreenIntentCard(Build.VERSION.SDK_INT, canUseFullScreenIntent)) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("Full-screen alarms not allowed", fontFamily = Bricolage, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(4.dp))
                        Text("Without this, an alarm may appear only as a banner instead of taking over the screen.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { explanation = Explanations.fullScreenAlarms {
                                try {
                                    context.startActivity(
                                        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, android.net.Uri.parse("package:${context.packageName}"))
                                    )
                                } catch (e: Exception) {
                                    try {
                                        context.startActivity(BatteryOptimizationHelper.getAppInfoIntent(context))
                                    } catch (e2: Exception) {
                                        Toast.makeText(context, "Unable to open settings.", Toast.LENGTH_LONG).show()
                                    }
                                }
                            } },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = primaryBtnTextColor),
                            shape = RoundedCornerShape(99.dp)
                        ) {
                            Text("Allow full-screen alarms", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp)
                        }
                    }
                }
            }

            if (!isIgnoringBatteryOptimizations) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("Allow background usage required", fontFamily = Bricolage, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(4.dp))
                        Text("Prevents the OS from stopping the engine during deep sleep.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { explanation = Explanations.unrestrictedBattery { 
                                try {
                                    batteryLauncher.launch(BatteryOptimizationHelper.getIgnoreBatteryOptimizationIntent(context))
                                } catch (e: Exception) {}
                            } },
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = primaryBtnTextColor),
                            shape = RoundedCornerShape(99.dp)
                        ) {
                            Text("Allow usage", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, lineHeight = 17.sp)
                        }
                    }
                }
            }
            
            if (XiaomiDeviceHelper.isXiaomiDevice()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("Xiaomi / HyperOS setup required", fontFamily = Bricolage, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "HyperOS and MIUI disconnect notification listeners when apps are closed. Enable Autostart and background permissions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { explanation = Explanations.autostart { 
                                    try {
                                        context.startActivity(XiaomiDeviceHelper.getAutostartIntent(context))
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Open Settings > Apps > Autostart", Toast.LENGTH_LONG).show()
                                    }
                                } },
                                modifier = Modifier.weight(1f).height(44.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = primaryBtnTextColor),
                                shape = RoundedCornerShape(99.dp)
                            ) {
                                Text("Autostart", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, lineHeight = 17.sp)
                            }
                            Button(
                                onClick = { explanation = Explanations.popUpPermissions { 
                                    try {
                                        context.startActivity(XiaomiDeviceHelper.getMiuiPermissionsIntent(context))
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Open App Info > Permissions", Toast.LENGTH_LONG).show()
                                    }
                                } },
                                modifier = Modifier.weight(1f).height(44.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface),
                                shape = RoundedCornerShape(99.dp)
                            ) {
                                Text("Pop-up perms", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, lineHeight = 17.sp)
                            }
                        }
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("Backup & restore rules", fontFamily = Bricolage, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Save all rules to a file or restore them. Importing merges by matching id.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { exportRulesLauncher.launch("notivib_rules_backup.json") },
                            modifier = Modifier.weight(1f).height(44.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = primaryBtnTextColor),
                            shape = RoundedCornerShape(99.dp)
                        ) {
                            Text("Export rules", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, lineHeight = 17.sp)
                        }
                        Button(
                            onClick = { importRulesLauncher.launch(arrayOf("application/json")) },
                            modifier = Modifier.weight(1f).height(44.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface),
                            shape = RoundedCornerShape(99.dp)
                        ) {
                            Text("Import rules", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, lineHeight = 17.sp)
                        }
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("App storage & maintenance", fontFamily = Bricolage, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Clears app cache, diagnostic logs and notification history. Protected messages are kept.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            if (hasDataToClear) {
                                try {
                                    context.cacheDir?.deleteRecursively()
                                    context.codeCacheDir?.deleteRecursively()
                                } catch (e: Exception) {}
                                rulesViewModel.clearSystemLogs()
                                rulesViewModel.clearConnectionLogs()
                                rulesViewModel.clearInterceptLogs()
                                isStorageClearedManually = true
                                Toast.makeText(context, "App cache, logs & history cleared (protected messages kept)", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Storage and logs are already cleared", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (hasDataToClear) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (hasDataToClear) primaryBtnTextColor else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        shape = RoundedCornerShape(99.dp)
                    ) {
                        Text(
                            if (hasDataToClear) "Clear cache & all logs" else "Already cleared",
                            fontFamily = InstrumentSans,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun canUseFullScreenIntent(context: android.content.Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
    return context.getSystemService(android.app.NotificationManager::class.java).canUseFullScreenIntent()
}

@Composable
private fun ImportPreviewDialog(preview: ImportPreview, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Import Rules?", fontFamily = Bricolage, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    importSummary(preview.newCount, preview.replacedCount),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (preview.replacedCount > 0) {
                    Text(
                        "Replaced rules are overwritten by the file's version.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (preview.mutingRules.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                "Mutes notifications outside its schedule (silently dismissed):",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            mutingRuleLabels(preview.mutingRules).forEach {
                                Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                shape = RoundedCornerShape(20.dp)
            ) {
                Text("Import", fontFamily = Bricolage, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface),
                shape = RoundedCornerShape(20.dp)
            ) {
                Text("Cancel", fontFamily = Bricolage, fontWeight = FontWeight.Bold)
            }
        }
    )
}

private const val POWER_FADE_MILLIS = 600

@Composable
fun EngineStatusCard(isActive: Boolean, onToggle: (Boolean) -> Unit) {
    val isDark = LocalIsDarkTheme.current
    val containerColor by animateColorAsState(
        targetValue = when {
            isActive -> VibLime
            isDark -> MaterialTheme.colorScheme.surface
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = tween(POWER_FADE_MILLIS),
        label = "engineCard"
    )
    val titleColor by animateColorAsState(
        targetValue = if (isActive) LightText else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(POWER_FADE_MILLIS),
        label = "engineTitle"
    )
    val subtitleColor by animateColorAsState(
        targetValue = if (isActive) LightText.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(POWER_FADE_MILLIS),
        label = "engineSubtitle"
    )

    // Switching off, Vib slumps flat and settles back as they fall asleep.
    val slump = remember { Animatable(1f) }
    var wasActive by remember { mutableStateOf(isActive) }
    LaunchedEffect(isActive) {
        val switchedOff = wasActive && !isActive
        wasActive = isActive
        if (switchedOff) {
            slump.animateTo(0.55f, tween(260))
            slump.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow))
        } else {
            slump.snapTo(1f)
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Row(
            modifier = Modifier.padding(18.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Crossfade(
                    targetState = isActive,
                    animationSpec = tween(POWER_FADE_MILLIS),
                    modifier = Modifier.graphicsLayer {
                        scaleY = slump.value
                        scaleX = 2f - slump.value
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    },
                    label = "engineMascot"
                ) { awake ->
                    VibMascot(
                        mood = if (awake) VibMood.CALM else VibMood.SLEEP,
                        modifier = Modifier.size(56.dp),
                        idleTick = awake,
                        zzColor = titleColor
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (isActive) "Engine active" else "Engine suspended",
                        fontFamily = Bricolage,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        color = titleColor
                    )
                    Text(
                        if (isActive) "Intercepting notifications" else "All rules are paused",
                        style = MaterialTheme.typography.bodySmall,
                        color = subtitleColor
                    )
                }
            }
            Switch(
                checked = isActive,
                onCheckedChange = onToggle,
                colors = if (isActive) {
                    SwitchDefaults.colors(
                        checkedThumbColor = VibLime,
                        checkedTrackColor = VibInkDark,
                        checkedBorderColor = Color.Transparent,
                        uncheckedThumbColor = VibInkDark,
                        uncheckedTrackColor = VibInkDark.copy(alpha = 0.2f),
                        uncheckedBorderColor = Color.Transparent
                    )
                } else {
                    notiVibSwitchColors(isDark)
                }
            )
        }
    }
}

@Composable
private fun AppearanceCard(
    selectedTheme: String,
    onSelectTheme: (String) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val selectedTextColor = if (isDark) MaterialTheme.colorScheme.onPrimary else VibLime
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                "Appearance",
                fontFamily = Bricolage,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "Choose System, Light, or Dark theme.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    com.example.notivib.framework.utils.EngineState.THEME_SYSTEM to "System",
                    com.example.notivib.framework.utils.EngineState.THEME_LIGHT to "Light",
                    com.example.notivib.framework.utils.EngineState.THEME_DARK to "Dark"
                ).forEach { (mode, label) ->
                    val selected = selectedTheme == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .clickable { onSelectTheme(mode) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontFamily = InstrumentSans,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            color = if (selected) selectedTextColor else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InterceptionLookCard(
    selectedLook: String,
    onSelectLook: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                "Interception look",
                fontFamily = Bricolage,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "How the alarm screen looks when a rule fires.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LookOptionTile(
                    label = "Buddy",
                    selected = selectedLook != com.example.notivib.framework.utils.EngineState.LOOK_BIG_FACE,
                    onClick = { onSelectLook(com.example.notivib.framework.utils.EngineState.LOOK_BUDDY) },
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(VibDanger)
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "URGENT",
                            fontFamily = Bricolage,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                            color = Color.White
                        )
                        VibMascot(mood = VibMood.ALERT, modifier = Modifier.size(64.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = LightBackground
                        ) {
                            Column(modifier = Modifier.padding(6.dp)) {
                                Text(
                                    "Slack · Boss",
                                    fontFamily = InstrumentSans,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 8.sp,
                                    lineHeight = 11.sp,
                                    color = LightText
                                )
                                Text(
                                    "Need that Q4 deck before 3 PM.",
                                    fontFamily = InstrumentSans,
                                    fontSize = 7.5.sp,
                                    lineHeight = 10.sp,
                                    color = LightText.copy(alpha = 0.8f),
                                    maxLines = 2
                                )
                                Spacer(Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(20.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(VibInkDark),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Got it", fontSize = 8.5.sp, lineHeight = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                LookOptionTile(
                    label = "Big face",
                    selected = selectedLook == com.example.notivib.framework.utils.EngineState.LOOK_BIG_FACE,
                    onClick = { onSelectLook(com.example.notivib.framework.utils.EngineState.LOOK_BIG_FACE) },
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(VibDanger)
                            .padding(top = 6.dp, bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            BigFace(
                                mood = FaceMood.ALERT,
                                modifier = Modifier.size(104.dp)
                            )
                        }
                        Text(
                            "Boss · Need that\nQ4 deck by 3 PM.",
                            fontFamily = Bricolage,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 9.5.sp,
                            lineHeight = 11.5.sp,
                            color = VibInkDark,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                        )
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .fillMaxWidth()
                                .height(20.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(VibInkDark),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Got it", fontSize = 8.5.sp, lineHeight = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LookOptionTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val tileBg = when {
        selected && !isDark -> Color(0xFFECF99B)
        selected && isDark -> Color(0xFF151311)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val tileBorder = when {
        selected && isDark -> BorderStroke(1.5.dp, VibLime)
        selected && !isDark -> BorderStroke(2.dp, VibInkDark)
        else -> null
    }
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = tileBg,
        border = tileBorder
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            preview()
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (selected) "$label ✓" else label,
                fontFamily = InstrumentSans,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
        }
    }
}