package be.streaming.realstream.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController

sealed class Screen(val route: String) {
    object Auth : Screen("auth")
    object Home : Screen("home")
    object TorrentDetail : Screen("torrent/{id}") {
        fun createRoute(id: String) = "torrent/$id"
    }
    object Player : Screen("player/{link}") {
        fun createRoute(link: String) = "player/${java.net.URLEncoder.encode(link, "UTF-8")}"
    }
    object Settings : Screen("settings")
}

@Composable
fun AppNavigation(modifier: Modifier = Modifier) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Screen.Auth.route,
        modifier = modifier
    ) {
        // Feature modules register their own nav graphs here
        // authNavGraph(navController)
        // torrentsNavGraph(navController)
        // playerNavGraph(navController)
    }
}
