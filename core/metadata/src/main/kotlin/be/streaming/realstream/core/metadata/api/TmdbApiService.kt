package be.streaming.realstream.core.metadata.api

import be.streaming.realstream.core.metadata.dto.TmdbMovieDetailsDto
import be.streaming.realstream.core.metadata.dto.TmdbMovieDto
import be.streaming.realstream.core.metadata.dto.TmdbSearchResponse
import be.streaming.realstream.core.metadata.dto.TmdbSeasonDetailsDto
import be.streaming.realstream.core.metadata.dto.TmdbTvDetailsDto
import be.streaming.realstream.core.metadata.dto.TmdbTvDto
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/** `language` : code à deux lettres de la langue des titres, résumés et genres. */
interface TmdbApiService {

    @GET("search/movie")
    suspend fun searchMovie(
        @Query("query") query: String,
        @Query("year") year: Int? = null,
        @Query("language") language: String,
        @Query("include_adult") includeAdult: Boolean = false
    ): Response<TmdbSearchResponse<TmdbMovieDto>>

    @GET("search/tv")
    suspend fun searchTv(
        @Query("query") query: String,
        @Query("first_air_date_year") year: Int? = null,
        @Query("language") language: String,
        @Query("include_adult") includeAdult: Boolean = false
    ): Response<TmdbSearchResponse<TmdbTvDto>>

    @GET("movie/{id}")
    suspend fun getMovieDetails(
        @Path("id") id: Int,
        @Query("language") language: String
    ): Response<TmdbMovieDetailsDto>

    @GET("tv/{id}")
    suspend fun getTvDetails(
        @Path("id") id: Int,
        @Query("language") language: String
    ): Response<TmdbTvDetailsDto>

    @GET("tv/{tvId}/season/{seasonNumber}")
    suspend fun getSeasonDetails(
        @Path("tvId") tvId: Int,
        @Path("seasonNumber") seasonNumber: Int,
        @Query("language") language: String
    ): Response<TmdbSeasonDetailsDto>
}
