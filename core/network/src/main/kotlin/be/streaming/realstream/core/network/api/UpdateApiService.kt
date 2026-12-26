package be.streaming.realstream.core.network.api

import be.streaming.realstream.core.network.dto.UpdateDto
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Streaming

/** Les releases de RealStream, sur GitHub : ce que `release.yml` joint à chacune. */
interface UpdateApiService {

    /** La dernière release ; 404 tant qu'elle n'a pas encore son APK. */
    @GET("latest/download/update.json")
    suspend fun getLatest(): Response<UpdateDto>

    @Streaming
    @GET("download/v{version}/app-release.apk")
    suspend fun getApk(@Path("version") version: String): Response<ResponseBody>
}
