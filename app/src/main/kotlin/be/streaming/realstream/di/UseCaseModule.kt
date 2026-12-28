package be.streaming.realstream.di

import be.streaming.realstream.core.domain.repository.AuthRepository
import be.streaming.realstream.core.domain.repository.FavoriteRepository
import be.streaming.realstream.core.domain.repository.StreamRepository
import be.streaming.realstream.core.domain.repository.TorrentRepository
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository
import be.streaming.realstream.core.domain.usecase.DeleteTitleUseCase
import be.streaming.realstream.core.domain.usecase.DeleteWatchProgressUseCase
import be.streaming.realstream.core.domain.usecase.GetDeviceCodeUseCase
import be.streaming.realstream.core.domain.usecase.GetLibraryUseCase
import be.streaming.realstream.core.domain.usecase.GetStreamUrlUseCase
import be.streaming.realstream.core.domain.usecase.GetVideosUseCase
import be.streaming.realstream.core.domain.usecase.GetWatchProgressUseCase
import be.streaming.realstream.core.domain.usecase.LogoutUseCase
import be.streaming.realstream.core.domain.usecase.PollAuthTokenUseCase
import be.streaming.realstream.core.domain.usecase.SaveWatchProgressUseCase
import be.streaming.realstream.core.domain.usecase.SetWatchedUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object UseCaseModule {

    @Provides
    fun provideGetLibraryUseCase(repository: TorrentRepository) =
        GetLibraryUseCase(repository)

    @Provides
    fun provideGetVideosUseCase(repository: TorrentRepository) =
        GetVideosUseCase(repository)

    @Provides
    fun provideLogoutUseCase(auth: AuthRepository, torrents: TorrentRepository, history: WatchHistoryRepository) =
        LogoutUseCase(auth, torrents, history)

    @Provides
    fun provideGetStreamUrlUseCase(repository: StreamRepository) =
        GetStreamUrlUseCase(repository)

    @Provides
    fun provideGetDeviceCodeUseCase(repository: AuthRepository) =
        GetDeviceCodeUseCase(repository)

    @Provides
    fun providePollAuthTokenUseCase(repository: AuthRepository) =
        PollAuthTokenUseCase(repository)

    @Provides
    fun provideSaveWatchProgressUseCase(repository: WatchHistoryRepository) =
        SaveWatchProgressUseCase(repository)

    @Provides
    fun provideGetWatchProgressUseCase(repository: WatchHistoryRepository) =
        GetWatchProgressUseCase(repository)

    @Provides
    fun provideSetWatchedUseCase(repository: WatchHistoryRepository) =
        SetWatchedUseCase(repository)

    @Provides
    fun provideDeleteTitleUseCase(torrents: TorrentRepository, history: WatchHistoryRepository, favorites: FavoriteRepository) =
        DeleteTitleUseCase(torrents, history, favorites)

    @Provides
    fun provideDeleteWatchProgressUseCase(repository: WatchHistoryRepository) =
        DeleteWatchProgressUseCase(repository)
}
