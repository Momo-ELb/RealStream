package be.streaming.realstream.e2e

import be.streaming.realstream.core.network.api.RealDebridApiService
import be.streaming.realstream.core.network.di.AuthTokenProvider
import be.streaming.realstream.core.network.di.NetworkModule
import be.streaming.realstream.core.network.interceptor.AuthInterceptor
import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Singleton

/**
 * Remplace [NetworkModule] pendant les tests E2E : même pile (OkHttp + AuthInterceptor + Retrofit),
 * mais l'adresse de base est celle du [FakeRealDebrid] démarré par le test.
 */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [NetworkModule::class])
object FakeNetworkModule {

    /** Adresse du faux serveur, posée par le test avant le premier accès réseau. */
    @Volatile var baseUrl: String = "http://127.0.0.1:1/"

    @Provides
    @Singleton
    fun provideAuthInterceptor(tokenProvider: dagger.Lazy<AuthTokenProvider>): AuthInterceptor =
        AuthInterceptor(
            tokenProvider = { tokenProvider.get().getToken() },
            onTokenExpired = { tokenProvider.get().clearToken() }
        )

    @Provides
    @Singleton
    fun provideOkHttpClient(authInterceptor: AuthInterceptor): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC })
            .build()

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient): Retrofit =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

    @Provides
    @Singleton
    fun provideRealDebridApiService(retrofit: Retrofit): RealDebridApiService =
        retrofit.create(RealDebridApiService::class.java)
}
