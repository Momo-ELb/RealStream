package be.streaming.realstream.feature.torrents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.component.KeyHint
import be.streaming.realstream.core.designsystem.component.SidePanel
import be.streaming.realstream.core.designsystem.component.TvButton
import be.streaming.realstream.core.designsystem.component.TvChoiceItem
import be.streaming.realstream.core.designsystem.component.TvPill
import be.streaming.realstream.core.designsystem.component.TvToggleItem
import be.streaming.realstream.core.designsystem.text.appLocale
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.designsystem.R as DesignR

/** Ouvre les filtres sur un téléviseur, et dit lesquels s'appliquent. */
@Composable
internal fun FilterButton(filter: TitleFilter, tab: FilteredTab, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val name = stringResource(R.string.filter)
    val text = when {
        filter.genre != null && filter.onlyUnseen -> stringResource(R.string.filter_two)
        filter.genre != null -> filter.genre
        filter.onlyUnseen -> stringResource(tab.unseen)
        else -> name
    }
    TvPill(
        text = text,
        icon = if (filter.isActive) DesignR.drawable.ic_check else DesignR.drawable.ic_filter,
        onClick = onClick,
        modifier = modifier.widthIn(max = 210.dp).semantics { contentDescription = if (filter.isActive) "$name, $text" else name }
    )
}

/** Les filtres d'un onglet, sur un téléviseur. Choisir un genre suffit à voir le résultat ; l'autre filtre se combine avec lui. */
@Composable
internal fun FilterPanel(filtered: FilteredTitles, tab: FilteredTab, onFilter: (TitleFilter) -> Unit, onDismiss: () -> Unit) = SidePanel(onDismiss) {
    val firstItem = remember { FocusRequester() }
    LaunchedEffect(Unit) { firstItem.requestFocus() }
    val filter = filtered.filter

    fun choose(genre: String?) {
        onFilter(filter.copy(genre = genre))
        onDismiss()
    }
    Text(stringResource(R.string.filter), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    Column(Modifier.padding(top = 14.dp).weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        TvToggleItem(
            text = stringResource(tab.unseen),
            checked = filter.onlyUnseen,
            onChange = { onFilter(filter.copy(onlyUnseen = it)) },
            modifier = Modifier.focusRequester(firstItem),
            note = countText(filtered.unseenCount)
        )
        Text(
            text = stringResource(R.string.filter_genre),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(top = 18.dp, bottom = 8.dp).semantics { heading() }
        )
        if (filtered.genres.isNotEmpty()) {
            TvChoiceItem(stringResource(R.string.filter_all_genres), filter.genre == null, { choose(null) }, note = countText(filtered.allGenresCount))
        }
        filtered.genres.forEach { (genre, count) ->
            // Il en arrive encore : la télécommande reste sur celui où elle est
            key(genre) { TvChoiceItem(genre, genre == filter.genre, { choose(genre) }, note = countText(count)) }
        }
        GenresNote(filtered, Modifier.padding(top = 8.dp))
    }
    KeyHint(stringResource(R.string.key_back), stringResource(R.string.dialog_close), Modifier.padding(top = 12.dp))
}

/** Pourquoi la liste des genres est vide, ou pas encore complète. */
@Composable
internal fun GenresNote(filtered: FilteredTitles, modifier: Modifier = Modifier) {
    val text = when {
        !filtered.areGenresKnown -> R.string.filter_searching
        filtered.genres.isEmpty() -> R.string.filter_no_genre
        else -> return
    }
    Text(stringResource(text), modifier, color = Mist, style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun countText(count: Int): String = "%d".format(appLocale(), count)

/** Sur un téléviseur, ce qu'on voit quand le filtre ne laisse aucune affiche. */
@Composable
internal fun NothingLeft(filtered: FilteredTitles, tab: FilteredTab, onClear: () -> Unit, focus: FocusRequester) = Column(
    modifier = Modifier.fillMaxWidth().padding(top = 110.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(22.dp)
) {
    Text(filtered.nothingLeftText(tab), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
    TvButton(stringResource(R.string.filter_clear), onClear, Modifier.focusRequester(focus))
}
