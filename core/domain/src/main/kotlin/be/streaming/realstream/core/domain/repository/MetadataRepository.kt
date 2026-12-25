package be.streaming.realstream.core.domain.repository

import be.streaming.realstream.core.domain.model.MediaMetadata

interface MetadataRepository {
    /**
     * Résout les métadonnées TMDB à partir d'un filename Real-Debrid.
     *
     * @return la fiche, ou null si TMDB ne connaît pas ce titre (filename trop bruité, hors-sujet, etc.).
     *   Un échec signifie que TMDB n'a pas pu répondre (réseau, clé refusée) : à redemander plus tard.
     */
    suspend fun resolveMetadata(filename: String): Result<MediaMetadata?>
}
