package be.streaming.realstream.feature.torrents

import androidx.annotation.StringRes
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.library.Video
import be.streaming.realstream.core.domain.library.normalized
import be.streaming.realstream.core.domain.library.showKeyOf
import be.streaming.realstream.core.domain.model.Favorite
import be.streaming.realstream.core.domain.model.WatchHistory

/** Une rangée de l'accueil en montre assez pour qu'on aille chercher la suite dans son onglet. */
private const val HOME_ROW_SIZE = 20

enum class LibrarySort(@StringRes internal val label: Int) {
    RECENT(R.string.sort_recent), NAME(R.string.sort_name), SIZE(R.string.sort_size)
}

/**
 * Un titre qu'on a commencé, et la vidéo où on s'est arrêté.
 *
 * @property season saison de cette vidéo ; null pour un film
 */
data class StartedTitle(val title: LibraryTitle, val history: WatchHistory, val season: Int?, val episode: Int?)

/** La bibliothèque, rangée comme l'écran la montre. */
data class Library(
    /** Le dernier regardé d'abord. */
    val started: List<StartedTitle>,
    val recent: List<LibraryTitle>,
    val recentShows: List<LibraryTitle>,
    /** Triés selon [sort], comme [shows] et [favorites]. */
    val movies: List<LibraryTitle>,
    val shows: List<LibraryTitle>,
    val favorites: List<LibraryTitle>,
    /** Pour chaque titre favori, les torrents par lesquels il l'est. */
    val favoriteRows: Map<String, List<String>>,
    /** Clés des films vus. */
    val watched: Set<String>,
    /** Clés des séries dont on a ouvert au moins un épisode. */
    val begun: Set<String>,
    val sort: LibrarySort,
    val isSomethingArriving: Boolean
) {
    private val startedByTitle = started.associateBy { it.title.key }

    fun started(title: LibraryTitle): StartedTitle? = startedByTitle[title.key]
    fun isFavorite(title: LibraryTitle): Boolean = title.key in favoriteRows
    fun isWatched(title: LibraryTitle): Boolean = title.key in watched

    /** Vrai pour un film qu'on n'a pas fini, ou une série qu'on n'a pas commencée. */
    fun isUnseen(title: LibraryTitle): Boolean = title.key !in watched && title.key !in begun
}

/** @param titles les titres du compte, le dernier ajouté d'abord */
internal fun libraryOf(
    titles: List<LibraryTitle>,
    history: List<WatchHistory>,
    favorites: List<Favorite>,
    sort: LibrarySort
): Library {
    val byLink = titles.flatMap { title -> title.torrents.flatMap { it.links }.map { it to title } }.toMap()
    val started = history.filter { it.isInProgress }.mapNotNull { entry -> byLink[entry.fileLink]?.let { startedTitle(it, entry) } }

    val finished = history.filter { it.isFinished }.map { it.fileLink }.toSet()
    val movies = titles.filterIsInstance<LibraryTitle.Movie>()

    val byTorrent = titles.flatMap { title -> title.torrents.map { it.id to title } }.toMap()
    val byKey = titles.associateBy { it.key }
    val favoriteRows = linkedMapOf<String, MutableList<String>>()
    for (favorite in favorites) {
        // Une série reste favorite quand le torrent par lequel elle l'était devenue a quitté le compte.
        val title = byTorrent[favorite.torrentId] ?: showKeyOf(favorite.filename)?.let(byKey::get) ?: continue
        favoriteRows.getOrPut(title.key) { mutableListOf() } += favorite.torrentId
    }

    val shows = titles.filterIsInstance<LibraryTitle.Show>()
    return Library(
        started = started.distinctBy { it.title.key },
        recent = titles.take(HOME_ROW_SIZE),
        recentShows = shows.take(HOME_ROW_SIZE),
        movies = movies.sortedFor(sort),
        shows = shows.sortedFor(sort),
        favorites = favoriteRows.keys.map { byKey.getValue(it) }.sortedFor(sort),
        favoriteRows = favoriteRows,
        // Un torrent de film peut contenir autre chose que le film : une bande-annonce, des sous-titres
        watched = movies.filter { movie -> movie.torrent.links.any { it in finished } }.map { it.key }.toSet(),
        begun = history.filter { it.isInProgress || it.isFinished }.mapNotNull { byLink[it.fileLink] as? LibraryTitle.Show }.map { it.key }.toSet(),
        sort = sort,
        isSomethingArriving = titles.any { title -> title.torrents.any { !it.status.isPlayable } }
    )
}

private fun startedTitle(title: LibraryTitle, entry: WatchHistory): StartedTitle {
    if (title !is LibraryTitle.Show) return StartedTitle(title, entry, season = null, episode = null)
    val torrent = title.torrents.first { entry.fileLink in it.links }
    val video = Video.of(torrent.id, torrent.filename, entry.fileLink, entry.filename, bytes = 0)
    return StartedTitle(title, entry, video.season, video.episode)
}

/** Reçue la plus récente d'abord, la liste l'est déjà pour [LibrarySort.RECENT]. */
private fun List<LibraryTitle>.sortedFor(sort: LibrarySort): List<LibraryTitle> = when (sort) {
    LibrarySort.RECENT -> this
    LibrarySort.NAME -> map { it to it.name.normalized() }.sortedBy { it.second }.map { it.first }
    LibrarySort.SIZE -> sortedByDescending { it.bytes }
}

/**
 * Titres dont le nom affiché ou un nom de fichier contient tous les mots de [words], ceux qui commencent par [words] d'abord.
 *
 * @param words texte déjà passé par [normalized]
 * @param translatedName nom donné par TMDB, s'il est connu
 */
internal fun List<LibraryTitle>.matching(words: String, translatedName: (LibraryTitle) -> String?): List<LibraryTitle> {
    if (words.isEmpty()) return this
    val wanted = words.split(' ')
    return mapNotNull { title ->
        val names = listOfNotNull(translatedName(title), title.name).map { it.normalized() }
        val text = (names + title.torrents.map { it.filename.normalized() }).joinToString(" ")
        when {
            wanted.any { it !in text } -> null
            names.any { it.startsWith(words) } -> 0 to title
            names.any { " $words" in it } -> 1 to title
            else -> 2 to title
        }
    }.sortedBy { it.first }.map { it.second }
}
