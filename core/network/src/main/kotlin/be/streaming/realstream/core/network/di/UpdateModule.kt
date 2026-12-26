package be.streaming.realstream.core.network.di

import be.streaming.realstream.core.network.BuildConfig
import be.streaming.realstream.core.network.api.UpdateApiService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Singleton

/** D'où viennent les mises à jour ; [api] est null pour une version de l'app qui ne se met pas à jour elle-même. */
class UpdateSource(val api: UpdateApiService?)

@Module
@InstallIn(SingletonComponent::class)
object UpdateModule {

    @Provides
    @Singleton
    fun provideUpdateSource(): UpdateSource = UpdateSource(BuildConfig.RELEASES_URL.takeIf { it.isNotEmpty() }?.let(::updateApi))

    /** Sans le client de [NetworkModule] : il joint à chaque demande le jeton Real-Debrid de l'utilisateur. */
    fun updateApi(releases: String): UpdateApiService =
        Retrofit.Builder()
            .baseUrl(releases)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(UpdateApiService::class.java)
}
