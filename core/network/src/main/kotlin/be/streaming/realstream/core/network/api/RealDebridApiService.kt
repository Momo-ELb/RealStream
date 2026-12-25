package be.streaming.realstream.core.network.api

import be.streaming.realstream.core.network.dto.DeviceCodeDto
import be.streaming.realstream.core.network.dto.DeviceCredentialsDto
import be.streaming.realstream.core.network.dto.DownloadDto
import be.streaming.realstream.core.network.dto.TokenDto
import be.streaming.realstream.core.network.dto.TorrentDto
import be.streaming.realstream.core.network.dto.TorrentInfoDto
import be.streaming.realstream.core.network.dto.UnrestrictedLinkDto
import be.streaming.realstream.core.network.dto.UserDto
import retrofit2.Call
import retrofit2.Response
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** Identifiant fixé par OAuth pour le Device Flow : un nom, pas une adresse contactée. */
@Suppress("kotlin:S5332")
private const val DEVICE_GRANT_TYPE = "http://oauth.net/grant_type/device/1.0"

interface RealDebridApiService {

    @GET("oauth/v2/device/code")
    suspend fun getDeviceCode(
        @Query("client_id") clientId: String,
        @Query("new_credentials") newCredentials: String = "yes"
    ): Response<DeviceCodeDto>

    // Étape 2 du Device Flow : poll jusqu'à validation utilisateur → renvoie de nouveaux client_id/client_secret
    // Le paramètre s'appelle "code" (pas "device_code") selon la doc Real-Debrid
    @GET("oauth/v2/device/credentials")
    suspend fun getDeviceCredentials(
        @Query("client_id") clientId: String,
        @Query("code") deviceCode: String
    ): Response<DeviceCredentialsDto>

    @FormUrlEncoded
    @POST("oauth/v2/token")
    suspend fun getToken(
        @Field("client_id") clientId: String,
        @Field("client_secret") clientSecret: String,
        @Field("code") code: String,
        @Field("grant_type") grantType: String = DEVICE_GRANT_TYPE
    ): Response<TokenDto>

    // Appel bloquant : il part de l'intercepteur, donc d'un fil OkHttp déjà occupé par l'appel refusé.
    @FormUrlEncoded
    @POST("oauth/v2/token")
    fun refreshToken(
        @Field("client_id") clientId: String,
        @Field("client_secret") clientSecret: String,
        @Field("code") refreshToken: String,
        @Field("grant_type") grantType: String = DEVICE_GRANT_TYPE
    ): Call<TokenDto>

    @GET("rest/1.0/user")
    suspend fun getUser(): Response<UserDto>

    // Real-Debrid : utiliser `page` (1-indexed) et NON `offset`. Avec offset=0 l'API
    // renvoie systématiquement HTTP 204 (bug ou comportement non documenté). page=1 marche.
    @GET("rest/1.0/torrents")
    suspend fun getTorrents(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 50,
        @Query("filter") filter: String? = null
    ): Response<List<TorrentDto>>

    @GET("rest/1.0/torrents/info/{id}")
    suspend fun getTorrentInfo(
        @Path("id") id: String
    ): Response<TorrentInfoDto>

    @GET("rest/1.0/downloads")
    suspend fun getDownloads(
        @Query("offset") offset: Int = 0,
        @Query("limit") limit: Int = 50
    ): Response<List<DownloadDto>>

    @FormUrlEncoded
    @POST("rest/1.0/unrestrict/link")
    suspend fun unrestrictLink(
        @Field("link") link: String,
        @Field("password") password: String? = null
    ): Response<UnrestrictedLinkDto>
}
