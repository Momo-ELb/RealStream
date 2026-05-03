package be.streaming.realstream.core.metadata.repository

import android.util.Log
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.ParsedFilename
import be.streaming.realstream.core.domain.repository.MetadataRepository
import be.streaming.realstream.core.metadata.BuildConfig
import be.streaming.realstream.core.metadata.api.TmdbApiService
import be.streaming.realstream.core.metadata.dto.TmdbEpisodeDto
import be.streaming.realstream.core.metadata.dto.TmdbMovieDetailsDto
import be.streaming.realstream.core.metadata.dto.TmdbMovieDto
import be.streaming.realstream.core.metadata.dto.TmdbTvDetailsDto
import be.streaming.realstream.core.metadata.dto.TmdbTvDto
import be.streaming.realstream.core.metadata.parser.FilenameParser
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "TmdbMetadataRepo"
private const val POSTER_SIZE = "w342" // ~228×342px, suffisant pour cards 160dp en Compose
private const val BACKDROP_SIZE = "w1280"

@Singleton
class TmdbMetadataRepositoryImpl @Inject constructor(
    private val api: TmdbApiService
) : MetadataRepository {

    override suspend fun resolveMetadata(filename: String): MediaMetadata? {
        val parsed = FilenameParser.parse(filename)
        Log.d(TAG, "resolveMetadata('$filename') → parsed=$parsed")
        return runCatching {
            when (parsed) {
                is ParsedFilename.Movie -> resolveMovie(parsed)
                is ParsedFilename.TvEpisode -> resolveTv(parsed)
                is ParsedFilename.TvSeason -> resolveTvSeason(parsed)
            }
        }.onSuccess { result ->
            Log.d(TAG, "resolveMetadata('$filename') → result=${result?.let { "${it.title} posterUrl=${it.posterUrl}" } ?: "NULL"}")
        }.onFailure {
            Log.w(TAG, "resolveMetadata('$filename') FAILED", it)
        }.getOrNull()
    }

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

        // Préférer le poster spécifique à la saison, sinon celui de la série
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
