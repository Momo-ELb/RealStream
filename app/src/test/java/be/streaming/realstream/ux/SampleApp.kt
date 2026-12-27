package be.streaming.realstream.ux

import androidx.lifecycle.SavedStateHandle
import be.streaming.realstream.core.domain.fake.FakeFavorites
import be.streaming.realstream.core.domain.fake.FakeHistory
import be.streaming.realstream.core.domain.fake.FakeMetadata
import be.streaming.realstream.core.domain.fake.FakePreferences
import be.streaming.realstream.core.domain.fake.FakeTorrents
import be.streaming.realstream.core.domain.fake.FakeUpdates
import be.streaming.realstream.core.domain.fake.season
import be.streaming.realstream.core.domain.fake.torrent
import be.streaming.realstream.core.domain.model.AppUpdate
import be.streaming.realstream.core.domain.model.DeviceCode
import be.streaming.realstream.core.domain.model.EpisodeMetadata
import be.streaming.realstream.core.domain.model.Favorite
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.StreamLink
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentStatus
import be.streaming.realstream.core.domain.model.User
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.AuthRepository
import be.streaming.realstream.core.domain.repository.StreamRepository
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
import be.streaming.realstream.feature.auth.AuthViewModel
import be.streaming.realstream.feature.player.PlayerViewModel
import be.streaming.realstream.feature.torrents.DetailViewModel
import be.streaming.realstream.feature.torrents.LibraryViewModel
import be.streaming.realstream.feature.torrents.SettingsViewModel
import be.streaming.realstream.feature.torrents.UpdateViewModel
import io.mockk.coEvery
import io.mockk.mockk
import java.io.File

private const val GB = 1_000_000_000L
private const val MINUTE_MS = 60_000L

/** Une bibliothèque de quoi remplir chaque écran : titres courts ou interminables, inconnus de TMDB, commencés ou encore en chemin. */
internal object Sample {
    const val DUNE = "Dune : Deuxième partie"
    const val STRANGELOVE = "Docteur Folamour ou : comment j'ai appris à ne plus m'en faire et à aimer la bombe"
    const val FOUNDATION = "Foundation"
    const val UNKNOWN = "Un Titre De Film Vraiment Tres Long Qui Deborde De La Carte 2023"
    const val ARRIVING = "Nosferatu 2024"

    private const val OVERVIEW = "Pendant que les empires se déchirent, une poignée de fidèles traverse le désert à la recherche " +
        "d'un allié dont plus personne ne prononce le nom. Ils ont trois jours, une carte incomplète et une promesse à tenir. " +
        "Au bout du voyage, chacun devra choisir entre ce qu'il croit et ceux qu'il aime, car il n'y aura pas de second départ."

    val dune = torrent("dune", "Dune.Part.Two.2024.2160p.UHD.BluRay.mkv", added = "2026-12-24", bytes = 62 * GB)
    val strangelove = torrent("strangelove", "Dr.Strangelove.1964.1080p.BluRay.mkv", added = "2026-12-23", bytes = 84 * GB / 10)
    val unknown = torrent("inconnu", "Un.Titre.De.Film.Vraiment.Tres.Long.Qui.Deborde.De.La.Carte.2023.MULTI.1080p.mkv", added = "2026-12-22", bytes = 4 * GB)
    val arriving = torrent("nosferatu", "Nosferatu.2024.1080p.mkv", added = "2026-12-21", bytes = 8 * GB, status = TorrentStatus.DOWNLOADING)
    val seasonOne = season("fondation-1", FOUNDATION, number = 1, episodes = 10, added = "2026-11-02", bytes = 32 * GB)
    val seasonTwo = season("fondation-2", FOUNDATION, number = 2, episodes = 10, added = "2026-11-03", bytes = 35 * GB)
    val torrents = listOf(dune, strangelove, unknown, arriving, seasonTwo, seasonOne)

    /** La vidéo des tests sur émulateur : une minute, deux pistes de sous-titres. Ici, rien ne décode son image, mais ses textes se lisent. */
    val video: String = asset("video.mp4")

    /** Une minute aussi, dont le générique va de 0:03 à 0:40. */
    val videoWithIntro: String = asset("intro.mkv")

    private fun asset(name: String) = File("src/androidTest/assets/$name").absoluteFile.toURI().toString()

    /** Un film arrêté à 1:14:20, et l'épisode 4 à 30 min. */
    val history = listOf(
        started("lien-strangelove", strangelove, positionMs = 4_460_000L, minutes = 95, at = 2),
        started("lien-fondation-1-4", seasonOne, positionMs = 30 * MINUTE_MS, minutes = 52, at = 1)
    )

    fun started(link: String, torrent: Torrent, positionMs: Long, minutes: Int, at: Long): WatchHistory {
        val file = torrent.videos.find { it.link == link }?.file?.name ?: torrent.filename
        return WatchHistory(link, torrent.id, file, positionMs, minutes * MINUTE_MS, at)
    }

    val metadata = mapOf(
        "Dune" to MediaMetadata.Movie(DUNE, OVERVIEW, null, null, 2024, 8.2, listOf("Science-Fiction", "Aventure"), 166),
        "Strangelove" to MediaMetadata.Movie(STRANGELOVE, OVERVIEW, null, null, 1964, 8.1, listOf("Comédie", "Guerre"), 95),
        FOUNDATION to MediaMetadata.TvShow(FOUNDATION, OVERVIEW, null, null, 2021, 7.8, listOf("Science-Fiction & Fantastique", "Drame"), null, null, null, null)
    )
    val seasons = mapOf(
        1 to (1..10).map { EpisodeMetadata(it, "Le long voyage vers la lointaine capitale de l'Empire $it", OVERVIEW, null, 52) },
        2 to (1..10).map { EpisodeMetadata(it, "Retour $it", OVERVIEW, null, 49) }
    )

    private val moreTitles = listOf("Le Voyage de Chihiro", "Interstellar", "Le Robot sauvage", "Amélie", "Ratatouille", "Parasite", "Gladiator II", "Arrival", "Whiplash", "Paddington 2", "Les Affranchis", "Fargo", "Soul", "Zodiac")
    val more = torrents + moreTitles.mapIndexed { i, name -> torrent("plus$i", "Plus.$i.2019.mkv", added = "2026-12-%02d".format(20 - i), bytes = (3 + i) * GB) } +
        season("andor", "Andor", 1, 8, added = "2026-12-01", bytes = 20 * GB) + season("severance", "Severance", 1, 9, added = "2026-11-20", bytes = 18 * GB)
    val moreMetadata = moreTitles.mapIndexed { i, name ->
        "Plus.$i." to withImages(MediaMetadata.Movie(name, OVERVIEW, null, null, 2001 + i, 7.5, listOf("Drame"), 100 + i))
    }.toMap() + listOf("Andor", "Severance").associateWith { withImages(MediaMetadata.TvShow(it, OVERVIEW, null, null, 2022, 8.4, listOf("Drame"), null, null, null, null)) }

    /** Textes venus des fichiers ou de TMDB, qui peuvent finir par « … ». */
    val names = metadata.values.map { it.title } + UNKNOWN + OVERVIEW + seasons.values.flatten().mapNotNull { it.title }
}

/**
 * L'app d'un test : de faux dépôts, et les ViewModels de ses écrans.
 *
 * @param video adresse de toutes les vidéos ; par défaut personne n'y répond, et le lecteur les attend
 */
internal class SampleApp(
    torrents: List<Torrent> = Sample.torrents,
    history: List<WatchHistory> = Sample.history,
    favorites: List<Torrent> = emptyList(),
    knownByTmdb: Boolean = true,
    update: AppUpdate? = null,
    video: String = "http://127.0.0.1:9/video.mkv",
    images: Boolean = false
) {
    val torrents = FakeTorrents(*torrents.toTypedArray())
    val history = FakeHistory(*history.toTypedArray())
    val updates = FakeUpdates(known = update)
    private val favorites = FakeFavorites(*favorites.map { Favorite(it.id, it.filename, addedAt = 1) }.toTypedArray())
    private val metadata = when {
        images -> FakeMetadata(Sample.metadata.mapValues { withImages(it.value) } + Sample.moreMetadata, Sample.seasons.mapValues { (s, l) -> l.map { it.copy(stillUrl = "https://image.tmdb.org/t/p/w500/large$s-${it.number}") } })
        knownByTmdb -> FakeMetadata(Sample.metadata, Sample.seasons)
        else -> FakeMetadata()
    }
    private val preferences = FakePreferences()
    private val getLibrary = GetLibraryUseCase(this.torrents)
    private val getVideos = GetVideosUseCase(this.torrents)
    private val setWatched = SetWatchedUseCase(this.history)
    private val deleteTitle = DeleteTitleUseCase(this.torrents, this.history, this.favorites)

    val auth = mockk<AuthRepository>(relaxed = true) {
        coEvery { getDeviceCode() } returns Result.success(DeviceCode("device", "ABCD1234", "https://real-debrid.com/device", expiresIn = 600, interval = 5))
        coEvery { pollToken(any()) } returns Result.failure(IllegalStateException("authorization_pending"))
    }

    val streams = mockk<StreamRepository> {
        coEvery { getUser() } returns Result.success(User(1, "mohamed", "m@example.com", "premium", 1, "2030-01-01T00:00:00.000Z", null))
        coEvery { unrestrictLink(any()) } answers {
            Result.success(StreamLink("id", "video.mkv", "video/x-matroska", GB, firstArg(), "host", video))
        }
    }

    fun login() = AuthViewModel(GetDeviceCodeUseCase(auth), PollAuthTokenUseCase(auth))
    fun library() = LibraryViewModel(getLibrary, getVideos, torrents, history, setWatched, favorites, deleteTitle, metadata, preferences)
    fun detail() = DetailViewModel(getLibrary, getVideos, metadata, history, setWatched, favorites, deleteTitle)
    fun settings() = SettingsViewModel(LogoutUseCase(auth, torrents, history), streams, preferences, updates)
    fun update() = UpdateViewModel(updates, SavedStateHandle())
    fun player() = PlayerViewModel(
        GetStreamUrlUseCase(streams), GetWatchProgressUseCase(history), SaveWatchProgressUseCase(history), DeleteWatchProgressUseCase(history),
        getLibrary, getVideos, metadata, preferences
    )
}

internal fun withImages(media: MediaMetadata): MediaMetadata = when (media) {
    is MediaMetadata.Movie -> media.copy(posterUrl = "https://image.tmdb.org/t/p/w500/${media.title}", backdropUrl = "https://image.tmdb.org/t/p/w500/large${media.title}")
    is MediaMetadata.TvShow -> media.copy(posterUrl = "https://image.tmdb.org/t/p/w500/${media.title}", backdropUrl = "https://image.tmdb.org/t/p/w500/large${media.title}")
}
