package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import com.example.R
import com.example.ReelGuardApp
import androidx.compose.ui.graphics.toArgb
import com.example.data.DiagnosticCommand
import com.example.data.ProtectionEvent
import com.example.data.ReelGuardRepository
import com.example.detector.NodeSnapshot
import com.example.detector.NodeSnapshotBuilder
import com.example.detector.ReelDetectors
import com.example.domain.AppConfig
import com.example.domain.LimitEngine
import com.example.domain.LimitMode
import com.example.ui.LocaleHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

/**
 * AccessibilityService restricted via packageNames to monitored social video apps.
 *
 * Privacy: never reads or stores text content, messages, or passwords.
 * Performance: processes window/scroll events, throttles tree inspection to 250ms,
 * caps traversal depth at 12, and cleans up all overlays in onUnbind/onDestroy.
 */
class ReelGuardAccessibilityService : AccessibilityService() {

    private lateinit var repository: ReelGuardRepository
    private lateinit var overlayController: OverlayController
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var tickerJob: Job? = null
    private var stateCollectorJob: Job? = null
    private var eventCollectorJob: Job? = null
    private var diagnosticCmdCollectorJob: Job? = null
    private var trailingInspectJob: Job? = null

    private var isScreenOn: Boolean = true
    private var lastTreeInspectElapsedMs: Long = 0L
    private var lastReelsActive: Boolean = false
    private var lastMessageModeActionMs: Long = 0L
    private var nudgeVisibleUntilMs: Long = 0L
    private var nudgeReelsCount: Int = 0
    private var lastPillCountRendered: Int = -1
    private var consecutiveNonMonitoredTicks: Int = 0

    // Diagnostic counters & state tracking
    private val swipeGate = SwipeGate(debounceMs = 700L, scrollGestureGapMs = 350L, hysteresisMs = 600L)
    private var totalEventsReceivedCount: Long = 0L
    private var totalEventsFromMonitoredCount: Long = 0L
    private var totalSwipesCounted: Long = 0L
    private val recentScrollTimestamps = ArrayDeque<Long>()
    private var lastAutoDumpMs: Long = 0L
    private var lastPackageDetectorState: Map<String, Boolean> = emptyMap()

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenOn = false
                    Log.d(TAG, "Screen OFF -> flushing database")
                    if (::repository.isInitialized) {
                        serviceScope.launch { repository.flushNow() }
                    }
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    isScreenOn = true
                    Log.d(TAG, "Screen ON / User Present")
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.d(TAG, "onServiceConnected: Service started and connected")

        // Programmatic fallback configuration so a bad XML merge can never silently disable view IDs
        val info = serviceInfo ?: AccessibilityServiceInfo()
        info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or
            AccessibilityEvent.TYPE_VIEW_SCROLLED or
            AccessibilityEvent.TYPE_WINDOWS_CHANGED
        info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
        info.flags = info.flags or
            AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
            AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or
            AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        info.notificationTimeout = 100L
        serviceInfo = info

        val app = application as ReelGuardApp
        repository = app.repository
        overlayController = OverlayController(
            context = this,
            stateFlow = repository.state,
            onStatusReport = { mode, lastErr ->
                repository.updateDiagnostics {
                    it.copy(overlayMode = mode, lastOverlayError = lastErr)
                }
            },
        )

        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isScreenOn = pm?.isInteractive ?: true

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenReceiver, filter)
        }

        val connectedTime = System.currentTimeMillis()
        repository.updateDiagnostics {
            it.copy(
                serviceConnected = true,
                serviceConnectedAtMillis = connectedTime,
                overlayMode = overlayController.activeOverlayMode,
            )
        }

        serviceScope.launch {
            repository.ensureInitialized()
            repository.refreshPermissionStatuses()
            val settings = repository.state.value.settings
            if (settings.protectionEnabled) {
                ProtectionForegroundService.startSafely(this@ReelGuardAccessibilityService)
            }
        }

        stateCollectorJob = serviceScope.launch {
            repository.state.collectLatest {
                refreshOverlays(triggerSpring = false)
            }
        }

        eventCollectorJob = serviceScope.launch {
            repository.events.collectLatest { event ->
                if (event is ProtectionEvent.PillNudgeTriggered) {
                    nudgeReelsCount = event.reelsToday
                    nudgeVisibleUntilMs = System.currentTimeMillis() + 3_000L
                    refreshOverlays(triggerSpring = true)
                }
            }
        }

        diagnosticCmdCollectorJob = serviceScope.launch {
            repository.diagnosticCommands.collectLatest { cmd ->
                handleDiagnosticCommand(cmd)
            }
        }

        startTickerLoop()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (!::repository.isInitialized || !::overlayController.isInitialized) {
            Log.w(TAG, "onAccessibilityEvent received before service initialization complete")
            return
        }
        try {
            totalEventsReceivedCount++

            val pkg = event.packageName?.toString() ?: return
            val isMonitored = pkg in AppConfig.allMonitoredPackages
            if (isMonitored) {
                totalEventsFromMonitoredCount++
            }

            val nowElapsed = SystemClock.elapsedRealtime()
            val nowMillis = System.currentTimeMillis()
            val eventType = event.eventType
            val eventTypeStr = AccessibilityEvent.eventTypeToString(eventType)

            repository.updateDiagnostics {
                it.copy(
                    lastEventPackage = pkg,
                    lastEventType = eventTypeStr,
                    lastEventAtMillis = nowMillis,
                    eventsReceivedCount = totalEventsReceivedCount,
                    eventsFromMonitoredCount = totalEventsFromMonitoredCount,
                )
            }

        val runtime = repository.state.value
        val settings = runtime.settings
        if (!settings.protectionEnabled) {
            clearActiveSession()
            return
        }
        if (pkg !in settings.enabledPackages) {
            if (runtime.currentForegroundPackage == pkg) {
                clearActiveSession()
            }
            return
        }

        val isScrollEvent = eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED
        val isWindowChange = eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED

        if (isScrollEvent) {
            recentScrollTimestamps.addLast(nowMillis)
            while (recentScrollTimestamps.isNotEmpty() && (nowMillis - recentScrollTimestamps.first) > 5_000L) {
                recentScrollTimestamps.removeFirst()
            }
        }

        if (!isScrollEvent && !isWindowChange && (nowElapsed - lastTreeInspectElapsedMs) < INSPECT_THROTTLE_MS) {
            // Schedule a trailing inspection 250ms after throttled event
            scheduleTrailingInspection(pkg)
            return
        }
        if ((nowElapsed - lastTreeInspectElapsedMs) < INSPECT_THROTTLE_MS && !isScrollEvent) {
            scheduleTrailingInspection(pkg)
            return
        }
        lastTreeInspectElapsedMs = nowElapsed

        // Instant lock check BEFORE tree inspection
        if (LimitEngine.isAppLocked(runtime.budget, settings, pkg, nowMillis)) {
            Log.d(TAG, "App locked ($pkg) -> Showing Block Screen")
            serviceScope.launch {
                repository.updateScreenContext(pkg, isReelsScreen = true, matchedRule = "locked")
                showBlockScreen()
            }
            return
        }

        val screenHeightPx = resources.displayMetrics.heightPixels.coerceAtLeast(1)
        val screenWidthPx = resources.displayMetrics.widthPixels.coerceAtLeast(1)
        val recentVerticalScroll = isScrollEvent && isVerticalScrollEvent(event)

        serviceScope.launch {
            repository.awaitInitialized()
            var root = rootInActiveWindow
            if (root == null && (isScrollEvent || isWindowChange)) {
                delay(150L)
                root = rootInActiveWindow
            }

            val snapshot = NodeSnapshotBuilder.build(root, maxDepth = 12, maxNodes = 400)
            val rawDetection = ReelDetectors.evaluate(
                packageName = pkg,
                snapshot = snapshot,
                screenWidthPx = screenWidthPx,
                screenHeightPx = screenHeightPx,
                recentVerticalScroll = recentVerticalScroll,
                recentScrollCountLast5s = recentScrollTimestamps.size,
                detectionMode = settings.detectionMode,
            )

            // Detector Hysteresis: prevent state flicker between transient non-reels events
            val isReelsActive = swipeGate.isReelsActiveWithHysteresis(nowMillis, rawDetection.isReelsScreen)
            val detection = rawDetection.copy(isReelsScreen = isReelsActive)

            val wasReels = lastReelsActive && runtime.currentForegroundPackage == pkg
            lastReelsActive = detection.isReelsScreen

            repository.updateDiagnostics {
                it.copy(
                    lastDetectionIsReels = detection.isReelsScreen,
                    lastDetectionScore = detection.score,
                    lastDetectionMatchedIds = detection.matchedIds.joinToString(),
                    lastDetectionExcludedMatch = detection.excludedMatch ?: "",
                    lastDetectionRule = detection.matchedRule,
                    ignoredDuplicateEvents = swipeGate.ignoredDuplicateEvents,
                )
            }

            // Auto-append compact dump in debug mode if detector state changed
            if (settings.debugModeEnabled) {
                val prevWasReels = lastPackageDetectorState[pkg]
                if (prevWasReels != detection.isReelsScreen && (nowMillis - lastAutoDumpMs) >= 5_000L) {
                    lastAutoDumpMs = nowMillis
                    lastPackageDetectorState = lastPackageDetectorState + (pkg to detection.isReelsScreen)
                    autoAppendCompactDump(pkg, snapshot, detection)
                }
            }

            repository.updateScreenContext(
                packageName = pkg,
                isReelsScreen = detection.isReelsScreen,
                matchedRule = detection.matchedRule,
            )

            // Message Mode enforcement: if user opens Reels during a Chat Pass
            if (detection.isReelsScreen && LimitEngine.isChatPassActive(repository.state.value.budget, nowMillis)) {
                enforceMessageModeRestriction(pkg, nowMillis)
                safeRecycleRoot(root)
                return@launch
            }

            if (detection.isReelsScreen) {
                val currentFingerprint = computePageFingerprint(snapshot, event)
                val enteredReels = !wasReels

                val shouldCount = swipeGate.shouldCount(
                    nowMs = nowMillis,
                    fingerprint = currentFingerprint,
                    isEnteringReels = enteredReels,
                    isVerticalScroll = recentVerticalScroll,
                )

                repository.updateDiagnostics {
                    it.copy(ignoredDuplicateEvents = swipeGate.ignoredDuplicateEvents)
                }

                if (shouldCount) {
                    val counted = repository.onReelEvent(pkg, nowMillis)
                    if (counted) {
                        totalSwipesCounted++
                        repository.updateDiagnostics {
                            it.copy(
                                lastCountAtMillis = nowMillis,
                                swipesCounted = totalSwipesCounted,
                                ignoredDuplicateEvents = swipeGate.ignoredDuplicateEvents,
                            )
                        }
                        Log.d(TAG, "Reel counted for $pkg! Total reels today: ${repository.state.value.budget.totalReels}")
                    }
                    refreshOverlays(triggerSpring = counted)
                    val updated = repository.state.value
                    if (LimitEngine.isAppLocked(updated.budget, updated.settings, pkg, nowMillis)) {
                        Log.d(TAG, "Limit reached after count for $pkg -> Showing Block Screen")
                        showBlockScreen()
                    }
                }
            } else {
                if (!wasReels) {
                    swipeGate.reset()
                }
            }

            safeRecycleRoot(root)
        }
    } catch (t: Throwable) {
        Log.w(TAG, "Unhandled exception in onAccessibilityEvent", t)
    }
}

    override fun onInterrupt() {
        // Required AccessibilityService callback
    }

    override fun onUnbind(intent: Intent?): Boolean {
        Log.d(TAG, "onUnbind")
        cleanupEverything()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        Log.d(TAG, "onDestroy")
        cleanupEverything()
        super.onDestroy()
    }

    private fun scheduleTrailingInspection(pkg: String) {
        trailingInspectJob?.cancel()
        trailingInspectJob = serviceScope.launch {
            delay(250L)
            val root = rootInActiveWindow
            if (root != null) {
                val screenHeightPx = resources.displayMetrics.heightPixels.coerceAtLeast(1)
                val screenWidthPx = resources.displayMetrics.widthPixels.coerceAtLeast(1)
                val snapshot = NodeSnapshotBuilder.build(root)
                val detection = ReelDetectors.evaluate(
                    packageName = pkg,
                    snapshot = snapshot,
                    screenWidthPx = screenWidthPx,
                    screenHeightPx = screenHeightPx,
                    recentVerticalScroll = false,
                    recentScrollCountLast5s = recentScrollTimestamps.size,
                    detectionMode = repository.state.value.settings.detectionMode,
                )
                repository.updateScreenContext(pkg, detection.isReelsScreen, detection.matchedRule)
                safeRecycleRoot(root)
            }
        }
    }

    private fun handleDiagnosticCommand(cmd: DiagnosticCommand) {
        when (cmd) {
            DiagnosticCommand.TestPill -> {
                val runtime = repository.state.value
                val localized = LocaleHelper.localizedContext(this, runtime.settings.language)
                overlayController.showOrUpdatePill(
                    model = DynamicIslandPillView.PillDisplayModel(
                        text = localized.getString(R.string.pill_nudge_text, 12),
                        progressRatio = 0.5f,
                        zone = com.example.domain.ThresholdColorZone.MINT,
                        isChatMode = false,
                        isNudge = true,
                        sizeScale = runtime.settings.pillSizeScale,
                        opacity = runtime.settings.pillOpacity,
                    ),
                    verticalOffsetDp = runtime.settings.pillVerticalOffsetDp,
                    triggerSpring = true,
                )
                serviceScope.launch {
                    delay(5_000L)
                    if (!runtime.isReelsScreenVisible && !repository.state.value.settings.pillShowAlwaysInMonitoredApp) {
                        overlayController.hidePill()
                    }
                }
            }
            DiagnosticCommand.TestBlockScreen -> {
                showBlockScreen()
            }
            DiagnosticCommand.ScheduledDumpIn10s -> {
                val localized = LocaleHelper.localizedContext(this, repository.state.value.settings.language)
                Toast.makeText(localized, "Switch to target app! Dumping in 10 seconds...", Toast.LENGTH_LONG).show()
                serviceScope.launch {
                    delay(10_000L)
                    var root = rootInActiveWindow
                    val pkg = repository.state.value.currentForegroundPackage ?: runCatching { root?.packageName?.toString() }.getOrNull() ?: "unknown"
                    val msg = performCalibrationDump(pkg, root)
                    Toast.makeText(this@ReelGuardAccessibilityService, msg, Toast.LENGTH_LONG).show()
                    safeRecycleRoot(root)
                }
            }
        }
    }

    private fun performCalibrationDump(packageName: String, root: AccessibilityNodeInfo?): String {
        if (root == null) return "Root node is null"
        val logFile = File(filesDir, "calibration_log.txt")
        rotateLogFileIfNeeded(logFile)

        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val sb = StringBuilder()
        sb.appendLine("=== CALIBRATION DUMP: $packageName at $timestamp ===")

        val snapshot = NodeSnapshotBuilder.build(root, maxDepth = 12, maxNodes = 400)
        fun dumpSnapshot(node: NodeSnapshot, depth: Int) {
            val id = node.viewId ?: ""
            val cls = node.className ?: ""
            val keyword = node.descKeyword ?: ""
            val bounds = "${node.left},${node.top}-${node.right},${node.bottom}"

            if (id.isNotBlank() || keyword.isNotBlank() || node.scrollable) {
                sb.appendLine("D$depth | ID: $id | Class: $cls | Kw: $keyword | Bounds: $bounds | Scroll: ${node.scrollable} | Sel: ${node.selected}")
            }
            for (child in node.children) {
                dumpSnapshot(child, depth + 1)
            }
        }

        if (snapshot != null) {
            dumpSnapshot(snapshot, depth = 0)
        }
        sb.appendLine("=== END DUMP ===")
        sb.appendLine()

        return try {
            logFile.appendText(sb.toString())
            "Dump saved to calibration_log.txt (${logFile.length()} bytes)"
        } catch (e: Exception) {
            "Dump write error: ${e.message}"
        }
    }

    private fun autoAppendCompactDump(packageName: String, snapshot: NodeSnapshot?, detection: ReelDetectors.DetectionResult) {
        val logFile = File(filesDir, "calibration_log.txt")
        rotateLogFileIfNeeded(logFile)
        val timestamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val text = "[$timestamp] AUTO $packageName -> isReels:${detection.isReelsScreen} rule:${detection.matchedRule}\n"
        runCatching { logFile.appendText(text) }
    }

    private fun rotateLogFileIfNeeded(file: File) {
        if (file.exists() && file.length() > 200 * 1024L) {
            runCatching {
                val lines = file.readLines()
                val keepCount = lines.size / 2
                file.writeText(lines.takeLast(keepCount).joinToString("\n"))
            }
        }
    }

    private fun computePageFingerprint(snapshot: NodeSnapshot?, event: AccessibilityEvent): String {
        if (snapshot == null) return ""
        val reelsIds = mutableSetOf<String>()
        var dominantBoundsStr = ""

        fun collect(node: NodeSnapshot) {
            val id = node.viewId
            if (!id.isNullOrBlank()) {
                val lower = id.lowercase()
                if (lower.contains("reel") || lower.contains("short") || lower.contains("clip") ||
                    lower.contains("feed") || lower.contains("pager") || lower.contains("player")
                ) {
                    reelsIds.add(id)
                }
            }
            if (node.height >= 300 && dominantBoundsStr.isEmpty()) {
                val roundedLeft = (node.left / 16) * 16
                val roundedTop = (node.top / 16) * 16
                val roundedRight = (node.right / 16) * 16
                val roundedBottom = (node.bottom / 16) * 16
                dominantBoundsStr = "[$roundedLeft,$roundedTop,$roundedRight,$roundedBottom]"
            }
            for (child in node.children) collect(child)
        }
        collect(snapshot)

        val sortedIds = reelsIds.sorted().take(6).joinToString(",")
        val indicesStr = if (event.fromIndex >= 0 || event.toIndex >= 0) "${event.fromIndex}:${event.toIndex}" else ""

        return "$sortedIds|$dominantBoundsStr|$indicesStr"
    }

    private var unmonitoredTickerTicks: Int = 0

    private fun startTickerLoop() {
        tickerJob?.cancel()
        tickerJob = serviceScope.launch {
            while (isActive) {
                delay(1_000L)
                val nowMillis = System.currentTimeMillis()
                val runtime = repository.state.value
                val activePkg = runtime.currentForegroundPackage

                if (activePkg == null) {
                    unmonitoredTickerTicks++
                    if (unmonitoredTickerTicks >= 30) {
                        unmonitoredTickerTicks = 0
                        repository.checkAndApplyRollover(nowMillis)
                    }
                    continue
                }

                unmonitoredTickerTicks = 0
                repository.checkAndApplyRollover(nowMillis)

                val rootPkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()

                // If in system UI or keyboard/IME, ignore and don't count as non-monitored tick
                if (rootPkg != null && isSystemOrImePackage(rootPkg)) {
                    consecutiveNonMonitoredTicks = 0
                } else if (!isMonitoredAppCurrentlyVisible(activePkg)) {
                    consecutiveNonMonitoredTicks++
                    if (consecutiveNonMonitoredTicks >= 2) {
                        Log.d(TAG, "2 consecutive non-monitored ticks -> clearing active session")
                        clearActiveSession()
                        consecutiveNonMonitoredTicks = 0
                        continue
                    }
                } else {
                    consecutiveNonMonitoredTicks = 0
                }

                // Accumulate 1s of watch time when reels screen is visible and screen is on
                if (runtime.isReelsScreenVisible &&
                    isScreenOn &&
                    runtime.settings.protectionEnabled &&
                    !overlayController.isBlockVisible
                ) {
                    repository.onSecondTick(activePkg, nowMillis)
                    val updated = repository.state.value
                    if (LimitEngine.isAppLocked(updated.budget, updated.settings, activePkg, nowMillis)) {
                        Log.d(TAG, "Limit reached during second tick -> Showing Block Screen")
                        showBlockScreen()
                    }
                }

                refreshOverlays(triggerSpring = false)
            }
        }
    }

    private fun isSystemOrImePackage(pkg: String): Boolean {
        return pkg == "com.android.systemui" ||
            pkg.contains("inputmethod") ||
            pkg.contains("keyboard") ||
            pkg == "android" ||
            pkg.contains("permissioncontroller")
    }

    private fun isMonitoredAppCurrentlyVisible(expectedPkg: String): Boolean {
        if (overlayController.isBlockVisible && overlayController.blockDisplayAgeMillis < 800L) {
            return true
        }
        val rootPkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
        if (rootPkg != null && rootPkg in AppConfig.allMonitoredPackages) {
            return true
        }
        val appWindows = runCatching { windows }.getOrNull().orEmpty()
        val hasMonitoredAppWindow = appWindows.any { window ->
            window.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                runCatching { window.root?.packageName?.toString() }.getOrNull() in AppConfig.allMonitoredPackages
        }
        if (hasMonitoredAppWindow) return true
        if (overlayController.isBlockVisible && appWindows.isEmpty()) return true
        return false
    }

    private fun clearActiveSession() {
        lastReelsActive = false
        swipeGate.reset()
        overlayController.hideBlockOverlay()
        overlayController.hidePill()
        serviceScope.launch {
            repository.updateScreenContext(null, isReelsScreen = false, matchedRule = "idle")
            repository.flushNow()
        }
    }

    private fun enforceMessageModeRestriction(pkg: String, nowMillis: Long) {
        val isTikTok = pkg == "com.zhiliaoapp.musically" ||
            pkg == "com.zhiliaoapp.musically.go" ||
            pkg == "com.ss.android.ugc.trill"

        if (nowMillis - lastMessageModeActionMs > 1_500L) {
            lastMessageModeActionMs = nowMillis
            val localized = LocaleHelper.localizedContext(this, repository.state.value.settings.language)
            Toast.makeText(
                localized,
                localized.getString(R.string.message_mode_toast),
                Toast.LENGTH_SHORT,
            ).show()

            if (isTikTok) {
                performGlobalAction(GLOBAL_ACTION_HOME)
                clearActiveSession()
            } else {
                performGlobalAction(GLOBAL_ACTION_BACK)
            }
        }
    }

    private fun showBlockScreen() {
        overlayController.hidePill()
        overlayController.showBlockOverlay(
            onMathSolvedUnlock = {
                serviceScope.launch {
                    if (repository.applyMathUnlock()) {
                        overlayController.hideBlockOverlay()
                        refreshOverlays(triggerSpring = true)
                    }
                }
            },
            onUsePointsUnlock = {
                serviceScope.launch {
                    if (repository.applyPointsUnlock()) {
                        overlayController.hideBlockOverlay()
                        refreshOverlays(triggerSpring = true)
                    }
                }
            },
            onStartChatPass = {
                serviceScope.launch {
                    if (repository.startChatPass()) {
                        overlayController.hideBlockOverlay()
                        refreshOverlays(triggerSpring = true)
                    }
                }
            },
            onGoHome = {
                overlayController.hideBlockOverlay()
                overlayController.hidePill()
                performGlobalAction(GLOBAL_ACTION_HOME)
                clearActiveSession()
            },
        )
    }

    private fun refreshOverlays(triggerSpring: Boolean) {
        val runtime = repository.state.value
        val settings = runtime.settings
        val pkg = runtime.currentForegroundPackage

        if (!settings.protectionEnabled) {
            Log.w(TAG, "refreshOverlays: protection is disabled in settings")
            overlayController.hidePill()
            overlayController.hideBlockOverlay()
            return
        }
        if (pkg == null) {
            Log.w(TAG, "refreshOverlays: currentForegroundPackage is null")
            overlayController.hidePill()
            overlayController.hideBlockOverlay()
            return
        }
        if (pkg !in settings.enabledPackages) {
            Log.w(TAG, "refreshOverlays: package $pkg is not in enabledPackages")
            overlayController.hidePill()
            overlayController.hideBlockOverlay()
            return
        }

        if (overlayController.isBlockVisible) {
            Log.w(TAG, "refreshOverlays: block overlay is currently visible")
            overlayController.hidePill()
            return
        }

        val nowMillis = System.currentTimeMillis()
        val chatActive = LimitEngine.isChatPassActive(runtime.budget, nowMillis)
        val shouldShowPill = !settings.pillHidden && (
            chatActive ||
                runtime.isReelsScreenVisible ||
                settings.pillShowAlwaysInMonitoredApp
            )

        if (!shouldShowPill) {
            Log.w(TAG, "refreshOverlays: shouldShowPill=false (pillHidden=${settings.pillHidden}, chatActive=$chatActive, isReelsScreenVisible=${runtime.isReelsScreenVisible}, showAlways=${settings.pillShowAlwaysInMonitoredApp})")
            overlayController.hidePill()
            return
        }

        val progress = LimitEngine.computeProgress(runtime.budget, settings, pkg, nowMillis)
        val localized = LocaleHelper.localizedContext(this, settings.language)

        val baseText = when {
            chatActive -> {
                val left = LimitEngine.formatDurationMmSs(LimitEngine.chatPassRemainingSeconds(runtime.budget, nowMillis))
                localized.getString(R.string.pill_chat_prefix, left)
            }
            nowMillis < nudgeVisibleUntilMs -> {
                localized.getString(R.string.pill_nudge_text, nudgeReelsCount)
            }
            settings.limitMode == LimitMode.REEL_COUNT -> {
                "${progress.reelsUsed} / ${progress.reelLimit}"
            }
            settings.limitMode == LimitMode.TIME_ONLY -> {
                val left = LimitEngine.formatDurationMmSs(progress.remainingSeconds)
                "$left left"
            }
            else -> {
                val left = LimitEngine.formatDurationMmSs(progress.remainingSeconds)
                "${progress.reelsUsed}/${progress.reelLimit} · $left"
            }
        }

        val displayText = if (settings.debugModeEnabled) {
            val shortPkg = AppConfig.findByPackage(pkg)?.group?.shortCode ?: pkg.takeLast(6)
            val screenTag = if (runtime.isReelsScreenVisible) "REELS" else "OTHER"
            "$baseText [$shortPkg:$screenTag]"
        } else {
            baseText
        }

        val didCountIncrease = progress.reelsUsed != lastPillCountRendered
        lastPillCountRendered = progress.reelsUsed

        val isDarkTheme = when (settings.themeMode) {
            com.example.domain.ThemeMode.SYSTEM -> {
                (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
            }
            com.example.domain.ThemeMode.DARK, com.example.domain.ThemeMode.AMOLED -> true
            com.example.domain.ThemeMode.LIGHT -> false
        }
        val accentArgb = com.example.ui.theme.accentFor(settings.accentPalette, isDarkTheme).toArgb()

        overlayController.showOrUpdatePill(
            model = DynamicIslandPillView.PillDisplayModel(
                text = displayText,
                progressRatio = progress.ratio.coerceIn(0f, 1f),
                zone = progress.zone,
                isChatMode = chatActive,
                isNudge = nowMillis < nudgeVisibleUntilMs,
                sizeScale = settings.pillSizeScale,
                opacity = settings.pillOpacity,
                accentColor = accentArgb,
            ),
            verticalOffsetDp = settings.pillVerticalOffsetDp,
            triggerSpring = triggerSpring || didCountIncrease,
        )
    }

    private fun isVerticalScrollEvent(event: AccessibilityEvent): Boolean {
        val dy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            kotlin.math.abs(event.scrollDeltaY)
        } else {
            0
        }
        val dx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            kotlin.math.abs(event.scrollDeltaX)
        } else {
            0
        }
        if (dy > 0 && dy >= dx) return true
        return event.fromIndex >= 0 || event.scrollY > 0
    }

    private fun safeRecycleRoot(root: AccessibilityNodeInfo?) {
        if (root != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            try {
                root.recycle()
            } catch (_: IllegalStateException) {
                // Ignore if already recycled
            }
        }
    }

    private fun cleanupEverything() {
        tickerJob?.cancel()
        stateCollectorJob?.cancel()
        eventCollectorJob?.cancel()
        diagnosticCmdCollectorJob?.cancel()
        trailingInspectJob?.cancel()

        if (::repository.isInitialized) {
            repository.updateDiagnostics {
                it.copy(serviceConnected = false)
            }
        }

        runCatching { unregisterReceiver(screenReceiver) }
        if (::overlayController.isInitialized) {
            overlayController.removeAllOverlays()
        }
        if (::repository.isInitialized) {
            runBlocking {
                withContext(NonCancellable) {
                    repository.flushNow()
                }
            }
        }
        serviceScope.cancel()
    }

    companion object {
        private const val INSPECT_THROTTLE_MS = 250L
        private const val TAG = "ReelGuard"
    }
}
