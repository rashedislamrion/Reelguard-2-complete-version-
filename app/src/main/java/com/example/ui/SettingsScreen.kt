package com.example.ui

import android.app.TimePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.ui.theme.accentFor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AccentPalette
import com.example.domain.AppConfig
import com.example.domain.AppLanguage
import com.example.domain.ChallengeDifficulty
import com.example.domain.LimitMode
import com.example.domain.ThemeMode
import com.example.ui.theme.LocalReelGuardColors
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.accentFor
import com.example.ui.theme.onPrimaryFor
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    uiState: MainUiState,
    viewModel: MainViewModel,
    onOpenPrivacy: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val runtime = uiState.runtime
    val settings = runtime.settings
    val ext = LocalReelGuardColors.current

    var pendingProtectedAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var perAppEditorPkg by remember { mutableStateOf<AppConfig.MonitoredAppSpec?>(null) }

    fun runGuardedIfWeakening(isWeakening: Boolean, action: () -> Unit) {
        if (isWeakening && settings.settingsLockEnabled) {
            pendingProtectedAction = action
        } else {
            action()
        }
    }

    pendingProtectedAction?.let { action ->
        SettingsLockDialog(
            difficulty = settings.challengeDifficulty,
            onDismiss = { pendingProtectedAction = null },
            onUnlocked = {
                pendingProtectedAction = null
                action()
            },
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(stringResource(R.string.reset_confirm_title)) },
            text = { Text(stringResource(R.string.reset_confirm_msg)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        viewModel.resetAllData()
                    },
                ) {
                    Text(stringResource(R.string.confirm), color = ext.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    perAppEditorPkg?.let { spec ->
        PerAppLimitDialog(
            spec = spec,
            isBengali = settings.language == AppLanguage.BENGALI,
            currentReels = settings.perAppReelLimits[spec.packageName] ?: settings.dailyReelLimit,
            currentMinutes = settings.perAppTimeLimitsMinutes[spec.packageName] ?: settings.dailyTimeLimitMinutes,
            onDismiss = { perAppEditorPkg = null },
            onSave = { r, m ->
                perAppEditorPkg = null
                val weakening = r > (settings.perAppReelLimits[spec.packageName] ?: settings.dailyReelLimit) ||
                    m > (settings.perAppTimeLimitsMinutes[spec.packageName] ?: settings.dailyTimeLimitMinutes)
                runGuardedIfWeakening(weakening) {
                    viewModel.setPerAppLimit(spec.packageName, r, m)
                }
            },
        )
    }

    val exportedSuccessMsg = stringResource(R.string.backup_exported)
    val importedSuccessMsg = stringResource(R.string.backup_imported)
    val backupFailedPrefix = stringResource(R.string.backup_failed, "")

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = viewModel.exportBackupJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess {
                    viewModel.setStatusMessage(exportedSuccessMsg)
                }.onFailure { err ->
                    viewModel.setStatusMessage("$backupFailedPrefix ${err.localizedMessage ?: "Write error"}")
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    } ?: error("Empty file")
                }.onSuccess { raw ->
                    viewModel.importBackupJson(raw, importedSuccessMsg, backupFailedPrefix)
                }.onFailure { err ->
                    viewModel.setStatusMessage("$backupFailedPrefix ${err.localizedMessage ?: "Read error"}")
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
            contentPadding = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.settings_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Status Banner (Backup import/export feedback)
            uiState.statusMessage?.let { msg ->
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { viewModel.clearStatusMessage() }) {
                                Text(stringResource(R.string.perm_ok))
                            }
                        }
                    }
                }
            }

            // 1. Device Check Card
            item {
                val detectedBrand = remember { com.example.domain.OemBrand.detectFromManufacturer() }
                val isBengali = settings.language == AppLanguage.BENGALI
                SettingsCard(
                    title = stringResource(R.string.device_check_title),
                    iconRes = R.drawable.ic_battery_saver,
                ) {
                    PermissionRow(
                        label = stringResource(R.string.perm_accessibility),
                        granted = runtime.isAccessibilityEnabled,
                        onFix = { IntentHelpers.openAccessibilitySettings(context) },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    PermissionRow(
                        label = stringResource(R.string.perm_notifications),
                        granted = runtime.isNotificationsGranted,
                        onFix = { IntentHelpers.openNotificationSettings(context) },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    PermissionRow(
                        label = stringResource(R.string.perm_battery),
                        granted = runtime.isBatteryUnrestricted,
                        onFix = { IntentHelpers.requestIgnoreBatteryOptimization(context) },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                    // OEM Auto-start Tip
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.detected_oem_label, detectedBrand.displayName),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = IntentHelpers.oemInstructionText(detectedBrand, isBengali),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = { IntentHelpers.openOemAutoStartSettings(context, detectedBrand) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.oem_battery_title))
                        }
                    }
                }
            }

            // 2. Limits & Budget Card
            item {
                SettingsCard(
                    title = stringResource(R.string.limits_budget),
                    iconRes = R.drawable.ic_timer,
                ) {
                    Text(
                        text = stringResource(R.string.limit_mode),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SegmentedRow(
                        options = listOf(
                            LimitMode.REEL_COUNT to stringResource(R.string.mode_reels),
                            LimitMode.TIME_ONLY to stringResource(R.string.mode_time),
                            LimitMode.BOTH to stringResource(R.string.mode_both),
                        ),
                        selected = settings.limitMode,
                        onSelect = { viewModel.setLimitMode(it) },
                    )

                    // Daily Reel Limit Slider + Stepper
                    var localReelLimit by remember(settings.dailyReelLimit) { androidx.compose.runtime.mutableFloatStateOf(settings.dailyReelLimit.toFloat()) }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.daily_reel_limit),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            StepperPill(
                                label = "${localReelLimit.roundToInt()} ${stringResource(R.string.reels_unit)}",
                                onMinus = {
                                    val target = (settings.dailyReelLimit - 5).coerceAtLeast(5)
                                    viewModel.setDailyReelLimit(target)
                                },
                                onPlus = {
                                    val target = settings.dailyReelLimit + 5
                                    runGuardedIfWeakening(true) {
                                        viewModel.setDailyReelLimit(target)
                                    }
                                },
                            )
                        }
                        Slider(
                            value = localReelLimit.coerceIn(5f, 120f),
                            onValueChange = { localReelLimit = it },
                            onValueChangeFinished = {
                                val target = localReelLimit.roundToInt()
                                if (target <= settings.dailyReelLimit) {
                                    viewModel.setDailyReelLimit(target)
                                } else {
                                    runGuardedIfWeakening(true) {
                                        viewModel.setDailyReelLimit(target)
                                    }
                                }
                            },
                            valueRange = 5f..120f,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }

                    // Daily Time Limit Slider + Stepper
                    var localTimeLimit by remember(settings.dailyTimeLimitMinutes) { androidx.compose.runtime.mutableFloatStateOf(settings.dailyTimeLimitMinutes.toFloat()) }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.daily_time_limit),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            StepperPill(
                                label = "${localTimeLimit.roundToInt()} ${stringResource(R.string.mins_unit)}",
                                onMinus = {
                                    val target = (settings.dailyTimeLimitMinutes - 5).coerceAtLeast(5)
                                    viewModel.setDailyTimeLimitMinutes(target)
                                },
                                onPlus = {
                                    val target = settings.dailyTimeLimitMinutes + 5
                                    runGuardedIfWeakening(true) {
                                        viewModel.setDailyTimeLimitMinutes(target)
                                    }
                                },
                            )
                        }
                        Slider(
                            value = localTimeLimit.coerceIn(5f, 180f),
                            onValueChange = { localTimeLimit = it },
                            onValueChangeFinished = {
                                val target = localTimeLimit.roundToInt()
                                if (target <= settings.dailyTimeLimitMinutes) {
                                    viewModel.setDailyTimeLimitMinutes(target)
                                } else {
                                    runGuardedIfWeakening(true) {
                                        viewModel.setDailyTimeLimitMinutes(target)
                                    }
                                }
                            },
                            valueRange = 5f..180f,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }

                    // Per-app override toggle
                    ToggleRow(
                        title = stringResource(R.string.per_app_override),
                        subtitle = stringResource(R.string.per_app_override_desc),
                        checked = settings.perAppOverrideEnabled,
                        onCheckedChange = { viewModel.setPerAppOverrideEnabled(it) },
                    )

                    // Daily Reset Time
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                TimePickerDialog(
                                    context,
                                    { _, h, m -> viewModel.setResetTime(h, m) },
                                    settings.resetHour,
                                    settings.resetMinute,
                                    android.text.format.DateFormat.is24HourFormat(context),
                                ).show()
                            }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.daily_reset_time),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Text(
                                text = String.format(Locale.US, "%02d:%02d", settings.resetHour, settings.resetMinute),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = SpaceGroteskFontFamily),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            // 3. Monitored Apps Card
            item {
                val isBengali = settings.language == AppLanguage.BENGALI
                SettingsCard(
                    title = stringResource(R.string.monitored_apps),
                    iconRes = R.drawable.ic_apps,
                ) {
                    AppConfig.monitoredApps.forEachIndexed { idx, spec ->
                        if (idx > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        }
                        val enabled = spec.packageName in settings.enabledPackages
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AppGroupIcon(group = spec.group, size = 36.dp)
                                Column {
                                    Text(
                                        text = if (isBengali) spec.displayNameBn else spec.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (settings.perAppOverrideEnabled) {
                                        val r = settings.perAppReelLimits[spec.packageName] ?: settings.dailyReelLimit
                                        val m = settings.perAppTimeLimitsMinutes[spec.packageName] ?: settings.dailyTimeLimitMinutes
                                        Text(
                                            text = "$r ${stringResource(R.string.reels_unit)} / $m ${stringResource(R.string.mins_unit)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.clickable { perAppEditorPkg = spec },
                                        )
                                    }
                                }
                            }
                            Switch(
                                checked = enabled,
                                onCheckedChange = { next ->
                                    runGuardedIfWeakening(!next) {
                                        viewModel.setAppEnabled(spec.packageName, next)
                                    }
                                },
                                colors = androidx.compose.material3.SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                ),
                            )
                        }
                    }
                }
            }

            // 4. Dynamic-Island Pill & Debug Mode Card
            item {
                SettingsCard(
                    title = stringResource(R.string.pill_settings),
                    iconRes = R.drawable.ic_visibility,
                ) {
                    ToggleRow(
                        title = stringResource(R.string.pill_show_always),
                        subtitle = stringResource(R.string.pill_show_always_desc),
                        checked = settings.pillShowAlwaysInMonitoredApp,
                        onCheckedChange = { v -> viewModel.updateSettings { it.copy(pillShowAlwaysInMonitoredApp = v) } },
                    )
                    ToggleRow(
                        title = stringResource(R.string.pill_hide),
                        subtitle = null,
                        checked = settings.pillHidden,
                        onCheckedChange = { v ->
                            runGuardedIfWeakening(v) {
                                viewModel.updateSettings { it.copy(pillHidden = v) }
                            }
                        },
                    )
                    LabeledSlider(
                        label = stringResource(R.string.pill_size),
                        valueText = "${(settings.pillSizeScale * 100).roundToInt()}%",
                        value = settings.pillSizeScale,
                        range = 0.75f..1.4f,
                        onChange = { v -> viewModel.updateSettings { it.copy(pillSizeScale = v) } },
                    )
                    LabeledSlider(
                        label = stringResource(R.string.pill_opacity),
                        valueText = "${(settings.pillOpacity * 100).roundToInt()}%",
                        value = settings.pillOpacity,
                        range = 0.35f..1.0f,
                        onChange = { v -> viewModel.updateSettings { it.copy(pillOpacity = v) } },
                    )
                    LabeledSlider(
                        label = stringResource(R.string.pill_offset),
                        valueText = "${settings.pillVerticalOffsetDp}dp",
                        value = settings.pillVerticalOffsetDp.toFloat(),
                        range = 0f..60f,
                        onChange = { v -> viewModel.updateSettings { it.copy(pillVerticalOffsetDp = v.roundToInt()) } },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    ToggleRow(
                        title = stringResource(R.string.debug_mode),
                        subtitle = stringResource(R.string.debug_mode_desc),
                        checked = settings.debugModeEnabled,
                        onCheckedChange = { v -> viewModel.updateSettings { it.copy(debugModeEnabled = v) } },
                        testTag = "settings_debug_switch",
                    )
                }
            }

            // Live Diagnostics Card (Visible when Debug Mode is ON)
            if (settings.debugModeEnabled) {
                item {
                    val diag = runtime.diagnostics
                    SettingsCard(
                        title = stringResource(R.string.diag_title),
                        iconRes = R.drawable.ic_bug_report,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.diag_service_status,
                                if (diag.serviceConnected) stringResource(R.string.perm_ok) else stringResource(R.string.protection_paused),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (diag.serviceConnected) MaterialTheme.colorScheme.primary else ext.danger,
                        )
                        Text(
                            text = stringResource(R.string.diag_events_monitored, diag.eventsFromMonitoredCount, diag.eventsReceivedCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.diag_overlay_mode, diag.overlayMode),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.diag_last_event, diag.lastEventPackage ?: "none", diag.lastEventType ?: "none"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(
                                R.string.diag_last_detection,
                                if (diag.lastDetectionIsReels) "YES" else "NO",
                                diag.lastDetectionScore,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (diag.lastDetectionIsReels) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.diag_swipes_counted, diag.swipesCounted),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                        // Diagnostic Self-Test Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.triggerDiagnosticCommand(com.example.data.DiagnosticCommand.TestPill) },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            ) {
                                Text(stringResource(R.string.diag_test_pill), style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = { viewModel.triggerDiagnosticCommand(com.example.data.DiagnosticCommand.TestBlockScreen) },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            ) {
                                Text(stringResource(R.string.diag_test_block), style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        OutlinedButton(
                            onClick = { viewModel.triggerDiagnosticCommand(com.example.data.DiagnosticCommand.ScheduledDumpIn10s) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.diag_dump_10s))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val logFile = java.io.File(context.filesDir, "calibration_log.txt")
                                    if (logFile.exists()) {
                                        val uri = androidx.core.content.FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            logFile,
                                        )
                                        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(android.content.Intent.EXTRA_STREAM, uri)
                                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(android.content.Intent.createChooser(intent, "Share Calibration Log"))
                                    } else {
                                        android.widget.Toast.makeText(context, "No calibration log found yet", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(stringResource(R.string.calibration_share_btn), style = MaterialTheme.typography.labelSmall)
                            }

                            OutlinedButton(
                                onClick = {
                                    val logFile = java.io.File(context.filesDir, "calibration_log.txt")
                                    if (logFile.exists()) logFile.delete()
                                    android.widget.Toast.makeText(context, context.getString(R.string.diag_log_cleared), android.widget.Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(stringResource(R.string.diag_clear_log), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            // 5. Unlock Challenge & Message Mode Card
            item {
                SettingsCard(
                    title = stringResource(R.string.challenge_settings),
                    iconRes = R.drawable.ic_calculate,
                ) {
                    Text(
                        text = stringResource(R.string.challenge_difficulty),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SegmentedRow(
                        options = listOf(
                            ChallengeDifficulty.EASY to stringResource(R.string.diff_easy),
                            ChallengeDifficulty.MEDIUM to stringResource(R.string.diff_medium),
                            ChallengeDifficulty.HARD to stringResource(R.string.diff_hard),
                        ),
                        selected = settings.challengeDifficulty,
                        onSelect = { viewModel.setChallengeDifficulty(it) },
                    )

                    StepperSettingRow(
                        title = stringResource(R.string.reward_reels),
                        valueText = "+${settings.mathRewardReels}",
                        onMinus = {
                            viewModel.updateSettings { it.copy(mathRewardReels = (it.mathRewardReels - 1).coerceAtLeast(1)) }
                        },
                        onPlus = {
                            runGuardedIfWeakening(true) {
                                viewModel.updateSettings { it.copy(mathRewardReels = (it.mathRewardReels + 1).coerceAtMost(30)) }
                            }
                        },
                    )
                    StepperSettingRow(
                        title = stringResource(R.string.reward_minutes),
                        valueText = "+${settings.mathRewardMinutes}m",
                        onMinus = {
                            viewModel.updateSettings { it.copy(mathRewardMinutes = (it.mathRewardMinutes - 1).coerceAtLeast(1)) }
                        },
                        onPlus = {
                            runGuardedIfWeakening(true) {
                                viewModel.updateSettings { it.copy(mathRewardMinutes = (it.mathRewardMinutes + 1).coerceAtMost(30)) }
                            }
                        },
                    )
                    StepperSettingRow(
                        title = stringResource(R.string.max_extensions),
                        valueText = settings.maxExtensionsPerDay.toString(),
                        onMinus = {
                            viewModel.updateSettings { it.copy(maxExtensionsPerDay = (it.maxExtensionsPerDay - 1).coerceAtLeast(1)) }
                        },
                        onPlus = {
                            runGuardedIfWeakening(true) {
                                viewModel.updateSettings { it.copy(maxExtensionsPerDay = (it.maxExtensionsPerDay + 1).coerceAtMost(20)) }
                            }
                        },
                    )

                    Text(
                        text = stringResource(R.string.chat_pass_duration),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SegmentedRow(
                        options = listOf(5 to "5m", 10 to "10m", 15 to "15m"),
                        selected = settings.chatPassDurationMinutes,
                        onSelect = { mins ->
                            runGuardedIfWeakening(mins > settings.chatPassDurationMinutes) {
                                viewModel.updateSettings { it.copy(chatPassDurationMinutes = mins) }
                            }
                        },
                    )

                    StepperSettingRow(
                        title = stringResource(R.string.max_chat_passes),
                        valueText = settings.maxChatPassesPerDay.toString(),
                        onMinus = {
                            viewModel.updateSettings { it.copy(maxChatPassesPerDay = (it.maxChatPassesPerDay - 1).coerceAtLeast(1)) }
                        },
                        onPlus = {
                            runGuardedIfWeakening(true) {
                                viewModel.updateSettings { it.copy(maxChatPassesPerDay = (it.maxChatPassesPerDay + 1).coerceAtMost(10)) }
                            }
                        },
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    ToggleRow(
                        title = stringResource(R.string.settings_lock),
                        subtitle = stringResource(R.string.settings_lock_desc),
                        checked = settings.settingsLockEnabled,
                        onCheckedChange = { next ->
                            runGuardedIfWeakening(!next) {
                                viewModel.updateSettings { it.copy(settingsLockEnabled = next) }
                            }
                        },
                        testTag = "settings_lock_switch",
                    )
                }
            }

            // 6. Reminders & Nudges Card
            item {
                SettingsCard(title = stringResource(R.string.reminders_nudges)) {
                    ToggleRow(
                        title = stringResource(R.string.notify_50),
                        subtitle = null,
                        checked = settings.notifyAt50,
                        onCheckedChange = { v -> viewModel.updateSettings { it.copy(notifyAt50 = v) } },
                    )
                    ToggleRow(
                        title = stringResource(R.string.notify_80),
                        subtitle = null,
                        checked = settings.notifyAt80,
                        onCheckedChange = { v -> viewModel.updateSettings { it.copy(notifyAt80 = v) } },
                    )
                    ToggleRow(
                        title = stringResource(R.string.notify_100),
                        subtitle = null,
                        checked = settings.notifyAt100,
                        onCheckedChange = { v -> viewModel.updateSettings { it.copy(notifyAt100 = v) } },
                    )
                    StepperSettingRow(
                        title = stringResource(R.string.nudge_every),
                        valueText = if (settings.nudgeEveryNReels == 0) "Off" else "${settings.nudgeEveryNReels}",
                        onMinus = {
                            viewModel.updateSettings { it.copy(nudgeEveryNReels = (it.nudgeEveryNReels - 5).coerceAtLeast(0)) }
                        },
                        onPlus = {
                            viewModel.updateSettings { it.copy(nudgeEveryNReels = (it.nudgeEveryNReels + 5).coerceAtMost(50)) }
                        },
                    )
                }
            }

            // 7. Theme & Appearance Card
            item {
                SettingsCard(
                    title = stringResource(R.string.theme_appearance),
                    iconRes = R.drawable.ic_palette,
                ) {
                    val modes = listOf(
                        ThemeMode.SYSTEM to stringResource(R.string.theme_system),
                        ThemeMode.DARK to stringResource(R.string.theme_dark),
                        ThemeMode.LIGHT to stringResource(R.string.theme_light),
                        ThemeMode.AMOLED to stringResource(R.string.theme_amoled),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        modes.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                pair.forEach { (mode, label) ->
                                    val selected = settings.themeMode == mode
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(52.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { viewModel.setThemeMode(mode) },
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                        ),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                            )
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    val systemInDark = isSystemInDarkTheme()
                    val isResolvedDark = when (settings.themeMode) {
                        ThemeMode.SYSTEM -> systemInDark
                        ThemeMode.DARK, ThemeMode.AMOLED -> true
                        ThemeMode.LIGHT -> false
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AccentPalette.entries.forEach { palette ->
                            val selected = settings.accentPalette == palette
                            val realColor = accentFor(palette, isResolvedDark)
                            val checkTint = onPrimaryFor(realColor)
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(realColor)
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline,
                                        shape = CircleShape,
                                    )
                                    .clickable { viewModel.setAccentPalette(palette) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = palette.label,
                                        tint = checkTint,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    ToggleRow(
                        title = stringResource(R.string.reduce_effects),
                        subtitle = stringResource(R.string.reduce_effects_desc),
                        checked = settings.reduceEffects,
                        onCheckedChange = { v -> viewModel.updateSettings { it.copy(reduceEffects = v) } },
                    )
                }
            }

            // 8. Language Card
            item {
                SettingsCard(
                    title = stringResource(R.string.language_section),
                    iconRes = R.drawable.ic_language,
                ) {
                    SegmentedRow(
                        options = listOf(
                            AppLanguage.AUTO to "Auto",
                            AppLanguage.BENGALI to "বাংলা",
                            AppLanguage.ENGLISH to "English",
                        ),
                        selected = settings.language,
                        onSelect = { viewModel.setLanguage(it) },
                    )
                }
            }

            // 9. Data, Backup & Privacy Card
            item {
                SettingsCard(
                    title = stringResource(R.string.data_privacy),
                    iconRes = R.drawable.ic_backup,
                ) {
                    OutlinedButton(
                        onClick = onOpenPrivacy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_privacy_btn"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_shield),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.how_it_works_privacy))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { exportLauncher.launch("reelguard_backup.json") },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.export_backup),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.import_backup),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    }

                    Button(
                        onClick = {
                            runGuardedIfWeakening(true) {
                                showResetConfirm = true
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ext.danger.copy(alpha = 0.16f),
                            contentColor = ext.danger,
                        ),
                    ) {
                        Icon(imageVector = Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.reset_all_data))
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    iconRes: Int? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (iconRes != null) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(iconRes),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            content()
        }
    }
}

@Composable
private fun PermissionRow(
    label: String,
    granted: Boolean,
    onFix: () -> Unit,
) {
    val ext = LocalReelGuardColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (granted) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
            ) {
                Text(
                    text = stringResource(R.string.perm_ok),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        } else {
            Button(
                onClick = onFix,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ext.warning,
                    contentColor = MaterialTheme.colorScheme.onTertiary,
                ),
            ) {
                Text(
                    text = stringResource(R.string.fix_btn),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun <T> SegmentedRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        )
                        .clickable { onSelect(value) }
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
        )
    }
}

@Composable
private fun StepperPill(
    label: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        ) {
            IconButton(onClick = onMinus, modifier = Modifier.size(34.dp)) {
                Text(
                    text = "−",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
            IconButton(onClick = onPlus, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Increase",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun StepperSettingRow(
    title: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        StepperPill(label = valueText, onMinus = onMinus, onPlus = onPlus)
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = SpaceGroteskFontFamily),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
            ),
        )
    }
}

@Composable
private fun PerAppLimitDialog(
    spec: AppConfig.MonitoredAppSpec,
    isBengali: Boolean,
    currentReels: Int,
    currentMinutes: Int,
    onDismiss: () -> Unit,
    onSave: (Int, Int) -> Unit,
) {
    var reels by remember { mutableIntStateOf(currentReels) }
    var minutes by remember { mutableIntStateOf(currentMinutes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isBengali) spec.displayNameBn else spec.displayName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                StepperSettingRow(
                    title = stringResource(R.string.daily_reel_limit),
                    valueText = reels.toString(),
                    onMinus = { reels = (reels - 5).coerceAtLeast(5) },
                    onPlus = { reels = (reels + 5).coerceAtMost(200) },
                )
                StepperSettingRow(
                    title = stringResource(R.string.daily_time_limit),
                    valueText = "${minutes}m",
                    onMinus = { minutes = (minutes - 5).coerceAtLeast(5) },
                    onPlus = { minutes = (minutes + 5).coerceAtMost(180) },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(reels, minutes) }) {
                Text(stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
