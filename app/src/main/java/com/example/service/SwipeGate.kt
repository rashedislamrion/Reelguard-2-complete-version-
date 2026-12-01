package com.example.service

/**
 * Pure Kotlin swipe gating and detector hysteresis helper with ZERO Android framework dependencies.
 *
 * Guarantees:
 * 1. Debounces swipes by 700 ms minimum.
 * 2. Requires fingerprint change or distinct vertical scroll gesture (>= 350 ms apart).
 * 3. Handles first entry into Reels immediately.
 * 4. Tracks ignored duplicate events for live diagnostics.
 * 5. Provides 600 ms detector hysteresis to prevent state flicker between transient events.
 */
class SwipeGate(
    private val debounceMs: Long = 700L,
    private val scrollGestureGapMs: Long = 350L,
    private val hysteresisMs: Long = 600L,
) {
    var lastCountedSwipeAtMillis: Long = 0L
        private set
    var lastCountedFingerprint: String = ""
        private set
    var lastVerticalScrollAtMillis: Long = 0L
        private set
    var ignoredDuplicateEvents: Long = 0L
        private set
    var lastPositiveReelsAtMillis: Long = 0L
        private set

    fun shouldCount(
        nowMs: Long,
        fingerprint: String,
        isEnteringReels: Boolean,
        isVerticalScroll: Boolean,
    ): Boolean {
        if (isEnteringReels) {
            lastCountedSwipeAtMillis = nowMs
            lastCountedFingerprint = fingerprint
            if (isVerticalScroll) {
                lastVerticalScrollAtMillis = nowMs
            }
            return true
        }

        if (nowMs - lastCountedSwipeAtMillis < debounceMs) {
            ignoredDuplicateEvents++
            return false
        }

        val isNewFingerprint = fingerprint.isNotBlank() && fingerprint != lastCountedFingerprint
        val isNewScrollGesture = isVerticalScroll && (nowMs - lastVerticalScrollAtMillis >= scrollGestureGapMs)

        if (isNewFingerprint || isNewScrollGesture) {
            lastCountedSwipeAtMillis = nowMs
            if (fingerprint.isNotBlank()) {
                lastCountedFingerprint = fingerprint
            }
            if (isVerticalScroll) {
                lastVerticalScrollAtMillis = nowMs
            }
            return true
        }

        ignoredDuplicateEvents++
        return false
    }

    fun isReelsActiveWithHysteresis(nowMs: Long, isReelsDetected: Boolean): Boolean {
        if (isReelsDetected) {
            lastPositiveReelsAtMillis = nowMs
            return true
        }
        return lastPositiveReelsAtMillis > 0L && (nowMs - lastPositiveReelsAtMillis < hysteresisMs)
    }

    fun reset() {
        lastCountedSwipeAtMillis = 0L
        lastCountedFingerprint = ""
        lastVerticalScrollAtMillis = 0L
        lastPositiveReelsAtMillis = 0L
    }
}
