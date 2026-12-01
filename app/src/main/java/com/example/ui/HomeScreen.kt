package com.example.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AppConfig
import com.example.domain.AppLanguage
import com.example.domain.AppUsageCount
import com.example.domain.LimitEngine
import com.example.domain.LimitMode
import com.example.domain.ThresholdColorZone
import com.example.ui.theme.LocalReelGuardColors
import com.example.ui.theme.SpaceGroteskFontFamily
import java.util.Calendar

@Composable
fun HomeScreen(
    uiState: MainUiState,
    onToggleProtection: (Boolean) -> Unit,
    onSelectDailyReelLimit: (Int) -> Unit,
    onSelectDailyTimeLimit: (Int) -> Unit,
    onStartChatPass: () -> Unit,
    onEndChatPass: () -> Unit,
) {
    val context = LocalContext.current
    val runtime = uiState.runtime
    val settings = runtime.settings
    val budget = runtime.budget
    val progress = uiState.progress
    val ext = LocalReelGuardColors.current

    var pendingProtectedAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showCustomLimitDialog by remember { mutableStateOf(false) }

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

    if (showCustomLimitDialog) {
        val isTimeOnly = settings.limitMode == LimitMode.TIME_ONLY
        CustomPlanLimitDialog(
            isTimeMode = isTimeOnly,
            currentValue = if (isTimeOnly) settings.dailyTimeLimitMinutes else settings.dailyReelLimit,
            onDismiss = { showCustomLimitDialog = false },
            onConfirm = { newValue ->
                showCustomLimitDialog = false
                if (isTimeOnly) {
                    runGuardedIfWeakening(newValue > settings.dailyTimeLimitMinutes) {
                        onSelectDailyTimeLimit(newValue)
                    }
                } else {
                    runGuardedIfWeakening(newValue > settings.dailyReelLimit) {
                        onSelectDailyReelLimit(newValue)
                    }
                }
            },
        )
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
            // Greeting Row
            item {
                Text(
                    text = greetingText(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Unmonitored Active App Banner
            val currentFgPkg = runtime.currentForegroundPackage
            val unmonitoredSpec = if (currentFgPkg != null && currentFgPkg in AppConfig.allMonitoredPackages && currentFgPkg !in settings.enabledPackages) {
                AppConfig.findByPackage(currentFgPkg)
            } else null

            if (unmonitoredSpec != null) {
                item {
                    PermissionWarningBanner(
                        message = stringResource(R.string.unmonitored_banner, unmonitoredSpec.displayName),
                        onFix = { },
                    )
                }
            }

            // Missing Permission Banners
            if (!runtime.isAccessibilityEnabled) {
                item {
                    PermissionWarningBanner(
                        message = stringResource(R.string.missing_accessibility_banner),
                        onFix = { IntentHelpers.openAccessibilitySettings(context) },
                    )
                }
            }
            if (!runtime.isNotificationsGranted) {
                item {
                    PermissionWarningBanner(
                        message = stringResource(R.string.missing_notif_banner),
                        onFix = { IntentHelpers.openNotificationSettings(context) },
                    )
                }
            }

            // Protection Status Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_shield),
                                    contentDescription = null,
                                    tint = if (settings.protectionEnabled) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = if (settings.protectionEnabled) {
                                            stringResource(R.string.protection_active)
                                        } else {
                                            stringResource(R.string.protection_paused)
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (settings.protectionEnabled) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary),
                                        )
                                    }
                                }
                                Text(
                                    text = if (settings.protectionEnabled) {
                                        stringResource(R.string.protection_active_desc)
                                    } else {
                                        stringResource(R.string.protection_paused_desc)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Switch(
                            checked = settings.protectionEnabled,
                            onCheckedChange = { checked ->
                                runGuardedIfWeakening(!checked) {
                                    onToggleProtection(checked)
                                }
                            },
                            colors = androidx.compose.material3.SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            ),
                            modifier = Modifier.testTag("home_protection_switch"),
                        )
                    }
                }
            }

            // Hero Animated Circular Progress Ring Card
            item {
                HeroProgressRingCard(
                    reelsUsed = progress.reelsUsed,
                    reelLimit = progress.reelLimit,
                    secondsUsed = progress.secondsUsed,
                    timeLimitSeconds = progress.timeLimitSeconds,
                    ratio = progress.ratio,
                    percent = progress.percent,
                    zone = progress.zone,
                    limitMode = settings.limitMode,
                    protectionEnabled = settings.protectionEnabled,
                )
            }

            // Today's Target Plan Chips
            item {
                val isTimeOnly = settings.limitMode == LimitMode.TIME_ONLY
                val presets = if (isTimeOnly) listOf(15, 30, 45, 60) else listOf(10, 20, 30, 50)
                val currentBase = if (isTimeOnly) settings.dailyTimeLimitMinutes else settings.dailyReelLimit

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
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.todays_target_plan),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (isTimeOnly) {
                                        stringResource(R.string.plan_time_prompt, currentBase)
                                    } else {
                                        stringResource(R.string.plan_chip_prompt, currentBase)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                onClick = { showCustomLimitDialog = true },
                                modifier = Modifier.testTag("home_custom_plan_btn"),
                            ) {
                                Text(
                                    text = stringResource(R.string.custom_rule),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            presets.forEach { preset ->
                                val isSelected = preset == currentBase
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            if (isTimeOnly) {
                                                runGuardedIfWeakening(preset > settings.dailyTimeLimitMinutes) {
                                                    onSelectDailyTimeLimit(preset)
                                                }
                                            } else {
                                                runGuardedIfWeakening(preset > settings.dailyReelLimit) {
                                                    onSelectDailyReelLimit(preset)
                                                }
                                            }
                                        }
                                        .testTag("plan_chip_$preset"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outline
                                        },
                                    ),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(
                                            text = preset.toString(),
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                fontFamily = SpaceGroteskFontFamily,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                        )
                                        Text(
                                            text = if (isTimeOnly) {
                                                stringResource(R.string.mins_unit)
                                            } else {
                                                stringResource(R.string.reels_unit)
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Start Chat Pass Quick Action
            item {
                val canStart = LimitEngine.canStartChatPass(budget, settings, System.currentTimeMillis())
                if (uiState.chatPassActive) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = CircleShape,
                        color = ext.sky.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, ext.sky),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_chat),
                                    contentDescription = null,
                                    tint = ext.sky,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = stringResource(
                                        R.string.chat_pass_running,
                                        LimitEngine.formatDurationMmSs(uiState.chatPassRemainingSeconds),
                                    ),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = SpaceGroteskFontFamily,
                                    ),
                                    color = ext.sky,
                                )
                            }
                            TextButton(onClick = onEndChatPass) {
                                Text(
                                    text = stringResource(R.string.stop_chat_pass),
                                    color = ext.danger,
                                )
                            }
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = onStartChatPass,
                        enabled = canStart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("home_chat_pass_btn"),
                        shape = CircleShape,
                        border = BorderStroke(
                            1.dp,
                            if (canStart) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        ),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_timer),
                            contentDescription = null,
                            tint = if (canStart) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (canStart) {
                                stringResource(R.string.start_chat_pass, settings.chatPassDurationMinutes)
                            } else {
                                stringResource(
                                    R.string.message_mode_exhausted,
                                    budget.chatPassesUsedToday,
                                    settings.maxChatPassesPerDay,
                                )
                            },
                            color = if (canStart) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            // Today's App Breakdown
            item {
                val isBengali = settings.language == AppLanguage.BENGALI
                val groupedTotals = remember(budget.perAppUsage, settings.enabledPackages) {
                    AppConfig.AppGroup.entries.map { group ->
                        val pkgs = AppConfig.monitoredApps.filter { it.group == group }
                        val anyEnabled = pkgs.any { it.packageName in settings.enabledPackages }
                        val usage = pkgs.fold(AppUsageCount()) { acc, spec ->
                            val u = budget.perAppUsage[spec.packageName] ?: AppUsageCount()
                            AppUsageCount(acc.reels + u.reels, acc.seconds + u.seconds)
                        }
                        Triple(group, anyEnabled, usage)
                    }
                }
                val totalReels = budget.totalReels.coerceAtLeast(1)

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.todays_app_breakdown),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = stringResource(R.string.apps_monitored_count, settings.enabledPackages.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        groupedTotals.forEachIndexed { idx, (group, enabled, usage) ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    AppGroupIcon(group = group, size = 36.dp)
                                    Column {
                                        Text(
                                            text = if (isBengali) group.displayNameBn else group.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (enabled) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                        Text(
                                            text = "${usage.reels} ${stringResource(R.string.reels_unit)} · ${LimitEngine.formatDurationMmSs(usage.seconds)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                val sharePct = if (budget.totalReels > 0) {
                                    ((usage.reels * 100f) / totalReels).toInt()
                                } else {
                                    0
                                }
                                Text(
                                    text = "$sharePct%",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun HeroProgressRingCard(
    reelsUsed: Int,
    reelLimit: Int,
    secondsUsed: Int,
    timeLimitSeconds: Int,
    ratio: Float,
    percent: Int,
    zone: ThresholdColorZone,
    limitMode: LimitMode,
    protectionEnabled: Boolean = true,
) {
    val ext = LocalReelGuardColors.current
    val ringColor = when (zone) {
        ThresholdColorZone.RED -> ext.danger
        ThresholdColorZone.AMBER -> ext.warning
        ThresholdColorZone.MINT -> ext.accent
    }
    val trackColor = MaterialTheme.colorScheme.outline
    val animatedSweep by animateFloatAsState(
        targetValue = ratio.coerceIn(0f, 1f) * 360f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "hero_ring_sweep",
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (protectionEnabled) 1.0f else 0.5f),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier.size(216.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(196.dp)) {
                    val strokePx = 10.dp.toPx()
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = animatedSweep,
                        useCenter = false,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (limitMode == LimitMode.TIME_ONLY) {
                            "${secondsUsed / 60}"
                        } else {
                            reelsUsed.toString()
                        },
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = if (limitMode == LimitMode.TIME_ONLY) {
                            stringResource(R.string.target_time_label, timeLimitSeconds / 60)
                        } else {
                            stringResource(R.string.target_reels_label, reelLimit)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_timer),
                                contentDescription = null,
                                tint = ringColor,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "${LimitEngine.formatDurationMmSs(secondsUsed)} / ${timeLimitSeconds / 60}m",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = SpaceGroteskFontFamily,
                                ),
                                color = ringColor,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(ringColor),
                    )
                    Text(
                        text = when (zone) {
                            ThresholdColorZone.RED -> stringResource(R.string.limit_reached_status)
                            ThresholdColorZone.AMBER -> stringResource(R.string.approaching_limit)
                            ThresholdColorZone.MINT -> stringResource(R.string.within_safe_limits)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = stringResource(R.string.percent_consumed, percent),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = ringColor,
                )
            }
        }
    }
}

@Composable
private fun PermissionWarningBanner(
    message: String,
    onFix: () -> Unit,
) {
    val ext = LocalReelGuardColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = ext.warning.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, ext.warning.copy(alpha = 0.55f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = ext.warning,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = onFix,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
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
private fun CustomPlanLimitDialog(
    isTimeMode: Boolean,
    currentValue: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var text by remember { mutableStateOf(currentValue.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isTimeMode) {
                    stringResource(R.string.daily_time_limit)
                } else {
                    stringResource(R.string.daily_reel_limit)
                },
            )
        },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter { ch -> ch.isDigit() } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                suffix = {
                    Text(
                        text = if (isTimeMode) {
                            stringResource(R.string.mins_unit)
                        } else {
                            stringResource(R.string.reels_unit)
                        },
                    )
                },
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val value = text.toIntOrNull()?.coerceIn(1, 500) ?: currentValue
                    onConfirm(value)
                },
            ) {
                Text(text = stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun greetingText(): String {
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    return when (hour) {
        in 5..11 -> stringResource(R.string.greeting_morning)
        in 12..16 -> stringResource(R.string.greeting_afternoon)
        in 17..20 -> stringResource(R.string.greeting_evening)
        else -> stringResource(R.string.greeting_night)
    }
}
