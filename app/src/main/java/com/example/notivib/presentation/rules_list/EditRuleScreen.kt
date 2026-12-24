package com.example.notivib.presentation.rules_list

import com.example.notivib.presentation.components.Explanations
import com.example.notivib.presentation.components.Explanation
import com.example.notivib.presentation.components.ExplainFirstDialog
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.notivib.domain.model.AlarmRule
import com.example.notivib.presentation.components.VibConfirmDialog
import com.example.notivib.presentation.theme.Bricolage
import com.example.notivib.presentation.theme.InstrumentSans
import com.example.notivib.presentation.theme.LocalIsDarkTheme
import com.example.notivib.presentation.theme.VibDanger
import com.example.notivib.presentation.theme.VibInkDark
import com.example.notivib.presentation.theme.VibLime
import com.example.notivib.presentation.theme.notiVibSwitchColors

private val chipListSaver = listSaver<SnapshotStateList<String>, String>(
    save = { it.toList() },
    restore = { it.toMutableStateList() }
)

private val daysSaver = Saver<Set<Int>, List<Int>>(save = { it.sorted() }, restore = { it.toSet() })

private val windowsSaver = Saver<Map<Int, com.example.notivib.domain.model.TimeWindow>, List<Int>>(
    save = { encodeWindows(it) },
    restore = { decodeWindows(it) }
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditRuleScreen(
    rule: AlarmRule?,
    isNew: Boolean = rule == null,
    leaveRequest: Int = 0,
    onLeaveCancelled: () -> Unit = {},
    onNavigateBack: () -> Unit,
    viewModel: RulesListViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isPasted = isNew && rule != null
    var ruleName by rememberSaveable { mutableStateOf(rule?.ruleName ?: "") }
    val keywordChips = rememberSaveable(saver = chipListSaver) {
        mutableStateListOf<String>().apply {
            addAll(com.example.notivib.domain.model.parseKeywords(rule?.keyword ?: ""))
        }
    }
    var interceptAll by rememberSaveable { mutableStateOf(rule == null || rule.keyword.isBlank()) }
    var targetPackage by rememberSaveable { mutableStateOf(rule?.targetPackage ?: "ANY") }
    var activeDays by rememberSaveable(stateSaver = daysSaver) { mutableStateOf(rule?.activeDays ?: setOf(1, 2, 3, 4, 5, 6, 7)) }

    var vibrationOnly by rememberSaveable { mutableStateOf(rule?.vibrationOnly ?: false) }
    var muteOutsideSchedule by rememberSaveable { mutableStateOf(rule?.muteOutsideSchedule ?: false) }
    var remindSchedule by rememberSaveable { mutableStateOf(rule?.remindSchedule ?: false) }
    var ringAlarm by rememberSaveable { mutableStateOf(rule?.ringAlarm ?: true) }
    var protectNotification by rememberSaveable { mutableStateOf(rule?.protectNotification ?: false) }
    var matchWholeWord by rememberSaveable { mutableStateOf(rule?.matchWholeWord ?: false) }
    var autoStop by rememberSaveable { mutableStateOf(rule?.autoStop ?: false) }
    val ignoredKeywordChips = rememberSaveable(saver = chipListSaver) {
        mutableStateListOf<String>().apply {
            val triggerParsed = com.example.notivib.domain.model.parseKeywords(rule?.keyword ?: "").map { it.lowercase() }
            val ignoredParsed = com.example.notivib.domain.model.parseKeywords(rule?.ignoredKeywords ?: "")
                .filter { !triggerParsed.contains(it.lowercase()) }
            addAll(ignoredParsed)
        }
    }

    var triggerInputText by rememberSaveable { mutableStateOf("") }
    var ignoredInputText by rememberSaveable { mutableStateOf("") }

    var hasCustomTimeWindows by rememberSaveable { mutableStateOf(rule?.hasCustomTimeWindows ?: false) }
    var customTimeWindows by rememberSaveable(stateSaver = windowsSaver) {
        mutableStateOf(rule?.customTimeWindows ?: emptyMap<Int, com.example.notivib.domain.model.TimeWindow>())
    }
    var startTimeMinute by rememberSaveable { mutableStateOf(rule?.startTimeMinute ?: 0) }
    var endTimeMinute by rememberSaveable { mutableStateOf(rule?.endTimeMinute ?: 1439) }

    val outsideScheduleMinutes = remember(activeDays, hasCustomTimeWindows, startTimeMinute, endTimeMinute, customTimeWindows) {
        calculateOutsideScheduleMinutes(activeDays, hasCustomTimeWindows, startTimeMinute, endTimeMinute, customTimeWindows)
    }
    val hasOutsideSchedule = outsideScheduleMinutes >= 30

    LaunchedEffect(hasOutsideSchedule, targetPackage) {
        if (!hasOutsideSchedule || targetPackage == "ANY") {
            muteOutsideSchedule = false
        }
    }

    var appName by rememberSaveable { 
        mutableStateOf(
            if (rule == null || rule.targetPackage == "ANY") "Any App"
            else {
                try {
                    val appInfo = context.packageManager.getApplicationInfo(rule.targetPackage, 0)
                    context.packageManager.getApplicationLabel(appInfo).toString()
                } catch (e: Exception) {
                    rule.targetPackage
                }
            }
        )
    }

    var expanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var installedApps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }

    LaunchedEffect(Unit) {
        installedApps = getInstalledApps(context)
    }

    // Colors matching the design
    val isDark = LocalIsDarkTheme.current
    val darkSurface = MaterialTheme.colorScheme.surfaceVariant
    val accentColor = VibLime
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant
    val switchColors = notiVibSwitchColors(isDark)

    val initialKeywordParsed = remember(rule) { com.example.notivib.domain.model.parseKeywords(rule?.keyword ?: "") }
    val initialIgnoredParsed = remember(rule) { com.example.notivib.domain.model.parseKeywords(rule?.ignoredKeywords ?: "") }
    val currentKeywordString = com.example.notivib.domain.model.joinKeywords(keywordChips)
    val currentIgnoredString = com.example.notivib.domain.model.joinKeywords(ignoredKeywordChips)
    val effectiveKeywordChips: List<String> = if (interceptAll) emptyList() else keywordChips
    val effectiveIgnoredKeywordChips: List<String> = ignoredKeywordChips
    val initialInterceptAll = rule == null || rule.keyword.isBlank()

    val hasUnsavedChanges = remember(
        ruleName, currentKeywordString, targetPackage, activeDays, vibrationOnly, muteOutsideSchedule,
        remindSchedule, ringAlarm, protectNotification, matchWholeWord, hasCustomTimeWindows, customTimeWindows, startTimeMinute, endTimeMinute, currentIgnoredString,
        triggerInputText, ignoredInputText, interceptAll, autoStop
    ) {
        isPasted ||
        (!interceptAll && triggerInputText.trim().isNotEmpty()) ||
        ignoredInputText.trim().isNotEmpty() ||
        ruleName != (rule?.ruleName ?: "") ||
        interceptAll != initialInterceptAll ||
        (!interceptAll && keywordChips.toList() != initialKeywordParsed) ||
        targetPackage != (rule?.targetPackage ?: "ANY") ||
        activeDays != (rule?.activeDays ?: setOf(1, 2, 3, 4, 5, 6, 7)) ||
        vibrationOnly != (rule?.vibrationOnly ?: false) ||
        muteOutsideSchedule != (rule?.muteOutsideSchedule ?: false) ||
        remindSchedule != (rule?.remindSchedule ?: false) ||
        ringAlarm != (rule?.ringAlarm ?: true) ||
        protectNotification != (rule?.protectNotification ?: false) ||
        matchWholeWord != (rule?.matchWholeWord ?: false) ||
        autoStop != (rule?.autoStop ?: false) ||
        ignoredKeywordChips.toList() != initialIgnoredParsed ||
        hasCustomTimeWindows != (rule?.hasCustomTimeWindows ?: false) ||
        customTimeWindows != (rule?.customTimeWindows ?: emptyMap<Int, com.example.notivib.domain.model.TimeWindow>()) ||
        startTimeMinute != (rule?.startTimeMinute ?: 0) ||
        endTimeMinute != (rule?.endTimeMinute ?: 1439)
    }

    var showUnsavedChangesDialog by rememberSaveable { mutableStateOf(false) }

    val handleBack = {
        if (hasUnsavedChanges) {
            showUnsavedChangesDialog = true
        } else {
            onNavigateBack()
        }
    }

    androidx.activity.compose.BackHandler(onBack = handleBack)

    val initialLeaveRequest = remember { leaveRequest }
    LaunchedEffect(leaveRequest) {
        if (leaveRequest != initialLeaveRequest) handleBack()
    }

    var showDeleteConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var showNotificationPermissionDialog by rememberSaveable { mutableStateOf(false) }
    var showRingEverythingDialog by rememberSaveable { mutableStateOf(false) }

    val performSave = {
        viewModel.saveRule(
            id = if (isNew) null else rule?.id,
            ruleName = ruleName,
            targetPackage = targetPackage,
            keyword = com.example.notivib.domain.model.joinKeywords(effectiveKeywordChips),
            startTimeMinute = startTimeMinute,
            endTimeMinute = endTimeMinute,
            vibrationOnly = vibrationOnly,
            isActive = rule?.isActive ?: true,
            activeDays = activeDays,
            hasCustomTimeWindows = hasCustomTimeWindows,
            customTimeWindows = customTimeWindows,
            muteOutsideSchedule = muteOutsideSchedule,
            remindSchedule = remindSchedule,
            ignoredKeywords = com.example.notivib.domain.model.joinKeywords(effectiveIgnoredKeywordChips),
            ringAlarm = ringAlarm,
            protectNotification = protectNotification,
            matchWholeWord = matchWholeWord,
            autoStop = autoStop
        )
        onNavigateBack()
    }

    if (showNotificationPermissionDialog) {
        NotificationPermissionDialog(
            appName = appName,
            targetPackage = targetPackage,
            onDismiss = { showNotificationPermissionDialog = false },
            onContinue = {
                showNotificationPermissionDialog = false
                com.example.notivib.framework.utils.EngineState.setNotificationReminderAcknowledged(context, targetPackage)
                performSave()
            }
        )
    }

    var explanation by remember { mutableStateOf<Explanation?>(null) }
    ExplainFirstDialog(explanation) { explanation = null }
    // Both can make you miss something, so turning them on goes through an explanation.
    val setAutoStop = { on: Boolean ->
        if (on) explanation = Explanations.autoStop { autoStop = true } else autoStop = false
    }
    val setMuteOutsideSchedule = { on: Boolean ->
        if (on) explanation = Explanations.muteOutsideSchedule { muteOutsideSchedule = true } else muteOutsideSchedule = false
    }

    if (showRingEverythingDialog) {
        VibConfirmDialog(
            title = "Ring for everything?",
            body = "This rule matches every notification from every app and rings an alarm for each one. Pick a target app or add trigger keywords to narrow it, or turn off Ring alarm.",
            primaryLabel = "Keep editing",
            onPrimaryClick = { showRingEverythingDialog = false },
            secondaryLabel = "Save anyway",
            onSecondaryClick = {
                showRingEverythingDialog = false
                performSave()
            },
            onDismissRequest = { showRingEverythingDialog = false }
        )
    }

    if (showDeleteConfirmDialog) {
        VibConfirmDialog(
            title = "Delete rule?",
            body = "Are you sure you want to delete this rule? This action cannot be undone.",
            primaryLabel = "Delete",
            onPrimaryClick = {
                showDeleteConfirmDialog = false
                if (rule != null) {
                    viewModel.deleteRule(rule.id)
                    onNavigateBack()
                }
            },
            secondaryLabel = "Cancel",
            onSecondaryClick = { showDeleteConfirmDialog = false },
            onDismissRequest = { showDeleteConfirmDialog = false },
            primaryIsDestructive = true
        )
    }

    if (showUnsavedChangesDialog) {
        VibConfirmDialog(
            title = "Unsaved changes",
            body = "You have unsaved changes. Are you sure you want to discard them?",
            primaryLabel = "Keep editing",
            onPrimaryClick = {
                showUnsavedChangesDialog = false
                onLeaveCancelled()
            },
            secondaryLabel = "Discard",
            onSecondaryClick = {
                showUnsavedChangesDialog = false
                onNavigateBack()
            },
            onDismissRequest = {
                showUnsavedChangesDialog = false
                onLeaveCancelled()
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = handleBack) {
                        Icon(com.example.notivib.presentation.theme.icons.arrow_back_ios_new, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                    }
                },
                title = { 
                    Text(
                        if (isNew) "New rule" else "Edit rule", 
                        fontFamily = Bricolage, 
                        fontWeight = FontWeight.ExtraBold, 
                        color = MaterialTheme.colorScheme.onSurface
                    ) 
                },
                actions = {
                    if (!isNew) {
                        IconButton(onClick = { 
                            showDeleteConfirmDialog = true
                        }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete Rule", tint = VibDanger)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        bottomBar = {
            val bg = MaterialTheme.colorScheme.background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.32f to bg.copy(alpha = 0.88f),
                            0.65f to bg,
                            1.0f to bg
                        )
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = handleBack,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        shape = RoundedCornerShape(99.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Text(
                            text = "Cancel",
                            fontFamily = InstrumentSans,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            lineHeight = 20.sp
                        )
                    }
                    Button(
                        onClick = {
                            if (!interceptAll && triggerInputText.trim().isNotEmpty()) {
                                val ok = tryAddKeyword(triggerInputText, keywordChips, ignoredKeywordChips, "Trigger Keywords", "Ignored Keywords", context) {
                                    triggerInputText = ""
                                }
                                if (!ok) return@Button
                            }

                            if (ignoredInputText.trim().isNotEmpty()) {
                                val ok = tryAddKeyword(ignoredInputText, ignoredKeywordChips, effectiveKeywordChips, "Ignored Keywords", "Trigger Keywords", context) {
                                    ignoredInputText = ""
                                }
                                if (!ok) return@Button
                            }

                            if (!interceptAll && keywordChips.isEmpty()) {
                                android.widget.Toast.makeText(context, "Please add at least one trigger keyword", android.widget.Toast.LENGTH_SHORT).show()
                                return@Button
                            }

                            if (!hasRuleAction(targetPackage, ringAlarm, protectNotification, muteOutsideSchedule)) {
                                android.widget.Toast.makeText(context, if (targetPackage == "ANY") "Rule must either ring alarm or protect notification" else "Rule must either ring alarm, protect notification, or mute outside schedule", android.widget.Toast.LENGTH_SHORT).show()
                                return@Button
                            }

                            val existingRules = viewModel.rules.value
                            val isDuplicateName = existingRules.any { it.ruleName.equals(ruleName, ignoreCase = true) && it.ruleName.isNotEmpty() && it.id != rule?.id }
                            
                            if (isDuplicateName) {
                                android.widget.Toast.makeText(context, "A rule with this name already exists", android.widget.Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            
                            val isExactDuplicate = existingRules.any { 
                                it.id != rule?.id &&
                                it.targetPackage == targetPackage &&
                                it.keyword == com.example.notivib.domain.model.joinKeywords(effectiveKeywordChips) &&
                                it.ignoredKeywords == com.example.notivib.domain.model.joinKeywords(effectiveIgnoredKeywordChips) &&
                                it.matchWholeWord == matchWholeWord &&
                                it.activeDays == activeDays &&
                                it.startTimeMinute == startTimeMinute &&
                                it.endTimeMinute == endTimeMinute &&
                                it.vibrationOnly == vibrationOnly &&
                                it.muteOutsideSchedule == muteOutsideSchedule &&
                                it.remindSchedule == remindSchedule &&
                                it.ringAlarm == ringAlarm &&
                                it.protectNotification == protectNotification &&
                                it.autoStop == autoStop &&
                                it.hasCustomTimeWindows == hasCustomTimeWindows &&
                                it.customTimeWindows == customTimeWindows
                            }
                            
                            if (isExactDuplicate) {
                                android.widget.Toast.makeText(context, "An identical rule already exists for this app", android.widget.Toast.LENGTH_SHORT).show()
                                return@Button
                            }

                            if (shouldWarnRingForEverything(targetPackage, interceptAll, ringAlarm)) {
                                showRingEverythingDialog = true
                                return@Button
                            }

                            val needsReminder = targetPackage != "ANY" && targetPackage.isNotEmpty() &&
                                !com.example.notivib.framework.utils.EngineState.isNotificationReminderAcknowledged(context, targetPackage)
                            if (needsReminder) {
                                showNotificationPermissionDialog = true
                            } else {
                                performSave()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = if (isDark) MaterialTheme.colorScheme.onPrimary else VibLime
                        ),
                        shape = RoundedCornerShape(99.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Text(
                            "Save rule",
                            fontFamily = InstrumentSans,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            lineHeight = 20.sp
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Rule name", color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 17.sp)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = ruleName,
                        onValueChange = { if (it.length <= 50) ruleName = it },
                        placeholder = { Text("e.g. Work Rule", color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = InstrumentSans) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = darkSurface,
                            unfocusedContainerColor = darkSurface,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { interceptAll = !interceptAll }
                        .padding(18.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Intercept all notifications", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, lineHeight = 19.sp)
                        Text("Every notification from the app; keywords not needed.", fontFamily = InstrumentSans, color = textColor, fontSize = 12.5.sp, lineHeight = 16.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = interceptAll,
                        onCheckedChange = { interceptAll = it },
                        colors = switchColors
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!interceptAll) {
                        KeywordChipInputGroup(
                            title = "Trigger keywords",
                            placeholder = "Type keyword & tap +",
                            textInput = triggerInputText,
                            onTextInputChange = { triggerInputText = it },
                            keywords = keywordChips,
                            otherKeywords = ignoredKeywordChips,
                            otherTitle = "Ignored keywords",
                            darkSurface = darkSurface,
                            accentColor = accentColor,
                            textColor = textColor,
                            isTrigger = true
                        )
                    }

                    KeywordChipInputGroup(
                        title = "Ignored keywords",
                        placeholder = "Type keyword & tap +",
                        helperText = "Notifications containing these words are skipped even if they match.",
                        textInput = ignoredInputText,
                        onTextInputChange = { ignoredInputText = it },
                        keywords = ignoredKeywordChips,
                        otherKeywords = effectiveKeywordChips,
                        otherTitle = "Trigger keywords",
                        darkSurface = darkSurface,
                        accentColor = accentColor,
                        textColor = textColor,
                        isTrigger = false
                    )

                    if (!interceptAll || ignoredKeywordChips.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { matchWholeWord = !matchWholeWord }
                                .padding(top = 4.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Match whole words only", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, lineHeight = 18.sp)
                                Text("\"art\" will not match \"party\".", fontFamily = InstrumentSans, color = textColor, fontSize = 12.sp, lineHeight = 16.sp)
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(
                                checked = matchWholeWord,
                                onCheckedChange = { matchWholeWord = it },
                                colors = switchColors
                            )
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Target application", color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 17.sp)
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = darkSurface,
                        modifier = Modifier.fillMaxWidth().clickable { expanded = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (targetPackage == "ANY") {
                                Icon(Icons.Outlined.Apps, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(28.dp))
                            } else {
                                AppIconImage(packageName = targetPackage, modifier = Modifier.size(28.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = if (targetPackage == "ANY") "All Applications" else appName,
                                fontFamily = InstrumentSans,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Change",
                                fontFamily = InstrumentSans,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                lineHeight = 17.sp,
                                color = if (isDark) accentColor else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (expanded) {
                Dialog(
                    onDismissRequest = { expanded = false },
                    properties = DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 20.dp),
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.background,
                        tonalElevation = 0.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp, vertical = 18.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { expanded = false },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = com.example.notivib.presentation.theme.icons.arrow_back_ios_new,
                                        contentDescription = "Back",
                                        tint = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Select app",
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontFamily = Bricolage,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 22.sp,
                                    lineHeight = 26.sp
                                )
                            }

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
                                            text = "Search apps...",
                                            fontFamily = InstrumentSans,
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
                                            fontFamily = InstrumentSans,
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

                            val allAppsFg = if (isDark) MaterialTheme.colorScheme.onPrimary else VibLime
                            Surface(
                                onClick = {
                                    targetPackage = "ANY"
                                    appName = "Any App"
                                    expanded = false
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(99.dp),
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "ALL APPLICATIONS",
                                        fontFamily = InstrumentSans,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp,
                                        lineHeight = 18.sp,
                                        color = allAppsFg
                                    )
                                    if (targetPackage == "ANY") {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = "Selected",
                                            tint = allAppsFg,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            val filteredApps = installedApps.filter {
                                it.name.contains(searchQuery, ignoreCase = true) || it.packageName.contains(searchQuery, ignoreCase = true)
                            }
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                items(filteredApps, key = { it.packageName }) { app ->
                                    val isSelected = targetPackage == app.packageName
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable {
                                                targetPackage = app.packageName
                                                appName = app.name
                                                expanded = false
                                            }
                                            .padding(horizontal = 4.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AppIconImage(
                                            packageName = app.packageName,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                        Spacer(Modifier.width(14.dp))
                                        Text(
                                            text = app.name,
                                            fontFamily = InstrumentSans,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                            fontSize = 15.sp,
                                            lineHeight = 19.sp,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Outlined.Check,
                                                contentDescription = "Selected",
                                                tint = MaterialTheme.colorScheme.onBackground,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(12.dp))

                            Button(
                                onClick = { expanded = false },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                shape = RoundedCornerShape(99.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                )
                            ) {
                                Text(
                                    text = "Cancel",
                                    fontFamily = InstrumentSans,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    lineHeight = 19.sp
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Active days", color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 17.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val inactiveDayBg = if (isDark) darkSurface else Color(0xFFCFC6B8)
                        val inactiveDayFg = if (isDark) MaterialTheme.colorScheme.onSurface else Color.White
                        EDITOR_DAY_LABELS.forEach { (day, label) ->
                            val isActive = activeDays.contains(day)
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(
                                        if (isActive) MaterialTheme.colorScheme.primary else inactiveDayBg,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        val newDays = activeDays.toMutableSet()
                                        if (isActive) {
                                            if (newDays.size > 1) newDays.remove(day)
                                        } else {
                                            newDays.add(day)
                                        }
                                        activeDays = newDays
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label.take(1),
                                    fontFamily = Bricolage,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 16.sp,
                                    lineHeight = 18.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    color = if (isActive) MaterialTheme.colorScheme.onPrimary else inactiveDayFg
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { hasCustomTimeWindows = !hasCustomTimeWindows }
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Custom schedule per day", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, lineHeight = 19.sp)
                            Text("Different start and end times for each day.", fontFamily = InstrumentSans, color = textColor, fontSize = 12.5.sp, lineHeight = 16.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = hasCustomTimeWindows,
                            onCheckedChange = { hasCustomTimeWindows = it },
                            colors = switchColors
                        )
                    }
            
            if (!hasCustomTimeWindows) {
                var showStartTimePicker by remember { mutableStateOf(false) }
                var showEndTimePicker by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = { showStartTimePicker = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = darkSurface
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "Start time",
                                color = textColor,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontFamily = InstrumentSans,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                formatTime(startTimeMinute),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 22.sp,
                                lineHeight = 26.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontFamily = Bricolage
                            )
                        }
                    }
                    Surface(
                        onClick = { showEndTimePicker = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = darkSurface
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "End time",
                                color = textColor,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontFamily = InstrumentSans,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                formatTime(endTimeMinute),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 22.sp,
                                lineHeight = 26.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontFamily = Bricolage
                            )
                        }
                    }
                }

                if (showStartTimePicker) {
                    CustomTimePickerDialog(
                        title = "Select start time",
                        initialHour = startTimeMinute / 60,
                        initialMinute = startTimeMinute % 60,
                        onCancel = { showStartTimePicker = false },
                        onConfirm = { hour, min ->
                            startTimeMinute = hour * 60 + min
                            showStartTimePicker = false
                        }
                    )
                }
                if (showEndTimePicker) {
                    CustomTimePickerDialog(
                        title = "Select end time",
                        initialHour = endTimeMinute / 60,
                        initialMinute = endTimeMinute % 60,
                        onCancel = { showEndTimePicker = false },
                        onConfirm = { hour, min ->
                            endTimeMinute = hour * 60 + min
                            showEndTimePicker = false
                        }
                    )
                }
            } else {
                val daysOfWeek = listOf(1 to "Mon", 2 to "Tue", 3 to "Wed", 4 to "Thu", 5 to "Fri", 6 to "Sat", 7 to "Sun")
                daysOfWeek.forEach { (dayInt, dayName) ->
                    if (activeDays.contains(dayInt)) {
                        val dayWindow = editorWindowFor(dayInt, customTimeWindows, startTimeMinute, endTimeMinute)
                        var showDayStartPicker by remember { mutableStateOf(false) }
                        var showDayEndPicker by remember { mutableStateOf(false) }
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(dayName, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f), fontFamily = InstrumentSans)
                            Button(
                                onClick = { showDayStartPicker = true },
                                colors = ButtonDefaults.buttonColors(containerColor = darkSurface, contentColor = MaterialTheme.colorScheme.onSurface),
                                shape = RoundedCornerShape(99.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text(formatTime(dayWindow.startTimeMinute), color = MaterialTheme.colorScheme.onSurface, fontFamily = InstrumentSans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 16.sp)
                            }
                            Text("–", color = textColor, modifier = Modifier.padding(horizontal = 8.dp), fontSize = 13.sp, lineHeight = 16.sp)
                            Button(
                                onClick = { showDayEndPicker = true },
                                colors = ButtonDefaults.buttonColors(containerColor = darkSurface, contentColor = MaterialTheme.colorScheme.onSurface),
                                shape = RoundedCornerShape(99.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text(formatTime(dayWindow.endTimeMinute), color = MaterialTheme.colorScheme.onSurface, fontFamily = InstrumentSans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 16.sp)
                            }
                        }
                        if (showDayStartPicker) {
                            CustomTimePickerDialog(
                                title = "Select start time ($dayName)",
                                initialHour = dayWindow.startTimeMinute / 60,
                                initialMinute = dayWindow.startTimeMinute % 60,
                                onCancel = { showDayStartPicker = false },
                                onConfirm = { hour, min ->
                                    val newMin = hour * 60 + min
                                    customTimeWindows = customTimeWindows.toMutableMap().apply { put(dayInt, dayWindow.copy(startTimeMinute = newMin)) }
                                    showDayStartPicker = false
                                }
                            )
                        }
                        if (showDayEndPicker) {
                            CustomTimePickerDialog(
                                title = "Select end time ($dayName)",
                                initialHour = dayWindow.endTimeMinute / 60,
                                initialMinute = dayWindow.endTimeMinute % 60,
                                onCancel = { showDayEndPicker = false },
                                onConfirm = { hour, min ->
                                    val newMin = hour * 60 + min
                                    customTimeWindows = customTimeWindows.toMutableMap().apply { put(dayInt, dayWindow.copy(endTimeMinute = newMin)) }
                                    showDayEndPicker = false
                                }
                            )
                        }
                    }
                }
            }
            }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { ringAlarm = !ringAlarm }) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Ring alarm", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, lineHeight = 19.sp)
                            Text("Triggers an alarm on a match.", fontFamily = InstrumentSans, color = textColor, fontSize = 12.5.sp, lineHeight = 16.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(checked = ringAlarm, onCheckedChange = { ringAlarm = it }, colors = switchColors)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { protectNotification = !protectNotification }) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Protect notification", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, lineHeight = 19.sp)
                            Text("Stays until you acknowledge it.", fontFamily = InstrumentSans, color = textColor, fontSize = 12.5.sp, lineHeight = 16.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(checked = protectNotification, onCheckedChange = { protectNotification = it }, colors = switchColors)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { remindSchedule = !remindSchedule }) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Remind when schedule starts/ends", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, lineHeight = 19.sp)
                            Text("Soft alarm when the window opens or closes.", fontFamily = InstrumentSans, color = textColor, fontSize = 12.5.sp, lineHeight = 16.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(checked = remindSchedule, onCheckedChange = { remindSchedule = it }, colors = switchColors)
                    }

                    if (ringAlarm || remindSchedule) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { setAutoStop(!autoStop) }) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Stop after 10 minutes", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, lineHeight = 19.sp)
                                Text("Off: rings until you acknowledge it.", fontFamily = InstrumentSans, color = textColor, fontSize = 12.5.sp, lineHeight = 16.sp)
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(checked = autoStop, onCheckedChange = setAutoStop, colors = switchColors)
                        }
                    }

                    if (hasOutsideSchedule && targetPackage != "ANY") {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { setMuteOutsideSchedule(!muteOutsideSchedule) }) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Mute outside schedule", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, lineHeight = 19.sp)
                                Text("Silently deletes notifications outside the window.", fontFamily = InstrumentSans, color = textColor, fontSize = 12.5.sp, lineHeight = 16.sp)
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(checked = muteOutsideSchedule, onCheckedChange = setMuteOutsideSchedule, colors = switchColors)
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { vibrationOnly = !vibrationOnly }) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Vibration only", fontFamily = InstrumentSans, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, lineHeight = 19.sp)
                            Text("No alarm audio.", fontFamily = InstrumentSans, color = textColor, fontSize = 12.5.sp, lineHeight = 16.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(checked = vibrationOnly, onCheckedChange = { vibrationOnly = it }, colors = switchColors)
                    }
                }
            }

            Spacer(Modifier.height(padding.calculateBottomPadding() + 16.dp))
        }
    }
}

@Composable
fun NotificationPermissionDialog(
    appName: String,
    targetPackage: String,
    onDismiss: () -> Unit,
    onContinue: () -> Unit
) {
    val context = LocalContext.current
    VibConfirmDialog(
        title = "Enable notifications for $appName",
        body = "If they are turned off, NotiVib will not receive them and this rule will never trigger.",
        primaryLabel = "Open $appName settings",
        onPrimaryClick = {
            try {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, targetPackage)
                context.startActivity(intent)
            } catch (e: Exception) {
                try {
                    val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.parse("package:$targetPackage"))
                    context.startActivity(fallbackIntent)
                } catch (e2: Exception) {
                    android.widget.Toast.makeText(context, "Unable to open settings for $appName", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        },
        secondaryLabel = "Save anyway",
        onSecondaryClick = onContinue,
        onDismissRequest = onDismiss
    )
}

@Composable
fun TimePickerDialog(
    title: String = "Select Time",
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    toggle: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = true),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    text = title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = InstrumentSans,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                content()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    toggle()
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = onCancel,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) { 
                        Text(
                            text = "Cancel", 
                            color = MaterialTheme.colorScheme.onSurface, 
                            fontFamily = InstrumentSans, 
                            fontWeight = FontWeight.Bold, 
                            fontSize = 14.sp
                        ) 
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Button(
                        onClick = onConfirm,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD9FF0B), contentColor = Color.Black),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                    ) { 
                        Text(
                            text = "OK", 
                            fontFamily = InstrumentSans, 
                            fontWeight = FontWeight.Bold, 
                            fontSize = 14.sp,
                            softWrap = false
                        ) 
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomTimePickerDialog(
    title: String = "Select Time",
    initialHour: Int,
    initialMinute: Int,
    onCancel: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit
) {
    val (startHour, startMinute) = clampPickerTime(initialHour, initialMinute)
    val timePickerState = rememberTimePickerState(
        initialHour = startHour,
        initialMinute = startMinute,
        is24Hour = true
    )
    var showKeyboardInput by remember { mutableStateOf(false) }

    TimePickerDialog(
        title = title,
        onCancel = onCancel,
        onConfirm = {
            onConfirm(timePickerState.hour, timePickerState.minute)
        },
        toggle = {
            IconButton(onClick = { showKeyboardInput = !showKeyboardInput }) {
                Icon(
                    imageVector = if (showKeyboardInput) Icons.Outlined.Schedule else Icons.Outlined.Keyboard,
                    contentDescription = if (showKeyboardInput) "Switch to Clock Dial" else "Switch to Keyboard Input",
                    tint = Color(0xFFD9FF0B)
                )
            }
        }
    ) {
        if (showKeyboardInput) {
            TimeInput(
                state = timePickerState,
                colors = customTimePickerColors()
            )
        } else {
            TimePicker(
                state = timePickerState,
                colors = customTimePickerColors()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun customTimePickerColors(): TimePickerColors {
    val accentColor = com.example.notivib.presentation.theme.VibLime
    return TimePickerDefaults.colors(
        clockDialColor = MaterialTheme.colorScheme.surface,
        clockDialSelectedContentColor = Color.Black,
        clockDialUnselectedContentColor = MaterialTheme.colorScheme.onSurface,
        selectorColor = accentColor,
        timeSelectorSelectedContainerColor = accentColor,
        timeSelectorUnselectedContainerColor = MaterialTheme.colorScheme.surface,
        timeSelectorSelectedContentColor = Color.Black,
        timeSelectorUnselectedContentColor = MaterialTheme.colorScheme.onSurface,
        periodSelectorBorderColor = Color.Transparent,
        periodSelectorSelectedContainerColor = accentColor.copy(alpha = 0.2f),
        periodSelectorUnselectedContainerColor = MaterialTheme.colorScheme.surface,
        periodSelectorSelectedContentColor = accentColor,
        periodSelectorUnselectedContentColor = MaterialTheme.colorScheme.onSurface
    )
}

fun calculateOutsideScheduleMinutes(
    activeDays: Set<Int>,
    hasCustomTimeWindows: Boolean,
    startTimeMinute: Int,
    endTimeMinute: Int,
    customTimeWindows: Map<Int, com.example.notivib.domain.model.TimeWindow>
): Int {
    var totalOutsideMinutes = 0
    for (day in 1..7) {
        if (!activeDays.contains(day)) {
            totalOutsideMinutes += 1440
        } else {
            val (start, end) = if (hasCustomTimeWindows) {
                val window = editorWindowFor(day, customTimeWindows, startTimeMinute, endTimeMinute)
                window.startTimeMinute to window.endTimeMinute
            } else {
                startTimeMinute to endTimeMinute
            }
            
            val activeMinutes = if (start == 0 && (end == 1439 || end == 1440)) {
                1440
            } else if (start < end) {
                (end - start + 1).coerceAtMost(1440)
            } else if (start > end) {
                ((1440 - start) + end + 1).coerceAtMost(1440)
            } else {
                1440
            }
            
            val outsideMinutes = (1440 - activeMinutes).coerceAtLeast(0)
            totalOutsideMinutes += outsideMinutes
        }
    }
    return totalOutsideMinutes
}

fun tryAddKeyword(
    rawText: String,
    targetList: SnapshotStateList<String>,
    otherList: List<String>,
    targetTitle: String,
    otherTitle: String,
    context: android.content.Context,
    onSuccess: () -> Unit = {}
): Boolean {
    val trimmed = rawText.trim()
    if (trimmed.isEmpty()) return true
    if (targetList.any { it.equals(trimmed, ignoreCase = true) }) {
        onSuccess()
        return true
    }
    if (otherList.any { it.equals(trimmed, ignoreCase = true) }) {
        android.widget.Toast.makeText(context, "Cannot add: '$trimmed' already exists in $otherTitle", android.widget.Toast.LENGTH_SHORT).show()
        return false
    }
    if (targetList.size >= 15) {
        android.widget.Toast.makeText(context, "Maximum 15 keywords allowed", android.widget.Toast.LENGTH_SHORT).show()
        return false
    }
    targetList.add(trimmed)
    onSuccess()
    return true
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeywordChipInputGroup(
    title: String,
    placeholder: String,
    helperText: String? = null,
    textInput: String,
    onTextInputChange: (String) -> Unit,
    keywords: SnapshotStateList<String>,
    otherKeywords: List<String> = emptyList(),
    otherTitle: String = "",
    darkSurface: Color,
    accentColor: Color,
    textColor: Color,
    isTrigger: Boolean = false
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val chipBg = if (isTrigger && !isDark) VibInkDark else darkSurface
    val chipFg = if (isTrigger && !isDark) VibLime else MaterialTheme.colorScheme.onSurface
    val chipIconFg = if (isTrigger && !isDark) VibLime else MaterialTheme.colorScheme.onSurfaceVariant

    val addKeyword: () -> Unit = {
        tryAddKeyword(textInput, keywords, otherKeywords, title, otherTitle, context) {
            onTextInputChange("")
        }
    }

    Column {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = InstrumentSans,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            lineHeight = 17.sp
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = textInput,
            onValueChange = onTextInputChange,
            placeholder = { Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = InstrumentSans, fontSize = 15.sp, lineHeight = 19.sp) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = addKeyword) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "Add Keyword",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            keyboardOptions = KeyboardOptions(
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = { addKeyword() }
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = darkSurface,
                unfocusedContainerColor = darkSurface,
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
            )
        )

        if (keywords.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            com.example.notivib.presentation.components.SimpleFlowRow(
                horizontalSpacing = 6.dp,
                verticalSpacing = 6.dp
            ) {
                keywords.forEach { kw ->
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = chipBg,
                        contentColor = chipFg
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
                        ) {
                            Text(
                                text = kw,
                                fontFamily = InstrumentSans,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                lineHeight = 16.sp,
                                color = chipFg
                            )
                            Spacer(Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { keywords.remove(kw) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Remove",
                                    tint = chipIconFg,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (helperText != null) {
            Text(
                text = helperText,
                fontFamily = InstrumentSans,
                color = textColor,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(top = 10.dp)
            )
        }
    }
}

