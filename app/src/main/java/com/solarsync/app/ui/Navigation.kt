package com.solarsync.app.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.solarsync.app.ui.screens.*

@Composable
fun SolarSyncNavGraph(navController: NavHostController) {
    NavHost(
        navController = navController,
        startDestination = "dashboard"
    ) {
        composable("dashboard") {
            DashboardScreen(
                onNavigateToHeartRate = { navController.navigate("heart_rate") },
                onNavigateToSteps = { navController.navigate("steps") },
                onNavigateToBattery = { navController.navigate("battery") },
                onNavigateToHistory = { navController.navigate("history") },
                onNavigateToDebug = { navController.navigate("debug") }
            )
        }
        composable("heart_rate") {
            HeartRateScreen(onBack = { navController.popBackStack() })
        }
        composable("steps") {
            StepsScreen(onBack = { navController.popBackStack() })
        }
        composable("battery") {
            BatteryScreen(onBack = { navController.popBackStack() })
        }
        composable("history") {
            HistoryScreen(onBack = { navController.popBackStack() })
        }
        composable("debug") {
            DebugScreen(onBack = { navController.popBackStack() })
        }
    }
}
