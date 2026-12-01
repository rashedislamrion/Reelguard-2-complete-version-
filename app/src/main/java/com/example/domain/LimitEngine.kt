package com.example.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure Kotlin business rules engine for ReelGuard.
 * Deterministic and unit-testable with zero Android framework dependencies.
 */
object LimitEngine {

    const val REEL_DEBOUNCE_MS = 700L
    const val POINTS_PER_UNDER_LIMIT_DAY = 10
    const val STREAK_BONUS_POINTS = 20
    const val STREAK_BONUS_INTERVAL = 3
    const val POINTS_COST_PER_UNLOCK = 10
    const val MAX_HISTORY_DAYS = 90

    private val DAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun computeLogicalDayKey(
        epochMillis: Long,
        resetHour: Int,
        resetMinute: Int,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val clampedHour = resetHour.coerceIn(0, 23)
        val clampedMinute = resetMinute.coerceIn(0, 59)
        val ldt: LocalDateTime = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDateTime()
        val minutesIntoDay = ldt.hour * 60 + ldt.minute
        val resetMinutes = clampedHour * 60 + clampedMinute
        val logicalDate: LocalDate = if (minutesIntoDay < resetMinutes) {
            ldt.toLocalDate().minusDays(1)
        } else {
            ldt.toLocalDate()
        }
        return logicalDate.format(DAY_FORMATTER)
    }

    data class RolloverResult(
        val newState: DailyBudgetState,
        val rolledOverFromDay: String?,
        val pointsEarned: Int,
        val closedDayWasUnderLimit: Boolean,
    )

    /**
     * Checks whether the logical day has rolled over and applies end-of-day points & streak updates.
     */
    fun evaluateRollover(
        state: DailyBudgetState,
        settings: AppSettings,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): RolloverResult {
        val todayKey = computeLogicalDayKey(nowMillis, settings.resetHour, settings.resetMinute, zoneId)
        if (state.logicalDayKey.isBlank()) {
            return RolloverResult(
                newState = state.copy(
                    logicalDayKey = todayKey,
                    protectionActiveToday = settings.protectionEnabled,
                ),
                rolledOverFromDay = null,
                pointsEarned = 0,
                closedDayWasUnderLimit = false,
            )
        }
        if (state.logicalDayKey == todayKey) {
            return RolloverResult(
                newState = state,
                rolledOverFromDay = null,
                pointsEarned = 0,
                closedDayWasUnderLimit = false,
            )
        }

        val startDate = runCatching { LocalDate.parse(state.logicalDayKey) }.getOrNull()
        val endDate = runCatching { LocalDate.parse(todayKey) }.getOrNull()

        var currentStreak = state.currentStreak
        var bestStreak = state.bestStreak
        var totalEarned = 0
        var firstDayWasUnderLimit = false

        if (startDate != null && endDate != null && endDate.isAfter(startDate)) {
            var curr = startDate
            while (curr != null && curr.isBefore(endDate)) {
                val isFirstDay = (curr == startDate)
                val dayFinishedUnderLimit = if (isFirstDay) {
                    val snap = computeProgress(state, settings, packageName = null, nowMillis = nowMillis)
                    val anyAppLocked = if (settings.perAppOverrideEnabled) {
                        settings.enabledPackages.any { pkg -> isAppLocked(state, settings, pkg, nowMillis) }
                    } else false
                    !snap.isLocked && !anyAppLocked && state.extensionsUsedToday == 0 && state.protectionActiveToday
                } else {
                    false
                }

                if (isFirstDay) {
                    firstDayWasUnderLimit = dayFinishedUnderLimit
                }

                if (dayFinishedUnderLimit) {
                    currentStreak += 1
                    totalEarned += POINTS_PER_UNDER_LIMIT_DAY
                    if (currentStreak > 0 && currentStreak % STREAK_BONUS_INTERVAL == 0) {
                        totalEarned += STREAK_BONUS_POINTS
                    }
                } else {
                    currentStreak = 0
                }
                bestStreak = max(bestStreak, currentStreak)
                curr = curr.plusDays(1)
            }
        } else {
            val snap = computeProgress(state, settings, packageName = null, nowMillis = nowMillis)
            firstDayWasUnderLimit = !snap.isLocked && state.extensionsUsedToday == 0 && state.protectionActiveToday
            if (firstDayWasUnderLimit) {
                currentStreak += 1
                totalEarned += POINTS_PER_UNDER_LIMIT_DAY
                if (currentStreak > 0 && currentStreak % STREAK_BONUS_INTERVAL == 0) {
                    totalEarned += STREAK_BONUS_POINTS
                }
            } else {
                currentStreak = 0
            }
            bestStreak = max(bestStreak, currentStreak)
        }

        val rolledState = DailyBudgetState(
            logicalDayKey = todayKey,
            totalReels = 0,
            totalSeconds = 0,
            perAppUsage = emptyMap(),
            bonusReelsToday = 0,
            bonusSecondsToday = 0,
            extensionsUsedToday = 0,
            chatPassesUsedToday = 0,
            chatPassEndsAtMillis = 0L,
            pointsBalance = state.pointsBalance + totalEarned,
            currentStreak = currentStreak,
            bestStreak = bestStreak,
            lastReelCountedAtMillis = 0L,
            notifiedThresholdsToday = emptySet(),
            protectionActiveToday = settings.protectionEnabled,
        )
        return RolloverResult(
            newState = rolledState,
            rolledOverFromDay = state.logicalDayKey,
            pointsEarned = totalEarned,
            closedDayWasUnderLimit = firstDayWasUnderLimit,
        )
    }

    fun isChatPassActive(state: DailyBudgetState, nowMillis: Long): Boolean =
        state.chatPassEndsAtMillis > nowMillis

    fun chatPassRemainingSeconds(state: DailyBudgetState, nowMillis: Long): Int {
        val diffMs = state.chatPassEndsAtMillis - nowMillis
        return if (diffMs <= 0L) 0 else ((diffMs + 999L) / 1000L).toInt()
    }

    fun effectiveReelLimit(
        state: DailyBudgetState,
        settings: AppSettings,
        packageName: String? = null,
    ): Int {
        val base = if (settings.perAppOverrideEnabled && packageName != null) {
            settings.perAppReelLimits[packageName] ?: settings.dailyReelLimit
        } else {
            settings.dailyReelLimit
        }
        return (base.coerceAtLeast(1)) + state.bonusReelsToday.coerceAtLeast(0)
    }

    fun effectiveTimeLimitSeconds(
        state: DailyBudgetState,
        settings: AppSettings,
        packageName: String? = null,
    ): Int {
        val baseMinutes = if (settings.perAppOverrideEnabled && packageName != null) {
            settings.perAppTimeLimitsMinutes[packageName] ?: settings.dailyTimeLimitMinutes
        } else {
            settings.dailyTimeLimitMinutes
        }
        return (baseMinutes.coerceAtLeast(1) * 60) + state.bonusSecondsToday.coerceAtLeast(0)
    }

    fun computeProgress(
        state: DailyBudgetState,
        settings: AppSettings,
        packageName: String? = null,
        nowMillis: Long = System.currentTimeMillis(),
    ): ProgressSnapshot {
        val usePerApp = settings.perAppOverrideEnabled && packageName != null
        val appUsage = if (usePerApp) state.perAppUsage[packageName] ?: AppUsageCount() else null

        val reelsUsed = appUsage?.reels ?: state.totalReels
        val secondsUsed = appUsage?.seconds ?: state.totalSeconds
        val reelLimit = effectiveReelLimit(state, settings, packageName)
        val timeLimitSeconds = effectiveTimeLimitSeconds(state, settings, packageName)

        val reelRatio = reelsUsed.toFloat() / reelLimit.toFloat().coerceAtLeast(1f)
        val timeRatio = secondsUsed.toFloat() / timeLimitSeconds.toFloat().coerceAtLeast(1f)

        val effectiveRatio = when (settings.limitMode) {
            LimitMode.REEL_COUNT -> reelRatio
            LimitMode.TIME_ONLY -> timeRatio
            LimitMode.BOTH -> max(reelRatio, timeRatio)
        }

        val locked = when (settings.limitMode) {
            LimitMode.REEL_COUNT -> reelsUsed >= reelLimit
            LimitMode.TIME_ONLY -> secondsUsed >= timeLimitSeconds
            LimitMode.BOTH -> reelsUsed >= reelLimit || secondsUsed >= timeLimitSeconds
        }

        val percent = (effectiveRatio * 100f).roundToInt().coerceAtLeast(0)
        val zone = when {
            locked || percent >= 100 -> ThresholdColorZone.RED
            percent >= 70 -> ThresholdColorZone.AMBER
            else -> ThresholdColorZone.MINT
        }

        return ProgressSnapshot(
            reelsUsed = reelsUsed,
            reelLimit = reelLimit,
            secondsUsed = secondsUsed,
            timeLimitSeconds = timeLimitSeconds,
            ratio = effectiveRatio.coerceIn(0f, 1.5f),
            percent = min(percent, 100),
            zone = zone,
            isLocked = locked,
            remainingReels = (reelLimit - reelsUsed).coerceAtLeast(0),
            remainingSeconds = (timeLimitSeconds - secondsUsed).coerceAtLeast(0),
        )
    }

    fun isAppLocked(
        state: DailyBudgetState,
        settings: AppSettings,
        packageName: String,
        nowMillis: Long,
    ): Boolean {
        if (!settings.protectionEnabled) return false
        if (packageName !in settings.enabledPackages) return false
        if (isChatPassActive(state, nowMillis)) return false
        return computeProgress(state, settings, packageName, nowMillis).isLocked
    }

    data class CountResult(
        val newState: DailyBudgetState,
        val counted: Boolean,
        val newlyCrossedThreshold: Int?,
    )

    /**
     * Attempts to record +1 reel watched with 700ms debounce.
     * Pauses during Message Mode (Chat Pass) or when protection is off.
     */
    fun recordReelWatched(
        state: DailyBudgetState,
        settings: AppSettings,
        packageName: String,
        nowMillis: Long,
        debounceMs: Long = REEL_DEBOUNCE_MS,
    ): CountResult {
        if (!settings.protectionEnabled) return CountResult(state, counted = false, newlyCrossedThreshold = null)
        if (packageName !in settings.enabledPackages) return CountResult(state, counted = false, newlyCrossedThreshold = null)
        if (isChatPassActive(state, nowMillis)) return CountResult(state, counted = false, newlyCrossedThreshold = null)
        if (state.lastReelCountedAtMillis > 0L && (nowMillis - state.lastReelCountedAtMillis) < debounceMs) {
            return CountResult(state, counted = false, newlyCrossedThreshold = null)
        }

        val prevSnapshot = computeProgress(state, settings, packageName, nowMillis)
        val existingApp = state.perAppUsage[packageName] ?: AppUsageCount()
        val updatedPerApp = state.perAppUsage.toMutableMap().apply {
            put(packageName, existingApp.copy(reels = existingApp.reels + 1))
        }
        var updatedState = state.copy(
            totalReels = state.totalReels + 1,
            perAppUsage = updatedPerApp,
            lastReelCountedAtMillis = nowMillis,
            protectionActiveToday = true,
        )

        val nextSnapshot = computeProgress(updatedState, settings, packageName, nowMillis)
        val crossed = detectNewlyCrossedThreshold(prevSnapshot.percent, nextSnapshot.percent, updatedState.notifiedThresholdsToday)
        if (crossed != null) {
            updatedState = updatedState.copy(
                notifiedThresholdsToday = updatedState.notifiedThresholdsToday + crossed,
            )
        }
        return CountResult(updatedState, counted = true, newlyCrossedThreshold = crossed)
    }

    /**
     * Records +1 second spent watching reels while the screen is on.
     * Pauses during Message Mode (Chat Pass).
     */
    fun recordSecondWatched(
        state: DailyBudgetState,
        settings: AppSettings,
        packageName: String,
        nowMillis: Long,
    ): CountResult {
        if (!settings.protectionEnabled) return CountResult(state, counted = false, newlyCrossedThreshold = null)
        if (packageName !in settings.enabledPackages) return CountResult(state, counted = false, newlyCrossedThreshold = null)
        if (isChatPassActive(state, nowMillis)) return CountResult(state, counted = false, newlyCrossedThreshold = null)

        val prevSnapshot = computeProgress(state, settings, packageName, nowMillis)
        val existingApp = state.perAppUsage[packageName] ?: AppUsageCount()
        val updatedPerApp = state.perAppUsage.toMutableMap().apply {
            put(packageName, existingApp.copy(seconds = existingApp.seconds + 1))
        }
        var updatedState = state.copy(
            totalSeconds = state.totalSeconds + 1,
            perAppUsage = updatedPerApp,
            protectionActiveToday = true,
        )

        val nextSnapshot = computeProgress(updatedState, settings, packageName, nowMillis)
        val crossed = detectNewlyCrossedThreshold(prevSnapshot.percent, nextSnapshot.percent, updatedState.notifiedThresholdsToday)
        if (crossed != null) {
            updatedState = updatedState.copy(
                notifiedThresholdsToday = updatedState.notifiedThresholdsToday + crossed,
            )
        }
        return CountResult(updatedState, counted = true, newlyCrossedThreshold = crossed)
    }

    fun detectNewlyCrossedThreshold(
        previousPercent: Int,
        newPercent: Int,
        alreadyNotified: Set<Int>,
    ): Int? {
        val candidates = listOf(100, 80, 50)
        for (threshold in candidates) {
            if (newPercent >= threshold && previousPercent < threshold && threshold !in alreadyNotified) {
                return threshold
            }
        }
        return null
    }

    fun shouldShowPillNudge(reelsToday: Int, nudgeEveryNReels: Int): Boolean =
        nudgeEveryNReels > 0 && reelsToday > 0 && reelsToday % nudgeEveryNReels == 0

    fun canUseMathExtension(state: DailyBudgetState, settings: AppSettings): Boolean =
        state.extensionsUsedToday < settings.maxExtensionsPerDay

    fun applyMathExtension(state: DailyBudgetState, settings: AppSettings): DailyBudgetState? {
        if (!canUseMathExtension(state, settings)) return null
        return state.copy(
            bonusReelsToday = state.bonusReelsToday + settings.mathRewardReels,
            bonusSecondsToday = state.bonusSecondsToday + (settings.mathRewardMinutes * 60),
            extensionsUsedToday = state.extensionsUsedToday + 1,
        )
    }

    fun canUsePointsExtension(state: DailyBudgetState): Boolean =
        state.pointsBalance >= POINTS_COST_PER_UNLOCK

    fun applyPointsExtension(state: DailyBudgetState, settings: AppSettings): DailyBudgetState? {
        if (!canUsePointsExtension(state)) return null
        return state.copy(
            pointsBalance = state.pointsBalance - POINTS_COST_PER_UNLOCK,
            bonusReelsToday = state.bonusReelsToday + settings.mathRewardReels,
            bonusSecondsToday = state.bonusSecondsToday + (settings.mathRewardMinutes * 60),
        )
    }

    fun canStartChatPass(state: DailyBudgetState, settings: AppSettings, nowMillis: Long): Boolean =
        !isChatPassActive(state, nowMillis) && state.chatPassesUsedToday < settings.maxChatPassesPerDay

    fun startChatPass(state: DailyBudgetState, settings: AppSettings, nowMillis: Long): DailyBudgetState? {
        if (!canStartChatPass(state, settings, nowMillis)) return null
        val durationMs = settings.chatPassDurationMinutes.coerceIn(1, 30) * 60_000L
        return state.copy(
            chatPassesUsedToday = state.chatPassesUsedToday + 1,
            chatPassEndsAtMillis = nowMillis + durationMs,
        )
    }

    fun endChatPass(state: DailyBudgetState): DailyBudgetState =
        state.copy(chatPassEndsAtMillis = 0L)

    fun formatDurationMmSs(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val mins = safe / 60
        val secs = safe % 60
        return "%02d:%02d".format(mins, secs)
    }
}
