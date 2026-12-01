package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class LimitEngineTest {

    private val utcZone = ZoneId.of("UTC")

    private fun epochUtc(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(utcZone).toInstant().toEpochMilli()

    @Test
    fun `recordReelWatched enforces 700ms debounce and increments per-app and global totals`() {
        val settings = AppSettings(dailyReelLimit = 30)
        val initial = DailyBudgetState(logicalDayKey = "2026-11-12")
        val t0 = 10_000L

        val first = LimitEngine.recordReelWatched(initial, settings, "com.instagram.android", t0)
        assertTrue(first.counted)
        assertEquals(1, first.newState.totalReels)
        assertEquals(1, first.newState.perAppUsage["com.instagram.android"]?.reels)

        // Within 700ms -> ignored
        val debounced = LimitEngine.recordReelWatched(first.newState, settings, "com.instagram.android", t0 + 500L)
        assertFalse(debounced.counted)
        assertEquals(1, debounced.newState.totalReels)

        // At 700ms -> counted
        val second = LimitEngine.recordReelWatched(debounced.newState, settings, "com.instagram.android", t0 + 700L)
        assertTrue(second.counted)
        assertEquals(2, second.newState.totalReels)
        assertEquals(2, second.newState.perAppUsage["com.instagram.android"]?.reels)
    }

    @Test
    fun `disabled or non-monitored package is never counted`() {
        val settings = AppSettings(enabledPackages = setOf("com.instagram.android"))
        val initial = DailyBudgetState(logicalDayKey = "2026-11-12")

        val youtubeIgnored = LimitEngine.recordReelWatched(initial, settings, "com.google.android.youtube", 10_000L)
        assertFalse(youtubeIgnored.counted)
        assertEquals(0, youtubeIgnored.newState.totalReels)

        val disabledSettings = settings.copy(protectionEnabled = false)
        val paused = LimitEngine.recordReelWatched(initial, disabledSettings, "com.instagram.android", 10_000L)
        assertFalse(paused.counted)
    }

    @Test
    fun `progress thresholds transition MINT to AMBER to RED and trigger notifications once`() {
        val settings = AppSettings(limitMode = LimitMode.REEL_COUNT, dailyReelLimit = 10)
        var state = DailyBudgetState(logicalDayKey = "2026-11-12")
        val crossedThresholds = mutableListOf<Int>()

        for (i in 1..10) {
            val res = LimitEngine.recordReelWatched(state, settings, "com.facebook.katana", i * 1_000L)
            state = res.newState
            res.newlyCrossedThreshold?.let { crossedThresholds.add(it) }
        }

        assertEquals(listOf(50, 80, 100), crossedThresholds)

        val snap6 = LimitEngine.computeProgress(state.copy(totalReels = 6), settings)
        assertEquals(ThresholdColorZone.MINT, snap6.zone)
        assertFalse(snap6.isLocked)

        val snap7 = LimitEngine.computeProgress(state.copy(totalReels = 7), settings)
        assertEquals(ThresholdColorZone.AMBER, snap7.zone)
        assertFalse(snap7.isLocked)

        val snap10 = LimitEngine.computeProgress(state, settings)
        assertEquals(ThresholdColorZone.RED, snap10.zone)
        assertTrue(snap10.isLocked)
    }

    @Test
    fun `BOTH mode locks whichever limit hits first`() {
        val settings = AppSettings(
            limitMode = LimitMode.BOTH,
            dailyReelLimit = 30,
            dailyTimeLimitMinutes = 5, // 300s
        )
        val timeHitState = DailyBudgetState(logicalDayKey = "2026-11-12", totalReels = 4, totalSeconds = 300)
        val timeSnap = LimitEngine.computeProgress(timeHitState, settings)
        assertTrue(timeSnap.isLocked)
        assertEquals(ThresholdColorZone.RED, timeSnap.zone)

        val reelHitState = DailyBudgetState(logicalDayKey = "2026-11-12", totalReels = 30, totalSeconds = 90)
        val reelSnap = LimitEngine.computeProgress(reelHitState, settings)
        assertTrue(reelSnap.isLocked)
    }

    @Test
    fun `computeLogicalDayKey respects custom reset time`() {
        val beforeReset = epochUtc(2026, 11, 12, 3, 45)
        val atReset = epochUtc(2026, 11, 12, 4, 0)

        assertEquals("2026-11-11", LimitEngine.computeLogicalDayKey(beforeReset, resetHour = 4, resetMinute = 0, zoneId = utcZone))
        assertEquals("2026-11-12", LimitEngine.computeLogicalDayKey(atReset, resetHour = 4, resetMinute = 0, zoneId = utcZone))
    }

    @Test
    fun `rollover awards +10 points per under-limit day and +20 bonus every 3-day streak`() {
        val settings = AppSettings(dailyReelLimit = 30, resetHour = 0, resetMinute = 0)
        var state = DailyBudgetState(
            logicalDayKey = "2026-11-10",
            totalReels = 15,
            currentStreak = 2,
            bestStreak = 2,
            pointsBalance = 20,
            protectionActiveToday = true,
        )

        val rolloverDay3 = LimitEngine.evaluateRollover(
            state = state,
            settings = settings,
            nowMillis = epochUtc(2026, 11, 11, 0, 5),
            zoneId = utcZone,
        )
        assertEquals("2026-11-10", rolloverDay3.rolledOverFromDay)
        assertTrue(rolloverDay3.closedDayWasUnderLimit)
        // +10 daily + 20 3-day streak bonus = +30
        assertEquals(30, rolloverDay3.pointsEarned)
        assertEquals(3, rolloverDay3.newState.currentStreak)
        assertEquals(3, rolloverDay3.newState.bestStreak)
        assertEquals(50, rolloverDay3.newState.pointsBalance)
        assertEquals(0, rolloverDay3.newState.totalReels)

        // Day where user hit limit or extended resets streak to 0 and awards 0 points
        state = rolloverDay3.newState.copy(totalReels = 30, extensionsUsedToday = 1)
        val rolloverFailed = LimitEngine.evaluateRollover(
            state = state,
            settings = settings,
            nowMillis = epochUtc(2026, 11, 12, 0, 5),
            zoneId = utcZone,
        )
        assertFalse(rolloverFailed.closedDayWasUnderLimit)
        assertEquals(0, rolloverFailed.pointsEarned)
        assertEquals(0, rolloverFailed.newState.currentStreak)
        assertEquals(3, rolloverFailed.newState.bestStreak)
        assertEquals(50, rolloverFailed.newState.pointsBalance)
    }

    @Test
    fun `math and points extensions increase daily allowance and enforce caps`() {
        val settings = AppSettings(
            dailyReelLimit = 10,
            dailyTimeLimitMinutes = 10,
            mathRewardReels = 5,
            mathRewardMinutes = 5,
            maxExtensionsPerDay = 2,
        )
        val lockedState = DailyBudgetState(
            logicalDayKey = "2026-11-12",
            totalReels = 10,
            pointsBalance = 15,
        )

        val afterMath1 = LimitEngine.applyMathExtension(lockedState, settings)
        assertNotNull(afterMath1)
        assertEquals(5, afterMath1!!.bonusReelsToday)
        assertEquals(300, afterMath1.bonusSecondsToday)
        assertEquals(1, afterMath1.extensionsUsedToday)
        assertFalse(LimitEngine.isAppLocked(afterMath1, settings, "com.instagram.android", 1_000L))

        val afterMath2 = LimitEngine.applyMathExtension(afterMath1, settings)
        assertNotNull(afterMath2)
        assertNull(LimitEngine.applyMathExtension(afterMath2!!, settings))

        // Points unlock costs 10 pts
        val afterPoints = LimitEngine.applyPointsExtension(lockedState, settings)
        assertNotNull(afterPoints)
        assertEquals(5, afterPoints!!.pointsBalance)
        assertEquals(5, afterPoints.bonusReelsToday)
        // Only 5 points remaining -> cannot unlock again
        assertNull(LimitEngine.applyPointsExtension(afterPoints, settings))
    }

    @Test
    fun `message mode chat pass pauses counting and locking until expiry and enforces daily cap`() {
        val settings = AppSettings(
            dailyReelLimit = 5,
            chatPassDurationMinutes = 5,
            maxChatPassesPerDay = 1,
        )
        val lockedState = DailyBudgetState(logicalDayKey = "2026-11-12", totalReels = 5)
        val now = 100_000L

        assertTrue(LimitEngine.isAppLocked(lockedState, settings, "com.facebook.katana", now))

        val activePass = LimitEngine.startChatPass(lockedState, settings, now)
        assertNotNull(activePass)
        assertTrue(LimitEngine.isChatPassActive(activePass!!, now + 60_000L))
        assertFalse(LimitEngine.isAppLocked(activePass, settings, "com.facebook.katana", now + 60_000L))

        // Counting reels & seconds pauses during chat pass
        val reelResult = LimitEngine.recordReelWatched(activePass, settings, "com.facebook.katana", now + 60_000L)
        val secResult = LimitEngine.recordSecondWatched(activePass, settings, "com.facebook.katana", now + 60_000L)
        assertFalse(reelResult.counted)
        assertFalse(secResult.counted)

        // Cannot start another pass today after expiry since maxChatPassesPerDay = 1
        val afterExpiry = now + 5 * 60_000L + 1L
        assertFalse(LimitEngine.isChatPassActive(activePass, afterExpiry))
        assertTrue(LimitEngine.isAppLocked(activePass, settings, "com.facebook.katana", afterExpiry))
        assertNull(LimitEngine.startChatPass(activePass, settings, afterExpiry))
    }

    @Test
    fun `per-app override limits apply only to the specified package`() {
        val settings = AppSettings(
            limitMode = LimitMode.REEL_COUNT,
            dailyReelLimit = 30,
            perAppOverrideEnabled = true,
            perAppReelLimits = mapOf("com.zhiliaoapp.musically" to 5),
        )
        val state = DailyBudgetState(
            logicalDayKey = "2026-11-12",
            totalReels = 8,
            perAppUsage = mapOf(
                "com.zhiliaoapp.musically" to AppUsageCount(reels = 5, seconds = 60),
                "com.instagram.android" to AppUsageCount(reels = 3, seconds = 40),
            ),
        )

        assertTrue(LimitEngine.isAppLocked(state, settings, "com.zhiliaoapp.musically", 10_000L))
        assertFalse(LimitEngine.isAppLocked(state, settings, "com.instagram.android", 10_000L))
    }

    @Test
    fun `rollover with multi-day gap resets streak to 0 when days are skipped`() {
        val settings = AppSettings(dailyReelLimit = 30, resetHour = 0, resetMinute = 0)
        val state = DailyBudgetState(
            logicalDayKey = "2026-11-10",
            totalReels = 10,
            currentStreak = 5,
            bestStreak = 5,
            protectionActiveToday = true,
        )

        // Skipped 2 days (from 2026-11-10 to 2026-11-13)
        val rolloverMultiDay = LimitEngine.evaluateRollover(
            state = state,
            settings = settings,
            nowMillis = epochUtc(2026, 11, 13, 0, 5),
            zoneId = utcZone,
        )
        assertEquals(0, rolloverMultiDay.newState.currentStreak)
        assertEquals(6, rolloverMultiDay.newState.bestStreak)
    }
}
