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
        AuthInterceptor(
            tokenProvider = { tokenProvider.get().getToken() },
            onTokenExpired = { tokenProvider.get().clearToken() }
        )

    @Provides
    @Singleton
    fun provideOkHttpClient(authInterceptor: AuthInterceptor): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor(HttpLoggingInterceptor().apply {
                level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY
                        else HttpLoggingInterceptor.Level.NONE
            })
            .build()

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
    fun clearToken()
}
