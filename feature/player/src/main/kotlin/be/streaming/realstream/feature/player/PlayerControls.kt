package be.streaming.realstream.feature.player

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.streaming.realstream.core.designsystem.component.TvButton
import be.streaming.realstream.core.designsystem.component.TvRoundButton
import be.streaming.realstream.core.designsystem.text.appLocale
import be.streaming.realstream.core.designsystem.text.commaSeparated
import be.streaming.realstream.core.designsystem.text.positionText
import be.streaming.realstream.core.designsystem.theme.Blue
import be.streaming.realstream.core.designsystem.theme.Chalk
import be.streaming.realstream.core.domain.model.MediaMetadata
import kotlinx.coroutines.delay
import java.util.Date
import be.streaming.realstream.core.designsystem.R as DesignR

/** Posé sur l'image, il ne la teinte pas, et ne se voit pas sur les bandes noires qui l'entourent. */
internal val Ink = Color.Black
internal val ScreenEdge = 58.dp

/** Tête de lecture quand la télécommande est sur les boutons. */
private val RestingHead = Color(0xFFAEB9C9)

/** Ce que font les boutons du lecteur. */
internal class PlayerActions(
    val restart: () -> Unit,
    val previous: () -> Unit,
    val next: () -> Unit,
    val skipIntro: () -> Unit,
    val show: (PlayerPanel) -> Unit
)

/**
 * Titre, heure de fin, avancement et boutons.
 *
 * @param isOnTimeline la télécommande agit sur la lecture, pas sur les boutons
 * @param takesFocus vrai quand on vient de demander les boutons (↓)
 * @param canSkipIntro vrai pendant le générique : c'est alors le premier bouton
 */
@Composable
internal fun PlayerControls(
    playback: Playback,
    nowPlaying: NowPlaying,
    isOnTimeline: Boolean,
    takesFocus: Boolean,
    onFocusTaken: () -> Unit,
    onButtonsFocus: (Boolean) -> Unit,
    actions: PlayerActions,
    canSkipIntro: Boolean
) {
    val firstButton = remember { FocusRequester() }
    LaunchedEffect(takesFocus) {
        if (!takesFocus) return@LaunchedEffect
        firstButton.requestFocus()
        onFocusTaken()
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(160.dp).background(Brush.verticalGradient(listOf(Ink.copy(alpha = 0.86f), Ink.copy(alpha = 0f)))))
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(260.dp)
                .background(Brush.verticalGradient(0f to Ink.copy(alpha = 0f), 0.72f to Ink.copy(alpha = 0.94f), 1f to Ink.copy(alpha = 0.94f)))
        )
        Row(Modifier.padding(start = ScreenEdge, end = ScreenEdge, top = 28.dp)) {
            Column(Modifier.weight(1f).padding(end = 40.dp)) {
                Text(nowPlaying.name, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(detailText(nowPlaying), style = MaterialTheme.typography.bodyLarge, color = Chalk, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            EndTime(playback)
        }
        // Le temps d'un film s'écoule de gauche à droite, même quand on lit de droite à gauche
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            if (playback.durationMs > 0) Timeline(playback, isOnTimeline)
            Row(
                modifier = Modifier
                    .padding(top = 465.dp)
                    .onFocusChanged { onButtonsFocus(it.hasFocus) }
                    .focusGroup()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = ScreenEdge, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                // S'il a le focus quand le générique finit, il reste : le focus ne saurait plus où aller
                var isOnSkip by remember { mutableStateOf(false) }
                val showsSkip = canSkipIntro || isOnSkip
                if (showsSkip) {
                    PlayerButton(
                        icon = DesignR.drawable.ic_next,
                        text = stringResource(R.string.player_skip_intro),
                        onClick = actions.skipIntro,
                        modifier = Modifier.focusRequester(firstButton).onFocusChanged { isOnSkip = it.isFocused }
                    )
                }
                val restart = if (showsSkip) Modifier else Modifier.focusRequester(firstButton)
                PlayerButton(DesignR.drawable.ic_restart, stringResource(R.string.player_restart), actions.restart, restart)
                nowPlaying.previous?.let { TvRoundButton(DesignR.drawable.ic_previous, neighbourText(it, R.string.player_previous), actions.previous) }
                nowPlaying.next?.let { PlayerButton(DesignR.drawable.ic_next, neighbourText(it, R.string.player_next), actions.next) }
                Languages(playback) { actions.show(PlayerPanel.LANGUAGES) }
                val speed = stringResource(R.string.player_speed)
                val text = speedText(playback.speed)
                PlayerButton(DesignR.drawable.ic_speed, text, { actions.show(PlayerPanel.SPEED) }, Modifier.semantics { contentDescription = "$speed, $text" })
            }
        }
    }
}

@Composable
private fun PlayerButton(@DrawableRes icon: Int, text: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    TvButton(text, onClick, modifier.widthIn(max = 230.dp), icon)

/** Ce qu'on entend et ce qu'on lit en ce moment ; les deux boutons ouvrent le même panneau. */
@Composable
private fun Languages(playback: Playback, onOpen: () -> Unit) {
    val locale = appLocale()
    val audio = remember(playback.tracks, locale) { playback.tracks.audioTracks(locale) }
    val subtitles = remember(playback.tracks, locale) { playback.tracks.subtitleTracks(locale) }
    if (audio.isNotEmpty()) {
        val current = audio.find { it.isSelected }
        val name = if (current == null) stringResource(R.string.player_audio_off) else current.name ?: stringResource(R.string.player_panel_audio)
        PlayerButton(DesignR.drawable.ic_audio, name, onOpen)
    }
    if (subtitles.isNotEmpty()) {
        PlayerButton(DesignR.drawable.ic_subtitles, subtitles.find { it.isSelected }?.name ?: stringResource(R.string.player_panel_subtitles), onOpen)
    }
}

/** « Épisode 5 », ou « Suivant » pour une vidéo sans numéro. */
@Composable
internal fun neighbourText(neighbour: EpisodeOrVideo, fallback: Int): String =
    neighbour.video.episode?.let { stringResource(R.string.player_episode, it) } ?: stringResource(fallback)

/** « Saison 1, épisode 4, La Cabane », ou « 2024, Aventure, drame » pour un film. */
@Composable
internal fun detailText(nowPlaying: NowPlaying): String {
    val locale = appLocale()
    val video = nowPlaying.video?.video
    val parts = if (video?.season != null && video.episode != null) {
        listOfNotNull(stringResource(R.string.player_season_episode, video.season!!, video.episode!!), nowPlaying.video.metadata?.title)
    } else {
        val movie = nowPlaying.metadata as? MediaMetadata.Movie
        listOfNotNull(movie?.releaseYear?.let { "%d".format(locale, it) }) + movie?.genres.orEmpty().take(2)
    }
    return commaSeparated(parts)
}

/** L'heure, et celle à laquelle la vidéo finira. */
@Composable
private fun EndTime(playback: Playback) {
    val format = android.text.format.DateFormat.getTimeFormat(LocalContext.current)
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(1_000L)
            value = System.currentTimeMillis()
        }
    }
    val left = ((playback.durationMs - playback.shownPositionMs) / playback.speed).toLong()
    Column(horizontalAlignment = Alignment.End) {
        Text(format.format(Date(now)), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Medium))
        if (playback.durationMs > 0) {
            Text(stringResource(R.string.player_ends_at, format.format(Date(now + left))), style = MaterialTheme.typography.bodyLarge, color = Chalk)
        }
    }
}

/** Avancement : le trait bleu du logo, et son triangle pour tête de lecture. */
@Composable
private fun Timeline(playback: Playback, isActive: Boolean) {
    val played = (playback.shownPositionMs.toFloat() / playback.durationMs).coerceIn(0f, 1f)
    val buffered = (playback.bufferedMs.toFloat() / playback.durationMs).coerceIn(played, 1f)
    BoxWithConstraints(Modifier.padding(top = 364.dp).fillMaxWidth().height(90.dp)) {
        // La tête garde sa place jusqu'au bout : le trait s'arrête un peu avant le bord
        val length = (maxWidth - ScreenEdge * 2) * 0.952f
        val head = ScreenEdge - 13.dp + length * played
        Canvas(Modifier.fillMaxSize()) {
            val y = 56.dp.toPx()
            val end = size.width - ScreenEdge.toPx()
            val afterHead = (head + 55.dp).toPx()
            bar(afterHead, end, y, 4.dp.toPx(), Color.White.copy(alpha = 0.36f))
            bar(afterHead, (ScreenEdge + length * buffered + 42.dp).toPx().coerceAtMost(end), y, 4.dp.toPx(), Color.White.copy(alpha = 0.55f))
            bar(ScreenEdge.toPx(), (head + if (playback.isPlaying) 23.dp else 14.dp).toPx(), y, 5.dp.toPx(), Blue)
        }
        Text(
            text = positionText(playback.shownPositionMs),
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp, lineHeight = 23.sp),
            textAlign = TextAlign.Center,
            modifier = Modifier.offset(x = head - 35.dp).width(118.dp)
        )
        Playhead(playback.isPlaying, if (isActive) Color.White else RestingHead, Modifier.offset(x = head, y = 26.dp).size(48.dp, 60.dp))
        // Tout près de la fin, la tête prend sa place
        if (played < 0.89f) {
            Text(
                text = "−" + positionText(playback.durationMs - playback.shownPositionMs),
                style = MaterialTheme.typography.bodyLarge,
                color = Chalk,
                modifier = Modifier.align(Alignment.TopEnd).padding(end = ScreenEdge, top = 23.dp)
            )
        }
    }
}

private fun DrawScope.bar(from: Float, to: Float, y: Float, thickness: Float, color: Color) {
    if (to > from) drawLine(color, Offset(from, y), Offset(to, y), thickness, StrokeCap.Round)
}

// Triangle du logo, dans le repère de la maquette : 96 × 120
private const val HEAD = "M26 34V26A10.5 10.5 0 0 1 42.5 17.2L89 48.8A13.5 13.5 0 0 1 89 71.2L42.5 102.8A10.5 10.5 0 0 1 26 94V86"
private const val HEAD_WIDTH = 96f
private const val HEAD_STROKE = 8f

/** Les deux petits traits du logo pendant la lecture, les deux barres d'une pause sinon. */
@Composable
private fun Playhead(isPlaying: Boolean, color: Color, modifier: Modifier) {
    val triangle = remember { PathParser().parsePathString(HEAD).toPath() }
    Canvas(modifier) {
        scale(size.width / HEAD_WIDTH, pivot = Offset.Zero) {
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(Blue, Offset(x1, y1), Offset(x2, y2), HEAD_STROKE, StrokeCap.Round)
            drawPath(triangle, color, style = Stroke(HEAD_STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (isPlaying) {
                line(4f, 46f, 30f, 46f)
                line(4f, 74f, 30f, 74f)
            } else {
                line(45f, 49f, 45f, 71f)
                line(60f, 49f, 60f, 71f)
            }
        }
    }
}
