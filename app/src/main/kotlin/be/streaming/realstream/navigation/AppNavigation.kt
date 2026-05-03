package be.streaming.realstream.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import be.streaming.realstream.MainViewModel
import be.streaming.realstream.feature.auth.AuthScreen
import be.streaming.realstream.feature.player.PlayerScreen
import be.streaming.realstream.feature.torrents.HomeScreen
import be.streaming.realstream.feature.torrents.SettingsScreen
import be.streaming.realstream.feature.torrents.TorrentDetailScreen
import java.net.URLDecoder
import java.net.URLEncoder

sealed class Screen(val route: String) {
    object Auth : Screen("auth")
    object Home : Screen("home")
    object TorrentDetail : Screen("torrent/{torrentId}") {
        fun createRoute(id: String) = "torrent/$id"
    }
    object Settings : Screen("settings")
    object Player : Screen("player?link={link}&title={title}") {
        fun createRoute(link: String, title: String) =
            "player?link=${URLEncoder.encode(link, "UTF-8")}&title=${URLEncoder.encode(title, "UTF-8")}"
    }
}

@Composable
fun AppNavigation(
    modifier: Modifier = Modifier,
    mainViewModel: MainViewModel = hiltViewModel()
) {
    val isAuthenticated by mainViewModel.isAuthenticated.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val startDestination = if (isAuthenticated) Screen.Home.route else Screen.Auth.route

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
    ) {
        composable(Screen.Auth.route) {
            AuthScreen(
                onAuthenticated = {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.Auth.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Home.route) {
            HomeScreen(
                onTorrentSelected = { id ->
                    navController.navigate(Screen.TorrentDetail.createRoute(id))
                },
                onContinueWatching = { link, title ->
                    navController.navigate(Screen.Player.createRoute(link, title))
                },
                onOpenSettings = { navController.navigate(Screen.Settings.route) }
            )
        }

        composable(Screen.Settings.route) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onLogout = {
                    navController.navigate(Screen.Auth.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = Screen.TorrentDetail.route,
            arguments = listOf(navArgument("torrentId") { type = NavType.StringType })
        ) { backStackEntry ->
            val torrentId = backStackEntry.arguments?.getString("torrentId") ?: return@composable
            TorrentDetailScreen(
                torrentId = torrentId,
                onPlayFile = { link, title ->
                    navController.navigate(Screen.Player.createRoute(link, title))
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.Player.route,
            arguments = listOf(
                navArgument("link") { type = NavType.StringType },
                navArgument("title") { type = NavType.StringType; defaultValue = "" }
            )
        ) { backStackEntry ->
            val link = URLDecoder.decode(
                backStackEntry.arguments?.getString("link") ?: "", "UTF-8"
            )
            val title = URLDecoder.decode(
                backStackEntry.arguments?.getString("title") ?: "", "UTF-8"
            )
            PlayerScreen(
                torrentLink = link,
                title = title,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
