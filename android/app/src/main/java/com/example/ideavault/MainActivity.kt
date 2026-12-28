package com.example.ideavault

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ideavault.ui.IdeaDetailScreen
import com.example.ideavault.ui.IdeasScreen
import com.example.ideavault.ui.IdeaVaultTheme
import com.example.ideavault.ui.NewIdeaScreen
import com.example.ideavault.ui.SettingsScreen

/**
 * Routes:
 *  "ideas"           -> IdeasScreen (Open/Closed tabs)
 *  "new"             -> NewIdeaScreen
 *  "ideas/{id}"      -> IdeaDetailScreen
 *  "settings"        -> SettingsScreen
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Edge-to-edge so the status bar blends with the app and the system
        // picks icon contrast (dark icons on light bars, white on dark).
        enableEdgeToEdge()
        setContent {
            IdeaVaultTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
private fun AppNavigation() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = "ideas") {
        composable("ideas") {
            IdeasScreen(navController)
        }
        composable("new") {
            NewIdeaScreen(navController)
        }
        composable(
            route = "ideas/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { backStackEntry ->
            val ideaId = backStackEntry.arguments?.getLong("id") ?: 0L
            IdeaDetailScreen(navController, ideaId)
        }
        composable("settings") {
            SettingsScreen(navController)
        }
    }
}