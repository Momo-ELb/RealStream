package be.streaming.realstream.core.domain.model

/**
 * Métadonnées enrichies d'un film ou d'une série, agrégées depuis TMDB.
 * Le mapping filename → MediaMetadata est fait par MetadataRepository via FilenameParser.
 */
sealed class MediaMetadata {
    abstract val title: String
    abstract val overview: String?
    abstract val posterUrl: String?
    abstract val backdropUrl: String?
    abstract val releaseYear: Int?
    abstract val rating: Double?
    abstract val genres: List<String>

    data class Movie(
        override val title: String,
        override val overview: String?,
        override val posterUrl: String?,
        override val backdropUrl: String?,
        override val releaseYear: Int?,
        override val rating: Double?,
        override val genres: List<String>,
        val runtimeMinutes: Int?
    ) : MediaMetadata()

    data class TvShow(
        override val title: String,
        override val overview: String?,
        override val posterUrl: String?,
        override val backdropUrl: String?,
        override val releaseYear: Int?,
        override val rating: Double?,
        override val genres: List<String>,
        val seasonNumber: Int?,
        val episodeNumber: Int?,
        val episodeTitle: String?,
        val episodeOverview: String?
    ) : MediaMetadata()
}
