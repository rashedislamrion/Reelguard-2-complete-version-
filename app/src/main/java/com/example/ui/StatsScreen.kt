package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AppConfig
import com.example.domain.AppLanguage
import com.example.domain.AppUsageCount
import com.example.domain.LimitEngine
import com.example.domain.LimitMode
import com.example.ui.theme.LocalReelGuardColors
import com.example.ui.theme.SpaceGroteskFontFamily
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private data class ChartBarPoint(
    val dayKey: String,
    val shortLabel: String,
    val fullDayName: String,
    val reels: Int,
    val minutes: Int,
)

@Composable
fun StatsScreen(uiState: MainUiState) {
    val runtime = uiState.runtime
    val settings = runtime.settings
    val budget = runtime.budget
    val ext = LocalReelGuardColors.current
    val isTimeOnly = settings.limitMode == LimitMode.TIME_ONLY
    val locale = remember(settings.language) { LocaleHelper.resolveLocale(settings.language) }

    val last7Points = remember(uiState.history90Days, budget.logicalDayKey, budget.totalReels, budget.totalSeconds, settings.language) {
        val byKey = uiState.history90Days.associateBy { it.dayKey }
        val todayDate = runCatching {
            if (budget.logicalDayKey.isNotBlank()) LocalDate.parse(budget.logicalDayKey) else LocalDate.now()
        }.getOrDefault(LocalDate.now())

        (6 downTo 0).map { offset ->
            val date = todayDate.minusDays(offset.toLong())
            val key = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
            val saved = byKey[key]
            val reels = if (key == budget.logicalDayKey) maxOf(budget.totalReels, saved?.totalReels ?: 0) else saved?.totalReels ?: 0
            val seconds = if (key == budget.logicalDayKey) maxOf(budget.totalSeconds, saved?.totalSeconds ?: 0) else saved?.totalSeconds ?: 0
            ChartBarPoint(
                dayKey = key,
                shortLabel = date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
                fullDayName = date.dayOfWeek.getDisplayName(TextStyle.FULL, locale),
                reels = reels,
                minutes = seconds / 60,
            )
        }
    }

    val limitValue = if (isTimeOnly) settings.dailyTimeLimitMinutes else settings.dailyReelLimit
    val values = last7Points.map { if (isTimeOnly) it.minutes else it.reels }
    val weeklyTotal = values.sum()
    val dailyAvg = weeklyTotal / 7.0
    val safeDaysCount = values.count { it <= limitValue }
    val bestPoint = last7Points.minByOrNull { if (isTimeOnly) it.minutes else it.reels }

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
                        text = stringResource(R.string.usage_analytics),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.stats_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Custom 7-Day Canvas Bar Chart Card
            item {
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
                                    text = stringResource(R.string.daily_reel_count),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.daily_limit_tag, limitValue),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.warning,
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary),
                                    )
                                    Text(
                                        text = stringResource(R.string.safe_pace),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        // Values row above bars
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            last7Points.forEach { pt ->
                                val v = if (isTimeOnly) pt.minutes else pt.reels
                                val over = v > limitValue
                                Text(
                                    text = v.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = if (over) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (over) ext.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        // Custom Compose Canvas Bars + Dashed Limit Line
                        val maxVal = maxOf(limitValue, values.maxOrNull() ?: 0, 1) * 1.15f
                        val mintColor = MaterialTheme.colorScheme.primary
                        val dangerColor = ext.danger
                        val warningColor = ext.warning
                        val axisColor = MaterialTheme.colorScheme.outline

                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(156.dp),
                        ) {
                            val barSlotW = size.width / 7f
                            val barW = (barSlotW * 0.52f).coerceAtMost(28.dp.toPx())
                            val chartBottom = size.height - 2.dp.toPx()

                            // Baseline
                            drawLine(
                                color = axisColor,
                                start = Offset(0f, chartBottom),
                                end = Offset(size.width, chartBottom),
                                strokeWidth = 1.dp.toPx(),
                            )

                            // Dashed Daily Limit Line
                            val limitY = chartBottom - ((limitValue / maxVal) * (chartBottom - 8.dp.toPx()))
                            drawLine(
                                color = warningColor.copy(alpha = 0.8f),
                                start = Offset(0f, limitY),
                                end = Offset(size.width, limitY),
                                strokeWidth = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                            )

                            // 7 Bars
                            values.forEachIndexed { idx, v ->
                                val ratio = (v / maxVal).coerceIn(0f, 1f)
                                val barHeight = (ratio * (chartBottom - 8.dp.toPx())).coerceAtLeast(if (v > 0) 6.dp.toPx() else 2.dp.toPx())
                                val left = (idx * barSlotW) + (barSlotW - barW) / 2f
                                val top = chartBottom - barHeight
                                val barColor = if (v > limitValue) dangerColor else mintColor
                                drawRoundRect(
                                    color = barColor,
                                    topLeft = Offset(left, top),
                                    size = Size(barW, barHeight),
                                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                                )
                            }
                        }

                        // Day Labels Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            last7Points.forEach { pt ->
                                val v = if (isTimeOnly) pt.minutes else pt.reels
                                val over = v > limitValue
                                Text(
                                    text = pt.shortLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (over) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (over) ext.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.days_safe_summary, safeDaysCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = if (weeklyTotal == 0) stringResource(R.string.no_data_yet) else "${weeklyTotal} total",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // 2x2 Metrics Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MetricCard(
                            modifier = Modifier.weight(1f),
                            label = stringResource(R.string.weekly_total),
                            value = weeklyTotal.toString(),
                            subtitle = if (isTimeOnly) stringResource(R.string.mins_unit) else stringResource(R.string.reels_unit),
                        )
                        MetricCard(
                            modifier = Modifier.weight(1f),
                            label = stringResource(R.string.daily_average),
                            value = String.format(Locale.US, "%.1f", dailyAvg),
                            subtitle = stringResource(R.string.reels_per_day),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MetricCard(
                            modifier = Modifier.weight(1f),
                            label = stringResource(R.string.best_day),
                            value = bestPoint?.fullDayName ?: "—",
                            subtitle = bestPoint?.let {
                                "${if (isTimeOnly) it.minutes else it.reels} ${if (isTimeOnly) stringResource(R.string.mins_unit) else stringResource(R.string.reels_unit)}"
                            } ?: "",
                            accentIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp),
                                )
                            },
                        )
                        MetricCard(
                            modifier = Modifier.weight(1f),
                            label = stringResource(R.string.current_streak),
                            value = stringResource(R.string.days_unit, budget.currentStreak),
                            subtitle = "${budget.pointsBalance} pts",
                        )
                    }
                }
            }

            // Today's Per-App Breakdown Bars
            item {
                val isBengali = settings.language == AppLanguage.BENGALI
                val grouped = remember(budget.perAppUsage) {
                    AppConfig.AppGroup.entries.map { group ->
                        val pkgs = AppConfig.monitoredApps.filter { it.group == group }
                        val usage = pkgs.fold(AppUsageCount()) { acc, spec ->
                            val u = budget.perAppUsage[spec.packageName] ?: AppUsageCount()
                            AppUsageCount(acc.reels + u.reels, acc.seconds + u.seconds)
                        }
                        group to usage
                    }
                }
                val denom = maxOf(budget.totalReels, 1)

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
                        Text(
                            text = stringResource(R.string.todays_app_breakdown),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        grouped.forEach { (group, usage) ->
                            val fraction = (usage.reels.toFloat() / denom.toFloat()).coerceIn(0f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    AppGroupIcon(group = group, size = 36.dp)
                                    Text(
                                        text = if (isBengali) group.displayNameBn else group.displayName,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                    Text(
                                        text = "${usage.reels} ${stringResource(R.string.reels_unit)} · ${LimitEngine.formatDurationMmSs(usage.seconds)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = SpaceGroteskFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(fraction)
                                            .height(6.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 90-Day Local History Zero-Knowledge Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.8f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.zero_knowledge_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.zero_knowledge_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun MetricCard(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    subtitle: String,
    accentIcon: (@Composable () -> Unit)? = null,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                accentIcon?.invoke()
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
