package be.streaming.realstream.core.network.di

import be.streaming.realstream.core.network.BuildConfig
import be.streaming.realstream.core.network.api.RealDebridApiService
import be.streaming.realstream.core.network.interceptor.AuthInterceptor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    private const val BASE_URL = "https://api.real-debrid.com/"

    @Provides
    @Singleton
    fun provideAuthInterceptor(tokenProvider: dagger.Lazy<AuthTokenProvider>): AuthInterceptor =
        AuthInterceptor { tokenProvider.get() }

    @Provides
    @Singleton
    fun provideOkHttpClient(authInterceptor: AuthInterceptor): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor(httpLogging())
            .build()

    /**
     * Journal HTTP du build debug : méthode, adresse et en-têtes, sans jamais le jeton, les codes OAuth
     * ni le corps des réponses (il contient `access_token` et `client_secret`).
     */
    internal fun httpLogging(
        logger: HttpLoggingInterceptor.Logger = HttpLoggingInterceptor.Logger.DEFAULT
    ): HttpLoggingInterceptor =
        HttpLoggingInterceptor(logger).apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.HEADERS
                    else HttpLoggingInterceptor.Level.NONE
            redactHeader("Authorization")
            redactQueryParams("client_id", "code")
        }

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient): Retrofit =
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

    @Provides
    @Singleton
    fun provideRealDebridApiService(retrofit: Retrofit): RealDebridApiService =
        retrofit.create(RealDebridApiService::class.java)
}

interface AuthTokenProvider {
    fun getToken(): String?

    /**
     * Demande à Real-Debrid un jeton pour remplacer [expired], en bloquant le fil réseau appelant.
     *
     * @return le jeton à utiliser, ou null s'il n'y en a pas : session terminée, ou Real-Debrid momentanément en panne.
     * @throws java.io.IOException si Real-Debrid est injoignable ; la session est gardée.
     */
    fun renewToken(expired: String): String?

    /** Oublie la session : l'app revient à l'écran de connexion. */
    fun endSession()
}
