package be.streaming.realstream.feature.player

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.component.TouchListItem
import be.streaming.realstream.core.designsystem.component.TvChoiceItem
import be.streaming.realstream.core.designsystem.component.TvListItem
import be.streaming.realstream.core.designsystem.device.LocalIsTelevision
import be.streaming.realstream.core.designsystem.text.appLocale
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.designsystem.R as DesignR

private const val STEREO = 2
private const val SURROUND = 6
private const val SURROUND_REAR = 8

/**
 * Sous-titres et audio.
 *
 * @param focus donné au choix en cours, pour la télécommande ; [adjustFocus] l'est à la ligne qui ouvre les réglages
 */
@Composable
internal fun Languages(
    playback: Playback,
    saveSubtitleLanguage: (String?) -> Unit,
    onAdjust: () -> Unit,
    focus: FocusRequester,
    adjustFocus: FocusRequester
) {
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
        val adjust = stringResource(R.string.player_subtitles_adjust)
        if (LocalIsTelevision.current) TvListItem(adjust, onAdjust, Modifier.focusRequester(adjustFocus), DesignR.drawable.ic_tune)
        else TouchListItem(adjust, onAdjust, icon = DesignR.drawable.ic_tune)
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

/** @param description ce que TalkBack lit, quand [text] ne lui suffit pas */
@Composable
internal fun Choice(
    text: String,
    isSelected: Boolean,
    focus: FocusRequester?,
    note: String? = null,
    description: String? = null,
    onClick: () -> Unit
) {
    val named = if (description != null) Modifier.semantics { contentDescription = description } else Modifier
    if (LocalIsTelevision.current) {
        TvChoiceItem(text, isSelected, onClick, if (isSelected && focus != null) named.focusRequester(focus) else named, note)
    } else {
        TouchListItem(text, onClick, named, note = note, selected = isSelected)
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
internal fun Heading(text: String) {
    val isTelevision = LocalIsTelevision.current
    Text(
        text = text,
        style = if (isTelevision) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodySmall,
        color = if (isTelevision) Color.White else Mist,
        modifier = Modifier.padding(start = if (isTelevision) 0.dp else 14.dp, bottom = 9.dp).semantics { heading() }
    )
}
