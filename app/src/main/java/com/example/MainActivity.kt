package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.domain.ThemeMode
import com.example.ui.HomeScreen
import com.example.ui.LocaleHelper
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.OnboardingScreen
import com.example.ui.PrivacyScreen
import com.example.ui.ReelGuardBottomBar
import com.example.ui.ReelGuardTopBar
import com.example.ui.SettingsScreen
import com.example.ui.StatsScreen
import com.example.ui.TopTab
import com.example.ui.theme.ReelGuardTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val lifecycleOwner = LocalLifecycleOwner.current

            val isDark = when (uiState.runtime.settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK, ThemeMode.AMOLED -> true
                ThemeMode.LIGHT -> false
            }

            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                )
                onDispose {}
            }

            // Refresh permission statuses whenever returning from Android System Settings
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        viewModel.refreshPermissions()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            val baseContext = LocalContext.current
            val language = uiState.runtime.settings.language
            val localizedContext = remember(baseContext, language) {
                LocaleHelper.localizedContext(baseContext, language)
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedContext.resources.configuration,
                LocalActivityResultRegistryOwner provides this@MainActivity,
                LocalOnBackPressedDispatcherOwner provides this@MainActivity,
            ) {
                ReelGuardTheme(
                    themeMode = uiState.runtime.settings.themeMode,
                    accentPalette = uiState.runtime.settings.accentPalette,
                    language = language,
                ) {
                    if (uiState.initialized) {
                        ReelGuardRootContent(uiState = uiState, viewModel = viewModel)
                    } else {
                        Box(modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}

private const val ROUTE_PRIVACY = "privacy"

@Composable
private fun ReelGuardRootContent(
    uiState: MainUiState,
    viewModel: MainViewModel,
) {
    val navController = rememberNavController()
    val settings = uiState.runtime.settings
    val budget = uiState.runtime.budget

    if (!settings.onboardingCompleted) {
        NavHost(
            navController = navController,
            startDestination = "onboarding",
            enterTransition = { androidx.compose.animation.slideInHorizontally(initialOffsetX = { 12 }) + androidx.compose.animation.fadeIn(animationSpec = androidx.compose.animation.core.tween(200)) },
            exitTransition = { androidx.compose.animation.slideOutHorizontally(targetOffsetX = { -12 }) + androidx.compose.animation.fadeOut(animationSpec = androidx.compose.animation.core.tween(200)) },
        ) {
            composable("onboarding") {
                OnboardingScreen(
                    runtime = uiState.runtime,
                    onSelectLanguage = viewModel::setLanguage,
                    onRefreshPermissions = viewModel::refreshPermissions,
                    onOpenPrivacy = { navController.navigate(ROUTE_PRIVACY) },
                    onFinish = viewModel::completeOnboarding,
                )
            }
            composable(ROUTE_PRIVACY) {
                PrivacyScreen(onBack = { navController.popBackStack() })
            }
        }
        return
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: TopTab.HOME.route
    val showChrome = currentRoute != ROUTE_PRIVACY

    val activeTab = when (currentRoute) {
        TopTab.STATS.route -> TopTab.STATS
        TopTab.SETTINGS.route -> TopTab.SETTINGS
        else -> TopTab.HOME
    }

    Scaffold(
        topBar = {
            if (showChrome) {
                ReelGuardTopBar(
                    streakDays = budget.currentStreak,
                    pointsBalance = budget.pointsBalance,
                    showTagline = activeTab == TopTab.HOME,
                )
            }
        },
        bottomBar = {
            if (showChrome) {
                ReelGuardBottomBar(
                    currentTab = activeTab,
                    onSelectTab = { target ->
                        if (currentRoute != target.route) {
                            navController.navigate(target.route) {
                                popUpTo(TopTab.HOME.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopTab.HOME.route,
            enterTransition = { androidx.compose.animation.slideInHorizontally(initialOffsetX = { 12 }) + androidx.compose.animation.fadeIn(animationSpec = androidx.compose.animation.core.tween(200)) },
            exitTransition = { androidx.compose.animation.slideOutHorizontally(targetOffsetX = { -12 }) + androidx.compose.animation.fadeOut(animationSpec = androidx.compose.animation.core.tween(200)) },
            popEnterTransition = { androidx.compose.animation.slideInHorizontally(initialOffsetX = { -12 }) + androidx.compose.animation.fadeIn(animationSpec = androidx.compose.animation.core.tween(200)) },
            popExitTransition = { androidx.compose.animation.slideOutHorizontally(targetOffsetX = { 12 }) + androidx.compose.animation.fadeOut(animationSpec = androidx.compose.animation.core.tween(200)) },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            composable(TopTab.HOME.route) {
                HomeScreen(
                    uiState = uiState,
                    onToggleProtection = viewModel::setProtectionEnabled,
                    onSelectDailyReelLimit = viewModel::setDailyReelLimit,
                    onSelectDailyTimeLimit = viewModel::setDailyTimeLimitMinutes,
                    onStartChatPass = viewModel::startChatPass,
                    onEndChatPass = viewModel::endChatPass,
                )
            }
            composable(TopTab.STATS.route) {
                StatsScreen(uiState = uiState)
            }
            composable(TopTab.SETTINGS.route) {
                SettingsScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    onOpenPrivacy = { navController.navigate(ROUTE_PRIVACY) },
                )
            }
            composable(ROUTE_PRIVACY) {
                PrivacyScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}
