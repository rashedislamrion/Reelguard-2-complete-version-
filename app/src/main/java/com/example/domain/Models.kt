package com.example.domain

enum class LimitMode {
    REEL_COUNT,
    TIME_ONLY,
    BOTH,
}

enum class DetectionMode {
    AUTO,
    STRICT,
    AGGRESSIVE,
}

enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT,
    AMOLED,
}

enum class AccentPalette(val colorHex: Long, val label: String) {
    MINT(0xFF2EE6A6L, "Mint"),
    SKY(0xFF7BD0FFL, "Sky"),
    VIOLET(0xFFC084FCL, "Violet"),
    AMBER(0xFFFFB955L, "Amber"),
    ROSE(0xFFFF85A1L, "Rose"),
    LIME(0xFFA3E635L, "Lime"),
}

enum class AppLanguage(val tag: String) {
    AUTO("auto"),
    BENGALI("bn"),
    ENGLISH("en"),
}

enum class ChallengeDifficulty {
    EASY,
    MEDIUM,
    HARD,
}

enum class ThresholdColorZone {
    MINT,
    AMBER,
    RED,
}

enum class OemBrand(val displayName: String) {
    XIAOMI("Xiaomi (MIUI/HyperOS)"),
    SAMSUNG("Samsung (OneUI)"),
    OPPO("Oppo / Realme / OnePlus"),
    VIVO("Vivo / iQOO"),
    HUAWEI("Huawei / Honor"),
    INFINIX("Infinix / Tecno / Itel");

    companion object {
        fun detectFromManufacturer(): OemBrand {
            val m = android.os.Build.MANUFACTURER.lowercase()
            return when {
                m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> XIAOMI
                m.contains("samsung") -> SAMSUNG
                m.contains("oppo") || m.contains("realme") || m.contains("oneplus") -> OPPO
                m.contains("vivo") || m.contains("iqoo") -> VIVO
                m.contains("huawei") || m.contains("honor") -> HUAWEI
                else -> INFINIX
            }
        }
    }
}

data class AppUsageCount(
    val reels: Int = 0,
    val seconds: Int = 0,
)

data class AppSettings(
    val onboardingCompleted: Boolean = false,
    val protectionEnabled: Boolean = true,
    val limitMode: LimitMode = LimitMode.REEL_COUNT,
    val detectionMode: DetectionMode = DetectionMode.AUTO,
    val dailyReelLimit: Int = 30,
    val dailyTimeLimitMinutes: Int = 30,
    val perAppOverrideEnabled: Boolean = false,
    val perAppReelLimits: Map<String, Int> = emptyMap(),
    val perAppTimeLimitsMinutes: Map<String, Int> = emptyMap(),
    val resetHour: Int = 0,
    val resetMinute: Int = 0,
    val enabledPackages: Set<String> = AppConfig.defaultEnabledPackages,
    val notifyAt50: Boolean = true,
    val notifyAt80: Boolean = true,
    val notifyAt100: Boolean = true,
    val nudgeEveryNReels: Int = 10,
    val pillShowAlwaysInMonitoredApp: Boolean = false,
    val pillHidden: Boolean = false,
    val pillSizeScale: Float = 1.0f,
    val pillOpacity: Float = 0.95f,
    val pillVerticalOffsetDp: Int = 12,
    val mathRewardReels: Int = 5,
    val mathRewardMinutes: Int = 5,
    val maxExtensionsPerDay: Int = 5,
    val chatPassDurationMinutes: Int = 5,
    val maxChatPassesPerDay: Int = 3,
    val challengeDifficulty: ChallengeDifficulty = ChallengeDifficulty.MEDIUM,
    val settingsLockEnabled: Boolean = true,
    val debugModeEnabled: Boolean = false,
    val reduceEffects: Boolean = false,
    val language: AppLanguage = AppLanguage.BENGALI,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPalette: AccentPalette = AccentPalette.MINT,
)

data class DailyBudgetState(
    val logicalDayKey: String = "",
    val totalReels: Int = 0,
    val totalSeconds: Int = 0,
    val perAppUsage: Map<String, AppUsageCount> = emptyMap(),
    val bonusReelsToday: Int = 0,
    val bonusSecondsToday: Int = 0,
    val extensionsUsedToday: Int = 0,
    val chatPassesUsedToday: Int = 0,
    val chatPassEndsAtMillis: Long = 0L,
    val pointsBalance: Int = 0,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val lastReelCountedAtMillis: Long = 0L,
    val notifiedThresholdsToday: Set<Int> = emptySet(),
    val protectionActiveToday: Boolean = true,
)

data class DiagnosticsState(
    val serviceConnected: Boolean = false,
    val serviceConnectedAtMillis: Long = 0L,
    val lastEventPackage: String? = null,
    val lastEventType: String? = null,
    val lastEventAtMillis: Long = 0L,
    val eventsReceivedCount: Long = 0L,
    val eventsFromMonitoredCount: Long = 0L,
    val lastDetectionIsReels: Boolean = false,
    val lastDetectionScore: Int = 0,
    val lastDetectionMatchedIds: String = "",
    val lastDetectionExcludedMatch: String = "",
    val lastDetectionRule: String = "idle",
    val lastCountAtMillis: Long = 0L,
    val swipesCounted: Long = 0L,
    val ignoredDuplicateEvents: Long = 0L,
    val overlayMode: String = "none",
    val lastOverlayError: String? = null,
)

data class ProgressSnapshot(
    val reelsUsed: Int,
    val reelLimit: Int,
    val secondsUsed: Int,
    val timeLimitSeconds: Int,
    val ratio: Float,
    val percent: Int,
    val zone: ThresholdColorZone,
    val isLocked: Boolean,
    val remainingReels: Int,
    val remainingSeconds: Int,
)

data class RuntimeProtectionState(
    val settings: AppSettings = AppSettings(),
    val budget: DailyBudgetState = DailyBudgetState(),
    val diagnostics: DiagnosticsState = DiagnosticsState(),
    val currentForegroundPackage: String? = null,
    val isReelsScreenVisible: Boolean = false,
    val lastDetectorRule: String = "idle",
    val isAccessibilityEnabled: Boolean = false,
    val isOverlayGranted: Boolean = false,
    val isNotificationsGranted: Boolean = true,
    val isBatteryUnrestricted: Boolean = false,
)

data class DailyHistorySummary(
    val dayKey: String,
    val totalReels: Int,
    val totalSeconds: Int,
    val limitSnapshotReels: Int,
    val limitSnapshotMinutes: Int,
)
