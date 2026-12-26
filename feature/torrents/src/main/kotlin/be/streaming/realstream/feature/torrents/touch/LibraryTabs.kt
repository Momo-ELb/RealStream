package be.streaming.realstream.feature.torrents.touch

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.streaming.realstream.core.designsystem.component.Logo
import be.streaming.realstream.core.designsystem.component.TouchIconButton
import be.streaming.realstream.core.designsystem.component.TouchTab
import be.streaming.realstream.core.designsystem.component.Wordmark
import be.streaming.realstream.core.designsystem.device.TouchWindow
import be.streaming.realstream.core.designsystem.theme.Blue
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.designsystem.theme.Night
import be.streaming.realstream.core.designsystem.theme.Slate
import be.streaming.realstream.feature.torrents.R
import be.streaming.realstream.core.designsystem.R as DesignR

/** Les pages de la bibliothèque, au doigt. La recherche en est une : sur un téléphone, elle est ainsi sous le pouce. */
enum class LibraryPage(@StringRes internal val label: Int, @DrawableRes internal val icon: Int) {
    HOME(R.string.tab_home, DesignR.drawable.ic_home),
    MOVIES(R.string.tab_movies, DesignR.drawable.ic_film),
    SHOWS(R.string.tab_shows, DesignR.drawable.ic_shows),
    FAVORITES(R.string.tab_favorites, DesignR.drawable.ic_star),
    SEARCH(R.string.tab_search, DesignR.drawable.ic_search)
}

/** Barre du téléphone, en bas. Elle reste sous les fiches : on passe de l'une à une autre page sans revenir en arrière. */
@Composable
fun LibraryBar(selected: LibraryPage, onSelect: (LibraryPage) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Night)
            .drawBehind { drawRect(Slate, size = Size(size.width, 1.dp.toPx())) }
            .navigationBarsPadding()
            .padding(horizontal = 8.dp)
            .selectableGroup()
    ) {
        LibraryPage.entries.forEach { page -> BarItem(page, page == selected, { onSelect(page) }, Modifier.weight(1f)) }
    }
}

@Composable
private fun BarItem(page: LibraryPage, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val color = if (selected) Color.White else Mist
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .drawBehind {
                if (!selected) return@drawBehind
                val line = Size(32.dp.toPx(), 3.dp.toPx())
                drawRect(Blue, Offset((size.width - line.width) / 2, 0f), line)
            }
            .heightIn(min = 60.dp)
            .padding(top = 9.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(painterResource(page.icon), contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        Text(
            text = stringResource(page.label),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // « Избранное » est un peu trop long pour un cinquième d'un petit téléphone
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MaterialTheme.typography.labelSmall.fontSize, stepSize = 0.5.sp)
        )
    }
}

/** Hauteur du menu d'une tablette, sous la barre d'état. */
internal val TabletMenuHeight = 76.dp

/** Menu de la tablette, en haut : les mêmes onglets que sur le téléviseur. Il prend un fond dès que la page défile dessous. */
@Composable
internal fun TabletMenu(
    selected: LibraryPage,
    window: TouchWindow,
    isScrolled: Boolean,
    onSelect: (LibraryPage) -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val veil = if (isScrolled) listOf(Night, Night) else listOf(Night.copy(alpha = 0.76f), Night.copy(alpha = 0f))
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(veil))
            .statusBarsPadding()
            .heightIn(min = TabletMenuHeight)
            .padding(start = window.edge, end = window.edge - 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Debout, il n'y a pas la place d'écrire aussi le nom dans toutes les langues
        if (window == TouchWindow.WIDE_TABLET) Wordmark(size = 26.sp) else Logo(Modifier.width(45.dp).clearAndSetSemantics {})
        Row(Modifier.padding(horizontal = 16.dp).weight(1f).horizontalScroll(rememberScrollState()).selectableGroup()) {
            LibraryPage.entries.filter { it != LibraryPage.SEARCH }.forEach { page ->
                TouchTab(stringResource(page.label), page == selected, { onSelect(page) })
            }
        }
        TouchIconButton(
            icon = DesignR.drawable.ic_search,
            description = stringResource(R.string.search_title),
            onClick = { onSelect(LibraryPage.SEARCH) },
            background = if (selected == LibraryPage.SEARCH) Slate else Color.Transparent
        )
        TouchIconButton(DesignR.drawable.ic_settings, stringResource(R.string.settings_title), onSettings)
    }
}
