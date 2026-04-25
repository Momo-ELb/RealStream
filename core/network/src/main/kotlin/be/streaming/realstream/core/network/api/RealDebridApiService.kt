package be.streaming.realstream.core.network.api

import be.streaming.realstream.core.network.dto.DeviceCodeDto
import be.streaming.realstream.core.network.dto.DeviceCredentialsDto
import be.streaming.realstream.core.network.dto.DownloadDto
import be.streaming.realstream.core.network.dto.TokenDto
import be.streaming.realstream.core.network.dto.TorrentDto
import be.streaming.realstream.core.network.dto.TorrentInfoDto
import be.streaming.realstream.core.network.dto.UnrestrictedLinkDto
import be.streaming.realstream.core.network.dto.UserDto
import retrofit2.Response
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface RealDebridApiService {

    @GET("oauth/v2/device/code")
    suspend fun getDeviceCode(
        @Query("client_id") clientId: String,
        @Query("new_credentials") newCredentials: String = "yes"
    ): Response<DeviceCodeDto>

    // Étape 2 du Device Flow : récupère client_id + client_secret une fois que l'utilisateur a validé
    // client_secret est vide à cette étape (obligatoire par l'API malgré tout)
    @GET("oauth/v2/device/credentials")
    suspend fun getDeviceCredentials(
        @Query("client_id") clientId: String,
        @Query("client_secret") clientSecret: String,
        @Query("device_code") deviceCode: String
    ): Response<DeviceCredentialsDto>

    @FormUrlEncoded
    @POST("oauth/v2/token")
    suspend fun getToken(
        @Field("client_id") clientId: String,
        @Field("client_secret") clientSecret: String,
        @Field("code") code: String,
        @Field("grant_type") grantType: String = "http://oauth.net/grant_type/device/1.0"
    ): Response<TokenDto>

    @FormUrlEncoded
    @POST("oauth/v2/token")
    suspend fun refreshToken(
        @Field("client_id") clientId: String,
        @Field("client_secret") clientSecret: String,
        @Field("code") refreshToken: String,
        @Field("grant_type") grantType: String = "http://oauth.net/grant_type/device/1.0"
    ): Response<TokenDto>

    @GET("rest/1.0/user")
    suspend fun getUser(): Response<UserDto>

    @GET("rest/1.0/torrents")
    suspend fun getTorrents(
        @Query("offset") offset: Int = 0,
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
