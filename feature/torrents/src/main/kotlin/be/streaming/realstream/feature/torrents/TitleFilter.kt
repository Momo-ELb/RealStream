package be.streaming.realstream.feature.torrents

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import be.streaming.realstream.core.designsystem.text.appLocale
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.model.MediaMetadata
import java.text.Collator
import java.util.Locale

/** Les onglets qu'on filtre, et les mots de chacun. */
internal enum class FilteredTab(@StringRes val label: Int, @StringRes val unseen: Int, @StringRes val nothingLeft: Int) {
    MOVIES(R.string.tab_movies, R.string.filter_unseen_movies, R.string.filter_no_movie),

    /** D'une série, on sait ce qui a été ouvert, mais pas combien d'épisodes il reste : il faudrait interroger Real-Debrid pour chacune. */
    SHOWS(R.string.tab_shows, R.string.filter_unseen_shows, R.string.filter_no_show)
}

/**
 * Ce qu'on garde d'un onglet.
 *
 * @property genre nom que TMDB lui donne dans la langue de l'app ; null pour tous
 */
internal data class TitleFilter(val onlyUnseen: Boolean = false, val genre: String? = null) {
    val isActive: Boolean get() = onlyUnseen || genre != null
}

/**
 * Les titres d'un onglet, une fois filtrés. Chaque nombre dit combien de titres resteraient en faisant ce choix.
 *
 * @property filter celui qui s'applique : un genre que plus aucun titre n'a, par exemple dans une autre langue, ne compte pas
 * @property areGenresKnown faux tant que TMDB n'a pas répondu pour tous les titres
 */
internal data class FilteredTitles(
    val titles: List<LibraryTitle>,
    val filter: TitleFilter,
    val unseenCount: Int,
    val allGenresCount: Int,
    val genres: List<Pair<String, Int>>,
    val areGenresKnown: Boolean
)

internal fun List<LibraryTitle>.filteredBy(
    asked: TitleFilter,
    isUnseen: (LibraryTitle) -> Boolean,
    metadata: Map<String, MediaMetadata>,
    areGenresKnown: Boolean,
    locale: Locale
): FilteredTitles {
    fun LibraryTitle.genres() = metadata[filename]?.genres.orEmpty()
    val genre = asked.genre?.takeIf { wanted -> !areGenresKnown || any { wanted in it.genres() } }
    val ofGenre = if (genre == null) this else filter { genre in it.genres() }
    val seenOrNot = if (asked.onlyUnseen) filter(isUnseen) else this
    val counts = seenOrNot.flatMap { it.genres().distinct() }.groupingBy { it }.eachCount()
    // Le genre choisi reste dans la liste, même si l'autre filtre n'en laisse rien
    val shownCounts = if (genre == null || genre in counts) counts else counts + (genre to 0)
    return FilteredTitles(
        titles = if (asked.onlyUnseen) ofGenre.filter(isUnseen) else ofGenre,
        filter = asked.copy(genre = genre),
        unseenCount = ofGenre.count(isUnseen),
        allGenresCount = seenOrNot.size,
        genres = shownCounts.toList().sortedWith(compareBy(Collator.getInstance(locale)) { (name, _): Pair<String, Int> -> name }),
        areGenresKnown = areGenresKnown
    )
}

/** Le filtre d'un onglet. Chaque onglet a le sien, qu'on retrouve en revenant d'une fiche. */
@Stable
internal class Filtering(initial: TitleFilter) {
    /** Ce que l'utilisateur a choisi. */
    var asked by mutableStateOf(initial)

    /** Vrai quand les choix sont ouverts. */
    var isChoosing by mutableStateOf(false)

    companion object {
        val Saver = listSaver<Filtering, Any?>(
            save = { listOf(it.asked.onlyUnseen, it.asked.genre) },
            restore = { Filtering(TitleFilter(onlyUnseen = it[0] as Boolean, genre = it[1] as String?)) }
        )
    }
}

@Composable
internal fun rememberFiltering(): Filtering = rememberSaveable(saver = Filtering.Saver) { Filtering(TitleFilter()) }

/**
 * Applique [filtering]. TMDB n'est interrogé que pour les affiches qu'on voit ; un genre demande de connaître tous les titres.
 *
 * @param library dit ce qui a déjà été vu
 */
@Composable
internal fun rememberFiltered(
    titles: List<LibraryTitle>,
    filtering: Filtering,
    library: Library,
    metadata: Map<String, MediaMetadata>,
    requestAllMetadata: suspend (List<LibraryTitle>) -> Unit
): FilteredTitles {
    val locale = appLocale()
    val needsGenres = filtering.isChoosing || filtering.asked.genre != null
    val areGenresKnown by produceState(false, titles, needsGenres) {
        if (!needsGenres) return@produceState
        requestAllMetadata(titles)
        value = true
    }
    return remember(titles, filtering.asked, library, metadata, areGenresKnown, locale) {
        titles.filteredBy(filtering.asked, library::isUnseen, metadata, areGenresKnown, locale)
    }
}

/** Ce qu'on lit à la place des affiches quand le filtre n'en laisse aucune. */
@Composable
internal fun FilteredTitles.nothingLeftText(tab: FilteredTab): String =
    stringResource(if (filter.genre != null && !areGenresKnown) R.string.filter_searching else tab.nothingLeft)
