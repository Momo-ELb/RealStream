package be.streaming.realstream.core.domain.fake

import be.streaming.realstream.core.domain.model.ApiException
import be.streaming.realstream.core.domain.model.AppUpdate
import be.streaming.realstream.core.domain.model.EpisodeMetadata
import be.streaming.realstream.core.domain.model.Favorite
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.PreferredPlayer
import be.streaming.realstream.core.domain.model.SubtitleStyle
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentFile
import be.streaming.realstream.core.domain.model.TorrentStatus
import be.streaming.realstream.core.domain.model.UpdateStep
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.FavoriteRepository
import be.streaming.realstream.core.domain.repository.MetadataRepository
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.domain.repository.TorrentRepository
import be.streaming.realstream.core.domain.repository.UpdateRepository
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update

/** Torrent d'un seul fichier, dont le lien est « lien-[id] ». Le plus grand [added] est le plus récent. */
fun torrent(
    id: String,
    filename: String,
    added: String = id,
    bytes: Long = 1_000L,
    status: TorrentStatus = TorrentStatus.DOWNLOADED,
    links: List<String> = listOf("lien-$id")
) = Torrent(id, "hash", filename, bytes, status, progress = 64, seeders = 0, speed = 0, added = added, links = links)

/** Saison entière dans un seul torrent : l'épisode 3 a le lien « lien-[id]-3 ». */
fun season(id: String, show: String, number: Int, episodes: Int, added: String = id, bytes: Long = 1_000L): Torrent {
    val name = "%s.S%02d".format(show, number)
    return torrent(id, "$name.1080p.WEB", added, bytes, links = (1..episodes).map { "lien-$id-$it" })
        .copy(files = (1..episodes).map { TorrentFile(it, "/%sE%02d.mkv".format(name, it), bytes / episodes, selected = true) })
}

/** Vidéo d'une heure laissée à [minutes] minutes. */
fun watched(link: String, minutes: Int, filename: String = "$link.mkv", at: Long = 1L) =
    WatchHistory(link, torrentId = link.removePrefix("lien-"), filename = filename, positionMs = minutes * 60_000L, durationMs = 3_600_000L, watchedAt = at)

/** Le compte Real-Debrid : [onAccount] est ce qu'une mise à jour reçoit. */
class FakeTorrents(vararg onDevice: Torrent) : TorrentRepository {
    private val list = MutableStateFlow(onDevice.toList())
    var onAccount: Result<List<Torrent>> = Result.success(onDevice.toList())

    /** Contenu des torrents ; ceux qui ont déjà des fichiers n'ont pas besoin d'y être. */
    val details = mutableMapOf<String, Result<Torrent>>()
    var refreshes = 0
        private set

    /** Torrents que Real-Debrid refuse de supprimer. */
    val undeletable = mutableSetOf<String>()

    /** Ce que Real-Debrid fait avant de répondre à une suppression. */
    var beforeDeleting: suspend () -> Unit = {}

    // Comme Real-Debrid : la liste ne dit pas quels fichiers contient un torrent
    override fun observeTorrents(): Flow<List<Torrent>> = list.map { all -> all.map { it.copy(files = emptyList()) } }

    override suspend fun refresh(): Result<Unit> {
        refreshes++
        return onAccount.map { list.value = it }
    }

    override suspend fun forget() {
        list.value = emptyList()
    }

    override suspend fun getTorrentInfo(id: String): Result<Torrent> =
        details[id] ?: list.value.find { it.id == id && it.files.isNotEmpty() }?.let { Result.success(it) } ?: Result.failure(NoSuchElementException(id))

    override suspend fun delete(id: String): Result<Unit> {
        beforeDeleting()
        if (id in undeletable) return Result.failure(ApiException(code = 503))
        onAccount = onAccount.map { all -> all.filterNot { it.id == id } }
        list.update { all -> all.filterNot { it.id == id } }
        return Result.success(Unit)
    }
}

class FakeHistory(vararg entries: WatchHistory) : WatchHistoryRepository {
    private val entries = MutableStateFlow(entries.associateBy { it.fileLink })
    var isOnTvHome = true
        private set

    override suspend fun get(fileLink: String) = entries.value[fileLink]
    override suspend fun save(entry: WatchHistory) = entries.update { it + (entry.fileLink to entry) }
    override suspend fun delete(fileLink: String) = entries.update { it - fileLink }
    override suspend fun saveAll(entries: List<WatchHistory>) = this.entries.update { it + entries.associateBy { entry -> entry.fileLink } }
    override suspend fun deleteAll(fileLinks: List<String>) = entries.update { it - fileLinks.toSet() }
    override fun observeAll(): Flow<List<WatchHistory>> = entries.map { all -> all.values.sortedByDescending { it.watchedAt } }

    override suspend fun leaveTvHome() {
        isOnTvHome = false
    }
}

class FakeFavorites(vararg favorites: Favorite) : FavoriteRepository {
    private val favorites = MutableStateFlow(favorites.toList())

    override fun observeFavorites(): Flow<List<Favorite>> = favorites
    override suspend fun add(torrentId: String, filename: String) = favorites.update { listOf(Favorite(torrentId, filename, addedAt = 0)) + it }
    override suspend fun remove(torrentIds: List<String>) = favorites.update { all -> all.filterNot { it.torrentId in torrentIds } }
}

/** TMDB : la fiche d'un titre dont le nom de fichier contient l'une des clés de [titles], et ses épisodes par saison. */
class FakeMetadata(
    private val titles: Map<String, MediaMetadata> = emptyMap(),
    private val seasons: Map<Int, List<EpisodeMetadata>> = emptyMap()
) : MetadataRepository {
    override suspend fun resolveMetadata(filename: String): Result<MediaMetadata?> =
        Result.success(titles.entries.find { it.key in filename }?.value)

    override suspend fun resolveSeason(filename: String, season: Int): Result<List<EpisodeMetadata>> = Result.success(seasons[season].orEmpty())
}

/**
 * Les versions suivantes de l'app. Une installation avance quand le test appelle [advance].
 *
 * @param known version déjà trouvée
 */
class FakeUpdates(known: AppUpdate? = null) : UpdateRepository {
    private val _available = MutableStateFlow(known)
    override val available: StateFlow<AppUpdate?> = _available
    override val isSupported = true

    /** Ce que reçoit une recherche. */
    var latest: Result<AppUpdate?> = Result.success(known)
    var checks = 0
        private set

    /** Réponse de l'utilisateur dans les réglages d'Android. */
    var isAllowed = true
    private val steps = MutableSharedFlow<UpdateStep>(extraBufferCapacity = 8)
    val isInstalling: Boolean get() = steps.subscriptionCount.value > 0

    override fun canInstall(): Boolean = isAllowed

    override suspend fun check(force: Boolean): Result<AppUpdate?> {
        checks++
        return latest.onSuccess { _available.value = it }
    }

    override fun install(update: AppUpdate): Flow<UpdateStep> = steps.onStart { emit(UpdateStep.Downloading(received = 0)) }

    fun advance(step: UpdateStep) {
        check(isInstalling) { "Aucune installation en cours" }
        steps.tryEmit(step)
    }
}

/** Une version à installer, de 16 Mo. */
fun appUpdate(versionName: String = "1.9.1", news: String = "• Du neuf") =
    AppUpdate(versionCode = 1_000, versionName, size = 16_300_000, sha256 = "", mapOf("en" to news))

/** Les choix de l'utilisateur, oubliés à la fin du test. */
class FakePreferences : PlayerPreferenceRepository {
    private val player = MutableStateFlow(PreferredPlayer.EXOPLAYER)
    private val language = MutableStateFlow("system")
    private val subtitles = MutableStateFlow<String?>(null)
    private val subtitleStyle = MutableStateFlow(SubtitleStyle())
    private val matchesFrameRate = MutableStateFlow(true)
    private var accepted = false

    override fun getPreferredPlayer(): Flow<PreferredPlayer> = player
    override suspend fun setPreferredPlayer(player: PreferredPlayer) = this.player.update { player }
    override fun getLanguage(): Flow<String> = language
    override suspend fun setLanguage(code: String) = language.update { code }
    override fun getSubtitleLanguage(): Flow<String?> = subtitles
    override suspend fun setSubtitleLanguage(lang: String?) = subtitles.update { lang }
    override fun getSubtitleStyle(): Flow<SubtitleStyle> = subtitleStyle
    override suspend fun setSubtitleStyle(style: SubtitleStyle) = subtitleStyle.update { style }
    override fun matchesFrameRate(): Flow<Boolean> = matchesFrameRate
    override suspend fun setMatchesFrameRate(matches: Boolean) = matchesFrameRate.update { matches }
    override fun hasAcceptedTerms(): Boolean = accepted

    override suspend fun setTermsAccepted() {
        accepted = true
    }
}
