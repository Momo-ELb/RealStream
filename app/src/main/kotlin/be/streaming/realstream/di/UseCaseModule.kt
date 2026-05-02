package be.streaming.realstream.di

import be.streaming.realstream.core.domain.repository.AuthRepository
import be.streaming.realstream.core.domain.repository.StreamRepository
import be.streaming.realstream.core.domain.repository.TorrentRepository
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository
import be.streaming.realstream.core.domain.usecase.DeleteWatchProgressUseCase
import be.streaming.realstream.core.domain.usecase.GetDeviceCodeUseCase
import be.streaming.realstream.core.domain.usecase.GetStreamUrlUseCase
import be.streaming.realstream.core.domain.usecase.GetTorrentInfoUseCase
import be.streaming.realstream.core.domain.usecase.GetTorrentsUseCase
import be.streaming.realstream.core.domain.usecase.GetWatchProgressUseCase
import be.streaming.realstream.core.domain.usecase.PollAuthTokenUseCase
import be.streaming.realstream.core.domain.usecase.SaveWatchProgressUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object UseCaseModule {

    @Provides
    fun provideGetTorrentsUseCase(repository: TorrentRepository) =
        GetTorrentsUseCase(repository)

    @Provides
    fun provideGetTorrentInfoUseCase(repository: TorrentRepository) =
        GetTorrentInfoUseCase(repository)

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
    fun provideDeleteWatchProgressUseCase(repository: WatchHistoryRepository) =
        DeleteWatchProgressUseCase(repository)
}
