package be.streaming.realstream.feature.torrents

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.streaming.realstream.core.designsystem.component.ChoiceDialog
import be.streaming.realstream.core.designsystem.component.DialogAction
import be.streaming.realstream.core.designsystem.component.TvButton
import be.streaming.realstream.core.designsystem.component.TvChoiceItem
import be.streaming.realstream.core.designsystem.component.TvListItem
import be.streaming.realstream.core.designsystem.component.TvToggleItem
import be.streaming.realstream.core.designsystem.component.defaultFocus
import be.streaming.realstream.core.designsystem.component.edgeFocus
import be.streaming.realstream.core.designsystem.component.focusOnArrival
import be.streaming.realstream.core.designsystem.device.LocalIsTelevision
import be.streaming.realstream.core.designsystem.text.appLocale
import be.streaming.realstream.core.designsystem.theme.Chalk
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.designsystem.theme.Night
import be.streaming.realstream.core.designsystem.theme.Slate
import be.streaming.realstream.core.domain.model.PreferredPlayer
import be.streaming.realstream.core.domain.model.User
import be.streaming.realstream.feature.torrents.touch.SettingsPage
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import be.streaming.realstream.core.designsystem.R as DesignR

private enum class SettingsSection(@StringRes val label: Int, @DrawableRes val icon: Int) {
    ACCOUNT(R.string.settings_section_account, DesignR.drawable.ic_account),
    PLAYER(R.string.settings_section_player, DesignR.drawable.ic_player),
    LANGUAGE(R.string.settings_section_language, DesignR.drawable.ic_language),
    ABOUT(R.string.settings_section_about, DesignR.drawable.ic_info)
}

internal enum class Reading(@StringRes val title: Int, @StringRes val content: Int, @DrawableRes val icon: Int) {
    CHANGELOG(R.string.settings_changelog, R.string.changelog_content, DesignR.drawable.ic_news),
    LEGAL(R.string.settings_legal, R.string.legal_content, DesignR.drawable.ic_legal),
    TERMS(R.string.settings_terms, R.string.terms_content, DesignR.drawable.ic_terms)
}

/** Paramètres, sur tous les appareils. */
@Composable
fun SettingsScreen(onLogout: () -> Unit, onOpenUpdate: () -> Unit, onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val account by viewModel.account.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    if (account is SettingsViewModel.Account.LoggedOut) LaunchedEffect(Unit) { onLogout() }
    LaunchedEffect(viewModel) { viewModel.languageChanged.collect { activity?.recreate() } }
    if (LocalIsTelevision.current) TelevisionSettings(account, viewModel, onOpenUpdate) else SettingsPage(account, viewModel, onOpenUpdate, onBack)
}

/** Les rubriques à gauche, ce que contient celle où l'on est à droite. */
@Composable
private fun TelevisionSettings(account: SettingsViewModel.Account, viewModel: SettingsViewModel, onOpenUpdate: () -> Unit) {
    var section by rememberSaveable { mutableStateOf(SettingsSection.ACCOUNT) }
    var reading by rememberSaveable { mutableStateOf<Reading?>(null) }
    val memory = rememberFocusMemory()

    reading?.let {
        Reader(it, onClose = { reading = null })
        return
    }
    LaunchedEffect(Unit) { memory.moveTo(memory.last ?: section.name) }

    val toContent = if (LocalLayoutDirection.current == LayoutDirection.Rtl) FocusDirection.Left else FocusDirection.Right
    val toSections = if (toContent == FocusDirection.Right) FocusDirection.Left else FocusDirection.Right
    Column(Modifier.fillMaxSize().defaultFocus { memory.focus(section.name) }.padding(start = 58.dp, end = 58.dp, top = 36.dp)) {
        Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
        Row(Modifier.padding(top = 30.dp), horizontalArrangement = Arrangement.spacedBy(64.dp)) {
            Column(
                modifier = Modifier.width(250.dp).focusOnArrival(toSections) { memory.focus(section.name) },
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                SettingsSection.entries.forEach {
                    SectionItem(
                        section = it,
                        selected = it == section,
                        onFocus = { section = it },
                        onClick = {
                            section = it
                            memory.focus(it.name)
                        },
                        modifier = Modifier.focusKey(it.name, memory)
                    )
                }
            }
            val preferredPlayer by viewModel.preferredPlayer.collectAsStateWithLifecycle()
            val language by viewModel.language.collectAsStateWithLifecycle()
            // En entrant dans une rubrique, on arrive sur le choix en cours
            val entrance = when (section) {
                SettingsSection.ACCOUNT -> LOGOUT_KEY
                SettingsSection.PLAYER -> preferredPlayer.name
                SettingsSection.LANGUAGE -> languageKey(language)
                SettingsSection.ABOUT -> if (viewModel.canUpdate) UPDATE_KEY else Reading.entries.first().name
            }
            Box(Modifier.weight(1f).focusOnArrival(toContent) { memory.focus(entrance) }) {
                when (section) {
                    SettingsSection.ACCOUNT -> AccountSection(account, viewModel::logout, memory)
                    SettingsSection.PLAYER -> PlayerSection(preferredPlayer, viewModel, memory)
                    SettingsSection.LANGUAGE -> LanguageSection(language, viewModel::setLanguage, memory)
                    SettingsSection.ABOUT -> AboutSection(viewModel, onOpenUpdate, onRead = { reading = it }, memory)
                }
            }
        }
    }
}

@Composable
private fun SectionItem(section: SettingsSection, selected: Boolean, onFocus: () -> Unit, onClick: () -> Unit, modifier: Modifier) {
    var focused by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalContentColor provides if (focused) Night else Color.White) {
        Row(
            modifier = modifier
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) onFocus()
                }
                .edgeFocus(focused)
                .background(if (focused) Color.White else if (selected) Slate else Color.Transparent, MaterialTheme.shapes.medium)
                .selectable(selected, interactionSource = null, indication = null, role = Role.Tab, onClick = onClick)
                .fillMaxWidth()
                .heightIn(min = 46.dp)
                .padding(start = 23.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(painterResource(section.icon), contentDescription = null, modifier = Modifier.size(20.dp))
            Text(stringResource(section.label), style = MaterialTheme.typography.labelLarge.copy(fontSize = 19.sp, lineHeight = 23.sp))
        }
    }
}

private const val LOGOUT_KEY = "deconnexion"
private const val FRAME_RATE_KEY = "cadence"

/** « Se déconnecter ? » */
@Composable
internal fun ConfirmLogout(onConfirm: () -> Unit, onDismiss: () -> Unit) = ChoiceDialog(
    title = stringResource(R.string.settings_logout_confirm_title),
    text = stringResource(R.string.settings_logout_confirm_body),
    safe = DialogAction(stringResource(R.string.settings_cancel), onDismiss),
    other = DialogAction(stringResource(R.string.settings_logout)) {
        onDismiss()
        onConfirm()
    },
    onDismiss = onDismiss
)

@Composable
private fun AccountSection(account: SettingsViewModel.Account, onLogout: () -> Unit, memory: FocusMemory) {
    var isConfirming by rememberSaveable { mutableStateOf(false) }
    if (isConfirming) ConfirmLogout(onLogout, onDismiss = { isConfirming = false })
    val isLoggingOut = account.isLeaving
    Column {
        AccountInfos(account)
        TvButton(
            text = stringResource(if (isLoggingOut) R.string.settings_logging_out else R.string.settings_logout),
            icon = DesignR.drawable.ic_logout,
            onClick = { isConfirming = true },
            enabled = !isLoggingOut,
            modifier = Modifier.padding(top = 26.dp).focusKey(LOGOUT_KEY, memory)
        )
        Text(
            text = stringResource(R.string.settings_privacy),
            style = MaterialTheme.typography.bodyMedium,
            color = Mist,
            modifier = Modifier.padding(top = 30.dp).widthIn(max = 430.dp)
        )
    }
}

/** Nom et abonnement ; rien tant que Real-Debrid n'a pas répondu. */
@Composable
internal fun AccountInfos(account: SettingsViewModel.Account) {
    if (account !is SettingsViewModel.Account.Loaded) return
    if (account.user != null) UserInfos(account.user)
    else Text(stringResource(R.string.settings_no_info), style = MaterialTheme.typography.bodyLarge, color = Mist)
}

@Composable
private fun UserInfos(user: User) {
    Text(user.username, style = MaterialTheme.typography.headlineLarge)
    val until = expirationOf(user)
    if (!user.isPremium || until == null) {
        Text(stringResource(R.string.settings_standard_account), Modifier.padding(top = 7.dp), Mist, style = MaterialTheme.typography.bodyLarge)
        return
    }
    val date = DateFormat.getDateInstance(DateFormat.LONG, appLocale()).format(until)
    val days = TimeUnit.MILLISECONDS.toDays(until.time - System.currentTimeMillis()).toInt().coerceAtLeast(0)
    Text(stringResource(R.string.settings_premium_until, date), Modifier.padding(top = 7.dp), Chalk, style = MaterialTheme.typography.bodyLarge)
    Text(pluralStringResource(R.plurals.settings_days_left, days, days), style = MaterialTheme.typography.bodyLarge, color = Mist)
}

/** Fin de l'abonnement ; null si Real-Debrid donne une date illisible. */
private fun expirationOf(user: User): Date? {
    val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }
    return runCatching { format.parse(user.expiration) }.getOrNull()
}

@Composable
private fun PlayerSection(preferred: PreferredPlayer, viewModel: SettingsViewModel, memory: FocusMemory) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        SectionTitle(stringResource(R.string.settings_open_with))
        PreferredPlayer.entries.forEach { player ->
            TvChoiceItem(
                text = player.displayName,
                note = stringResource(player.note),
                selected = player == preferred,
                onClick = { viewModel.setPreferredPlayer(player) },
                modifier = Modifier.focusKey(player.name, memory)
            )
        }
        val matchesFrameRate by viewModel.matchesFrameRate.collectAsStateWithLifecycle()
        SectionTitle(stringResource(R.string.settings_picture), Modifier.padding(top = 16.dp))
        TvToggleItem(
            text = stringResource(R.string.settings_match_rate),
            checked = matchesFrameRate,
            onChange = viewModel::setMatchesFrameRate,
            modifier = Modifier.focusKey(FRAME_RATE_KEY, memory)
        )
        Text(
            text = stringResource(R.string.settings_match_rate_note),
            style = MaterialTheme.typography.bodySmall,
            color = Mist,
            modifier = Modifier.padding(start = 52.dp, top = 4.dp).widthIn(max = 430.dp)
        )
    }
}

internal val PreferredPlayer.displayName: String
    get() = when (this) {
        PreferredPlayer.EXOPLAYER -> "RealStream"
        PreferredPlayer.VLC -> "VLC"
        PreferredPlayer.MX_PLAYER -> "MX Player"
    }

/** Ce que fait ce lecteur, ou ce qu'il ne fait pas. */
internal val PreferredPlayer.note: Int
    @StringRes get() = if (this == PreferredPlayer.EXOPLAYER) R.string.settings_player_built_in else R.string.settings_player_external

private fun languageKey(code: String) = "langue/$code"

/** Codes et noms des langues proposées, celle de l'appareil d'abord. */
@Composable
internal fun languageChoices(): List<Pair<String, String>> =
    listOf(AppLanguages.SYSTEM to stringResource(R.string.settings_language_system)) + AppLanguages.supported.map { it.code to it.endonym }

@Composable
private fun LanguageSection(current: String, onChoose: (String) -> Unit, memory: FocusMemory) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        SectionTitle(stringResource(R.string.settings_app_language))
        languageChoices().chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                pair.forEach { (code, name) ->
                    TvChoiceItem(name, selected = code == current, onClick = { onChoose(code) }, Modifier.weight(1f).focusKey(languageKey(code), memory))
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

private const val UPDATE_KEY = "mise à jour"

@Composable
private fun AboutSection(viewModel: SettingsViewModel, onOpenUpdate: () -> Unit, onRead: (Reading) -> Unit, memory: FocusMemory) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        SectionTitle(stringResource(R.string.settings_version, appVersionName()))
        if (viewModel.canUpdate) {
            val update by viewModel.update.collectAsStateWithLifecycle()
            TvListItem(
                text = stringResource(R.string.update_label),
                note = update?.let { stringResource(R.string.update_available, it.versionName) },
                icon = DesignR.drawable.ic_update,
                onClick = onOpenUpdate,
                modifier = Modifier.focusKey(UPDATE_KEY, memory)
            )
        }
        Reading.entries.forEach {
            TvListItem(stringResource(it.title), { onRead(it) }, Modifier.focusKey(it.name, memory), it.icon)
        }
        TmdbNotice(Modifier.padding(top = 25.dp))
    }
}

/** Mention et logo exigés par TMDB, qui fournit les affiches et les résumés. Le logo ne se redessine pas : c'est leur fichier. */
@Composable
internal fun TmdbNotice(modifier: Modifier = Modifier) {
    Row(modifier.widthIn(max = 500.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Image(painterResource(R.drawable.tmdb_logo), contentDescription = null, modifier = Modifier.width(62.dp)) // nommé par le texte
        Text(stringResource(R.string.settings_tmdb_notice), style = MaterialTheme.typography.bodySmall, color = Mist)
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.headlineSmall, modifier = modifier.padding(top = 6.dp, bottom = 13.dp).semantics { heading() })

/** Un texte en grand ; Retour le referme. */
@Composable
private fun Reader(reading: Reading, onClose: () -> Unit) {
    val panel = remember { FocusRequester() }
    LaunchedEffect(Unit) { panel.requestFocus() }
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        TextPanel(
            sections = listOf(TextSection(stringResource(reading.title), textBlocks(stringResource(reading.content)))),
            scroll = rememberScrollState(),
            modifier = Modifier.focusRequester(panel).size(700.dp, 468.dp)
        )
    }
}

@Composable
internal fun appVersionName(): String {
    val context = LocalContext.current
    return remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
    }
}
