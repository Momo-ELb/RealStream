package be.streaming.realstream.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.component.SidePanel
import be.streaming.realstream.core.designsystem.component.TvChoiceItem
import be.streaming.realstream.core.designsystem.text.appLocale

private const val STEREO = 2
private const val SURROUND = 6
private const val SURROUND_REAR = 8

/** Sous-titres et audio, sur le bord : on choisit en regardant l'image. Retour referme. */
@Composable
internal fun LanguagePanel(playback: Playback, saveSubtitleLanguage: (String?) -> Unit, onDismiss: () -> Unit) {
    val locale = appLocale()
    val subtitles = remember(playback.tracks, locale) { playback.tracks.subtitleTracks(locale) }
    val audio = remember(playback.tracks, locale) { playback.tracks.audioTracks(locale) }
    val current = remember { FocusRequester() }

    SidePanel(onDismiss, dimmed = false) {
        LaunchedEffect(Unit) { current.requestFocus() }
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (subtitles.isNotEmpty()) {
                val isOff = subtitles.none { it.isSelected }
                Heading(stringResource(R.string.player_panel_subtitles))
                TvChoiceItem(
                    text = stringResource(R.string.player_subtitles_off),
                    selected = isOff,
                    onClick = {
                        playback.player.selectSubtitles(null)
                        saveSubtitleLanguage(null)
                    },
                    modifier = if (isOff) Modifier.focusRequester(current) else Modifier
                )
                Tracks(subtitles, if (isOff) null else current) {
                    playback.player.selectSubtitles(it)
                    saveSubtitleLanguage(it.language)
                }
                Spacer(Modifier.height(14.dp))
            }
            val isMuted = audio.none { it.isSelected }
            val audioFocus = current.takeIf { subtitles.isEmpty() }
            Heading(stringResource(R.string.player_panel_audio))
            Tracks(audio, audioFocus.takeIf { !isMuted }) { playback.player.selectAudio(it) }
            TvChoiceItem(
                text = stringResource(R.string.player_audio_disable),
                selected = isMuted,
                onClick = { playback.player.selectAudio(null) },
                modifier = if (isMuted && audioFocus != null) Modifier.focusRequester(audioFocus) else Modifier
            )
        }
    }
}

/** @param selectedFocus donné à la piste en cours */
@Composable
private fun Tracks(tracks: List<TrackInfo>, selectedFocus: FocusRequester?, onSelect: (TrackInfo) -> Unit) {
    tracks.forEachIndexed { index, track ->
        TvChoiceItem(
            text = track.name ?: stringResource(R.string.player_track_number, index + 1),
            note = channelsText(track.channels),
            selected = track.isSelected,
            onClick = { onSelect(track) },
            modifier = if (track.isSelected && selectedFocus != null) Modifier.focusRequester(selectedFocus) else Modifier
        )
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
private fun Heading(text: String) =
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 9.dp).semantics { heading() })
