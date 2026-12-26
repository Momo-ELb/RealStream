package be.streaming.realstream.core.metadata.repository

import android.util.Log
import be.streaming.realstream.core.data.local.dao.MetadataCacheDao
import be.streaming.realstream.core.data.local.entity.MetadataCacheEntity
import be.streaming.realstream.core.domain.model.EpisodeMetadata
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.ParsedFilename
import be.streaming.realstream.core.domain.repository.MetadataRepository
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.metadata.BuildConfig
import be.streaming.realstream.core.metadata.api.TmdbApiService
import be.streaming.realstream.core.metadata.dto.TmdbEpisodeDto
import be.streaming.realstream.core.metadata.dto.TmdbMovieDto
import be.streaming.realstream.core.metadata.dto.TmdbSearchResponse
import be.streaming.realstream.core.domain.library.FilenameParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import retrofit2.HttpException
import retrofit2.Response
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "TmdbMetadataRepo"
private const val POSTER_SIZE = "w342" // ~228×342px, suffisant pour cards 160dp en Compose
private const val BACKDROP_SIZE = "w1280"
private const val STILL_SIZE = "w500"
private const val HTTP_NOT_FOUND = 404
private const val ENGLISH = "en"

private const val TYPE_NOT_FOUND = "not_found"

/** Ecrit jusqu'a la 1.1.1 pour un titre inconnu, mais aussi apres une panne ou sans cle : a redemander. */
private const val LEGACY_TYPE_NONE = "none"

@Singleton
class TmdbMetadataRepositoryImpl @Inject constructor(
    private val api: TmdbApiService,
    private val cacheDao: MetadataCacheDao,
    private val preferences: PlayerPreferenceRepository
) : MetadataRepository {

    companion object {
        /** TTL du cache : 7 jours en millisecondes. */
        private const val CACHE_TTL_MS = 7 * 24 * 3600 * 1000L
    }

    override suspend fun resolveMetadata(filename: String): Result<MediaMetadata?> {
        val language = appLanguage()
        val cacheKey = "$language:$filename" // une fiche par langue : titre, resume et genres sont traduits

        // 1. Verifier le cache Room avant tout appel reseau.
        val cached = cacheDao.get(cacheKey)?.takeUnless { it.type == LEGACY_TYPE_NONE }
        if (cached != null && System.currentTimeMillis() - cached.cachedAt < CACHE_TTL_MS) {
            Log.d(TAG, "resolveMetadata('$filename') → cache HIT (type=${cached.type})")
            return Result.success(cached.toMediaMetadata())
        }

        // 2. Cache MISS ou entree expiree : appel reseau.
        val parsed = FilenameParser.parse(filename)
        Log.d(TAG, "resolveMetadata('$filename') → cache MISS, parsed=$parsed")

        // 3. Stocker en cache, y compris « inconnu de TMDB » pour ne pas le redemander. Une panne n'est pas stockee :
        //    elle priverait le titre de son affiche pendant tout le TTL.
        return runCatching { fetch(parsed, language) }
            .onSuccess { cacheDao.upsert(it.toCacheEntity(cacheKey)) }
            .onFailure { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "resolveMetadata('$filename') FAILED", error)
            }
    }

    /** Identifiant TMDB d'une serie par titre cherche : la recherche n'est pas refaite a chaque saison. */
    private val showIds = ConcurrentHashMap<String, Int>()

    override suspend fun resolveSeason(filename: String, season: Int): Result<List<EpisodeMetadata>> = runCatching {
        val language = appLanguage()
        val parsed = FilenameParser.parse(filename)
        val showId = showIds[parsed.title] ?: api.searchTv(parsed.title, parsed.year, language).firstResult()?.id
            ?: return@runCatching emptyList()
        showIds[parsed.title] = showId

        val episodes = seasonEpisodes(showId, season, language)
        // Un episode que personne n'a traduit n'a pas de resume et s'appelle « Episode 4 » : l'anglais vaut mieux.
        val untranslated = language != ENGLISH && episodes.any { it.overview.isNullOrBlank() }
        val english = if (untranslated) runCatching { seasonEpisodes(showId, season, ENGLISH) }.getOrNull().orEmpty() else emptyList()
        episodes.map { episode ->
            val text = if (episode.overview.isNullOrBlank()) english.find { it.episodeNumber == episode.episodeNumber } ?: episode else episode
            EpisodeMetadata(
                number = episode.episodeNumber,
                title = text.name,
                overview = text.overview?.ifBlank { null },
                stillUrl = episode.stillPath?.let { imageUrl(STILL_SIZE, it) },
                runtimeMinutes = episode.runtime?.takeIf { it > 0 }
            )
        }
    }.onFailure { error ->
        if (error is CancellationException) throw error
        Log.w(TAG, "resolveSeason('$filename', $season) FAILED", error)
    }

    private suspend fun seasonEpisodes(showId: Int, season: Int, language: String): List<TmdbEpisodeDto> {
        val response = api.getSeasonDetails(showId, season, language)
        if (response.code() == HTTP_NOT_FOUND) return emptyList()
        if (!response.isSuccessful) throw HttpException(response)
        return response.body()?.episodes.orEmpty()
    }

    /** Langue choisie dans l'app, ou celle du televiseur. */
    private suspend fun appLanguage(): String =
        preferences.getLanguage().first().takeUnless { it == "system" }
            ?: Locale.getDefault().toLanguageTag().substringBefore('-')

    private suspend fun fetch(parsed: ParsedFilename, language: String): MediaMetadata? = when (parsed) {
        is ParsedFilename.Movie -> resolveMovie(parsed, language)
        is ParsedFilename.TvEpisode -> resolveTv(parsed, language)
        is ParsedFilename.TvSeason -> resolveTvSeason(parsed, language)
    }

    /** TMDB renvoie un resume vide quand personne ne l'a traduit : l'anglais vaut alors mieux que rien. */
    private suspend fun String?.orEnglish(language: String, inEnglish: suspend () -> String?): String? =
        if (!isNullOrBlank() || language == ENGLISH) this else runCatching { inEnglish() }.getOrNull()

    /** Premier resultat d'une recherche ; une reponse en erreur (cle refusee, TMDB en panne) n'est pas « aucun resultat ». */
    private fun <T> Response<TmdbSearchResponse<T>>.firstResult(): T? =
        if (isSuccessful) body()?.results?.firstOrNull() else throw HttpException(this)

    // ---------------------------------------------------------------------------
    // Fonctions de resolution reseau
    // ---------------------------------------------------------------------------

    private suspend fun resolveMovie(parsed: ParsedFilename.Movie, language: String): MediaMetadata.Movie? {
        val searchResp = api.searchMovie(query = parsed.title, year = parsed.year, language = language)
        val first = searchResp.firstResult() ?: return null
        val details = api.getMovieDetails(first.id, language).body() ?: return movieFromSearch(first)
        return MediaMetadata.Movie(
            title = details.title,
            overview = details.overview.orEnglish(language) { api.getMovieDetails(first.id, ENGLISH).body()?.overview },
            posterUrl = details.posterPath?.let { imageUrl(POSTER_SIZE, it) },
            backdropUrl = details.backdropPath?.let { imageUrl(BACKDROP_SIZE, it) },
            releaseYear = details.releaseDate?.take(4)?.toIntOrNull(),
            rating = details.voteAverage,
            genres = details.genres?.map { it.name }.orEmpty(),
            runtimeMinutes = details.runtime
        )
    }

    private suspend fun resolveTv(parsed: ParsedFilename.TvEpisode, language: String): MediaMetadata.TvShow? {
        val searchResp = api.searchTv(query = parsed.title, year = parsed.year, language = language)
        val first = searchResp.firstResult() ?: return null
        val details = api.getTvDetails(first.id, language).body()
        val episode = runCatching {
            api.getSeasonDetails(first.id, parsed.seasonNumber, language).body()
                ?.episodes?.firstOrNull { it.episodeNumber == parsed.episodeNumber }
        }.getOrNull()

        return MediaMetadata.TvShow(
            title = details?.name ?: first.name,
            overview = (details?.overview ?: first.overview)
                .orEnglish(language) { api.getTvDetails(first.id, ENGLISH).body()?.overview },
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

    private suspend fun resolveTvSeason(parsed: ParsedFilename.TvSeason, language: String): MediaMetadata.TvShow? {
        val searchResp = api.searchTv(query = parsed.title, year = parsed.year, language = language)
        val first = searchResp.firstResult() ?: return null
        val details = api.getTvDetails(first.id, language).body()
        val seasonDetails = runCatching {
            api.getSeasonDetails(first.id, parsed.seasonNumber, language).body()
        }.getOrNull()

        // Preferer le poster specifique a la saison, sinon celui de la serie
        val posterPath = seasonDetails?.posterPath
            ?: details?.posterPath
            ?: first.posterPath

        return MediaMetadata.TvShow(
            title = details?.name ?: first.name,
            overview = (details?.overview ?: first.overview)
                .orEnglish(language) { api.getTvDetails(first.id, ENGLISH).body()?.overview },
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
 * Serialise un [MediaMetadata] (ou null) en [MetadataCacheEntity], rangee sous [cacheKey] (langue et nom du fichier).
 *
 * - null → type "not_found" avec tous les champs optionnels a null.
 * - [MediaMetadata.Movie] → type "movie".
 * - [MediaMetadata.TvShow] → type "tvshow".
 */
private fun MediaMetadata?.toCacheEntity(cacheKey: String): MetadataCacheEntity {
    val now = System.currentTimeMillis()
    return when (this) {
        null -> MetadataCacheEntity(
            filename = cacheKey,
            type = TYPE_NOT_FOUND,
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
            filename = cacheKey,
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
            filename = cacheKey,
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
 * - type "not_found" → null (titre inconnu de TMDB lors du dernier appel reseau).
 * - type "movie" → [MediaMetadata.Movie].
 * - type "tvshow" → [MediaMetadata.TvShow].
 */
private fun MetadataCacheEntity.toMediaMetadata(): MediaMetadata? {
    return when (type) {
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
