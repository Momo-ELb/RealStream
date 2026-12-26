package be.streaming.realstream.feature.torrents.touch

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.device.TouchWindow
import be.streaming.realstream.core.designsystem.theme.Night
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.feature.torrents.Info
import be.streaming.realstream.feature.torrents.Rating

/** Marge en bas de ce qui défile. Sur un téléphone, la barre des pages a déjà pris la place des gestes du système. */
@Composable
internal fun TouchWindow.bottomSpace(): Dp =
    if (isTablet) 40.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 28.dp

/** Largeur des textes : au-delà, une ligne se lit mal. */
internal val TextWidth = 620.dp

/** Image au-dessus des textes, sur une tablette debout. */
internal val TabletImageHeight = 440.dp

/** De combien le titre remonte sur l'image. */
internal val TitleOverImage = 52.dp

/** Place de l'heure et de la batterie. */
@Composable
internal fun statusBarHeight(): Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

/** Prévient quand la page n'est plus tout en haut. */
@Composable
internal fun ReportScroll(page: ScrollableState, onScrolled: (Boolean) -> Unit) {
    LaunchedEffect(page) { snapshotFlow { page.canScrollBackward }.collect { onScrolled(it) } }
}

/** Fond sous l'heure et la batterie quand la page a défilé : sans lui, elles se liraient par-dessus les affiches. */
@Composable
internal fun StatusBarVeil(isScrolled: Boolean, modifier: Modifier = Modifier) {
    if (isScrolled) Box(modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Night.copy(alpha = 0.9f)))
}

/** Année, durée, genre et note ; elles passent à la ligne s'il le faut. */
@Composable
internal fun Infos(infos: List<String>, modifier: Modifier = Modifier, rated: MediaMetadata? = null) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        infos.forEach { Info(it) }
        Rating(rated)
    }
}
