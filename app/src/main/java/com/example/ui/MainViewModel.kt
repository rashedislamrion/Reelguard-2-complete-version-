package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ReelGuardApp
import com.example.data.DailyUsageEntity
import com.example.data.ReelGuardRepository
import com.example.domain.AccentPalette
import com.example.domain.AppLanguage
import com.example.domain.AppSettings
import com.example.domain.ChallengeDifficulty
import com.example.domain.DailyHistorySummary
import com.example.domain.LimitEngine
import com.example.domain.LimitMode
import com.example.domain.ProgressSnapshot
import com.example.domain.RuntimeProtectionState
import com.example.domain.ThemeMode
import com.example.service.ProtectionForegroundService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(
    val initialized: Boolean = false,
    val runtime: RuntimeProtectionState = RuntimeProtectionState(),
    val progress: ProgressSnapshot = LimitEngine.computeProgress(
        RuntimeProtectionState().budget,
        RuntimeProtectionState().settings,
    ),
    val history90Days: List<DailyHistorySummary> = emptyList(),
    val chatPassActive: Boolean = false,
    val chatPassRemainingSeconds: Int = 0,
    val statusMessage: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: ReelGuardRepository = (application as ReelGuardApp).repository
    private val initializedFlow = MutableStateFlow(false)
    private val statusMessageFlow = MutableStateFlow<String?>(null)

    private val tickerFlow = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1_000L)
        }
    }

    val uiState: StateFlow<MainUiState> = combine(
        initializedFlow,
        repository.state,
        repository.historyLast90Days,
        tickerFlow,
        statusMessageFlow,
    ) { initialized, runtime, history, nowMillis, message ->
        val progress = LimitEngine.computeProgress(runtime.budget, runtime.settings, packageName = null, nowMillis = nowMillis)
        val chatActive = LimitEngine.isChatPassActive(runtime.budget, nowMillis)
        val chatLeft = LimitEngine.chatPassRemainingSeconds(runtime.budget, nowMillis)
        MainUiState(
            initialized = initialized,
            runtime = runtime,
            progress = progress,
            history90Days = history,
            chatPassActive = chatActive,
            chatPassRemainingSeconds = chatLeft,
            statusMessage = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MainUiState(),
    )

    init {
        viewModelScope.launch {
            repository.ensureInitialized()
            repository.checkAndApplyRollover()
            repository.refreshPermissionStatuses()
            initializedFlow.value = true
            val settings = repository.state.value.settings
            if (settings.onboardingCompleted && settings.protectionEnabled) {
                ProtectionForegroundService.startSafely(getApplication())
            }
        }
    }

    fun refreshPermissions() {
        viewModelScope.launch {
            repository.checkAndApplyRollover()
            repository.refreshPermissionStatuses()
        }
    }

    fun clearStatusMessage() {
        statusMessageFlow.value = null
    }

    fun setStatusMessage(msg: String) {
        statusMessageFlow.value = msg
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            repository.updateSettings { it.copy(onboardingCompleted = true) }
            if (repository.state.value.settings.protectionEnabled) {
                ProtectionForegroundService.startSafely(getApplication())
            }
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(language = language) }
        }
    }

    fun setThemeMode(themeMode: ThemeMode) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(themeMode = themeMode) }
        }
    }

    fun setAccentPalette(palette: AccentPalette) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(accentPalette = palette) }
        }
    }

    fun setProtectionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(protectionEnabled = enabled) }
            if (enabled) {
                ProtectionForegroundService.startSafely(getApplication())
            }
        }
    }

    fun setLimitMode(mode: LimitMode) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(limitMode = mode) }
        }
    }

    fun setDailyReelLimit(limit: Int) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(dailyReelLimit = limit.coerceIn(1, 500)) }
        }
    }

    fun setDailyTimeLimitMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(dailyTimeLimitMinutes = minutes.coerceIn(1, 480)) }
        }
    }

    fun setPerAppOverrideEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(perAppOverrideEnabled = enabled) }
        }
    }

    fun setPerAppLimit(packageName: String, reels: Int, minutes: Int) {
        viewModelScope.launch {
            repository.updateSettings { current ->
                current.copy(
                    perAppReelLimits = current.perAppReelLimits.toMutableMap().apply {
                        put(packageName, reels.coerceIn(1, 500))
                    },
                    perAppTimeLimitsMinutes = current.perAppTimeLimitsMinutes.toMutableMap().apply {
                        put(packageName, minutes.coerceIn(1, 480))
                    },
                )
            }
        }
    }

    fun setResetTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(resetHour = hour.coerceIn(0, 23), resetMinute = minute.coerceIn(0, 59))
            }
        }
    }

    fun setAppEnabled(packageName: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { current ->
                val updated = current.enabledPackages.toMutableSet()
                if (enabled) updated.add(packageName) else updated.remove(packageName)
                current.copy(enabledPackages = updated)
            }
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            repository.updateSettings(transform)
        }
    }

    fun setChallengeDifficulty(difficulty: ChallengeDifficulty) {
        updateSettings { it.copy(challengeDifficulty = difficulty) }
    }

    fun startChatPass() {
        viewModelScope.launch {
            repository.startChatPass()
        }
    }

    fun endChatPass() {
        viewModelScope.launch {
            repository.endChatPass()
        }
    }

    suspend fun exportBackupJson(): String = repository.exportBackupJson()

    fun importBackupJson(rawJson: String, successMsg: String, errorPrefix: String) {
        viewModelScope.launch {
            val result = repository.importBackupJson(rawJson)
            statusMessageFlow.value = if (result.isSuccess) {
                successMsg
            } else {
                "$errorPrefix ${result.exceptionOrNull()?.localizedMessage ?: "Invalid JSON"}"
            }
        }
    }

    fun resetAllData() {
        viewModelScope.launch {
            repository.resetAllData()
        }
    }

    fun triggerDiagnosticCommand(command: com.example.data.DiagnosticCommand) {
        repository.sendDiagnosticCommand(command)
    }
}
