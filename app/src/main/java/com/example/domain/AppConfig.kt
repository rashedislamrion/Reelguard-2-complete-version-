package com.example.domain

/**
 * Single configuration registry for all short-video applications monitored by ReelGuard.
 * Keep package names in sync with res/xml/accessibility_service_config.xml.
 */
object AppConfig {

    enum class AppGroup(
        val id: String,
        val displayName: String,
        val displayNameBn: String,
        val brandColorHex: Long,
        val shortCode: String,
    ) {
        FACEBOOK("facebook", "Facebook", "ফেসবুক", 0xFF1877F2L, "FB"),
        INSTAGRAM("instagram", "Instagram", "ইনস্টাগ্রাম", 0xFFE4405FL, "IG"),
        TIKTOK("tiktok", "TikTok", "টিকটক", 0xFF2EE6A6L, "TT"),
        YOUTUBE("youtube", "YouTube Shorts", "ইউটিউব শর্টস", 0xFFFF4D4DL, "YT"),
    }

    data class MonitoredAppSpec(
        val packageName: String,
        val displayName: String,
        val displayNameBn: String,
        val group: AppGroup,
        val enabledByDefault: Boolean,
        val isOptional: Boolean = false,
    )

    val monitoredApps: List<MonitoredAppSpec> = listOf(
        MonitoredAppSpec(
            packageName = "com.facebook.katana",
            displayName = "Facebook",
            displayNameBn = "ফেসবুক",
            group = AppGroup.FACEBOOK,
            enabledByDefault = true,
        ),
        MonitoredAppSpec(
            packageName = "com.facebook.lite",
            displayName = "Facebook Lite",
            displayNameBn = "ফেসবুক লাইট",
            group = AppGroup.FACEBOOK,
            enabledByDefault = true,
        ),
        MonitoredAppSpec(
            packageName = "com.instagram.android",
            displayName = "Instagram",
            displayNameBn = "ইনস্টাগ্রাম",
            group = AppGroup.INSTAGRAM,
            enabledByDefault = true,
        ),
        MonitoredAppSpec(
            packageName = "com.instagram.lite",
            displayName = "Instagram Lite",
            displayNameBn = "ইনস্টাগ্রাম লাইট",
            group = AppGroup.INSTAGRAM,
            enabledByDefault = true,
        ),
        MonitoredAppSpec(
            packageName = "com.zhiliaoapp.musically",
            displayName = "TikTok",
            displayNameBn = "টিকটক",
            group = AppGroup.TIKTOK,
            enabledByDefault = true,
        ),
        MonitoredAppSpec(
            packageName = "com.zhiliaoapp.musically.go",
            displayName = "TikTok Lite",
            displayNameBn = "টিকটক লাইট",
            group = AppGroup.TIKTOK,
            enabledByDefault = true,
        ),
        MonitoredAppSpec(
            packageName = "com.ss.android.ugc.trill",
            displayName = "TikTok (Trill)",
            displayNameBn = "টিকটক (Trill)",
            group = AppGroup.TIKTOK,
            enabledByDefault = true,
        ),
        MonitoredAppSpec(
            packageName = "com.google.android.youtube",
            displayName = "YouTube Shorts",
            displayNameBn = "ইউটিউব শর্টস",
            group = AppGroup.YOUTUBE,
            enabledByDefault = false,
            isOptional = true,
        ),
    )

    val defaultEnabledPackages: Set<String> =
        monitoredApps.filter { it.enabledByDefault }.map { it.packageName }.toSet()

    val allMonitoredPackages: Set<String> =
        monitoredApps.map { it.packageName }.toSet()

    private val byPackage: Map<String, MonitoredAppSpec> =
        monitoredApps.associateBy { it.packageName }

    fun findByPackage(packageName: String?): MonitoredAppSpec? =
        packageName?.let { byPackage[it] }

    fun isKnownMonitoredPackage(packageName: String?): Boolean =
        packageName != null && byPackage.containsKey(packageName)
}
