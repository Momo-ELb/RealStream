package be.streaming.realstream.core.domain.library

import be.streaming.realstream.core.domain.model.ParsedFilename
import be.streaming.realstream.core.domain.model.Torrent
import java.text.Normalizer

/** Un titre de la bibliothèque, tel qu'on le montre : un film, ou une série entière même répartie sur plusieurs torrents. */
sealed class LibraryTitle {

    /** Identifie le titre d'un lancement à l'autre. */
    abstract val key: String

    /** Nom tiré du fichier, montré tant que TMDB n'en donne pas un meilleur. */
    abstract val name: String

    /** Du plus récent au plus ancien ; jamais vide. */
    abstract val torrents: List<Torrent>

    /** Nom de fichier à présenter à TMDB. */
    val filename: String get() = torrents.first().filename
    val addedAt: String get() = torrents.first().added
    val bytes: Long get() = torrents.sumOf { it.bytes }

    /** Faux tant que Real-Debrid n'a rien fini de télécharger : il n'y a encore rien à lire. */
    val isReady: Boolean get() = torrents.any { it.status.isPlayable }

    data class Movie(val torrent: Torrent, override val name: String) : LibraryTitle() {
        override val key get() = "film:${torrent.id}"
        override val torrents get() = listOf(torrent)
    }

    /** @property seasons numéros de saison lus dans les noms ; un torrent « intégrale » n'en donne qu'une partie. */
    data class Show(
        override val key: String,
        override val name: String,
        override val torrents: List<Torrent>,
        val seasons: Set<Int>
    ) : LibraryTitle()
}

/** Range les torrents par titre, le dernier ajouté d'abord. */
fun List<Torrent>.toLibrary(parse: (String) -> ParsedFilename = FilenameParser::parse): List<LibraryTitle> {
    val shows = linkedMapOf<String, MutableList<Pair<Torrent, ParsedFilename>>>()
    val movies = mutableListOf<LibraryTitle>()
    for (torrent in sortedByDescending { it.added }) {
        when (val parsed = parse(torrent.filename)) {
            is ParsedFilename.Movie -> movies += LibraryTitle.Movie(torrent, parsed.displayName(torrent.filename))
            is ParsedFilename.TvEpisode, is ParsedFilename.TvSeason ->
                shows.getOrPut(parsed.showKey(torrent.filename)) { mutableListOf() } += torrent to parsed
        }
    }
    return (movies + shows.map { (key, parts) -> toShow(key, parts) }).sortedByDescending { it.addedAt }
}

/** Clé de la série à laquelle appartient un fichier ; null pour un film. Elle retrouve la série après l'ajout ou le retrait d'une saison. */
fun showKeyOf(filename: String): String? =
    FilenameParser.parse(filename).takeUnless { it is ParsedFilename.Movie }?.showKey(filename)

/** Nom à montrer pour un fichier tant que TMDB n'en donne pas un meilleur. */
fun nameOf(filename: String): String = FilenameParser.parse(filename).displayName(filename)

private fun toShow(key: String, parts: List<Pair<Torrent, ParsedFilename>>) = LibraryTitle.Show(
    key = key,
    name = parts.first().let { (torrent, parsed) -> parsed.displayName(torrent.filename) },
    torrents = parts.map { it.first },
    seasons = parts.mapNotNullTo(sortedSetOf()) { (_, parsed) -> parsed.season }
)

private val ParsedFilename.season: Int?
    get() = when (this) {
        is ParsedFilename.TvEpisode -> seasonNumber
        is ParsedFilename.TvSeason -> seasonNumber
        is ParsedFilename.Movie -> null
    }

/** L'année aide à reconnaître un film que TMDB ne connaît pas (« Mariage Karim et Lina 2019 »). */
private fun ParsedFilename.displayName(filename: String): String = when {
    title.isBlank() -> filename
    this is ParsedFilename.Movie && year != null -> "$title $year"
    else -> title
}

/** Même série, malgré la casse, les accents et la ponctuation. L'année sépare une série de son remake. */
private fun ParsedFilename.showKey(filename: String): String =
    "serie:" + listOfNotNull(title.ifBlank { filename }.normalized(), year).joinToString(" ")

private val ACCENTS = Regex("\\p{M}+")
private val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")

/** Sans accents, casse ni ponctuation : sert à comparer et à chercher. */
fun String.normalized(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(ACCENTS, "").lowercase().replace(SEPARATORS, " ").trim()
