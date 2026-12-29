package com.yourname.katvid.route

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.yourname.katvid.feature.editor.EditorScreen
import com.yourname.katvid.feature.export.ExportScreen
import com.yourname.katvid.feature.home.HomeScreen
import com.yourname.katvid.feature.myvideos.MyVideosScreen
import com.yourname.katvid.feature.result.ResultScreen
import com.yourname.katvid.feature.settings.SettingsScreen

@Composable
fun KatVidNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    // The bottom bar only shows on the three main screens, not while editing or exporting.
    val entry by navController.currentBackStackEntryAsState()
    val selectedTab = Tab.entries.firstOrNull { entry?.destination?.hasRoute(it.route::class) == true }

    Scaffold(
        modifier = modifier,
        // Each screen handles the status bar itself.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (selectedTab != null) {
                BottomBar(selected = selectedTab, onSelected = navController::openTab)
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            composable<MyVideosRoute> {
                MyVideosScreen()
            }

            composable<SettingsRoute> {
                SettingsScreen()
            }

            composable<HomeRoute> {
                HomeScreen(
                    onVideoSelected = { uri ->
                        navController.navigate(EditorRoute(videoUri = uri))
                    },
                )
            }

            composable<EditorRoute> {
                EditorScreen(
                    onBack = dropUnlessResumed { navController.popBackStack() },
                    // singleTop: a quick double tap must not start two exports.
                    onExport = { route -> navController.navigate(route) { launchSingleTop = true } },
                )
            }

            composable<ExportRoute> {
                ExportScreen(
                    onBackToEditor = dropUnlessResumed { navController.popBackStack() },
                    onFinished = { result ->
                        // Close Editor and Export so Back from Result goes straight to Home.
                        navController.navigate(result) {
                            popUpTo<HomeRoute>()
                        }
                    },
                )
            }

            composable<ResultRoute> {
                ResultScreen(
                    onEditAnother = dropUnlessResumed {
                        navController.popBackStack<HomeRoute>(inclusive = false)
                    },
                )
            }
        }    }
}

/** Switches tab. Back from any tab returns to Edit, and each tab keeps its scroll position. */
private fun NavHostController.openTab(tab: Tab) {
    navigate(tab.route) {
        popUpTo<HomeRoute> { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
