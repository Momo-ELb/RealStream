package be.streaming.realstream.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import be.streaming.realstream.core.designsystem.component.FittingTitle
import be.streaming.realstream.core.designsystem.component.ImageWidth
import be.streaming.realstream.core.designsystem.component.TitleImage
import be.streaming.realstream.core.designsystem.component.TouchButton
import be.streaming.realstream.core.designsystem.component.TvButton
import be.streaming.realstream.core.designsystem.component.WatchProgressBar
import be.streaming.realstream.core.designsystem.component.atWidth
import be.streaming.realstream.core.designsystem.component.darkBottom
import be.streaming.realstream.core.designsystem.device.LocalIsTelevision
import be.streaming.realstream.core.designsystem.text.commaSeparated
import be.streaming.realstream.core.designsystem.theme.Mist
import kotlinx.coroutines.delay
import be.streaming.realstream.core.designsystem.R as DesignR

private const val COUNTDOWN_S = 10
private const val SIDE_BY_SIDE_MIN_WIDTH_DP = 600
private const val TALL_MIN_HEIGHT_DP = 480

/**
 * La vidéo est finie : la suivante commence toute seule, sauf si l'on s'arrête là.
 *
 * @param isSmall dans la petite fenêtre, il n'y a la place que pour le compte à rebours
 */
@Composable
internal fun UpNext(nowPlaying: NowPlaying, next: EpisodeOrVideo, isSmall: Boolean, onPlay: () -> Unit, onStop: () -> Unit) {
    var left by rememberSaveable { mutableIntStateOf(COUNTDOWN_S) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        // L'app en arrière-plan, rien ne démarre
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (left > 0) {
                delay(1_000L)
                left--
            }
            onPlay()
        }
    }
    val isTelevision = LocalIsTelevision.current
    val veil = Brush.verticalGradient(0f to Ink.copy(alpha = 0.35f), 0.4f to Ink.copy(alpha = 0.62f), 0.78f to Ink.copy(alpha = 0.96f))
    Box(Modifier.fillMaxSize().background(veil), contentAlignment = Alignment.BottomStart) {
        val margins = if (isTelevision) Modifier.padding(start = 58.dp, end = 58.dp, bottom = 42.dp) else Modifier.safeDrawingPadding().padding(24.dp)
        when {
            isSmall -> Text(stringResource(R.string.player_starts_in, left), Modifier.padding(12.dp), style = MaterialTheme.typography.titleSmall)
            // La moitié d'un écran partagé : l'image au-dessus des textes
            LocalConfiguration.current.screenWidthDp < SIDE_BY_SIDE_MIN_WIDTH_DP -> Column(margins, Arrangement.spacedBy(20.dp)) {
                Preview(nowPlaying, next, left, Modifier.fillMaxWidth().aspectRatio(16 / 9f))
                Presentation(nowPlaying, next, onPlay, onStop)
            }
            else -> Row(margins, Arrangement.spacedBy(32.dp), Alignment.Bottom) {
                val isTall = LocalConfiguration.current.screenHeightDp >= TALL_MIN_HEIGHT_DP
                Preview(nowPlaying, next, left, Modifier.size(if (isTall) DpSize(320.dp, 180.dp) else DpSize(256.dp, 144.dp)))
                Presentation(nowPlaying, next, onPlay, onStop, Modifier.weight(1f))
            }
        }
    }
}

/** L'image de la suite, et le temps avant qu'elle commence. */
@Composable
private fun Preview(nowPlaying: NowPlaying, next: EpisodeOrVideo, left: Int, modifier: Modifier) = TitleImage(
    url = (next.metadata?.stillUrl ?: nowPlaying.metadata?.backdropUrl)?.atWidth(ImageWidth.W780),
    modifier = modifier,
    overlay = {
        Column(
            modifier = Modifier.matchParentSize().darkBottom().padding(horizontal = 16.dp, vertical = 15.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.Bottom)
        ) {
            Text(stringResource(R.string.player_starts_in, left), style = MaterialTheme.typography.labelLarge)
            WatchProgressBar(1f - left.toFloat() / COUNTDOWN_S, height = 5.dp)
        }
    }
)

/** Ce qui vient, et le choix : commencer tout de suite ou s'arrêter là. */
@Composable
private fun Presentation(nowPlaying: NowPlaying, next: EpisodeOrVideo, onPlay: () -> Unit, onStop: () -> Unit, modifier: Modifier = Modifier) {
    val isTelevision = LocalIsTelevision.current
    Column(modifier) {
        val episode = next.video.episode?.let { stringResource(R.string.player_episode, it) }
        val title = next.metadata?.title ?: episode ?: next.video.filename.substringBeforeLast('.')
        val place = (episode ?: stringResource(R.string.player_up_next)).takeIf { it != title }
        Text(
            text = commaSeparated(listOfNotNull(nowPlaying.name, place)),
            style = MaterialTheme.typography.bodyLarge,
            color = Mist,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        FittingTitle(
            text = title,
            style = MaterialTheme.typography.displaySmall.let { if (isTelevision) it.copy(fontSize = 42.sp, lineHeight = 48.sp) else it },
            smallest = 26,
            maxLines = 2,
            modifier = Modifier.padding(top = 2.dp)
        )
        next.metadata?.overview?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = Mist,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 7.dp).widthIn(max = 440.dp)
            )
        }
        if (isTelevision) {
            val playNow = remember { FocusRequester() }
            LaunchedEffect(Unit) { playNow.requestFocus() }
            Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvButton(stringResource(R.string.player_play_now), onPlay, Modifier.focusRequester(playNow), DesignR.drawable.ic_play)
                TvButton(stringResource(R.string.player_stop_here), onStop)
            }
        } else {
            FlowRow(Modifier.padding(top = 18.dp), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(10.dp)) {
                TouchButton(stringResource(R.string.player_play_now), onPlay, icon = DesignR.drawable.ic_play, main = true)
                TouchButton(stringResource(R.string.player_stop_here), onStop)
            }
        }
    }
}
