package be.streaming.realstream.core.domain.repository

import be.streaming.realstream.core.domain.model.EpisodeMetadata
import be.streaming.realstream.core.domain.model.MediaMetadata

interface MetadataRepository {
    /**
     * Résout les métadonnées TMDB à partir d'un filename Real-Debrid.
     *
     * @return la fiche, ou null si TMDB ne connaît pas ce titre (filename trop bruité, hors-sujet, etc.).
     *   Un échec signifie que TMDB n'a pas pu répondre (réseau, clé refusée) : à redemander plus tard.
     */
    suspend fun resolveMetadata(filename: String): Result<MediaMetadata?>

    /** Épisodes de la saison [season] de la série à laquelle appartient [filename] ; liste vide si TMDB ne la connaît pas. */
    suspend fun resolveSeason(filename: String, season: Int): Result<List<EpisodeMetadata>>
}
