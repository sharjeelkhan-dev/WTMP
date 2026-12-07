package com.sharjeel.wtmp.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.sharjeel.wtmp.repository.UserPreferencesRepository
import com.sharjeel.wtmp.ui.screens.dashboard.DashboardScreen
import com.sharjeel.wtmp.ui.screens.history.EventDetailsScreen
import com.sharjeel.wtmp.ui.screens.history.HistoryScreen
import com.sharjeel.wtmp.ui.screens.onboarding.OnboardingScreen
import com.sharjeel.wtmp.ui.screens.privacy.PrivacyCenterScreen
import com.sharjeel.wtmp.ui.screens.settings.SettingsScreen
import com.sharjeel.wtmp.ui.screens.splash.SplashScreen
import com.sharjeel.wtmp.ui.screens.stats.StatsScreen

// =================================================================
// 1. NAVIGATION DESTINATIONS
// =================================================================

sealed class Screen(val route: String) {
    object Splash : Screen("splash")
    object Onboarding : Screen("onboarding")
    object Dashboard : Screen("dashboard")
    object History : Screen("history")
    object EventDetails : Screen("event_details/{eventId}") {
        fun createRoute(eventId: String) = "event_details/$eventId"
    }
    object Settings : Screen("settings")
    object Stats : Screen("stats")
    object PrivacyCenter : Screen("privacy_center")
}

// =================================================================
// 2. NAV GRAPH CONTROLLER
// =================================================================

@Composable
fun NavGraph(
    navController: NavHostController,
    userPreferencesRepository: UserPreferencesRepository
) {
    val hasCompletedOnboarding by userPreferencesRepository.hasCompletedOnboarding.collectAsState(initial = false)
    val latestHasCompletedOnboarding by rememberUpdatedState(hasCompletedOnboarding)

    NavHost(
        navController = navController,
        startDestination = Screen.Splash.route
    ) {
        // Splash Screen
        composable(Screen.Splash.route) {
            SplashScreen(
                onNavigationToOnboarding = {
                    val targetDestination = if (latestHasCompletedOnboarding) {
                        Screen.Dashboard.route
                    } else {
                        Screen.Onboarding.route
                    }

                    navController.navigate(targetDestination) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                    }
                }
            )
        }

        // Onboarding Screen
        composable(Screen.Onboarding.route) {
            OnboardingScreen(
                onNavigationToDashboard = {
                    navController.navigate(Screen.Dashboard.route) {
                        popUpTo(Screen.Onboarding.route) { inclusive = true }
                    }
                }
            )
        }

        // Dashboard Screen
        composable(Screen.Dashboard.route) {
            DashboardScreen(
                onNavigateToEventDetails = { eventId ->
                    navController.navigate(Screen.EventDetails.createRoute(eventId))
                },
                onNavigateToSettings = {
                    navController.navigate(Screen.Settings.route) {
                        popUpTo(Screen.Dashboard.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onNavigateToHistory = {
                    navController.navigate(Screen.History.route) {
                        popUpTo(Screen.Dashboard.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onNavigateToStats = {
                    navController.navigate(Screen.Stats.route) {
                        popUpTo(Screen.Dashboard.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }

        // History Screen
        composable(Screen.History.route) {
            HistoryScreen(
                onNavigateToDetails = { eventId ->
                    navController.navigate(Screen.EventDetails.createRoute(eventId))
                },
                onBackClick = {
                    navController.navigate(Screen.Dashboard.route) {
                        popUpTo(Screen.Dashboard.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onNavigateToSettings = {
                    navController.navigate(Screen.Settings.route) {
                        popUpTo(Screen.Dashboard.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onNavigateToStats = {
                    navController.navigate(Screen.Stats.route) {
                        popUpTo(Screen.Dashboard.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }

        // Event Details Screen (With Arguments)
        composable(
            route = Screen.EventDetails.route,
            arguments = listOf(navArgument("eventId") { type = NavType.StringType })
        ) { backStackEntry ->
            val eventId = backStackEntry.arguments?.getString("eventId").orEmpty()
            EventDetailsScreen(
                eventId = eventId,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        // Settings Screen
        composable(Screen.Settings.route) {
            SettingsScreen(
                onNavigateBack = {
                    navController.navigate(Screen.Dashboard.route) {
                        popUpTo(Screen.Dashboard.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onNavigateToHistory = {
                    navController.navigate(Screen.History.route) {
                        popUpTo(Screen.Dashboard.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onNavigateToStats = {
                    navController.navigate(Screen.Stats.route) {
                        popUpTo(Screen.Dashboard.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }

        // Stats Screen
        composable(Screen.Stats.route) {
            StatsScreen(
                onNavigateBack = {
                    navController.navigate(Screen.Dashboard.route) {
                        popUpTo(Screen.Dashboard.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onNavigateToHistory = {
                    navController.navigate(Screen.History.route) {
                        popUpTo(Screen.Dashboard.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onNavigateToSettings = {
                    navController.navigate(Screen.Settings.route) {
                        popUpTo(Screen.Dashboard.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }

        // Privacy Center Screen
        composable(Screen.PrivacyCenter.route) {
            PrivacyCenterScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}