package be.streaming.realstream.navigation

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import be.streaming.realstream.MainViewModel
import be.streaming.realstream.R
import be.streaming.realstream.core.domain.library.nameOf
import be.streaming.realstream.core.domain.model.PreferredPlayer
import be.streaming.realstream.feature.auth.AuthScreen
import be.streaming.realstream.feature.player.PlayerScreen
import be.streaming.realstream.feature.torrents.DetailScreen
import be.streaming.realstream.feature.torrents.FirstLaunchScreen
import be.streaming.realstream.feature.torrents.LibraryScreen
import be.streaming.realstream.feature.torrents.SearchScreen
import be.streaming.realstream.feature.torrents.SettingsScreen

sealed class Screen(val route: String) {
    object FirstLaunch : Screen("first_launch")
    object Auth : Screen("auth")
    object Library : Screen("library")
    object Search : Screen("search")

    /** Fiche du titre qui contient ce torrent. */
    object Detail : Screen("detail/{torrentId}") {
        fun createRoute(id: String) = "detail/$id"
    }
    object Settings : Screen("settings")
    object Player : Screen("player?link={link}&name={name}&torrentId={torrentId}") {
        fun createRoute(link: String, name: String, torrentId: String = "") =
            "player?link=${Uri.encode(link)}&name=${Uri.encode(name)}&torrentId=${Uri.encode(torrentId)}"

        val arguments = listOf(
            navArgument("link") { type = NavType.StringType },
            navArgument("name") { type = NavType.StringType; defaultValue = "" },
            navArgument("torrentId") { type = NavType.StringType; defaultValue = "" }
        )
    }
}

/**
 * Lien, nom et torrent de la route du lecteur. Navigation a déjà décodé les arguments : les décoder une 2e fois
 * plantait sur un nom avec « % » et changeait « + » en espace.
 */
internal fun NavBackStackEntry.playerArguments(): Triple<String, String, String> = Triple(
    arguments?.getString("link").orEmpty(),
    arguments?.getString("name").orEmpty(),
    arguments?.getString("torrentId").orEmpty()
)

private val VLC_PACKAGES = listOf("org.videolan.vlc")
private val MX_PACKAGES = listOf("com.mxtech.videoplayer.pro", "com.mxtech.videoplayer.ad")

@Composable
fun AppNavigation(
    mainViewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val isAuthenticated by mainViewModel.isAuthenticated.collectAsStateWithLifecycle()
    val termsAccepted by mainViewModel.termsAccepted.collectAsStateWithLifecycle()
    val preferredPlayer by mainViewModel.preferredPlayer.collectAsStateWithLifecycle()
    val playRequest by mainViewModel.playRequest.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    // Résolus pendant la composition (lint LocalContextGetResourceValueCall) pour le toast hors composition
    val vlcNotInstalled = stringResource(R.string.player_not_installed, "VLC")
    val mxNotInstalled = stringResource(R.string.player_not_installed, "MX Player")
    // Fixée au premier affichage : la changer ensuite recréerait le graphe et viderait l'historique de navigation.
    val startDestination = rememberSaveable {
        when {
            !termsAccepted -> Screen.FirstLaunch.route
            isAuthenticated -> Screen.Library.route
            else -> Screen.Auth.route
        }
    }

    fun goToAuth() {
        if (navController.currentDestination?.route == Screen.Auth.route) return
        navController.navigate(Screen.Auth.route) { popUpTo(0) { inclusive = true } }
    }

    // Déconnexion, ou session refusée par Real-Debrid : retour à la connexion, où qu'on soit.
    LaunchedEffect(isAuthenticated) {
        val consentShown = navController.currentDestination?.route == Screen.FirstLaunch.route
        if (!isAuthenticated && !consentShown) goToAuth()
    }

    fun playExternal(link: String, title: String, torrentId: String, packages: List<String>, notInstalledMessage: String) {
        coroutineScope.launch {
            val streamUrl = mainViewModel.resolveStreamUrl(link)
            if (streamUrl != null) {
                launchExternalPlayer(context, streamUrl, packages) {
                    Toast.makeText(context, notInstalledMessage, Toast.LENGTH_SHORT).show()
                    navController.navigate(Screen.Player.createRoute(link, title, torrentId))
                }
            } else {
                // résolution échouée → fallback ExoPlayer
                navController.navigate(Screen.Player.createRoute(link, title, torrentId))
            }
        }
    }

    fun playVideo(link: String, title: String, torrentId: String, player: PreferredPlayer = preferredPlayer) {
        when (player) {
            PreferredPlayer.EXOPLAYER ->
                navController.navigate(Screen.Player.createRoute(link, title, torrentId))
            PreferredPlayer.VLC ->
                playExternal(link, title, torrentId, VLC_PACKAGES, vlcNotInstalled)
            PreferredPlayer.MX_PLAYER ->
                playExternal(link, title, torrentId, MX_PACKAGES, mxNotInstalled)
        }
    }

    fun openTitle(torrentId: String) = navController.navigate(Screen.Detail.createRoute(torrentId))

    // Carte de l'accueil du téléviseur : la vidéo s'ouvre au-dessus de notre accueil, quel que soit l'écran en cours.
    LaunchedEffect(isAuthenticated, playRequest) {
        val request = playRequest
        if (isAuthenticated && request != null) {
            mainViewModel.onPlayRequestHandled()
            navController.popBackStack(Screen.Library.route, inclusive = false)
            playVideo(request.video.fileLink, nameOf(request.video.filename), request.video.torrentId, request.player)
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
    ) {
        composable(Screen.FirstLaunch.route) {
            FirstLaunchScreen(
                onAccepted = {
                    mainViewModel.acceptTerms()
                    val next = if (isAuthenticated) Screen.Library.route else Screen.Auth.route
                    navController.navigate(next) { popUpTo(Screen.FirstLaunch.route) { inclusive = true } }
                }
            )
        }
        composable(Screen.Auth.route) {
            AuthScreen(
                onAuthenticated = {
                    navController.navigate(Screen.Library.route) { popUpTo(Screen.Auth.route) { inclusive = true } }
                }
            )
        }
        composable(Screen.Library.route) {
            LibraryScreen(
                onOpenTitle = ::openTitle,
                onPlay = { link, name, torrentId -> playVideo(link, name, torrentId) },
                onOpenSearch = { navController.navigate(Screen.Search.route) },
                onOpenSettings = { navController.navigate(Screen.Settings.route) }
            )
        }
        composable(Screen.Search.route) {
            SearchScreen(onOpenTitle = ::openTitle, onPlay = { link, name, torrentId -> playVideo(link, name, torrentId) })
        }
        composable(Screen.Settings.route) { SettingsScreen(onLogout = ::goToAuth) }
        composable(
            route = Screen.Detail.route,
            arguments = listOf(navArgument("torrentId") { type = NavType.StringType })
        ) { backStackEntry ->
            DetailScreen(
                torrentId = backStackEntry.arguments?.getString("torrentId").orEmpty(),
                onPlay = { link, name, torrentId -> playVideo(link, name, torrentId) },
                onBack = { navController.popBackStack() }
            )
        }
        composable(route = Screen.Player.route, arguments = Screen.Player.arguments) { backStackEntry ->
            val (link, name, torrentId) = backStackEntry.playerArguments()
            PlayerScreen(link, name, torrentId, onBack = { navController.popBackStack() })
        }
    }
}

private fun launchExternalPlayer(
    context: android.content.Context,
    url: String,
    packages: List<String>,
    onNotInstalled: () -> Unit
) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(Uri.parse(url), "video/*")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val pm = context.packageManager
    val pkg = packages.firstOrNull { pm.getLaunchIntentForPackage(it) != null }
    if (pkg == null) {
        onNotInstalled()
        return
    }
    intent.setPackage(pkg)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        onNotInstalled()
    }
}
