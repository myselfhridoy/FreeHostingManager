package com.multihost.manager.feature

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.multihost.manager.core.ui.ThemeMode
import com.multihost.manager.feature.activity.ActivityScreen
import com.multihost.manager.feature.dashboard.DashboardScreen
import com.multihost.manager.feature.filemanager.FileManagerScreen
import com.multihost.manager.feature.hosting.EditHostingScreen
import com.multihost.manager.feature.hosting.HostingListScreen
import com.multihost.manager.feature.settings.SettingsScreen
import com.multihost.manager.feature.transfer.TransfersScreen

private enum class Tab(val route: String, val label: String) {
    DASHBOARD("dashboard", "Dashboard"),
    HOSTING("hosting", "Hosting"),
    TRANSFERS("transfers", "Transfers"),
    ACTIVITY("activity", "Activity"),
    SETTINGS("settings", "Settings"),
}

private fun NavHostController.openTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
fun AppNavigation(themeMode: ThemeMode, onThemeChange: (ThemeMode) -> Unit) {
    val navController = rememberNavController()
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route

    Scaffold(
        bottomBar = {
            if (Tab.entries.any { it.route == route }) {
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = { navController.openTab(tab.route) },
                            icon = {
                                val icon = when (tab) {
                                    Tab.DASHBOARD -> Icons.Default.Dashboard
                                    Tab.HOSTING -> Icons.Default.Dns
                                    Tab.TRANSFERS -> Icons.Default.SwapVert
                                    Tab.ACTIVITY -> Icons.Default.History
                                    Tab.SETTINGS -> Icons.Default.Settings
                                }
                                Icon(icon, contentDescription = null)
                            },
                            label = { Text(tab.label, maxLines = 1) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Tab.DASHBOARD.route,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable(Tab.DASHBOARD.route) {
                DashboardScreen(
                    onAddAccount = { navController.navigate("edit/0") },
                    onOpenHosting = { navController.openTab(Tab.HOSTING.route) },
                    onOpenActivity = { navController.openTab(Tab.ACTIVITY.route) },
                )
            }
            composable(Tab.HOSTING.route) {
                HostingListScreen(
                    onEdit = { id -> navController.navigate("edit/$id") },
                    onFiles = { id -> navController.navigate("files/$id") },
                )
            }
            composable(Tab.TRANSFERS.route) { TransfersScreen() }
            composable(Tab.ACTIVITY.route) { ActivityScreen() }
            composable(Tab.SETTINGS.route) { SettingsScreen(themeMode, onThemeChange) }
            composable(
                route = "files/{accountId}",
                arguments = listOf(navArgument("accountId") { type = NavType.LongType }),
            ) {
                FileManagerScreen(onBack = { navController.popBackStack() })
            }
            composable(
                route = "edit/{accountId}",
                arguments = listOf(navArgument("accountId") { type = NavType.LongType }),
            ) {
                EditHostingScreen(onDone = { navController.popBackStack() })
            }
        }
    }
}
