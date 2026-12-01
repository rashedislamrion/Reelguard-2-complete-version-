package com.example.ui

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.example.domain.OemBrand

object IntentHelpers {

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openAppInfoSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openOverlayPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(intent) }.isFailure) {
            openAppInfoSettings(context)
        }
    }

    fun openNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    @SuppressLint("BatteryLife")
    fun requestIgnoreBatteryOptimization(context: Context) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm != null && !pm.isIgnoringBatteryOptimizations(context.packageName)) {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(intent) }.isSuccess) return
        }
        val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(fallback) }.isFailure) {
            openAppInfoSettings(context)
        }
    }

    fun openOemAutoStartSettings(context: Context, brand: OemBrand) {
        val candidates: List<Pair<String, String>> = when (brand) {
            OemBrand.XIAOMI -> listOf(
                "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
            )
            OemBrand.SAMSUNG -> listOf(
                "com.samsung.android.lool" to "com.samsung.android.sm.battery.ui.BatteryActivity",
                "com.samsung.android.sm" to "com.samsung.android.sm.ui.battery.BatteryActivity",
            )
            OemBrand.OPPO -> listOf(
                "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
                "com.oppo.safe" to "com.oppo.safe.permission.startup.StartupAppListActivity",
            )
            OemBrand.VIVO -> listOf(
                "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity",
                "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
            )
            OemBrand.HUAWEI -> listOf(
                "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            )
            OemBrand.INFINIX -> listOf(
                "com.transsion.phonemaster" to "com.cyin.himgr.autostart.AutoStartActivity",
            )
        }

        for ((pkg, cls) in candidates) {
            val intent = Intent().apply {
                component = ComponentName(pkg, cls)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(intent) }.isSuccess) return
        }
        requestIgnoreBatteryOptimization(context)
    }

    fun oemInstructionText(brand: OemBrand, isBengali: Boolean): String {
        return if (isBengali) {
            when (brand) {
                OemBrand.XIAOMI -> "Security অ্যাপ > Permissions > Autostart-এ ReelGuard চালু করুন এবং Battery saver থেকে \"No restrictions\" বেছে নিন।"
                OemBrand.SAMSUNG -> "Settings > Battery & device care > Background usage limits > Never sleeping apps-এ ReelGuard যোগ করুন।"
                OemBrand.OPPO -> "Settings > Battery > More battery settings > Allow background activity ও Auto-launch চালু করুন।"
                OemBrand.VIVO -> "Settings > Battery > Background power consumption management > ReelGuard-এ \"High background power\" দিন।"
                OemBrand.HUAWEI -> "Settings > Battery > App launch > ReelGuard অটোমেটিক বন্ধ করে Auto-launch ও Run in background চালু করুন।"
                OemBrand.INFINIX -> "Phone Master > Auto-start management > ReelGuard চালু করুন এবং Battery optimization বন্ধ রাখুন।"
            }
        } else {
            when (brand) {
                OemBrand.XIAOMI -> "Allow Autostart in Security > Permissions > Autostart, and set Battery Saver to \"No restrictions\"."
                OemBrand.SAMSUNG -> "Go to Battery & Device Care > Background usage limits > Add ReelGuard to \"Never sleeping apps\"."
                OemBrand.OPPO -> "Open Settings > Battery > More Settings > Enable \"Allow Background Activity\" & Auto-launch."
                OemBrand.VIVO -> "Navigate to Settings > Battery > Background power consumption > Choose \"High background power\"."
                OemBrand.HUAWEI -> "Go to Battery > App launch > Toggle off automatic and enable Auto-launch & Run in background."
                OemBrand.INFINIX -> "Open Phone Master > Auto-start management > Enable ReelGuard toggle and disable battery restriction."
            }
        }
    }
}
