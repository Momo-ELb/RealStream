@file:OptIn(UnstableApi::class)

package be.streaming.realstream.feature.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import java.util.Locale

/** Piste audio ou de sous-titres que l'appareil sait lire ; [name] est nul si le fichier n'en dit rien. */
internal data class TrackInfo(
    val mediaTrackGroup: TrackGroup,
    val trackIndex: Int,
    val name: String?,
    val isSelected: Boolean,
    val language: String?,
    /** Nombre de canaux d'une piste audio ; 0 s'il n'est pas connu. */
    val channels: Int,
    /** Sous-titres dessinés, comme ceux d'un Blu-ray : ce sont des images, dont on ne change ni la taille ni le fond. */
    val isPicture: Boolean = false
)

private val PICTURE_SUBTITLES = setOf(MimeTypes.APPLICATION_PGS, MimeTypes.APPLICATION_VOBSUB, MimeTypes.APPLICATION_DVBSUBS)

internal fun Tracks.audioTracks(locale: Locale): List<TrackInfo> = tracksOfType(C.TRACK_TYPE_AUDIO, locale)

internal fun Tracks.subtitleTracks(locale: Locale): List<TrackInfo> = tracksOfType(C.TRACK_TYPE_TEXT, locale)

private fun Tracks.tracksOfType(type: Int, locale: Locale): List<TrackInfo> =
    groups.filter { it.type == type }.flatMap { group ->
        (0 until group.length).filter { group.isTrackSupported(it) }.map { i ->
            val format = group.getTrackFormat(i)
            TrackInfo(
                mediaTrackGroup = group.mediaTrackGroup,
                trackIndex = i,
                name = trackName(format.language, format.label, locale),
                isSelected = group.isTrackSelected(i),
                language = format.language,
                channels = format.channelCount.coerceAtLeast(0),
                // Déjà déchiffrés en chargeant, les sous-titres gardent leur format d'origine dans « codecs »
                isPicture = format.sampleMimeType in PICTURE_SUBTITLES || format.codecs in PICTURE_SUBTITLES
            )
        }
    }

/**
 * Nom d'une piste dans la langue de l'app ([locale]), suivi de ce que le fichier en dit : « Français (VFF) », « Anglais (SDH) ».
 * Sans cette précision, deux pistes d'une même langue auraient le même nom.
 */
internal fun trackName(language: String?, label: String?, locale: Locale): String? {
    val languageName = language
        ?.let { Locale.forLanguageTag(it).getDisplayName(locale) }
        ?.takeIf { it.isNotBlank() }
        ?.replaceFirstChar { it.titlecase(locale) }
    val detail = label?.trim()?.takeUnless { it.isEmpty() || it.equals(languageName, ignoreCase = true) }
    return if (languageName != null && detail != null) "$languageName ($detail)" else languageName ?: detail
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
