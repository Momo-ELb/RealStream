package be.streaming.realstream.feature.torrents.touch

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.streaming.realstream.core.designsystem.component.BottomSheet
import be.streaming.realstream.core.designsystem.component.TouchButton
import be.streaming.realstream.core.designsystem.component.TouchIconButton
import be.streaming.realstream.core.designsystem.component.TouchListItem
import be.streaming.realstream.core.designsystem.device.touchWindow
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.designsystem.theme.Night
import be.streaming.realstream.core.designsystem.theme.Panel
import be.streaming.realstream.core.designsystem.theme.Slate
import be.streaming.realstream.core.domain.model.PreferredPlayer
import be.streaming.realstream.feature.torrents.AccountInfos
import be.streaming.realstream.feature.torrents.ConfirmLogout
import be.streaming.realstream.feature.torrents.R
import be.streaming.realstream.feature.torrents.Reading
import be.streaming.realstream.feature.torrents.Section
import be.streaming.realstream.feature.torrents.SettingsViewModel
import be.streaming.realstream.feature.torrents.TextSection
import be.streaming.realstream.feature.torrents.TmdbNotice
import be.streaming.realstream.feature.torrents.appVersionName
import be.streaming.realstream.feature.torrents.displayName
import be.streaming.realstream.feature.torrents.languageChoices
import be.streaming.realstream.feature.torrents.note
import be.streaming.realstream.feature.torrents.textBlocks
import be.streaming.realstream.core.designsystem.R as DesignR

/** Une ligne se lit mal au-delà : sur une tablette, la page n'en prend pas toute la largeur. */
private val PageWidth = 640.dp

/** Paramètres au doigt : une seule page qu'on fait défiler. */
@Composable
internal fun SettingsPage(account: SettingsViewModel.Account, viewModel: SettingsViewModel, onOpenUpdate: () -> Unit, onBack: () -> Unit) {
    var reading by rememberSaveable { mutableStateOf<Reading?>(null) }
    reading?.let {
        BackHandler { reading = null }
        TouchPage(it.title, onBack = { reading = null }) {
            Section(TextSection(title = null, textBlocks(stringResource(it.content))))
        }
        return
    }
    TouchPage(R.string.settings_title, onBack) {
        AccountPart(account, viewModel::logout)

        PartTitle(R.string.settings_section_player)
        val preferredPlayer by viewModel.preferredPlayer.collectAsStateWithLifecycle()
        Note(stringResource(R.string.settings_open_with))
        Column(Modifier.selectableGroup()) {
            PreferredPlayer.entries.forEach { player ->
                TouchListItem(
                    text = player.displayName,
                    note = stringResource(player.note),
                    selected = player == preferredPlayer,
                    onClick = { viewModel.setPreferredPlayer(player) },
                    modifier = Modifier.outdented()
                )
            }
        }

        PartTitle(R.string.settings_section_language)
        LanguagePart(viewModel)

        PartTitle(R.string.settings_section_about)
        Note(stringResource(R.string.settings_version, appVersionName()))
        if (viewModel.canUpdate) {
            val update by viewModel.update.collectAsStateWithLifecycle()
            TouchListItem(
                text = stringResource(R.string.update_label),
                note = update?.let { stringResource(R.string.update_available, it.versionName) },
                icon = DesignR.drawable.ic_update,
                onClick = onOpenUpdate,
                modifier = Modifier.outdented()
            )
        }
        Reading.entries.forEach { TouchListItem(stringResource(it.title), { reading = it }, Modifier.outdented(), it.icon) }
        TmdbNotice(Modifier.padding(top = 20.dp))
    }
}

@Composable
private fun AccountPart(account: SettingsViewModel.Account, onLogout: () -> Unit) {
    var isConfirming by rememberSaveable { mutableStateOf(false) }
    if (isConfirming) ConfirmLogout(onLogout, onDismiss = { isConfirming = false })
    PartTitle(R.string.settings_section_account)
    AccountInfos(account)
    TouchButton(
        text = stringResource(if (account.isLeaving) R.string.settings_logging_out else R.string.settings_logout),
        icon = DesignR.drawable.ic_logout,
        onClick = { isConfirming = true },
        enabled = !account.isLeaving,
        modifier = Modifier.padding(top = 18.dp)
    )
    Text(stringResource(R.string.settings_privacy), Modifier.padding(top = 18.dp), Mist, style = MaterialTheme.typography.bodyMedium)
}

/** La langue en cours ; la toucher ouvre la liste. */
@Composable
private fun LanguagePart(viewModel: SettingsViewModel) {
    val language by viewModel.language.collectAsStateWithLifecycle()
    val choices = languageChoices()
    var isChoosing by rememberSaveable { mutableStateOf(false) }
    TouchListItem(
        text = stringResource(R.string.settings_app_language),
        note = choices.find { it.first == language }?.second,
        icon = DesignR.drawable.ic_language,
        onClick = { isChoosing = true },
        modifier = Modifier.outdented()
    )
    if (!isChoosing) return
    BottomSheet(onDismiss = { isChoosing = false }) { close ->
        Column(Modifier.selectableGroup()) {
            choices.forEach { (code, name) ->
                TouchListItem(
                    text = name,
                    selected = code == language,
                    onClick = {
                        close()
                        viewModel.setLanguage(code)
                    }
                )
            }
        }
    }
}

@Composable
private fun PartTitle(@StringRes text: Int) = Text(
    text = stringResource(text),
    style = MaterialTheme.typography.titleMedium,
    modifier = Modifier.padding(top = 32.dp, bottom = 8.dp).semantics { heading() }
)

@Composable
private fun Note(text: String) = Text(text, Modifier.padding(bottom = 6.dp), Mist, style = MaterialTheme.typography.bodySmall)

/** Le texte d'une ligne s'aligne sur celui de la page ; c'est son fond qui déborde, des deux côtés. */
private fun Modifier.outdented() = layout { row, constraints ->
    val margin = 14.dp.roundToPx()
    val width = constraints.maxWidth
    val placed = row.measure(constraints.copy(minWidth = 0, maxWidth = width + 2 * margin))
    layout(width, placed.height) { placed.placeRelative(-margin, 0) }
}

/**
 * Page avec son nom et un bouton Retour, qui restent en haut.
 *
 * @param footer ce qui reste en bas, sous ce qui défile
 */
@Composable
internal fun TouchPage(
    @StringRes title: Int,
    onBack: () -> Unit,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val window = touchWindow()
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (scroll.canScrollBackward) Panel else Night)
                .statusBarsPadding()
                .padding(horizontal = window.edge - 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TouchIconButton(DesignR.drawable.ic_back, stringResource(DesignR.string.error_back), onBack)
            Text(
                text = stringResource(title),
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scroll)
                .then(if (footer == null) Modifier.navigationBarsPadding() else Modifier)
                .padding(start = window.edge, end = window.edge, bottom = 32.dp)
                .wrapContentWidth(Alignment.Start)
                .widthIn(max = PageWidth),
            content = content
        )
        if (footer == null) return@Column
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind { drawRect(Slate, size = Size(size.width, 1.dp.toPx())) }
                .navigationBarsPadding()
                .padding(horizontal = window.edge, vertical = 16.dp)
                .wrapContentWidth(Alignment.Start)
                .widthIn(max = PageWidth),
            content = footer
        )
    }
}
