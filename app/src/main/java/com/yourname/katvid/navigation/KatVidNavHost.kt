package com.yourname.katvid.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.yourname.katvid.ui.editor.EditorScreen
import com.yourname.katvid.ui.export.ExportScreen
import com.yourname.katvid.ui.home.HomeScreen
import com.yourname.katvid.ui.result.ResultScreen

/**
 * Connects the four screens: Home → Editor → Export → Result.
 *
 * dropUnlessResumed ignores extra taps while a screen is already leaving,
 * so a quick double tap cannot close two screens at once.
 */
@Composable
fun KatVidNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    NavHost(
        navController = navController,
        startDestination = HomeRoute,
        modifier = modifier,
    ) {
        composable<HomeRoute> {
            HomeScreen(
                onVideoSelected = { uri ->
                    navController.navigate(EditorRoute(videoUri = uri.toString()))
                },
            )
        }

        composable<EditorRoute> {
            EditorScreen(
                onBack = dropUnlessResumed { navController.popBackStack() },
                onExport = { route -> navController.navigate(route) },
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
    }
}
