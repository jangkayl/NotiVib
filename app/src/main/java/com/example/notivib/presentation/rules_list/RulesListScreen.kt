package com.example.notivib.presentation.rules_list

import android.Manifest

import android.content.ComponentName

import android.content.Context

import android.content.Intent

import android.content.pm.PackageManager

import android.os.Build

import android.provider.Settings

import android.service.notification.NotificationListenerService

import android.widget.Toast

import androidx.activity.compose.rememberLauncherForActivityResult

import androidx.activity.result.contract.ActivityResultContracts

import androidx.compose.animation.AnimatedVisibility


import androidx.compose.animation.core.*

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip

import androidx.compose.foundation.clickable

import androidx.compose.foundation.layout.*




import androidx.compose.foundation.BorderStroke

import androidx.compose.foundation.lazy.LazyColumn

import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState

import androidx.compose.foundation.shape.CircleShape

import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.material.icons.Icons

import androidx.compose.material.icons.outlined.*

import androidx.compose.material.icons.automirrored.outlined.*

import androidx.compose.material.icons.filled.*

import androidx.compose.material3.*






import androidx.compose.runtime.*

import androidx.compose.runtime.saveable.rememberSaveable

import androidx.compose.ui.Alignment

import androidx.compose.ui.Modifier

import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.rotate

import androidx.compose.ui.graphics.Color

import androidx.compose.ui.platform.LocalContext

import androidx.compose.ui.text.font.FontWeight


import androidx.compose.ui.unit.dp

import androidx.compose.ui.window.Dialog

import androidx.compose.ui.window.DialogProperties

import androidx.core.content.ContextCompat

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel

import androidx.lifecycle.Lifecycle

import androidx.lifecycle.LifecycleEventObserver

import androidx.lifecycle.compose.LocalLifecycleOwner

import com.example.notivib.domain.model.AlarmRule

import com.example.notivib.framework.service.InterceptorService

import com.example.notivib.framework.utils.BatteryOptimizationHelper

import com.example.notivib.presentation.components.NotiVibBottomBar
import com.example.notivib.presentation.components.VibConfirmDialog
import com.example.notivib.presentation.components.vib.VibMascot
import com.example.notivib.presentation.components.vib.VibMood
import com.example.notivib.presentation.navigation.Destination
import com.example.notivib.presentation.theme.Bricolage
import com.example.notivib.presentation.theme.InstrumentSans
import com.example.notivib.presentation.theme.LocalIsDarkTheme
import com.example.notivib.presentation.theme.VibDanger
import com.example.notivib.presentation.theme.VibInkDark
import com.example.notivib.presentation.theme.VibLime
import com.example.notivib.presentation.components.grayedOut
import com.example.notivib.presentation.components.rememberSweep
import com.example.notivib.presentation.components.sweepOut
import com.example.notivib.presentation.theme.notiVibSwitchColors
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers

import kotlinx.coroutines.withContext

fun checkNotificationAccess(context: Context): Boolean {

    return try {

        val componentName = ComponentName(context, InterceptorService::class.java)

        val enabledListeners = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")

        enabledListeners != null && enabledListeners.contains(componentName.flattenToString())

    } catch (e: Exception) {

        false

    }

}

fun formatTime(minutes: Int): String {

    return String.format("%02d:%02d", minutes / 60, minutes % 60)

}

data class AppInfo(val name: String, val packageName: String)

object AppListCache {

    var cachedApps: List<AppInfo>? = null

}

suspend fun getInstalledApps(context: Context): List<AppInfo> = withContext(Dispatchers.IO) {

    if (AppListCache.cachedApps != null) {

        return@withContext AppListCache.cachedApps!!

    }

    try {

        val pm = context.packageManager

        val intent = Intent(Intent.ACTION_MAIN, null).apply {

            addCategory(Intent.CATEGORY_LAUNCHER)

        }

        val resolveInfoList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {

            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))

        } else {

            @Suppress("DEPRECATION")

            pm.queryIntentActivities(intent, 0)

        }

        val apps = resolveInfoList.mapNotNull { resolveInfo ->

            val appName = resolveInfo.loadLabel(pm).toString()

            val packageName = resolveInfo.activityInfo.packageName

            if (!appName.startsWith("com.") && !appName.startsWith("android.") && !appName.startsWith("org.")) {

                AppInfo(appName, packageName)

            } else null

        }.distinctBy { it.packageName }.sortedBy { it.name.lowercase() }

        AppListCache.cachedApps = apps

        apps

    } catch (e: Exception) {

        emptyList()

    }

}

@OptIn(ExperimentalMaterial3Api::class)

@Composable

fun RulesListScreen(
    viewModel: RulesListViewModel = hiltViewModel(),
    onNavigateToLogs: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToEditRule: (AlarmRule?, Boolean) -> Unit = { _, _ -> },
    onNavigateToProtectedNotices: () -> Unit = {},
    currentDestination: Destination = Destination.RulesList,
    onSelectDestination: (Destination) -> Unit = {}
) {
    val rules by viewModel.rules.collectAsState()
    val logs by viewModel.logs.collectAsState()
    val systemLogs by viewModel.systemLogs.collectAsState()
    val connectionLogs by viewModel.connectionLogs.collectAsState()
    val protectedNotices by viewModel.protectedNotices.collectAsState()
    val listenerConnected by InterceptorService.connectionState.collectAsState()
    var selectedTabIndex by rememberSaveable { mutableStateOf(0) }
    val activeRules = rules.filter { it.isActive }
    val inactiveRules = rules.filter { !it.isActive }
    val currentRulesList = if (selectedTabIndex == 0) activeRules else inactiveRules

    var showSystemLogsDialog by remember { mutableStateOf(false) }

    var showStatusCards by remember { mutableStateOf(false) }

    val context = LocalContext.current

    var hasNotificationAccess by remember { mutableStateOf(checkNotificationAccess(context)) }

    var isServiceEnabled by remember {

        mutableStateOf(com.example.notivib.framework.utils.EngineState.isGloballyEnabled(context))

    }

    var isIgnoringBatteryOptimizations by remember { mutableStateOf(BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {

        val observer = LifecycleEventObserver { _, event ->

            if (event == Lifecycle.Event.ON_RESUME) {

                hasNotificationAccess = checkNotificationAccess(context)

                isIgnoringBatteryOptimizations = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)

                isServiceEnabled = com.example.notivib.framework.utils.EngineState.isGloballyEnabled(context)

                if (hasNotificationAccess && isServiceEnabled && !InterceptorService.isConnected) {

                    try {

                        val componentName = ComponentName(context, InterceptorService::class.java)

                        NotificationListenerService.requestRebind(componentName)

                    } catch (e: Exception) {}

                }

            }

        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }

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

    var showFabMenu by remember { mutableStateOf(false) }
    val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { 
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val isEngineActive = hasNotificationAccess && isServiceEnabled && listenerConnected
                        VibMascot(
                            mood = if (isEngineActive) VibMood.CALM else VibMood.SLEEP,
                            modifier = Modifier.size(34.dp),
                            zzColor = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("NotiVib", fontFamily = Bricolage, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                ),
                actions = {
                    val isDark = LocalIsDarkTheme.current
                    if (protectedNotices.isNotEmpty()) {
                        Surface(
                            onClick = onNavigateToProtectedNotices,
                            shape = RoundedCornerShape(99.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                val badgeFg = if (isDark) MaterialTheme.colorScheme.onPrimary else VibLime
                                Icon(
                                    Icons.Outlined.Shield,
                                    contentDescription = "Protected Messages",
                                    tint = badgeFg,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = badgeLabel(protectedNotices.size),
                                    fontFamily = InstrumentSans,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    lineHeight = 16.sp,
                                    color = badgeFg
                                )
                            }
                        }
                    } else {
                        IconButton(onClick = onNavigateToProtectedNotices) {
                            Icon(Icons.Outlined.Shield, contentDescription = "Protected Messages", tint = MaterialTheme.colorScheme.onBackground)
                        }
                    }
                    IconButton(onClick = { showSystemLogsDialog = true }) {
                        Icon(com.example.notivib.presentation.theme.icons.pulse_line, contentDescription = "Engine Diagnostics", tint = MaterialTheme.colorScheme.onBackground)
                    }
                }
            )
        },
        bottomBar = {
            NotiVibBottomBar(
                currentDestination = currentDestination,
                onSelectDestination = {
                    showFabMenu = false
                    onSelectDestination(it)
                },
                onAddClick = { showFabMenu = !showFabMenu },
                isAddMenuExpanded = showFabMenu
            )
        }
    ) { padding ->

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .background(MaterialTheme.colorScheme.background)
        ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            val isDark = LocalIsDarkTheme.current

            // Custom Segmented Control matching Figma
            val selectedTabTextColor = if (isDark) MaterialTheme.colorScheme.onPrimary else VibLime
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(99.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(
                            color = if (selectedTabIndex == 0) MaterialTheme.colorScheme.primary else Color.Transparent
                        )
                        .clickable { selectedTabIndex = 0 },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Active (${activeRules.size})",
                        fontFamily = InstrumentSans,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = if (selectedTabIndex == 0) selectedTabTextColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(
                            color = if (selectedTabIndex == 1) MaterialTheme.colorScheme.primary else Color.Transparent
                        )
                        .clickable { selectedTabIndex = 1 },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Inactive (${inactiveRules.size})",
                        fontFamily = InstrumentSans,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = if (selectedTabIndex == 1) selectedTabTextColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (currentRulesList.isEmpty()) {
                val isEngineActive = hasNotificationAccess && isServiceEnabled && listenerConnected
                Box(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        VibMascot(
                            mood = if (isEngineActive) VibMood.CALM else VibMood.SLEEP,
                            modifier = Modifier.size(180.dp),
                            zzColor = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "No interception rules",
                            fontFamily = Bricolage,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Add a rule and Vib will watch your notifications for the words that matter.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            } else {

                LazyColumn(

                    modifier = Modifier.fillMaxSize(),

                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = padding.calculateBottomPadding() + 16.dp),

                    verticalArrangement = Arrangement.spacedBy(12.dp)

                ) {

                    items(currentRulesList, key = { it.id }) { rule ->

                    AnimatedVisibility(visible = true) {

                        RuleCard(

                            rule = rule, 

                            modifier = Modifier.grayedOut(!isServiceEnabled),

                            onDelete = { viewModel.deleteRule(it.id) },

                            onEdit = { 
                                onNavigateToEditRule(it, false)
                            },

                            onToggleActive = { isActive -> 

                                viewModel.toggleRuleActive(rule, isActive)

                                if (!isActive) {

                                    android.widget.Toast.makeText(context, "Rule moved to Inactive", android.widget.Toast.LENGTH_SHORT).show()

                                }

                            }

                        )

                    }

                }

            }

        }

        }

        androidx.activity.compose.BackHandler(enabled = showFabMenu) { showFabMenu = false }
        if (showFabMenu) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .clickable(interactionSource = null, indication = null) { showFabMenu = false }
            )
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = showFabMenu,
            enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically(initialOffsetY = { 50 }),
            exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.slideOutVertically(targetOffsetY = { 50 }),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = padding.calculateBottomPadding() + 8.dp)
        ) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExtendedFloatingActionButton(
                    onClick = {
                        showFabMenu = false
                        onNavigateToEditRule(null, true)
                    },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(26.dp),
                    icon = { Icon(Icons.Outlined.Edit, contentDescription = "Manual") },
                    text = { Text("Create manually", fontWeight = FontWeight.Bold) }
                )
                ExtendedFloatingActionButton(
                    onClick = {
                        showFabMenu = false
                        val clipboardText = clipboardManager.getText()?.text
                        if (!clipboardText.isNullOrBlank()) {
                            com.example.notivib.domain.model.parsePastedRule(clipboardText).fold(
                                onSuccess = { onNavigateToEditRule(it, true) },
                                onFailure = {
                                    android.widget.Toast.makeText(context, "Can't paste rule: ${it.message ?: "invalid rule JSON"}", android.widget.Toast.LENGTH_LONG).show()
                                }
                            )
                        } else {
                            android.widget.Toast.makeText(context, "Clipboard is empty", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(26.dp),
                    icon = { Icon(Icons.Outlined.ContentPaste, contentDescription = "Paste") },
                    text = { Text("Paste copied rule", fontWeight = FontWeight.Bold) }
                )
            }
        }
        }

        // Held outside the dialog so closing it mid-sweep still clears.
        val diagnosticsSweep = rememberSweep {
            viewModel.clearSystemLogs()
            viewModel.clearConnectionLogs()
        }

        if (showSystemLogsDialog) {
            val isDark = LocalIsDarkTheme.current
            Dialog(onDismissRequest = { showSystemLogsDialog = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(20.dp).heightIn(max = 600.dp),
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    Column(modifier = Modifier.padding(22.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Engine diagnostics", color = MaterialTheme.colorScheme.onSurface, fontFamily = Bricolage, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                            IconButton(onClick = diagnosticsSweep::start, enabled = !diagnosticsSweep.isSweeping) {
                                Icon(com.example.notivib.presentation.theme.icons.mop, contentDescription = "Clear All", tint = VibDanger)
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        // Merge both buffers for display (they stay separate underneath so connection
                        // churn never evicts real errors). isConnection=true tags the lime rows;
                        // "[Engine Error]" tags the red interruption rows; everything else is neutral.
                        var diagLogsShown by remember { mutableStateOf(12) }
                        val mergedLogs = remember(systemLogs, connectionLogs) {
                            (systemLogs.map { it to false } + connectionLogs.map { it to true })
                                .sortedByDescending { it.first }
                        }

                        if (mergedLogs.isEmpty()) {
                            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    VibMascot(mood = VibMood.HAPPY, modifier = Modifier.size(110.dp), idleBreath = true)
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        "All systems nominal.",
                                        fontFamily = InstrumentSans,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            val visibleLogs = mergedLogs.take(diagLogsShown)
                            val diagListState = rememberLazyListState()
                            LazyColumn(
                                state = diagListState,
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(visibleLogs, key = { index, _ -> index }, contentType = { _, _ -> "log" }) { index, (log, isConnection) ->
                                    val isError = !isConnection && log.contains("[Engine Error]")
                                    val isPositive = isConnection || log.contains("restarted") || log.contains("restored")
                                    val rowBg = when {
                                        isPositive -> VibLime
                                        isError -> VibDanger.copy(alpha = 0.20f)
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    }
                                    val rowTextColor = if (isPositive) VibInkDark else MaterialTheme.colorScheme.onSurface
                                    val rowIconTint = if (isPositive) VibInkDark.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .sweepOut(diagnosticsSweep, index - diagListState.firstVisibleItemIndex)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(rowBg)
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            log,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (isPositive) FontWeight.SemiBold else FontWeight.Medium,
                                            color = rowTextColor,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { if (isConnection) viewModel.deleteConnectionLog(log) else viewModel.deleteSystemLog(log) },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(Icons.Outlined.Close, contentDescription = "Clear", tint = rowIconTint, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }

                                if (diagLogsShown < mergedLogs.size) {
                                    item(key = "load_more") {
                                        Box(modifier = Modifier.fillMaxWidth().padding(top = 4.dp).sweepOut(diagnosticsSweep, visibleLogs.size), contentAlignment = Alignment.Center) {
                                            TextButton(onClick = { diagLogsShown += 12 }) {
                                                Text(
                                                    "Load more",
                                                    color = if (isDark) VibLime else MaterialTheme.colorScheme.onSurface,
                                                    fontFamily = InstrumentSans,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(18.dp))

                        Button(
                            onClick = {
                                if (com.example.notivib.framework.utils.EngineState.isShowForegroundNotification(context)) {
                                    // Foreground notification is enabled: let the service redraw the
                                    // healthy banner in addition to restarting the engine.
                                    val restartIntent = Intent(context, com.example.notivib.framework.service.EngineForegroundService::class.java).apply {
                                        action = com.example.notivib.framework.service.EngineForegroundService.ACTION_RESTART
                                    }
                                    context.startForegroundService(restartIntent)
                                } else {
                                    // User disabled the persistent notification: restart directly without
                                    // forcing a foreground-service banner they opted out of.
                                    com.example.notivib.framework.utils.EngineRestarter.restart(context)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(99.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = VibLime, contentColor = VibInkDark)
                        ) {
                            Text("Restart engine", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }

                        Spacer(Modifier.height(10.dp))

                        Button(
                            onClick = { showSystemLogsDialog = false },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(99.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Text("Dismiss", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                }
            }
        }

    }

}

@Composable

fun EngineStatusCard(isActive: Boolean, onToggle: (Boolean) -> Unit) {

    Card(

        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),

        shape = RoundedCornerShape(24.dp),

        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),

        border = BorderStroke(1.dp, if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.3f) else MaterialTheme.colorScheme.error.copy(alpha = 0.3f))

    ) {

        Row(

            modifier = Modifier.padding(24.dp).fillMaxWidth(),

            verticalAlignment = Alignment.CenterVertically,

            horizontalArrangement = Arrangement.SpaceBetween

        ) {

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {

                VibMascot(
                    mood = if (isActive) VibMood.CALM else VibMood.SLEEP,
                    modifier = Modifier.size(28.dp)
                )

                Spacer(Modifier.width(16.dp))

                Column {

                    Text(

                        if (isActive) "Engine Active" else "Engine Suspended",

                        fontWeight = FontWeight.Bold,

                        style = MaterialTheme.typography.titleMedium,

                        color = MaterialTheme.colorScheme.onSurface

                    )

                    Text(

                        if (isActive) "Intercepting notifications" else "All rules are paused",

                        style = MaterialTheme.typography.bodySmall,

                        color = MaterialTheme.colorScheme.onSurfaceVariant

                    )

                }

            }

            Switch(

                checked = isActive,

                onCheckedChange = onToggle,

                colors = SwitchDefaults.colors(

                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,

                    checkedTrackColor = MaterialTheme.colorScheme.primary

                ),

                modifier = Modifier.scale(0.8f)

            )

        }

    }

}

@Composable
fun RuleCard(rule: AlarmRule, onDelete: (AlarmRule) -> Unit, onEdit: (AlarmRule) -> Unit, onToggleActive: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    val cardBg = MaterialTheme.colorScheme.surface
    val textColor = MaterialTheme.colorScheme.onSurface
    val subTextColor = MaterialTheme.colorScheme.onSurfaceVariant

    if (showDeleteConfirmDialog) {
        VibConfirmDialog(
            title = "Delete rule?",
            body = "Are you sure you want to delete this rule? This action cannot be undone.",
            primaryLabel = "Delete",
            onPrimaryClick = {
                showDeleteConfirmDialog = false
                onDelete(rule)
            },
            secondaryLabel = "Cancel",
            onSecondaryClick = { showDeleteConfirmDialog = false },
            onDismissRequest = { showDeleteConfirmDialog = false },
            primaryIsDestructive = true
        )
    }

    var friendlyAppName by remember(rule.targetPackage) { mutableStateOf(if (rule.targetPackage == "ANY") "All Applications" else rule.targetPackage) }

    LaunchedEffect(rule.targetPackage) {
        if (rule.targetPackage != "ANY") {
            try {
                val pm = context.packageManager
                val appInfo = pm.getApplicationInfo(rule.targetPackage, 0)
                friendlyAppName = pm.getApplicationLabel(appInfo).toString()
            } catch (e: Exception) {}
        }
    }

    val displayTitle = if (rule.ruleName.isNotBlank()) rule.ruleName else friendlyAppName

    val isDark = LocalIsDarkTheme.current
    Card(
        onClick = { onEdit(rule) },
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    if (rule.targetPackage == "ANY") {
                        Box(
                            modifier = Modifier.size(44.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Apps, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
                        }
                    } else {
                        AppIconImage(packageName = rule.targetPackage, modifier = Modifier.size(44.dp))
                    }

                    Spacer(Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayTitle,
                            fontFamily = Bricolage,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            color = textColor,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (rule.targetPackage == "ANY") "all.apps" else rule.targetPackage,
                            style = MaterialTheme.typography.labelSmall,
                            color = subTextColor,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }

                if (rule.protectNotification) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = "Protected",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) MaterialTheme.colorScheme.onPrimary else VibLime
                        )
                    }
                }

                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "Menu", tint = textColor)
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                    ) {
                        DropdownMenuItem(
                            text = { Text("Edit Rule", color = MaterialTheme.colorScheme.onSurface) },
                            onClick = {
                                showMenu = false
                                onEdit(rule)
                            },
                            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) }
                        )
                        DropdownMenuItem(
                            text = { Text("Copy Rule", color = MaterialTheme.colorScheme.onSurface) },
                            onClick = {
                                showMenu = false
                                val json = com.example.notivib.domain.model.RuleSerialization.serializeRule(rule)
                                clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(json.toString(4)))
                                android.widget.Toast.makeText(context, "Rule copied to clipboard", android.widget.Toast.LENGTH_SHORT).show()
                            },
                            leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete Rule", color = VibDanger) },
                            onClick = {
                                showMenu = false
                                showDeleteConfirmDialog = true
                            },
                            leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = VibDanger) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            val keywordsList = com.example.notivib.domain.model.parseKeywords(rule.keyword)
            if (keywordsList.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    Text(
                        text = "Any keyword",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                val displayLimit = 3
                val visibleKeywords = keywordsList.take(displayLimit)
                val overflowCount = keywordsList.size - visibleKeywords.size

                com.example.notivib.presentation.components.SimpleFlowRow(
                    horizontalSpacing = 6.dp,
                    verticalSpacing = 6.dp
                ) {
                    visibleKeywords.forEach { kw ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ) {
                            Text(
                                text = kw,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (overflowCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ) {
                            Text(
                                text = "+$overflowCount more",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatActiveDays(rule.activeDays),
                    style = MaterialTheme.typography.bodyMedium,
                    color = subTextColor,
                    fontWeight = FontWeight.Medium
                )

                Switch(
                    checked = rule.isActive,
                    onCheckedChange = onToggleActive,
                    colors = notiVibSwitchColors(isDark)
                )
            }
        }
    }
}


