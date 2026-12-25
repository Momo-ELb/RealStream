@file:OptIn(UnstableApi::class)

package be.streaming.realstream.feature.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import java.util.Locale

/** Piste audio ou de sous-titres que l'appareil sait lire. */
internal data class TrackInfo(
    val mediaTrackGroup: TrackGroup,
    val trackIndex: Int,
    val label: String,
    val isSelected: Boolean,
    val language: String?
)

internal fun Tracks.audioTracks(): List<TrackInfo> = tracksOfType(C.TRACK_TYPE_AUDIO, "Audio")

internal fun Tracks.subtitleTracks(): List<TrackInfo> = tracksOfType(C.TRACK_TYPE_TEXT, "Sous-titres")

private fun Tracks.tracksOfType(type: Int, unnamed: String): List<TrackInfo> =
    groups.filter { it.type == type }.flatMap { group ->
        (0 until group.length).filter { group.isTrackSupported(it) }.map { i ->
            val format = group.getTrackFormat(i)
            val language = format.language?.let {
                runCatching { Locale.forLanguageTag(it).getDisplayLanguage(Locale.FRENCH) }.getOrDefault(it)
            }
            val label = language?.takeIf { it.isNotBlank() } ?: format.label ?: "$unnamed ${i + 1}"
            TrackInfo(group.mediaTrackGroup, i, label, group.isTrackSelected(i), format.language)
        }
    }

/** Passe à la piste audio [track], ou coupe le son si elle est nulle. */
internal fun Player.selectAudio(track: TrackInfo?) = select(C.TRACK_TYPE_AUDIO, track)

/**
 * Passe aux sous-titres [track], ou les retire s'ils sont nuls. Retirer désactive toutes les pistes de texte : sans cela,
 * celle que le fichier marque « par défaut » resterait affichée.
 */
internal fun Player.selectSubtitles(track: TrackInfo?) = select(C.TRACK_TYPE_TEXT, track)

private fun Player.select(type: Int, track: TrackInfo?) {
    val parameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(type, track == null)
    if (track != null) {
        parameters.setOverrideForType(TrackSelectionOverride(track.mediaTrackGroup, track.trackIndex))
        // L'épisode suivant a d'autres pistes : c'est la langue qui y fait retrouver la même.
        if (type == C.TRACK_TYPE_AUDIO) parameters.setPreferredAudioLanguage(track.language)
        else parameters.setPreferredTextLanguage(track.language)
    }
    trackSelectionParameters = parameters.build()
}
