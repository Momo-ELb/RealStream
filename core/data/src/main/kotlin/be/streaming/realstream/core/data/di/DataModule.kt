package be.streaming.realstream.core.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import be.streaming.realstream.core.data.local.RealStreamDatabase
import be.streaming.realstream.core.data.local.RealStreamDatabase.Companion.withMigrationPolicy
import be.streaming.realstream.core.data.local.dao.FavoriteDao
import be.streaming.realstream.core.data.local.dao.MetadataCacheDao
import be.streaming.realstream.core.data.local.dao.TorrentDao
import be.streaming.realstream.core.data.local.dao.WatchHistoryDao
import be.streaming.realstream.core.data.repository.AuthRepositoryImpl
import be.streaming.realstream.core.data.repository.FavoriteRepositoryImpl
import be.streaming.realstream.core.data.repository.PlayerPreferenceRepositoryImpl
import be.streaming.realstream.core.data.repository.StreamRepositoryImpl
import be.streaming.realstream.core.data.repository.TorrentRepositoryImpl
import be.streaming.realstream.core.data.repository.WatchHistoryRepositoryImpl
import be.streaming.realstream.core.data.update.UpdateRepositoryImpl
import be.streaming.realstream.core.domain.repository.AuthRepository
import be.streaming.realstream.core.domain.repository.FavoriteRepository
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.domain.repository.StreamRepository
import be.streaming.realstream.core.domain.repository.TorrentRepository
import be.streaming.realstream.core.domain.repository.UpdateRepository
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository
import be.streaming.realstream.core.network.di.AuthTokenProvider
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "realstream_prefs")

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): RealStreamDatabase =
        Room.databaseBuilder(context, RealStreamDatabase::class.java, "realstream.db")
            .withMigrationPolicy()
            .build()

    @Provides
    fun provideTorrentDao(db: RealStreamDatabase): TorrentDao = db.torrentDao()

    @Provides
    fun provideWatchHistoryDao(db: RealStreamDatabase): WatchHistoryDao = db.watchHistoryDao()

    @Provides
    fun provideMetadataCacheDao(db: RealStreamDatabase): MetadataCacheDao = db.metadataCacheDao()

    @Provides
    fun provideFavoriteDao(db: RealStreamDatabase): FavoriteDao = db.favoriteDao()

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.dataStore
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    abstract fun bindAuthRepository(impl: AuthRepositoryImpl): AuthRepository

    @Binds
    abstract fun bindTorrentRepository(impl: TorrentRepositoryImpl): TorrentRepository

    @Binds
    abstract fun bindStreamRepository(impl: StreamRepositoryImpl): StreamRepository

    @Binds
    abstract fun bindWatchHistoryRepository(impl: WatchHistoryRepositoryImpl): WatchHistoryRepository

    @Binds
    abstract fun bindAuthTokenProvider(impl: AuthRepositoryImpl): AuthTokenProvider

    @Binds
    abstract fun bindPlayerPreferenceRepository(impl: PlayerPreferenceRepositoryImpl): PlayerPreferenceRepository

    @Binds
    abstract fun bindFavoriteRepository(impl: FavoriteRepositoryImpl): FavoriteRepository

    @Binds
    abstract fun bindUpdateRepository(impl: UpdateRepositoryImpl): UpdateRepository
}
