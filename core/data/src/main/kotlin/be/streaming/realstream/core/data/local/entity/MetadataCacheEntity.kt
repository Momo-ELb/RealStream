package be.streaming.realstream.core.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Entite Room representant une entree en cache des metadonnees TMDB.
 *
 * @property filename     Nom du fichier torrent (cle primaire).
 * @property type         Type de media : "movie", "tvshow" ou "not_found" (titre inconnu de TMDB). Jusqu'a la 1.1.1,
 *                        "none" etait aussi ecrit apres une panne ou sans cle : ces entrees sont ignorees.
 * @property title        Titre du film ou de la serie.
 * @property overview     Synopsis.
 * @property posterUrl    URL complete de l'affiche.
 * @property backdropUrl  URL complete du backdrop.
 * @property releaseYear  Annee de sortie.
 * @property rating       Note TMDB.
 * @property genres       Genres separes par des virgules.
 * @property runtimeMinutes Duree en minutes (films uniquement).
 * @property seasonNumber   Numero de saison (series uniquement).
 * @property episodeNumber  Numero d'episode (series uniquement).
 * @property episodeTitle   Titre de l'episode (series uniquement).
 * @property episodeOverview Synopsis de l'episode (series uniquement).
 * @property cachedAt     Timestamp Unix (ms) de la mise en cache.
 */
@Entity(tableName = "metadata_cache")
data class MetadataCacheEntity(
    @PrimaryKey val filename: String,
    val type: String,           // "movie" | "tvshow" | "not_found"
    val title: String?,
    val overview: String?,
    val posterUrl: String?,
    val backdropUrl: String?,
    val releaseYear: Int?,
    val rating: Double?,
    val genres: String?,        // comma-separated
    val runtimeMinutes: Int?,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    val episodeTitle: String?,
    val episodeOverview: String?,
    val cachedAt: Long
)
