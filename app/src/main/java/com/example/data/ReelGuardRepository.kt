package com.example.data

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import com.example.domain.AccentPalette
import com.example.domain.AppConfig
import com.example.domain.AppLanguage
import com.example.domain.AppSettings
import com.example.domain.AppUsageCount
import com.example.domain.ChallengeDifficulty
import com.example.domain.DailyBudgetState
import com.example.domain.DailyHistorySummary
import com.example.domain.LimitEngine
import com.example.domain.LimitMode
import com.example.domain.RuntimeProtectionState
import com.example.domain.ThemeMode
import com.example.service.ReelGuardAccessibilityService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter

sealed interface ProtectionEvent {
    data class BudgetThresholdCrossed(
        val percent: Int,
        val reelsUsed: Int,
        val reelLimit: Int,
        val remainingSeconds: Int,
    ) : ProtectionEvent

    data object ChatPassExpired : ProtectionEvent
    data class PillNudgeTriggered(val reelsToday: Int) : ProtectionEvent
}

sealed interface DiagnosticCommand {
    data object TestPill : DiagnosticCommand
    data object TestBlockScreen : DiagnosticCommand
    data object ScheduledDumpIn10s : DiagnosticCommand
}

/**
 * Single offline repository coordinating DataStore settings, Room 90-day history,
 * debounced counter persistence (2s), midnight/reset-time rollover, and JSON backup.
 */
class ReelGuardRepository(
    private val context: Context,
    private val database: ReelGuardDatabase,
    private val settingsRepository: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateMutex = Mutex()
    private val usageDao = database.usageDao()

    private val _state = MutableStateFlow(RuntimeProtectionState())
    val state: StateFlow<RuntimeProtectionState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<ProtectionEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<ProtectionEvent> = _events.asSharedFlow()

    private val _diagnosticCommands = MutableSharedFlow<DiagnosticCommand>(extraBufferCapacity = 8)
    val diagnosticCommands: SharedFlow<DiagnosticCommand> = _diagnosticCommands.asSharedFlow()

    fun sendDiagnosticCommand(command: DiagnosticCommand) {
        _diagnosticCommands.tryEmit(command)
    }

    fun updateDiagnostics(transform: (com.example.domain.DiagnosticsState) -> com.example.domain.DiagnosticsState) {
        _state.update { current ->
            current.copy(diagnostics = transform(current.diagnostics))
        }
    }

    suspend fun awaitInitialized() {
        ensureInitialized()
    }

    val historyLast90Days: Flow<List<DailyHistorySummary>> =
        usageDao.observeLast90Days().map { list ->
            list.map {
                DailyHistorySummary(
                    dayKey = it.dayKey,
                    totalReels = it.totalReels,
                    totalSeconds = it.totalSeconds,
                    limitSnapshotReels = it.limitSnapshotReels,
                    limitSnapshotMinutes = it.limitSnapshotMinutes,
                )
            }
        }

    private var debouncedPersistJob: Job? = null
    private var initialized = false
    private var previousChatPassActive = false

    suspend fun ensureInitialized() {
        stateMutex.withLock {
            if (initialized) return
            val settings = settingsRepository.getSettingsOnce()
            val extras = settingsRepository.getBudgetExtrasOnce()
            val now = System.currentTimeMillis()
            val todayKey = LimitEngine.computeLogicalDayKey(now, settings.resetHour, settings.resetMinute)

            val savedToday = usageDao.getDailyUsage(todayKey)
            val savedAppUsage = usageDao.getAppUsageForDay(todayKey)
            val perAppMap = savedAppUsage.associate {
                it.packageName to AppUsageCount(reels = it.reelsCount, seconds = it.secondsSpent)
            }

            val mergedBudget = if (extras.logicalDayKey.isBlank() || extras.logicalDayKey == todayKey) {
                extras.copy(
                    logicalDayKey = todayKey,
                    totalReels = savedToday?.totalReels ?: 0,
                    totalSeconds = savedToday?.totalSeconds ?: 0,
                    perAppUsage = perAppMap,
                )
            } else {
                // Hydrate previous day totals before rolling over so under-limit bonus is accurate
                val prevSaved = usageDao.getDailyUsage(extras.logicalDayKey)
                val prevBudget = extras.copy(
                    totalReels = prevSaved?.totalReels ?: 0,
                    totalSeconds = prevSaved?.totalSeconds ?: 0,
                )
                val rollover = LimitEngine.evaluateRollover(prevBudget, settings, now)
                settingsRepository.saveBudgetExtras(rollover.newState)
                pruneOldHistory()
                rollover.newState
            }

            previousChatPassActive = LimitEngine.isChatPassActive(mergedBudget, now)
            _state.value = RuntimeProtectionState(
                settings = settings,
                budget = mergedBudget,
                isAccessibilityEnabled = checkAccessibilityEnabled(),
                isOverlayGranted = checkOverlayGranted(),
                isNotificationsGranted = checkNotificationsGranted(),
                isBatteryUnrestricted = checkBatteryUnrestricted(),
            )
            initialized = true
        }
    }

    fun refreshPermissionStatuses() {
        _state.update { current ->
            current.copy(
                isAccessibilityEnabled = checkAccessibilityEnabled(),
                isOverlayGranted = checkOverlayGranted(),
                isNotificationsGranted = checkNotificationsGranted(),
                isBatteryUnrestricted = checkBatteryUnrestricted(),
            )
        }
    }

    suspend fun checkAndApplyRollover(nowMillis: Long = System.currentTimeMillis()) {
        ensureInitialized()
        var rolled = false
        stateMutex.withLock {
            val current = _state.value
            val rollover = LimitEngine.evaluateRollover(current.budget, current.settings, nowMillis)
            if (rollover.rolledOverFromDay != null) {
                persistBudgetImmediateLocked(current.budget, current.settings)
                _state.update { it.copy(budget = rollover.newState) }
                settingsRepository.saveBudgetExtras(rollover.newState)
                persistBudgetImmediateLocked(rollover.newState, current.settings)
                pruneOldHistory()
                rolled = true
            }
            val chatActive = LimitEngine.isChatPassActive(_state.value.budget, nowMillis)
            if (previousChatPassActive && !chatActive) {
                _state.update { it.copy(budget = it.budget.copy(chatPassEndsAtMillis = 0L)) }
                settingsRepository.saveBudgetExtras(_state.value.budget)
                _events.tryEmit(ProtectionEvent.ChatPassExpired)
            }
            previousChatPassActive = chatActive
        }
        if (rolled) {
            refreshPermissionStatuses()
        }
    }

    suspend fun updateScreenContext(
        packageName: String?,
        isReelsScreen: Boolean,
        matchedRule: String,
    ) {
        _state.update {
            it.copy(
                currentForegroundPackage = packageName,
                isReelsScreenVisible = isReelsScreen,
                lastDetectorRule = matchedRule,
            )
        }
    }

    suspend fun onReelEvent(
        packageName: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        checkAndApplyRollover(nowMillis)
        var counted = false
        stateMutex.withLock {
            val current = _state.value
            val result = LimitEngine.recordReelWatched(
                state = current.budget,
                settings = current.settings,
                packageName = packageName,
                nowMillis = nowMillis,
            )
            if (result.counted) {
                counted = true
                _state.update { it.copy(budget = result.newState) }
                scheduleDebouncedPersist()

                val progress = LimitEngine.computeProgress(result.newState, current.settings, packageName, nowMillis)
                result.newlyCrossedThreshold?.let { threshold ->
                    val shouldNotify = when (threshold) {
                        50 -> current.settings.notifyAt50
                        80 -> current.settings.notifyAt80
                        100 -> current.settings.notifyAt100
                        else -> false
                    }
                    if (shouldNotify) {
                        _events.tryEmit(
                            ProtectionEvent.BudgetThresholdCrossed(
                                percent = threshold,
                                reelsUsed = progress.reelsUsed,
                                reelLimit = progress.reelLimit,
                                remainingSeconds = progress.remainingSeconds,
                            ),
                        )
                    }
                }
                if (LimitEngine.shouldShowPillNudge(result.newState.totalReels, current.settings.nudgeEveryNReels)) {
                    _events.tryEmit(ProtectionEvent.PillNudgeTriggered(result.newState.totalReels))
                }
            }
        }
        return counted
    }

    suspend fun onSecondTick(
        packageName: String,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        checkAndApplyRollover(nowMillis)
        stateMutex.withLock {
            val current = _state.value
            val result = LimitEngine.recordSecondWatched(
                state = current.budget,
                settings = current.settings,
                packageName = packageName,
                nowMillis = nowMillis,
            )
            if (result.counted) {
                _state.update { it.copy(budget = result.newState) }
                scheduleDebouncedPersist()
                val progress = LimitEngine.computeProgress(result.newState, current.settings, packageName, nowMillis)
                result.newlyCrossedThreshold?.let { threshold ->
                    val shouldNotify = when (threshold) {
                        50 -> current.settings.notifyAt50
                        80 -> current.settings.notifyAt80
                        100 -> current.settings.notifyAt100
                        else -> false
                    }
                    if (shouldNotify) {
                        _events.tryEmit(
                            ProtectionEvent.BudgetThresholdCrossed(
                                percent = threshold,
                                reelsUsed = progress.reelsUsed,
                                reelLimit = progress.reelLimit,
                                remainingSeconds = progress.remainingSeconds,
                            ),
                        )
                    }
                }
            }
        }
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        ensureInitialized()
        stateMutex.withLock {
            val updated = transform(_state.value.settings)
            val newBudget = _state.value.budget.let { b ->
                if (updated.protectionEnabled) b.copy(protectionActiveToday = true) else b
            }
            _state.update { it.copy(settings = updated, budget = newBudget) }
            settingsRepository.saveSettings(updated)
            settingsRepository.saveBudgetExtras(newBudget)
        }
        checkAndApplyRollover()
    }

    suspend fun applyMathUnlock(): Boolean {
        ensureInitialized()
        return stateMutex.withLock {
            val current = _state.value
            val updated = LimitEngine.applyMathExtension(current.budget, current.settings) ?: return@withLock false
            _state.update { it.copy(budget = updated) }
            settingsRepository.saveBudgetExtras(updated)
            persistBudgetImmediateLocked(updated, current.settings)
            true
        }
    }

    suspend fun applyPointsUnlock(): Boolean {
        ensureInitialized()
        return stateMutex.withLock {
            val current = _state.value
            val updated = LimitEngine.applyPointsExtension(current.budget, current.settings) ?: return@withLock false
            _state.update { it.copy(budget = updated) }
            settingsRepository.saveBudgetExtras(updated)
            persistBudgetImmediateLocked(updated, current.settings)
            true
        }
    }

    suspend fun startChatPass(nowMillis: Long = System.currentTimeMillis()): Boolean {
        ensureInitialized()
        return stateMutex.withLock {
            val current = _state.value
            val updated = LimitEngine.startChatPass(current.budget, current.settings, nowMillis) ?: return@withLock false
            previousChatPassActive = true
            _state.update { it.copy(budget = updated) }
            settingsRepository.saveBudgetExtras(updated)
            persistBudgetImmediateLocked(updated, current.settings)
            true
        }
    }

    suspend fun endChatPass() {
        ensureInitialized()
        stateMutex.withLock {
            val updated = LimitEngine.endChatPass(_state.value.budget)
            previousChatPassActive = false
            _state.update { it.copy(budget = updated) }
            settingsRepository.saveBudgetExtras(updated)
        }
    }

    suspend fun flushNow() {
        debouncedPersistJob?.cancel()
        stateMutex.withLock {
            val current = _state.value
            if (current.budget.logicalDayKey.isNotBlank()) {
                settingsRepository.saveBudgetExtras(current.budget)
                persistBudgetImmediateLocked(current.budget, current.settings)
            }
        }
    }

    suspend fun exportBackupJson(): String {
        flushNow()
        val current = _state.value
        val s = current.settings
        val b = current.budget
        val dailyList = usageDao.getLast90DaysOnce()
        val appList = usageDao.getAllAppUsageOnce()

        val root = JSONObject()
        root.put("version", 1)
        root.put("exportedAtMillis", System.currentTimeMillis())

        val settingsObj = JSONObject().apply {
            put("onboardingCompleted", s.onboardingCompleted)
            put("protectionEnabled", s.protectionEnabled)
            put("limitMode", s.limitMode.name)
            put("dailyReelLimit", s.dailyReelLimit)
            put("dailyTimeLimitMinutes", s.dailyTimeLimitMinutes)
            put("perAppOverrideEnabled", s.perAppOverrideEnabled)
            put("resetHour", s.resetHour)
            put("resetMinute", s.resetMinute)
            put("enabledPackages", JSONArray(s.enabledPackages.toList()))
            put("notifyAt50", s.notifyAt50)
            put("notifyAt80", s.notifyAt80)
            put("notifyAt100", s.notifyAt100)
            put("nudgeEveryNReels", s.nudgeEveryNReels)
            put("pillShowAlwaysInMonitoredApp", s.pillShowAlwaysInMonitoredApp)
            put("pillHidden", s.pillHidden)
            put("pillSizeScale", s.pillSizeScale.toDouble())
            put("pillOpacity", s.pillOpacity.toDouble())
            put("pillVerticalOffsetDp", s.pillVerticalOffsetDp)
            put("mathRewardReels", s.mathRewardReels)
            put("mathRewardMinutes", s.mathRewardMinutes)
            put("maxExtensionsPerDay", s.maxExtensionsPerDay)
            put("chatPassDurationMinutes", s.chatPassDurationMinutes)
            put("maxChatPassesPerDay", s.maxChatPassesPerDay)
            put("challengeDifficulty", s.challengeDifficulty.name)
            put("settingsLockEnabled", s.settingsLockEnabled)
            put("debugModeEnabled", s.debugModeEnabled)
            put("reduceEffects", s.reduceEffects)
            put("language", s.language.name)
            put("themeMode", s.themeMode.name)
            put("accentPalette", s.accentPalette.name)
            put("perAppReelLimits", JSONObject(s.perAppReelLimits))
            put("perAppTimeLimitsMinutes", JSONObject(s.perAppTimeLimitsMinutes))
        }
        root.put("settings", settingsObj)

        val walletObj = JSONObject().apply {
            put("pointsBalance", b.pointsBalance)
            put("currentStreak", b.currentStreak)
            put("bestStreak", b.bestStreak)
            put("extensionsUsedToday", b.extensionsUsedToday)
            put("chatPassesUsedToday", b.chatPassesUsedToday)
        }
        root.put("wallet", walletObj)

        val dailyArray = JSONArray()
        dailyList.forEach { d ->
            dailyArray.put(
                JSONObject().apply {
                    put("dayKey", d.dayKey)
                    put("totalReels", d.totalReels)
                    put("totalSeconds", d.totalSeconds)
                    put("extensionsUsed", d.extensionsUsed)
                    put("chatPassesUsed", d.chatPassesUsed)
                    put("limitSnapshotReels", d.limitSnapshotReels)
                    put("limitSnapshotMinutes", d.limitSnapshotMinutes)
                    put("updatedAtMillis", d.updatedAtMillis)
                },
            )
        }
        root.put("dailyUsage", dailyArray)

        val appArray = JSONArray()
        appList.forEach { a ->
            appArray.put(
                JSONObject().apply {
                    put("dayKey", a.dayKey)
                    put("packageName", a.packageName)
                    put("reelsCount", a.reelsCount)
                    put("secondsSpent", a.secondsSpent)
                },
            )
        }
        root.put("appDailyUsage", appArray)

        return root.toString(2)
    }

    suspend fun importBackupJson(rawJson: String): Result<Unit> = runCatching {
        val root = JSONObject(rawJson)
        val settingsObj = root.getJSONObject("settings")
        val enabledJson = settingsObj.optJSONArray("enabledPackages")
        val enabledSet = mutableSetOf<String>()
        if (enabledJson != null) {
            for (i in 0 until enabledJson.length()) {
                val pkg = enabledJson.optString(i)
                if (pkg.isNotBlank()) enabledSet.add(pkg)
            }
        } else {
            enabledSet.addAll(AppConfig.defaultEnabledPackages)
        }

        val perAppReelsMap = mutableMapOf<String, Int>()
        val perAppReelsObj = settingsObj.optJSONObject("perAppReelLimits")
        if (perAppReelsObj != null) {
            val keys = perAppReelsObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                perAppReelsMap[k] = perAppReelsObj.optInt(k, 30)
            }
        }

        val perAppTimeMap = mutableMapOf<String, Int>()
        val perAppTimeObj = settingsObj.optJSONObject("perAppTimeLimitsMinutes")
        if (perAppTimeObj != null) {
            val keys = perAppTimeObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                perAppTimeMap[k] = perAppTimeObj.optInt(k, 30)
            }
        }

        val restoredSettings = AppSettings(
            onboardingCompleted = settingsObj.optBoolean("onboardingCompleted", true),
            protectionEnabled = settingsObj.optBoolean("protectionEnabled", true),
            limitMode = runCatching { LimitMode.valueOf(settingsObj.optString("limitMode")) }.getOrDefault(LimitMode.REEL_COUNT),
            dailyReelLimit = settingsObj.optInt("dailyReelLimit", 30).coerceIn(1, 500),
            dailyTimeLimitMinutes = settingsObj.optInt("dailyTimeLimitMinutes", 30).coerceIn(1, 480),
            perAppOverrideEnabled = settingsObj.optBoolean("perAppOverrideEnabled", false),
            perAppReelLimits = perAppReelsMap,
            perAppTimeLimitsMinutes = perAppTimeMap,
            resetHour = settingsObj.optInt("resetHour", 0).coerceIn(0, 23),
            resetMinute = settingsObj.optInt("resetMinute", 0).coerceIn(0, 59),
            enabledPackages = enabledSet,
            notifyAt50 = settingsObj.optBoolean("notifyAt50", true),
            notifyAt80 = settingsObj.optBoolean("notifyAt80", true),
            notifyAt100 = settingsObj.optBoolean("notifyAt100", true),
            nudgeEveryNReels = settingsObj.optInt("nudgeEveryNReels", 10).coerceIn(0, 100),
            pillShowAlwaysInMonitoredApp = settingsObj.optBoolean("pillShowAlwaysInMonitoredApp", false),
            pillHidden = settingsObj.optBoolean("pillHidden", false),
            pillSizeScale = settingsObj.optDouble("pillSizeScale", 1.0).toFloat().coerceIn(0.75f, 1.4f),
            pillOpacity = settingsObj.optDouble("pillOpacity", 0.95).toFloat().coerceIn(0.35f, 1.0f),
            pillVerticalOffsetDp = settingsObj.optInt("pillVerticalOffsetDp", 12).coerceIn(0, 80),
            debugModeEnabled = settingsObj.optBoolean("debugModeEnabled", false),
            mathRewardReels = settingsObj.optInt("mathRewardReels", 5).coerceIn(1, 30),
            mathRewardMinutes = settingsObj.optInt("mathRewardMinutes", 5).coerceIn(1, 30),
            maxExtensionsPerDay = settingsObj.optInt("maxExtensionsPerDay", 5).coerceIn(1, 20),
            chatPassDurationMinutes = settingsObj.optInt("chatPassDurationMinutes", 5).coerceIn(1, 30),
            maxChatPassesPerDay = settingsObj.optInt("maxChatPassesPerDay", 3).coerceIn(1, 10),
            challengeDifficulty = runCatching { ChallengeDifficulty.valueOf(settingsObj.optString("challengeDifficulty")) }
                .getOrDefault(ChallengeDifficulty.MEDIUM),
            settingsLockEnabled = settingsObj.optBoolean("settingsLockEnabled", true),
            reduceEffects = settingsObj.optBoolean("reduceEffects", false),
            language = runCatching { AppLanguage.valueOf(settingsObj.optString("language")) }.getOrDefault(AppLanguage.BENGALI),
            themeMode = runCatching { ThemeMode.valueOf(settingsObj.optString("themeMode")) }.getOrDefault(ThemeMode.DARK),
            accentPalette = runCatching { AccentPalette.valueOf(settingsObj.optString("accentPalette")) }.getOrDefault(AccentPalette.MINT),
        )

        val walletObj = root.optJSONObject("wallet")
        val dailyArray = root.optJSONArray("dailyUsage")
        val appArray = root.optJSONArray("appDailyUsage")

        stateMutex.withLock {
            usageDao.clearAllDaily()
            usageDao.clearAllAppDaily()

            if (dailyArray != null) {
                for (i in 0 until dailyArray.length()) {
                    val obj = dailyArray.getJSONObject(i)
                    usageDao.upsertDailyUsage(
                        DailyUsageEntity(
                            dayKey = obj.getString("dayKey"),
                            totalReels = obj.optInt("totalReels", 0),
                            totalSeconds = obj.optInt("totalSeconds", 0),
                            extensionsUsed = obj.optInt("extensionsUsed", 0),
                            chatPassesUsed = obj.optInt("chatPassesUsed", 0),
                            limitSnapshotReels = obj.optInt("limitSnapshotReels", restoredSettings.dailyReelLimit),
                            limitSnapshotMinutes = obj.optInt("limitSnapshotMinutes", restoredSettings.dailyTimeLimitMinutes),
                            updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis()),
                        ),
                    )
                }
            }
            if (appArray != null) {
                val appEntities = mutableListOf<AppDailyUsageEntity>()
                for (i in 0 until appArray.length()) {
                    val obj = appArray.getJSONObject(i)
                    appEntities.add(
                        AppDailyUsageEntity(
                            dayKey = obj.getString("dayKey"),
                            packageName = obj.getString("packageName"),
                            reelsCount = obj.optInt("reelsCount", 0),
                            secondsSpent = obj.optInt("secondsSpent", 0),
                        ),
                    )
                }
                if (appEntities.isNotEmpty()) {
                    usageDao.upsertAppDailyUsages(appEntities)
                }
            }

            settingsRepository.saveSettings(restoredSettings)
            val now = System.currentTimeMillis()
            val todayKey = LimitEngine.computeLogicalDayKey(now, restoredSettings.resetHour, restoredSettings.resetMinute)
            val todayRow = usageDao.getDailyUsage(todayKey)
            val todayApps = usageDao.getAppUsageForDay(todayKey)
            val restoredBudget = DailyBudgetState(
                logicalDayKey = todayKey,
                totalReels = todayRow?.totalReels ?: 0,
                totalSeconds = todayRow?.totalSeconds ?: 0,
                perAppUsage = todayApps.associate { it.packageName to AppUsageCount(it.reelsCount, it.secondsSpent) },
                extensionsUsedToday = walletObj?.optInt("extensionsUsedToday", todayRow?.extensionsUsed ?: 0) ?: 0,
                chatPassesUsedToday = walletObj?.optInt("chatPassesUsedToday", todayRow?.chatPassesUsed ?: 0) ?: 0,
                pointsBalance = walletObj?.optInt("pointsBalance", 0) ?: 0,
                currentStreak = walletObj?.optInt("currentStreak", 0) ?: 0,
                bestStreak = walletObj?.optInt("bestStreak", 0) ?: 0,
            )
            settingsRepository.saveBudgetExtras(restoredBudget)
            _state.update { it.copy(settings = restoredSettings, budget = restoredBudget) }
        }
    }

    suspend fun resetAllData() {
        debouncedPersistJob?.cancel()
        stateMutex.withLock {
            usageDao.clearAllDaily()
            usageDao.clearAllAppDaily()
            settingsRepository.clearAll()
            val defaultSettings = AppSettings(onboardingCompleted = true)
            val todayKey = LimitEngine.computeLogicalDayKey(
                System.currentTimeMillis(),
                defaultSettings.resetHour,
                defaultSettings.resetMinute,
            )
            val freshBudget = DailyBudgetState(logicalDayKey = todayKey)
            settingsRepository.saveSettings(defaultSettings)
            settingsRepository.saveBudgetExtras(freshBudget)
            _state.update {
                it.copy(
                    settings = defaultSettings,
                    budget = freshBudget,
                    currentForegroundPackage = null,
                    isReelsScreenVisible = false,
                )
            }
        }
    }

    private fun scheduleDebouncedPersist() {
        debouncedPersistJob?.cancel()
        debouncedPersistJob = scope.launch {
            delay(2_000L)
            stateMutex.withLock {
                val current = _state.value
                settingsRepository.saveBudgetExtras(current.budget)
                persistBudgetImmediateLocked(current.budget, current.settings)
            }
        }
    }

    private suspend fun persistBudgetImmediateLocked(
        budget: DailyBudgetState,
        settings: AppSettings,
    ) {
        if (budget.logicalDayKey.isBlank()) return
        usageDao.upsertDailyUsage(
            DailyUsageEntity(
                dayKey = budget.logicalDayKey,
                totalReels = budget.totalReels,
                totalSeconds = budget.totalSeconds,
                extensionsUsed = budget.extensionsUsedToday,
                chatPassesUsed = budget.chatPassesUsedToday,
                limitSnapshotReels = settings.dailyReelLimit,
                limitSnapshotMinutes = settings.dailyTimeLimitMinutes,
                updatedAtMillis = System.currentTimeMillis(),
            ),
        )
        if (budget.perAppUsage.isNotEmpty()) {
            val entities = budget.perAppUsage.map { (pkg, count) ->
                AppDailyUsageEntity(
                    dayKey = budget.logicalDayKey,
                    packageName = pkg,
                    reelsCount = count.reels,
                    secondsSpent = count.seconds,
                )
            }
            usageDao.upsertAppDailyUsages(entities)
        }
    }

    private suspend fun pruneOldHistory() {
        val cutoff = LocalDate.now().minusDays(LimitEngine.MAX_HISTORY_DAYS.toLong())
            .format(DateTimeFormatter.ISO_LOCAL_DATE)
        usageDao.pruneDailyOlderThan(cutoff)
        usageDao.pruneAppDailyOlderThan(cutoff)
    }

    fun checkAccessibilityEnabled(): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return false
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        val expectedPackage = context.packageName
        val expectedClass = ReelGuardAccessibilityService::class.java.name
        if (enabledServices.any {
                it.resolveInfo?.serviceInfo?.packageName == expectedPackage &&
                    it.resolveInfo?.serviceInfo?.name == expectedClass
            }
        ) {
            return true
        }
        val flat = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return flat.contains(expectedPackage) && flat.contains("ReelGuardAccessibilityService")
    }

    fun checkOverlayGranted(): Boolean = Settings.canDrawOverlays(context)

    fun checkNotificationsGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun checkBatteryUnrestricted(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }
}
