package be.streaming.realstream.core.data.di

import android.content.Context
import androidx.room.Room
import be.streaming.realstream.core.data.local.RealStreamDatabase
import be.streaming.realstream.core.data.local.dao.TorrentDao
import be.streaming.realstream.core.data.local.dao.WatchHistoryDao
import be.streaming.realstream.core.data.repository.AuthRepositoryImpl
import be.streaming.realstream.core.data.repository.StreamRepositoryImpl
import be.streaming.realstream.core.data.repository.TorrentRepositoryImpl
import be.streaming.realstream.core.data.repository.WatchHistoryRepositoryImpl
import be.streaming.realstream.core.domain.repository.AuthRepository
import be.streaming.realstream.core.domain.repository.StreamRepository
import be.streaming.realstream.core.domain.repository.TorrentRepository
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository
import be.streaming.realstream.core.network.di.AuthTokenProvider
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): RealStreamDatabase =
        Room.databaseBuilder(context, RealStreamDatabase::class.java, "realstream.db")
            .fallbackToDestructiveMigration()
            .build()

    @Provides
    fun provideTorrentDao(db: RealStreamDatabase): TorrentDao = db.torrentDao()

    @Provides
    fun provideWatchHistoryDao(db: RealStreamDatabase): WatchHistoryDao = db.watchHistoryDao()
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
}
