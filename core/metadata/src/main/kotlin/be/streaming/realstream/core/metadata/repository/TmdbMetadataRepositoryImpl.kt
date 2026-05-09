package be.streaming.realstream.core.metadata.repository

import android.util.Log
import be.streaming.realstream.core.data.local.dao.MetadataCacheDao
import be.streaming.realstream.core.data.local.entity.MetadataCacheEntity
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.ParsedFilename
import be.streaming.realstream.core.domain.repository.MetadataRepository
import be.streaming.realstream.core.metadata.BuildConfig
import be.streaming.realstream.core.metadata.api.TmdbApiService
import be.streaming.realstream.core.metadata.dto.TmdbMovieDto
import be.streaming.realstream.core.metadata.parser.FilenameParser
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "TmdbMetadataRepo"
private const val POSTER_SIZE = "w342" // ~228×342px, suffisant pour cards 160dp en Compose
private const val BACKDROP_SIZE = "w1280"

@Singleton
class TmdbMetadataRepositoryImpl @Inject constructor(
    private val api: TmdbApiService,
    private val cacheDao: MetadataCacheDao
) : MetadataRepository {

    companion object {
        /** TTL du cache : 7 jours en millisecondes. */
        private const val CACHE_TTL_MS = 7 * 24 * 3600 * 1000L
    }

    override suspend fun resolveMetadata(filename: String): MediaMetadata? {
        // 1. Verifier le cache Room avant tout appel reseau.
        val cached = cacheDao.get(filename)
        if (cached != null && System.currentTimeMillis() - cached.cachedAt < CACHE_TTL_MS) {
            Log.d(TAG, "resolveMetadata('$filename') → cache HIT (type=${cached.type})")
            return cached.toMediaMetadata()
        }

        // 2. Cache MISS ou entree expiree : appel reseau.
        val parsed = FilenameParser.parse(filename)
        Log.d(TAG, "resolveMetadata('$filename') → cache MISS, parsed=$parsed")

        val result = runCatching {
            when (parsed) {
                is ParsedFilename.Movie -> resolveMovie(parsed)
                is ParsedFilename.TvEpisode -> resolveTv(parsed)
                is ParsedFilename.TvSeason -> resolveTvSeason(parsed)
            }
        }.onSuccess { meta ->
            Log.d(TAG, "resolveMetadata('$filename') → result=${meta?.let { "${it.title} posterUrl=${it.posterUrl}" } ?: "NULL"}")
        }.onFailure { err ->
            Log.w(TAG, "resolveMetadata('$filename') FAILED", err)
        }.getOrNull()

        // 3. Stocker en cache (y compris les resultats null → type "none")
        //    afin d'eviter de re-interroger TMDB pour des fichiers non reconnus.
        cacheDao.upsert(result.toCacheEntity(filename))

        return result
    }

    // ---------------------------------------------------------------------------
    // Fonctions de resolution reseau (inchangees)
    // ---------------------------------------------------------------------------

    private suspend fun resolveMovie(parsed: ParsedFilename.Movie): MediaMetadata.Movie? {
        val searchResp = api.searchMovie(query = parsed.title, year = parsed.year)
        val first = searchResp.body()?.results?.firstOrNull() ?: return null
        val details = api.getMovieDetails(first.id).body() ?: return movieFromSearch(first)
        return MediaMetadata.Movie(
            title = details.title,
            overview = details.overview,
            posterUrl = details.posterPath?.let { imageUrl(POSTER_SIZE, it) },
            backdropUrl = details.backdropPath?.let { imageUrl(BACKDROP_SIZE, it) },
            releaseYear = details.releaseDate?.take(4)?.toIntOrNull(),
            rating = details.voteAverage,
            genres = details.genres?.map { it.name }.orEmpty(),
            runtimeMinutes = details.runtime
        )
    }

    private suspend fun resolveTv(parsed: ParsedFilename.TvEpisode): MediaMetadata.TvShow? {
        val searchResp = api.searchTv(query = parsed.title, year = parsed.year)
        val first = searchResp.body()?.results?.firstOrNull() ?: return null
        val details = api.getTvDetails(first.id).body()
        val episode = runCatching {
            api.getSeasonDetails(first.id, parsed.seasonNumber).body()
                ?.episodes?.firstOrNull { it.episodeNumber == parsed.episodeNumber }
        }.getOrNull()

        return MediaMetadata.TvShow(
            title = details?.name ?: first.name,
            overview = details?.overview ?: first.overview,
            posterUrl = (details?.posterPath ?: first.posterPath)?.let { imageUrl(POSTER_SIZE, it) },
            backdropUrl = (details?.backdropPath ?: first.backdropPath)?.let { imageUrl(BACKDROP_SIZE, it) },
            releaseYear = (details?.firstAirDate ?: first.firstAirDate)?.take(4)?.toIntOrNull(),
            rating = details?.voteAverage ?: first.voteAverage,
            genres = details?.genres?.map { it.name }.orEmpty(),
            seasonNumber = parsed.seasonNumber,
            episodeNumber = parsed.episodeNumber,
            episodeTitle = episode?.name,
            episodeOverview = episode?.overview
        )
    }

    private fun movieFromSearch(s: TmdbMovieDto) = MediaMetadata.Movie(
        title = s.title,
        overview = s.overview,
        posterUrl = s.posterPath?.let { imageUrl(POSTER_SIZE, it) },
        backdropUrl = s.backdropPath?.let { imageUrl(BACKDROP_SIZE, it) },
        releaseYear = s.releaseDate?.take(4)?.toIntOrNull(),
        rating = s.voteAverage,
        genres = emptyList(),
        runtimeMinutes = null
    )

    private suspend fun resolveTvSeason(parsed: ParsedFilename.TvSeason): MediaMetadata.TvShow? {
        val searchResp = api.searchTv(query = parsed.title, year = parsed.year)
        val first = searchResp.body()?.results?.firstOrNull() ?: return null
        val details = api.getTvDetails(first.id).body()
        val seasonDetails = runCatching {
            api.getSeasonDetails(first.id, parsed.seasonNumber).body()
        }.getOrNull()

        // Preferer le poster specifique a la saison, sinon celui de la serie
        val posterPath = seasonDetails?.posterPath
            ?: details?.posterPath
            ?: first.posterPath

        return MediaMetadata.TvShow(
            title = details?.name ?: first.name,
            overview = details?.overview ?: first.overview,
            posterUrl = posterPath?.let { imageUrl(POSTER_SIZE, it) },
            backdropUrl = (details?.backdropPath ?: first.backdropPath)?.let { imageUrl(BACKDROP_SIZE, it) },
            releaseYear = (details?.firstAirDate ?: first.firstAirDate)?.take(4)?.toIntOrNull(),
            rating = details?.voteAverage ?: first.voteAverage,
            genres = details?.genres?.map { it.name }.orEmpty(),
            seasonNumber = parsed.seasonNumber,
            episodeNumber = null,
            episodeTitle = null,
            episodeOverview = null
        )
    }

    private fun imageUrl(size: String, path: String): String =
        BuildConfig.TMDB_IMAGE_BASE_URL + size + path
}

// ---------------------------------------------------------------------------
// Extensions de conversion domain <-> cache
// ---------------------------------------------------------------------------

/**
 * Serialise un [MediaMetadata] (ou null) en [MetadataCacheEntity].
 *
 * - null → type "none" avec tous les champs optionnels a null.
 * - [MediaMetadata.Movie] → type "movie".
 * - [MediaMetadata.TvShow] → type "tvshow".
 */
private fun MediaMetadata?.toCacheEntity(filename: String): MetadataCacheEntity {
    val now = System.currentTimeMillis()
    return when (this) {
        null -> MetadataCacheEntity(
            filename = filename,
            type = "none",
            title = null,
            overview = null,
            posterUrl = null,
            backdropUrl = null,
            releaseYear = null,
            rating = null,
            genres = null,
            runtimeMinutes = null,
            seasonNumber = null,
            episodeNumber = null,
            episodeTitle = null,
            episodeOverview = null,
            cachedAt = now
        )
        is MediaMetadata.Movie -> MetadataCacheEntity(
            filename = filename,
            type = "movie",
            title = title,
            overview = overview,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            releaseYear = releaseYear,
            rating = rating,
            genres = genres.joinToString(","),
            runtimeMinutes = runtimeMinutes,
            seasonNumber = null,
            episodeNumber = null,
            episodeTitle = null,
            episodeOverview = null,
            cachedAt = now
        )
        is MediaMetadata.TvShow -> MetadataCacheEntity(
            filename = filename,
            type = "tvshow",
            title = title,
            overview = overview,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            releaseYear = releaseYear,
            rating = rating,
            genres = genres.joinToString(","),
            runtimeMinutes = null,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            episodeTitle = episodeTitle,
            episodeOverview = episodeOverview,
            cachedAt = now
        )
    }
}

/**
 * Deserialise un [MetadataCacheEntity] en [MediaMetadata].
 *
 * - type "none" → null (metadata introuvable lors du dernier appel reseau).
 * - type "movie" → [MediaMetadata.Movie].
 * - type "tvshow" → [MediaMetadata.TvShow].
 * - type inconnu → null (defensive).
 */
private fun MetadataCacheEntity.toMediaMetadata(): MediaMetadata? {
    return when (type) {
        "none" -> null
        "movie" -> MediaMetadata.Movie(
            title = title ?: return null,
            overview = overview,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            releaseYear = releaseYear,
            rating = rating,
            genres = genres?.split(",")?.filter { it.isNotBlank() }.orEmpty(),
            runtimeMinutes = runtimeMinutes
        )
        "tvshow" -> MediaMetadata.TvShow(
            title = title ?: return null,
            overview = overview,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            releaseYear = releaseYear,
            rating = rating,
            genres = genres?.split(",")?.filter { it.isNotBlank() }.orEmpty(),
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            episodeTitle = episodeTitle,
            episodeOverview = episodeOverview
        )
        else -> null
    }
}
