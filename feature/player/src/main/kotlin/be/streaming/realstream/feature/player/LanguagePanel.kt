package be.streaming.realstream.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.component.SidePanel
import be.streaming.realstream.core.designsystem.component.TouchListItem
import be.streaming.realstream.core.designsystem.component.TvChoiceItem
import be.streaming.realstream.core.designsystem.device.LocalIsTelevision
import be.streaming.realstream.core.designsystem.text.appLocale
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.designsystem.theme.Panel
import be.streaming.realstream.core.designsystem.R as DesignR

private const val STEREO = 2
private const val SURROUND = 6
private const val SURROUND_REAR = 8

/** Sous-titres et audio, sur le bord : on choisit en regardant l'image. Retour referme, comme toucher à côté. */
@Composable
internal fun LanguagePanel(playback: Playback, saveSubtitleLanguage: (String?) -> Unit, onDismiss: () -> Unit) {
    val current = remember { FocusRequester() }
    if (LocalIsTelevision.current) {
        SidePanel(onDismiss, dimmed = false) {
            LaunchedEffect(Unit) { current.requestFocus() }
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Choices(playback, saveSubtitleLanguage, current)
            }
        }
    } else {
        TouchPanel(onDismiss) { Choices(playback, saveSubtitleLanguage, current) }
    }
}

/** Dans la fenêtre du lecteur : une fenêtre de plus ferait revenir l'heure et la barre du système par-dessus la vidéo. */
@Composable
private fun TouchPanel(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onDismiss)
    val close = stringResource(DesignR.string.error_back)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Ink.copy(alpha = 0.45f))
                .clickable(interactionSource = null, indication = null, onClick = onDismiss)
                .semantics { contentDescription = close }
        )
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .background(Panel)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End + WindowInsetsSides.Vertical))
                .width(332.dp)
                .verticalScroll(rememberScrollState())
                .padding(start = 12.dp, end = 20.dp, top = 18.dp, bottom = 18.dp),
            content = content
        )
    }
}

/** @param focus donné au choix en cours, pour la télécommande */
@Composable
private fun Choices(playback: Playback, saveSubtitleLanguage: (String?) -> Unit, focus: FocusRequester) {
    val locale = appLocale()
    val subtitles = remember(playback.tracks, locale) { playback.tracks.subtitleTracks(locale) }
    val audio = remember(playback.tracks, locale) { playback.tracks.audioTracks(locale) }
    if (subtitles.isNotEmpty()) {
        val isOff = subtitles.none { it.isSelected }
        Heading(stringResource(R.string.player_panel_subtitles))
        Choice(stringResource(R.string.player_subtitles_off), isOff, focus) {
            playback.player.selectSubtitles(null)
            saveSubtitleLanguage(null)
        }
        Tracks(subtitles, focus) {
            playback.player.selectSubtitles(it)
            saveSubtitleLanguage(it.language)
        }
        Spacer(Modifier.height(14.dp))
    }
    // La télécommande arrive sur les sous-titres, s'il y en a
    val audioFocus = focus.takeIf { subtitles.isEmpty() }
    Heading(stringResource(R.string.player_panel_audio))
    Tracks(audio, audioFocus) { playback.player.selectAudio(it) }
    Choice(stringResource(R.string.player_audio_disable), isSelected = audio.none { it.isSelected }, audioFocus) { playback.player.selectAudio(null) }
}

@Composable
private fun Tracks(tracks: List<TrackInfo>, focus: FocusRequester?, onSelect: (TrackInfo) -> Unit) {
    tracks.forEachIndexed { index, track ->
        val name = track.name ?: stringResource(R.string.player_track_number, index + 1)
        Choice(name, track.isSelected, focus, channelsText(track.channels)) { onSelect(track) }
    }
}

@Composable
private fun Choice(text: String, isSelected: Boolean, focus: FocusRequester?, note: String? = null, onClick: () -> Unit) {
    if (LocalIsTelevision.current) {
        TvChoiceItem(text, isSelected, onClick, if (isSelected && focus != null) Modifier.focusRequester(focus) else Modifier, note)
    } else {
        TouchListItem(text, onClick, note = note, selected = isSelected)
    }
}

@Composable
private fun channelsText(channels: Int): String? = when (channels) {
    1 -> stringResource(R.string.player_mono)
    STEREO -> stringResource(R.string.player_stereo)
    SURROUND -> "5.1"
    SURROUND_REAR -> "7.1"
    else -> null
}

@Composable
private fun Heading(text: String) {
    val isTelevision = LocalIsTelevision.current
    Text(
        text = text,
        style = if (isTelevision) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodySmall,
        color = if (isTelevision) Color.White else Mist,
        modifier = Modifier.padding(start = if (isTelevision) 0.dp else 14.dp, bottom = 9.dp).semantics { heading() }
    )
}
