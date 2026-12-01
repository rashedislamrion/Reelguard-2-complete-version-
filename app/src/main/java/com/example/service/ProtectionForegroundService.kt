package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.ReelGuardApp
import com.example.data.ProtectionEvent
import com.example.domain.LimitEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Low-importance foreground service (specialUse on Android 14+) keeping ReelGuard
 * reliable across OEM memory managers and dispatching budget threshold alerts.
 */
class ProtectionForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectJob: Job? = null
    private var eventsJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        val repo = (application as ReelGuardApp).repository

        collectJob = serviceScope.launch {
            repo.ensureInitialized()
            repo.state.collectLatest { runtime ->
                val progress = LimitEngine.computeProgress(runtime.budget, runtime.settings)
                val notif = NotificationHelper.buildForegroundNotification(
                    context = this@ProtectionForegroundService,
                    language = runtime.settings.language,
                    protectionEnabled = runtime.settings.protectionEnabled,
                    limitMode = runtime.settings.limitMode,
                    reelsUsed = progress.reelsUsed,
                    reelLimit = progress.reelLimit,
                    secondsUsed = progress.secondsUsed,
                    timeLimitSeconds = progress.timeLimitSeconds,
                )
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
                nm?.notify(NotificationHelper.NOTIF_ID_FOREGROUND, notif)
            }
        }

        eventsJob = serviceScope.launch {
            repo.events.collectLatest { event ->
                val lang = repo.state.value.settings.language
                when (event) {
                    is ProtectionEvent.BudgetThresholdCrossed -> {
                        NotificationHelper.showBudgetAlert(
                            context = this@ProtectionForegroundService,
                            language = lang,
                            percent = event.percent,
                            reelsUsed = event.reelsUsed,
                            reelLimit = event.reelLimit,
                            remainingSeconds = event.remainingSeconds,
                        )
                    }
                    ProtectionEvent.ChatPassExpired -> {
                        NotificationHelper.showChatPassExpiredAlert(this@ProtectionForegroundService, lang)
                    }
                    is ProtectionEvent.PillNudgeTriggered -> Unit
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        return START_STICKY
    }

    override fun onDestroy() {
        collectJob?.cancel()
        eventsJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startAsForeground() {
        try {
            val repo = (application as ReelGuardApp).repository
            val runtime = repo.state.value
            val progress = LimitEngine.computeProgress(runtime.budget, runtime.settings)
            val notification = NotificationHelper.buildForegroundNotification(
                context = this,
                language = runtime.settings.language,
                protectionEnabled = runtime.settings.protectionEnabled,
                limitMode = runtime.settings.limitMode,
                reelsUsed = progress.reelsUsed,
                reelLimit = progress.reelLimit,
                secondsUsed = progress.secondsUsed,
                timeLimitSeconds = progress.timeLimitSeconds,
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NotificationHelper.NOTIF_ID_FOREGROUND,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(NotificationHelper.NOTIF_ID_FOREGROUND, notification)
            }
        } catch (e: Exception) {
            android.util.Log.w("ReelGuard", "startAsForeground failed: ${e.message}")
        }
    }

    companion object {
        fun startSafely(context: Context) {
            val intent = Intent(context, ProtectionForegroundService::class.java)
            runCatching {
                try {
                    ContextCompat.startForegroundService(context, intent)
                } catch (e: Exception) {
                    android.util.Log.w("ReelGuard", "startSafely failed: ${e.message}")
                }
            }
        }
    }
}
