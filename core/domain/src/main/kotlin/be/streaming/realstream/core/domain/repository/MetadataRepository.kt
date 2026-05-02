package be.streaming.realstream.core.domain.repository

import be.streaming.realstream.core.domain.model.MediaMetadata

interface MetadataRepository {
    /**
     * Résout les métadonnées TMDB à partir d'un filename Real-Debrid.
     * Retourne null si aucun match (filename trop bruité, hors-sujet, etc.).
     * Ne lance jamais d'exception : les erreurs réseau retournent null aussi.
     */
    suspend fun resolveMetadata(filename: String): MediaMetadata?
}
