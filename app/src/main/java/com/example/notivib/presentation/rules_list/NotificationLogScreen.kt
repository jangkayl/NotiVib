package com.example.notivib.presentation.rules_list

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.scale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.example.notivib.domain.repository.NotificationLog
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import com.example.notivib.presentation.components.NotiVibBottomBar
import com.example.notivib.presentation.components.rememberSweep
import com.example.notivib.presentation.components.sweepOut
import com.example.notivib.presentation.components.vib.VibMascot
import com.example.notivib.presentation.components.vib.VibMood
import com.example.notivib.presentation.navigation.Destination
import com.example.notivib.presentation.theme.Bricolage
import com.example.notivib.presentation.theme.InstrumentSans
import com.example.notivib.presentation.theme.LocalIsDarkTheme
import com.example.notivib.presentation.theme.VibInkDark
import com.example.notivib.presentation.theme.VibLime
import com.example.notivib.presentation.theme.notiVibSwitchColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationLogScreen(
    viewModel: RulesListViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {},
    currentDestination: Destination = Destination.Logs,
    onSelectDestination: (Destination) -> Unit = {},
    onAddRuleClick: () -> Unit = {}
) {
    val logs by viewModel.logs.collectAsState()
    var showTrackedAppsDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var trackedApps by remember { mutableStateOf(com.example.notivib.framework.utils.EngineState.getTrackedApps(context)) }
    var searchLogQuery by remember { mutableStateOf("") }
    var displayedLogsCount by remember { mutableStateOf(20) }
    
    val sweep = rememberSweep(viewModel::clearInterceptLogs)
    val logListState = rememberLazyListState()

    LaunchedEffect(searchLogQuery) {
        displayedLogsCount = 20
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
                    .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onNavigateBack) {
                    Icon(com.example.notivib.presentation.theme.icons.arrow_back_ios_new, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
                }
                Text(
                    "History",
                    fontFamily = Bricolage,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 24.sp,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { showTrackedAppsDialog = true }) {
                    Icon(com.example.notivib.presentation.theme.icons.list_alt_add, contentDescription = "Tracked Apps", tint = MaterialTheme.colorScheme.onBackground)
                }
                if (logs.isNotEmpty()) {
                    IconButton(onClick = sweep::start, enabled = !sweep.isSweeping) {
                        Icon(com.example.notivib.presentation.theme.icons.mop, contentDescription = "Clear All", tint = MaterialTheme.colorScheme.onBackground)
                    }
                }
            }
        },
        bottomBar = {
            NotiVibBottomBar(
                currentDestination = currentDestination,
                onSelectDestination = onSelectDestination,
                onAddClick = onAddRuleClick
            )
        }
    ) { padding ->
        val filteredLogs = remember(logs, searchLogQuery) {
            if (searchLogQuery.isBlank()) logs
            else logs.filter { 
                it.title.contains(searchLogQuery, true) || 
                it.text.contains(searchLogQuery, true) || 
                it.appName.contains(searchLogQuery, true) ||
                it.packageName.contains(searchLogQuery, true)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .background(MaterialTheme.colorScheme.background)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .height(44.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchLogQuery.isEmpty()) {
                        Text(
                            text = "Search notifications...",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    BasicTextField(
                        value = searchLogQuery,
                        onValueChange = { searchLogQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (filteredLogs.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        VibMascot(mood = VibMood.CALM, modifier = Modifier.size(160.dp))
                        Spacer(Modifier.height(16.dp))
                        Text("No notifications recorded yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
                    }
                }
            } else {
                LazyColumn(
                    state = logListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = padding.calculateBottomPadding() + 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val visibleLogs = filteredLogs.take(displayedLogsCount)
                    itemsIndexed(visibleLogs, key = { index, log -> "${log.date}_${log.time}_${log.packageName}_${log.title}_$index" }) { index, log ->
                        Box(Modifier.sweepOut(sweep, index - logListState.firstVisibleItemIndex)) {
                            LogItemCard(log = log, onDelete = { viewModel.deleteInterceptLog(log) })
                        }
                    }
                    
                    if (displayedLogsCount < filteredLogs.size) {
                        item {
                            Button(
                                onClick = { displayedLogsCount += 20 },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                                    .height(50.dp)
                                    .sweepOut(sweep, visibleLogs.size),
                                colors = ButtonDefaults.buttonColors(containerColor = VibLime, contentColor = VibInkDark),
                                shape = RoundedCornerShape(99.dp)
                            ) {
                                Text("Load more", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                        }
                    }
                }
            }
        }
    }



    if (showTrackedAppsDialog) {
        TrackedAppsDialog(
            initialTrackedApps = trackedApps,
            onDismiss = { showTrackedAppsDialog = false },
            onSave = { selectedApps ->
                trackedApps = selectedApps
                com.example.notivib.framework.utils.EngineState.setTrackedApps(context, selectedApps)
                showTrackedAppsDialog = false
            }
        )
    }
}

@Composable
fun TrackedAppsDialog(
    initialTrackedApps: Set<String>,
    onDismiss: () -> Unit,
    onSave: (Set<String>) -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    var installedApps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    var selectedApps by remember { mutableStateOf(initialTrackedApps) }
    var searchQuery by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        installedApps = getInstalledApps(context)
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.8f)
                .padding(horizontal = 20.dp, vertical = 24.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp
        ) {
            Column(modifier = Modifier.padding(22.dp).fillMaxSize()) {
                Text(
                    text = "Tracked apps",
                    fontFamily = Bricolage,
                    fontSize = 22.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Select apps to record in your history.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search apps",
                                fontSize = 14.sp,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontSize = 14.sp,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                val filteredApps = remember(installedApps, searchQuery) {
                    installedApps.filter { it.name.contains(searchQuery, ignoreCase = true) }
                        .sortedWith(
                            compareByDescending<AppInfo> { initialTrackedApps.contains(it.packageName) }
                                .thenBy { it.name.lowercase() }
                        )
                }
                val isAllSelected = selectedApps.contains("ALL_APPS")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selectedApps = if (isAllSelected) selectedApps - "ALL_APPS" else selectedApps + "ALL_APPS"
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Track all applications",
                        fontFamily = InstrumentSans,
                        fontSize = 15.sp,
                        lineHeight = 19.sp,
                        modifier = Modifier.weight(1f),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Switch(
                        checked = isAllSelected,
                        onCheckedChange = { selectedApps = if (it) selectedApps + "ALL_APPS" else selectedApps - "ALL_APPS" },
                        colors = notiVibSwitchColors(isDark)
                    )
                }
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                Spacer(Modifier.height(6.dp))
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(filteredApps, key = { it.packageName }) { app ->
                        val isSelected = selectedApps.contains(app.packageName)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedApps = if (isSelected) {
                                        selectedApps - app.packageName
                                    } else {
                                        selectedApps + app.packageName
                                    }
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIconImage(packageName = app.packageName, modifier = Modifier.size(32.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = app.name,
                                fontFamily = InstrumentSans,
                                fontSize = 15.sp,
                                lineHeight = 19.sp,
                                modifier = Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                            if (isSelected) {
                                Icon(
                                    Icons.Outlined.Check,
                                    contentDescription = "Selected",
                                    tint = if (isDark) VibLime else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(99.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                    ) {
                        Text("Cancel", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp)
                    }
                    Button(
                        onClick = { onSave(selectedApps) },
                        shape = RoundedCornerShape(99.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = if (isDark) MaterialTheme.colorScheme.onPrimary else VibLime
                        ),
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp)
                    ) {
                        Text("Save", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun LogItemCard(log: NotificationLog, onDelete: () -> Unit) {
    val isDark = LocalIsDarkTheme.current
    val isTriggered = log.matchedRule != null
    var showActions by remember { mutableStateOf(false) }
    val cardBg = when {
        isTriggered && !isDark -> Color(0xFFECF99B)
        else -> MaterialTheme.colorScheme.surface
    }
    val cardBorder = if (isTriggered && isDark) androidx.compose.foundation.BorderStroke(1.5.dp, VibLime) else null
    val chipBg = if (isDark) VibLime else VibInkDark
    val chipFg = if (isDark) VibInkDark else VibLime

    Card(
        modifier = Modifier.fillMaxWidth().clickable { showActions = !showActions },
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = cardBorder,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp).animateContentSize()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    AppIconImage(packageName = log.packageName, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(log.appName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                }
                Text(log.time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
            Text(log.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(log.text, style = MaterialTheme.typography.bodyMedium, color = if (isTriggered && !isDark) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            Text("Package: ${log.packageName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f))
            if (isTriggered) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = chipBg
                ) {
                    Text(
                        text = "Triggered by: ${log.matchedRule}",
                        color = chipFg,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
            if (showActions) {
                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDelete, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Delete Log", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private object AppIconCache {
    private val cache = android.util.LruCache<String, androidx.compose.ui.graphics.ImageBitmap>(100)

    fun get(packageName: String): androidx.compose.ui.graphics.ImageBitmap? = cache.get(packageName)
    fun put(packageName: String, bitmap: androidx.compose.ui.graphics.ImageBitmap) = cache.put(packageName, bitmap)
}

@Composable
fun AppIconImage(packageName: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var bitmap by remember(packageName) { mutableStateOf(AppIconCache.get(packageName)) }
    
    LaunchedEffect(packageName) {
        if (bitmap == null && packageName.isNotEmpty()) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    val d = context.packageManager.getApplicationIcon(packageName)
                    val width = if (d.intrinsicWidth > 0) d.intrinsicWidth else 100
                    val height = if (d.intrinsicHeight > 0) d.intrinsicHeight else 100
                    val b = d.toBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
                    val imgBitmap = b.asImageBitmap()
                    AppIconCache.put(packageName, imgBitmap)
                    bitmap = imgBitmap
                } catch (e: Exception) {}
            }
        }
    }
    
    if (bitmap != null) {
        androidx.compose.foundation.Image(
            bitmap = bitmap!!,
            contentDescription = null,
            modifier = modifier
        )
    } else {
        androidx.compose.foundation.layout.Box(modifier = modifier)
    }
}

@Preview
@Composable
fun LogItemCardPreview() {
    MaterialTheme {
        LogItemCard(
            log = NotificationLog(
                date = "2026-07-11",
                time = "10:30:15",
                appName = "WhatsApp",
                packageName = "com.whatsapp",
                title = "Emergency Meeting",
                text = "We need to talk right now.",
                matchedRule = "Emergency"
            ),
            onDelete = {}
        )
    }
}