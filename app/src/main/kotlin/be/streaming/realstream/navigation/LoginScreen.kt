package be.streaming.realstream.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import be.streaming.realstream.core.designsystem.device.LocalIsTelevision
import be.streaming.realstream.feature.auth.AuthScreen
import be.streaming.realstream.feature.auth.AuthViewModel
import be.streaming.realstream.feature.torrents.UpdatePill

/**
 * Connexion, avec l'annonce d'une mise à jour s'il y en a une : quand on n'arrive plus à se connecter, c'est peut-être elle qui
 * corrige la panne, et le reste de l'app est inaccessible.
 */
@Composable
internal fun LoginScreen(onAuthenticated: () -> Unit, onOpenUpdate: (() -> Unit)?, viewModel: AuthViewModel = hiltViewModel()) {
    Box(Modifier.fillMaxSize()) {
        AuthScreen(onAuthenticated, viewModel)
        if (onOpenUpdate == null) return@Box
        val margin = if (LocalIsTelevision.current) PaddingValues(top = 36.dp, end = 58.dp) else PaddingValues(top = 12.dp, end = 20.dp)
        UpdatePill(onOpenUpdate, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(margin))
    }
}
