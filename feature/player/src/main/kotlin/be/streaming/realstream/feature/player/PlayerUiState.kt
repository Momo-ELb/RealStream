package be.streaming.realstream.feature.player

import be.streaming.realstream.core.domain.library.Video
import be.streaming.realstream.core.domain.model.EpisodeMetadata
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.UserMessage

sealed interface PlayerUiState {
    /** On demande à Real-Debrid l'adresse de la vidéo. */
    data object Loading : PlayerUiState

    /** @property resumeAtMs où commencer ; 0 pour le début */
    data class Ready(val streamUrl: String, val resumeAtMs: Long) : PlayerUiState
    data class Error(val message: UserMessage) : PlayerUiState

    /** La vidéo est finie, la suivante va commencer. */
    data object UpNext : PlayerUiState

    /** La vidéo est finie et rien ne la suit : retour à l'écran d'avant. */
    data object Ended : PlayerUiState
}

/**
 * Ce qu'on regarde, et ce qui l'entoure. Seul [name] est là tout de suite : la lecture n'attend ni TMDB ni la liste des
 * épisodes.
 */
data class NowPlaying(
    val name: String,
    val metadata: MediaMetadata? = null,
    val video: EpisodeOrVideo? = null,
    val previous: EpisodeOrVideo? = null,
    val next: EpisodeOrVideo? = null
)

/** Une vidéo, et ce que TMDB en dit si c'est un épisode qu'il connaît. */
data class EpisodeOrVideo(val video: Video, val metadata: EpisodeMetadata?)
