package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.AccentPalette
import com.example.domain.AppConfig
import com.example.domain.AppLanguage
import com.example.domain.AppSettings
import com.example.domain.ChallengeDifficulty
import com.example.domain.DailyBudgetState
import com.example.domain.LimitMode
import com.example.domain.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.reelGuardDataStore by preferencesDataStore(name = "reelguard_prefs")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val PROTECTION_ENABLED = booleanPreferencesKey("protection_enabled")
        val LIMIT_MODE = stringPreferencesKey("limit_mode")
        val DAILY_REEL_LIMIT = intPreferencesKey("daily_reel_limit")
        val DAILY_TIME_LIMIT_MIN = intPreferencesKey("daily_time_limit_min")
        val PER_APP_OVERRIDE = booleanPreferencesKey("per_app_override")
        val PER_APP_REEL_LIMITS_JSON = stringPreferencesKey("per_app_reel_limits_json")
        val PER_APP_TIME_LIMITS_JSON = stringPreferencesKey("per_app_time_limits_json")
        val RESET_HOUR = intPreferencesKey("reset_hour")
        val RESET_MINUTE = intPreferencesKey("reset_minute")
        val ENABLED_PACKAGES = stringSetPreferencesKey("enabled_packages")
        val NOTIFY_50 = booleanPreferencesKey("notify_50")
        val NOTIFY_80 = booleanPreferencesKey("notify_80")
        val NOTIFY_100 = booleanPreferencesKey("notify_100")
        val NUDGE_EVERY_N = intPreferencesKey("nudge_every_n")
        val PILL_SHOW_ALWAYS = booleanPreferencesKey("pill_show_always")
        val PILL_HIDDEN = booleanPreferencesKey("pill_hidden")
        val PILL_SIZE_SCALE = floatPreferencesKey("pill_size_scale")
        val PILL_OPACITY = floatPreferencesKey("pill_opacity")
        val PILL_VERTICAL_OFFSET = intPreferencesKey("pill_vertical_offset")
        val MATH_REWARD_REELS = intPreferencesKey("math_reward_reels")
        val MATH_REWARD_MINUTES = intPreferencesKey("math_reward_minutes")
        val MAX_EXTENSIONS_DAY = intPreferencesKey("max_extensions_day")
        val CHAT_PASS_DURATION_MIN = intPreferencesKey("chat_pass_duration_min")
        val MAX_CHAT_PASSES_DAY = intPreferencesKey("max_chat_passes_day")
        val CHALLENGE_DIFFICULTY = stringPreferencesKey("challenge_difficulty")
        val SETTINGS_LOCK = booleanPreferencesKey("settings_lock")
        val DEBUG_MODE = booleanPreferencesKey("debug_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")

        // Budget runtime keys
        val LAST_LOGICAL_DAY = stringPreferencesKey("last_logical_day")
        val BONUS_REELS_TODAY = intPreferencesKey("bonus_reels_today")
        val BONUS_SECONDS_TODAY = intPreferencesKey("bonus_seconds_today")
        val EXTENSIONS_USED_TODAY = intPreferencesKey("extensions_used_today")
        val CHAT_PASSES_USED_TODAY = intPreferencesKey("chat_passes_used_today")
        val CHAT_PASS_ENDS_AT = longPreferencesKey("chat_pass_ends_at")
        val POINTS_BALANCE = intPreferencesKey("points_balance")
        val CURRENT_STREAK = intPreferencesKey("current_streak")
        val BEST_STREAK = intPreferencesKey("best_streak")
        val NOTIFIED_THRESHOLDS = stringSetPreferencesKey("notified_thresholds")
        val PROTECTION_ACTIVE_TODAY = booleanPreferencesKey("protection_active_today")
    }

    val settingsFlow: Flow<AppSettings> = context.reelGuardDataStore.data.map { prefs ->
        mapSettings(prefs)
    }

    suspend fun getSettingsOnce(): AppSettings = mapSettings(context.reelGuardDataStore.data.first())

    suspend fun getBudgetExtrasOnce(): DailyBudgetState {
        val prefs = context.reelGuardDataStore.data.first()
        return DailyBudgetState(
            logicalDayKey = prefs[Keys.LAST_LOGICAL_DAY] ?: "",
            bonusReelsToday = prefs[Keys.BONUS_REELS_TODAY] ?: 0,
            bonusSecondsToday = prefs[Keys.BONUS_SECONDS_TODAY] ?: 0,
            extensionsUsedToday = prefs[Keys.EXTENSIONS_USED_TODAY] ?: 0,
            chatPassesUsedToday = prefs[Keys.CHAT_PASSES_USED_TODAY] ?: 0,
            chatPassEndsAtMillis = prefs[Keys.CHAT_PASS_ENDS_AT] ?: 0L,
            pointsBalance = prefs[Keys.POINTS_BALANCE] ?: 0,
            currentStreak = prefs[Keys.CURRENT_STREAK] ?: 0,
            bestStreak = prefs[Keys.BEST_STREAK] ?: 0,
            notifiedThresholdsToday = prefs[Keys.NOTIFIED_THRESHOLDS]?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet(),
            protectionActiveToday = prefs[Keys.PROTECTION_ACTIVE_TODAY] ?: true,
        )
    }

    suspend fun saveSettings(settings: AppSettings) {
        context.reelGuardDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = settings.onboardingCompleted
            prefs[Keys.PROTECTION_ENABLED] = settings.protectionEnabled
            prefs[Keys.LIMIT_MODE] = settings.limitMode.name
            prefs[Keys.DAILY_REEL_LIMIT] = settings.dailyReelLimit
            prefs[Keys.DAILY_TIME_LIMIT_MIN] = settings.dailyTimeLimitMinutes
            prefs[Keys.PER_APP_OVERRIDE] = settings.perAppOverrideEnabled
            prefs[Keys.PER_APP_REEL_LIMITS_JSON] = encodeIntMap(settings.perAppReelLimits)
            prefs[Keys.PER_APP_TIME_LIMITS_JSON] = encodeIntMap(settings.perAppTimeLimitsMinutes)
            prefs[Keys.RESET_HOUR] = settings.resetHour
            prefs[Keys.RESET_MINUTE] = settings.resetMinute
            prefs[Keys.ENABLED_PACKAGES] = settings.enabledPackages
            prefs[Keys.NOTIFY_50] = settings.notifyAt50
            prefs[Keys.NOTIFY_80] = settings.notifyAt80
            prefs[Keys.NOTIFY_100] = settings.notifyAt100
            prefs[Keys.NUDGE_EVERY_N] = settings.nudgeEveryNReels
            prefs[Keys.PILL_SHOW_ALWAYS] = settings.pillShowAlwaysInMonitoredApp
            prefs[Keys.PILL_HIDDEN] = settings.pillHidden
            prefs[Keys.PILL_SIZE_SCALE] = settings.pillSizeScale
            prefs[Keys.PILL_OPACITY] = settings.pillOpacity
            prefs[Keys.PILL_VERTICAL_OFFSET] = settings.pillVerticalOffsetDp
            prefs[Keys.MATH_REWARD_REELS] = settings.mathRewardReels
            prefs[Keys.MATH_REWARD_MINUTES] = settings.mathRewardMinutes
            prefs[Keys.MAX_EXTENSIONS_DAY] = settings.maxExtensionsPerDay
            prefs[Keys.CHAT_PASS_DURATION_MIN] = settings.chatPassDurationMinutes
            prefs[Keys.MAX_CHAT_PASSES_DAY] = settings.maxChatPassesPerDay
            prefs[Keys.CHALLENGE_DIFFICULTY] = settings.challengeDifficulty.name
            prefs[Keys.SETTINGS_LOCK] = settings.settingsLockEnabled
            prefs[Keys.DEBUG_MODE] = settings.debugModeEnabled
            prefs[Keys.LANGUAGE] = settings.language.name
            prefs[Keys.THEME_MODE] = settings.themeMode.name
            prefs[Keys.ACCENT_PALETTE] = settings.accentPalette.name
        }
    }

    suspend fun saveBudgetExtras(budget: DailyBudgetState) {
        context.reelGuardDataStore.edit { prefs ->
            prefs[Keys.LAST_LOGICAL_DAY] = budget.logicalDayKey
            prefs[Keys.BONUS_REELS_TODAY] = budget.bonusReelsToday
            prefs[Keys.BONUS_SECONDS_TODAY] = budget.bonusSecondsToday
            prefs[Keys.EXTENSIONS_USED_TODAY] = budget.extensionsUsedToday
            prefs[Keys.CHAT_PASSES_USED_TODAY] = budget.chatPassesUsedToday
            prefs[Keys.CHAT_PASS_ENDS_AT] = budget.chatPassEndsAtMillis
            prefs[Keys.POINTS_BALANCE] = budget.pointsBalance
            prefs[Keys.CURRENT_STREAK] = budget.currentStreak
            prefs[Keys.BEST_STREAK] = budget.bestStreak
            prefs[Keys.NOTIFIED_THRESHOLDS] = budget.notifiedThresholdsToday.map { it.toString() }.toSet()
            prefs[Keys.PROTECTION_ACTIVE_TODAY] = budget.protectionActiveToday
        }
    }

    suspend fun clearAll() {
        context.reelGuardDataStore.edit { it.clear() }
    }

    private fun mapSettings(prefs: Preferences): AppSettings {
        return AppSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            protectionEnabled = prefs[Keys.PROTECTION_ENABLED] ?: true,
            limitMode = prefs[Keys.LIMIT_MODE]?.let { runCatching { LimitMode.valueOf(it) }.getOrNull() }
                ?: LimitMode.REEL_COUNT,
            dailyReelLimit = prefs[Keys.DAILY_REEL_LIMIT] ?: 30,
            dailyTimeLimitMinutes = prefs[Keys.DAILY_TIME_LIMIT_MIN] ?: 30,
            perAppOverrideEnabled = prefs[Keys.PER_APP_OVERRIDE] ?: false,
            perAppReelLimits = decodeIntMap(prefs[Keys.PER_APP_REEL_LIMITS_JSON]),
            perAppTimeLimitsMinutes = decodeIntMap(prefs[Keys.PER_APP_TIME_LIMITS_JSON]),
            resetHour = prefs[Keys.RESET_HOUR] ?: 0,
            resetMinute = prefs[Keys.RESET_MINUTE] ?: 0,
            enabledPackages = prefs[Keys.ENABLED_PACKAGES] ?: AppConfig.defaultEnabledPackages,
            notifyAt50 = prefs[Keys.NOTIFY_50] ?: true,
            notifyAt80 = prefs[Keys.NOTIFY_80] ?: true,
            notifyAt100 = prefs[Keys.NOTIFY_100] ?: true,
            nudgeEveryNReels = prefs[Keys.NUDGE_EVERY_N] ?: 10,
            pillShowAlwaysInMonitoredApp = prefs[Keys.PILL_SHOW_ALWAYS] ?: false,
            pillHidden = prefs[Keys.PILL_HIDDEN] ?: false,
            pillSizeScale = prefs[Keys.PILL_SIZE_SCALE] ?: 1.0f,
            pillOpacity = prefs[Keys.PILL_OPACITY] ?: 0.95f,
            pillVerticalOffsetDp = prefs[Keys.PILL_VERTICAL_OFFSET] ?: 12,
            mathRewardReels = prefs[Keys.MATH_REWARD_REELS] ?: 5,
            mathRewardMinutes = prefs[Keys.MATH_REWARD_MINUTES] ?: 5,
            maxExtensionsPerDay = prefs[Keys.MAX_EXTENSIONS_DAY] ?: 5,
            chatPassDurationMinutes = prefs[Keys.CHAT_PASS_DURATION_MIN] ?: 5,
            maxChatPassesPerDay = prefs[Keys.MAX_CHAT_PASSES_DAY] ?: 3,
            challengeDifficulty = prefs[Keys.CHALLENGE_DIFFICULTY]?.let { runCatching { ChallengeDifficulty.valueOf(it) }.getOrNull() }
                ?: ChallengeDifficulty.MEDIUM,
            settingsLockEnabled = prefs[Keys.SETTINGS_LOCK] ?: true,
            debugModeEnabled = prefs[Keys.DEBUG_MODE] ?: false,
            language = prefs[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                ?: AppLanguage.BENGALI,
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.DARK,
            accentPalette = prefs[Keys.ACCENT_PALETTE]?.let { runCatching { AccentPalette.valueOf(it) }.getOrNull() }
                ?: AccentPalette.MINT,
        )
    }

    private fun encodeIntMap(map: Map<String, Int>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    private fun decodeIntMap(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = mutableMapOf<String, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                result[key] = obj.optInt(key, 30)
            }
            result
        }.getOrDefault(emptyMap())
    }
}
