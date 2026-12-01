package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.ReelGuardApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Re-displays the silent "Protection active" foreground notification after device reboot
 * or app update if protection is enabled.
 */
class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val pendingResult = goAsync()
        val app = context.applicationContext as? ReelGuardApp
        if (app == null) {
            pendingResult.finish()
            return
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.repository.ensureInitialized()
                val settings = app.repository.state.value.settings
                if (settings.onboardingCompleted && settings.protectionEnabled) {
                    ProtectionForegroundService.startSafely(context)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
