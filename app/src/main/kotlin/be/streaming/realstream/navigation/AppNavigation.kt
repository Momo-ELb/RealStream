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
import be.streaming.realstream.core.domain.model.PreferredPlayer
import be.streaming.realstream.feature.auth.AuthScreen
import be.streaming.realstream.feature.player.PlayerScreen
import be.streaming.realstream.feature.torrents.HomeScreen
import be.streaming.realstream.feature.torrents.LegalConsentScreen
import be.streaming.realstream.feature.torrents.SettingsScreen
import be.streaming.realstream.feature.torrents.TorrentDetailScreen

sealed class Screen(val route: String) {
    object LegalConsent : Screen("legal_consent")
    object Auth : Screen("auth")
    object Home : Screen("home")
    object TorrentDetail : Screen("torrent/{torrentId}") {
        fun createRoute(id: String) = "torrent/$id"
    }
    object Settings : Screen("settings")
    object Player : Screen("player?link={link}&title={title}&torrentId={torrentId}") {
        fun createRoute(link: String, title: String, torrentId: String = "") =
            "player?link=${Uri.encode(link)}&title=${Uri.encode(title)}&torrentId=${Uri.encode(torrentId)}"

        val arguments = listOf(
            navArgument("link") { type = NavType.StringType },
            navArgument("title") { type = NavType.StringType; defaultValue = "" },
            navArgument("torrentId") { type = NavType.StringType; defaultValue = "" }
        )
    }
}

/**
 * Lien, titre et torrent de la route du lecteur. Navigation a déjà décodé les arguments : les décoder une 2e fois
 * plantait sur un titre avec « % » et changeait « + » en espace.
 */
internal fun NavBackStackEntry.playerArguments(): Triple<String, String, String> = Triple(
    arguments?.getString("link").orEmpty(),
    arguments?.getString("title").orEmpty(),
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
            !termsAccepted -> Screen.LegalConsent.route
            isAuthenticated -> Screen.Home.route
            else -> Screen.Auth.route
        }
    }

    fun goToAuth() {
        if (navController.currentDestination?.route == Screen.Auth.route) return
        navController.navigate(Screen.Auth.route) { popUpTo(0) { inclusive = true } }
    }

    // Déconnexion, ou session refusée par Real-Debrid : retour à la connexion, où qu'on soit.
    LaunchedEffect(isAuthenticated) {
        val consentShown = navController.currentDestination?.route == Screen.LegalConsent.route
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

    // Carte de l'accueil du téléviseur : la vidéo s'ouvre au-dessus de notre accueil, quel que soit l'écran en cours.
    LaunchedEffect(isAuthenticated, playRequest) {
        val request = playRequest
        if (isAuthenticated && request != null) {
            mainViewModel.onPlayRequestHandled()
            navController.popBackStack(Screen.Home.route, inclusive = false)
            playVideo(request.video.fileLink, request.video.filename, request.video.torrentId, request.player)
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
    ) {
        composable(Screen.LegalConsent.route) {
            LegalConsentScreen(
                onAccepted = {
                    mainViewModel.acceptTerms()
                    val next = if (isAuthenticated) Screen.Home.route else Screen.Auth.route
                    navController.navigate(next) {
                        popUpTo(Screen.LegalConsent.route) { inclusive = true }
                    }
                }
            )
        }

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
                onContinueWatching = { link, title, torrentId -> playVideo(link, title, torrentId) },
                onOpenSettings = { navController.navigate(Screen.Settings.route) }
            )
        }

        composable(Screen.Settings.route) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onLogout = ::goToAuth
            )
        }

        composable(
            route = Screen.TorrentDetail.route,
            arguments = listOf(navArgument("torrentId") { type = NavType.StringType })
        ) { backStackEntry ->
            val torrentId = backStackEntry.arguments?.getString("torrentId") ?: return@composable
            TorrentDetailScreen(
                torrentId = torrentId,
                onPlayFile = { link, title, tid -> playVideo(link, title, tid) },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.Player.route,
            arguments = Screen.Player.arguments
        ) { backStackEntry ->
            val (link, title, torrentId) = backStackEntry.playerArguments()
            PlayerScreen(
                torrentLink = link,
                title = title,
                onBack = { navController.popBackStack() },
                torrentId = torrentId
            )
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
