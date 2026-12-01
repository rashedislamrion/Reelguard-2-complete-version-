package com.example.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeGateTest {

    @Test
    fun testOneSwipeEmittingThreeEventsCountsOnlyOnce() {
        val gate = SwipeGate(debounceMs = 700L)
        val t0 = 10_000L
        val fp = "com.instagram.android:clips_view_pager|0,0,1080,2400"

        // 1st event of the swipe
        val first = gate.shouldCount(t0, fp, isEnteringReels = true, isVerticalScroll = true)
        assertTrue(first)

        // 2nd event of the same swipe 100ms later (content changed)
        val second = gate.shouldCount(t0 + 100L, fp, isEnteringReels = false, isVerticalScroll = false)
        assertFalse(second)

        // 3rd event of the same swipe 250ms later (scroll finished)
        val third = gate.shouldCount(t0 + 250L, fp, isEnteringReels = false, isVerticalScroll = true)
        assertFalse(third)

        assertEquals(2L, gate.ignoredDuplicateEvents)
    }

    @Test
    fun testTwoSwipesEightHundredMsApartCountTwice() {
        val gate = SwipeGate(debounceMs = 700L, scrollGestureGapMs = 350L)
        val t0 = 10_000L
        val fp1 = "page_1_fingerprint"
        val fp2 = "page_2_fingerprint"

        val swipe1 = gate.shouldCount(t0, fp1, isEnteringReels = true, isVerticalScroll = true)
        assertTrue(swipe1)

        val swipe2 = gate.shouldCount(t0 + 800L, fp2, isEnteringReels = false, isVerticalScroll = true)
        assertTrue(swipe2)

        assertEquals(0L, gate.ignoredDuplicateEvents)
    }

    @Test
    fun testSameFingerprintWithin700MsReturnsFalse() {
        val gate = SwipeGate(debounceMs = 700L)
        val t0 = 10_000L
        val fp = "same_page_fingerprint"

        val first = gate.shouldCount(t0, fp, isEnteringReels = true, isVerticalScroll = false)
        assertTrue(first)

        val immediateDuplicate = gate.shouldCount(t0 + 400L, fp, isEnteringReels = false, isVerticalScroll = true)
        assertFalse(immediateDuplicate)
        assertEquals(1L, gate.ignoredDuplicateEvents)
    }

    @Test
    fun testEnteringReelsCountsOnceEvenWithEmptyFingerprint() {
        val gate = SwipeGate(debounceMs = 700L)
        val t0 = 10_000L

        val entry = gate.shouldCount(t0, fingerprint = "", isEnteringReels = true, isVerticalScroll = false)
        assertTrue(entry)
    }

    @Test
    fun testTrailingInspectionEventsNeverCount() {
        val gate = SwipeGate(debounceMs = 700L)
        val t0 = 10_000L
        val fp = "reels_page_1"

        val mainCount = gate.shouldCount(t0, fp, isEnteringReels = true, isVerticalScroll = true)
        assertTrue(mainCount)

        // Trailing inspection runs 250ms later -> should be rejected by gate
        val trailing = gate.shouldCount(t0 + 250L, fp, isEnteringReels = false, isVerticalScroll = false)
        assertFalse(trailing)
    }

    @Test
    fun testDetectorHysteresisKeepsReelsActiveFor600MsAfterLastPositiveDetection() {
        val gate = SwipeGate(hysteresisMs = 600L)
        val t0 = 10_000L

        // Positive detection
        assertTrue(gate.isReelsActiveWithHysteresis(t0, isReelsDetected = true))

        // Transient non-detection event 300ms later (e.g. popup or content change)
        assertTrue(gate.isReelsActiveWithHysteresis(t0 + 300L, isReelsDetected = false))

        // 700ms after last positive detection -> hysteresis expires
        assertFalse(gate.isReelsActiveWithHysteresis(t0 + 700L, isReelsDetected = false))
    }

    @Test
    fun testResetClearsLastCountedFingerprintAndAllowsNextSwipe() {
        val gate = SwipeGate(debounceMs = 700L)
        val t0 = 10_000L
        val fp = "same_page_fingerprint"

        assertTrue(gate.shouldCount(t0, fp, isEnteringReels = true, isVerticalScroll = false))

        // Reset called on session end
        gate.reset()
        assertEquals("", gate.lastCountedFingerprint)
        assertEquals(0L, gate.lastCountedSwipeAtMillis)

        // New session with same fingerprint counts immediately as entry
        assertTrue(gate.shouldCount(t0 + 100L, fp, isEnteringReels = true, isVerticalScroll = false))
    }

    @Test
    fun testMonitoredAppSwitchWithNewPackagePrefixCountsAsNewPage() {
        val gate = SwipeGate(debounceMs = 700L)
        val t0 = 10_000L
        val igFp = "com.instagram.android:clips_view_pager|[0,0,1080,2400]|1:2"
        val ttFp = "com.zhiliaoapp.musically:view_pager|[0,0,1080,2400]|1:2"

        assertTrue(gate.shouldCount(t0, igFp, isEnteringReels = true, isVerticalScroll = true))
        assertTrue(gate.shouldCount(t0 + 800L, ttFp, isEnteringReels = true, isVerticalScroll = true))
        assertEquals(ttFp, gate.lastCountedFingerprint)
    }
}
