package be.streaming.realstream.core.domain.model

/** Ce que TMDB dit d'un épisode, dans la langue de l'app. */
data class EpisodeMetadata(
    val number: Int,
    val title: String?,
    val overview: String?,
    val stillUrl: String?,
    val runtimeMinutes: Int?
)
