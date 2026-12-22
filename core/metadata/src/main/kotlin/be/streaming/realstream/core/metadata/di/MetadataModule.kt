package be.streaming.realstream.core.metadata.di

import android.content.Context
import be.streaming.realstream.core.domain.repository.MetadataRepository
import be.streaming.realstream.core.metadata.BuildConfig
import be.streaming.realstream.core.metadata.api.TmdbApiKeyInterceptor
import be.streaming.realstream.core.metadata.api.TmdbApiService
import be.streaming.realstream.core.metadata.repository.TmdbMetadataRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class TmdbHttpClient

@Module
@InstallIn(SingletonComponent::class)
object MetadataModule {

    private const val CACHE_SIZE_BYTES = 10L * 1024 * 1024 // 10 MB
    private const val CACHE_DIR = "tmdb_http_cache"

    @Provides
    @Singleton
    @TmdbHttpClient
    fun provideTmdbOkHttpClient(@ApplicationContext context: Context): OkHttpClient {
        val cache = Cache(context.cacheDir.resolve(CACHE_DIR), CACHE_SIZE_BYTES)
        return OkHttpClient.Builder()
            .cache(cache)
            .addInterceptor(TmdbApiKeyInterceptor(BuildConfig.TMDB_API_KEY))
            .addInterceptor(httpLogging())
            .build()
    }

    /** Journal HTTP du build debug, sans la clé TMDB. */
    internal fun httpLogging(
        logger: HttpLoggingInterceptor.Logger = HttpLoggingInterceptor.Logger.DEFAULT
    ): HttpLoggingInterceptor =
        HttpLoggingInterceptor(logger).apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY
                    else HttpLoggingInterceptor.Level.NONE
            redactQueryParams("api_key")
        }

    @Provides
    @Singleton
    fun provideTmdbApiService(@TmdbHttpClient client: OkHttpClient): TmdbApiService =
        Retrofit.Builder()
            .baseUrl(BuildConfig.TMDB_BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(TmdbApiService::class.java)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class MetadataRepositoryModule {

    @Binds
    abstract fun bindMetadataRepository(impl: TmdbMetadataRepositoryImpl): MetadataRepository
}
