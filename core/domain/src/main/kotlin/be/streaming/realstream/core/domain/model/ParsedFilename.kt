package be.streaming.realstream.core.domain.model

/**
 * Résultat du parsing d'un filename Real-Debrid.
 * Sert d'input à TMDB search pour matcher la fiche correcte.
 */
sealed class ParsedFilename {
    abstract val title: String
    abstract val year: Int?

    data class Movie(
        override val title: String,
        override val year: Int?
    ) : ParsedFilename()

    data class TvEpisode(
        override val title: String,
        override val year: Int?,
        val seasonNumber: Int,
        val episodeNumber: Int
    ) : ParsedFilename()

    data class TvSeason(
        override val title: String,
        override val year: Int?,
        val seasonNumber: Int
    ) : ParsedFilename()
}
