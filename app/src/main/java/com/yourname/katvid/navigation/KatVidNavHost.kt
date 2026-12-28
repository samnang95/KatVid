package com.yourname.katvid.navigation

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.yourname.katvid.ui.editor.EditorScreen
import com.yourname.katvid.ui.home.HomeScreen

private const val TAG = "KatVid"

/** Connects all screens together. New screens are added here in later steps. */
@Composable
fun KatVidNavHost(modifier: Modifier = Modifier) {
    val navController = rememberNavController()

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
                // dropUnlessResumed ignores extra taps while the screen is already leaving,
                // so a double tap on Back cannot close two screens.
                onBack = dropUnlessResumed { navController.popBackStack() },
                onExport = { route ->
                    // Step 4 replaces this line with: navController.navigate(route)
                    Log.d(TAG, "Export requested: $route")
                },
            )
        }
    }
}
