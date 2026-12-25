package be.streaming.realstream.feature.torrents

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import be.streaming.realstream.feature.torrents.R
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.streaming.realstream.core.designsystem.component.ChoiceDialog
import be.streaming.realstream.core.designsystem.component.DialogAction
import be.streaming.realstream.core.designsystem.component.FocusableCard
import be.streaming.realstream.core.designsystem.component.PrimaryButton
import be.streaming.realstream.core.designsystem.component.SecondaryButton
import be.streaming.realstream.core.domain.model.PreferredPlayer

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onLogout: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val preferredPlayer by viewModel.preferredPlayer.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showLegalDialog by remember { mutableStateOf(false) }
    var showTermsDialog by remember { mutableStateOf(false) }
    var showChangelogDialog by remember { mutableStateOf(false) }
    val activity = LocalActivity.current

    if (uiState is SettingsViewModel.UiState.LoggedOut) {
        LaunchedEffect(Unit) { onLogout() }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                SettingsViewModel.Event.RestartRequired -> activity?.recreate()
            }
        }
    }

    if (showLegalDialog) {
        LegalDialog(
            title = stringResource(R.string.legal_title),
            content = stringResource(R.string.legal_content),
            onDismiss = { showLegalDialog = false }
        )
    }

    if (showTermsDialog) {
        LegalDialog(
            title = stringResource(R.string.terms_title),
            content = stringResource(R.string.terms_content),
            onDismiss = { showTermsDialog = false }
        )
    }

    if (showChangelogDialog) {
        LegalDialog(
            title = stringResource(R.string.changelog_title),
            content = stringResource(R.string.changelog_content),
            onDismiss = { showChangelogDialog = false }
        )
    }

    if (showLogoutDialog) {
        ChoiceDialog(
            title = stringResource(R.string.settings_logout_confirm_title),
            text = stringResource(R.string.settings_logout_confirm_body),
            safe = DialogAction(stringResource(R.string.settings_cancel)) { showLogoutDialog = false },
            other = DialogAction(stringResource(R.string.settings_confirm)) {
                showLogoutDialog = false
                viewModel.logout()
            },
            onDismiss = { showLogoutDialog = false }
        )
    }

    when (val state = uiState) {
        is SettingsViewModel.UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.detail_loading),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        is SettingsViewModel.UiState.Loaded,
        is SettingsViewModel.UiState.LoggingOut -> {
            val user = when (state) {
                is SettingsViewModel.UiState.Loaded -> state.user
                else -> null
            }
            val isLoggingOut = state is SettingsViewModel.UiState.LoggingOut

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 48.dp, end = 48.dp, top = 32.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Spacer(modifier = Modifier.height(32.dp))

                SectionCard(title = stringResource(R.string.settings_section_account)) {
                    if (user == null) {
                        Text(
                            text = stringResource(R.string.settings_no_info),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.settings_account_connected),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = user.username,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (user.isPremium) stringResource(R.string.settings_premium_expires, user.expiration.take(10))
                                   else stringResource(R.string.settings_standard_account),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    PrimaryButton(
                        text = if (isLoggingOut) stringResource(R.string.settings_logging_out) else stringResource(R.string.settings_logout),
                        onClick = { if (!isLoggingOut) showLogoutDialog = true },
                        enabled = !isLoggingOut
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                SectionCard(title = stringResource(R.string.settings_section_player)) {
                    Text(
                        text = stringResource(R.string.settings_player_default),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PlayerOption(
                            modifier = Modifier.weight(1f),
                            label = "ExoPlayer",
                            subtitle = stringResource(R.string.settings_player_built_in),
                            selected = preferredPlayer == PreferredPlayer.EXOPLAYER,
                            onClick = { viewModel.setPreferredPlayer(PreferredPlayer.EXOPLAYER) }
                        )
                        PlayerOption(
                            modifier = Modifier.weight(1f),
                            label = "VLC",
                            subtitle = "org.videolan.vlc",
                            selected = preferredPlayer == PreferredPlayer.VLC,
                            onClick = { viewModel.setPreferredPlayer(PreferredPlayer.VLC) }
                        )
                        PlayerOption(
                            modifier = Modifier.weight(1f),
                            label = "MX Player",
                            subtitle = "com.mxtech.videoplayer",
                            selected = preferredPlayer == PreferredPlayer.MX_PLAYER,
                            onClick = { viewModel.setPreferredPlayer(PreferredPlayer.MX_PLAYER) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                SectionCard(title = stringResource(R.string.settings_section_language)) {
                    // Langue du système + les 8 langues de l'app, 3 par ligne pour rester lisible à 3 m.
                    val languages = listOf("system" to stringResource(R.string.settings_language_system)) +
                        AppLanguages.supported.map { it.code to it.endonym }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        languages.chunked(3).forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                row.forEach { (code, label) ->
                                    PlayerOption(
                                        modifier = Modifier.weight(1f),
                                        label = label,
                                        subtitle = "",
                                        selected = language == code,
                                        onClick = { viewModel.setLanguage(code) }
                                    )
                                }
                                repeat(3 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                SectionCard(title = stringResource(R.string.settings_section_about)) {
                    Text(
                        text = stringResource(R.string.settings_version, appVersionName()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.settings_tmdb_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        SecondaryButton(
                            text = stringResource(R.string.settings_legal),
                            onClick = { showLegalDialog = true }
                        )
                        SecondaryButton(
                            text = stringResource(R.string.settings_terms),
                            onClick = { showTermsDialog = true }
                        )
                        SecondaryButton(
                            text = stringResource(R.string.settings_changelog),
                            onClick = { showChangelogDialog = true }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(48.dp))
            }
        }

        is SettingsViewModel.UiState.LoggedOut -> {}
    }
}

@Composable
private fun PlayerOption(
    label: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(8.dp)
    FocusableCard(
        onClick = onClick,
        modifier = modifier
            .then(
                if (selected) Modifier.border(
                    width = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                    shape = shape
                ) else Modifier
            )
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (selected) stringResource(R.string.settings_player_selected) else subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(24.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(16.dp))
            content()
        }
    }
}

@Composable
private fun LegalDialog(
    title: String,
    content: String,
    onDismiss: () -> Unit
) {
    val scrollState = rememberScrollState()
    val textFocus = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        LaunchedEffect(Unit) { textFocus.requestFocus() }
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .widthIn(max = 800.dp)
                .heightIn(max = 480.dp)
        ) {
            Column(modifier = Modifier.padding(32.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(20.dp))
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .focusRequester(textFocus)
                        .scrollWithRemote(scrollState, onLeaveDown = { closeFocus.requestFocus() })
                        .focusable()
                        .verticalScroll(scrollState)
                ) {
                    Text(
                        text = parseStyledText(content, MaterialTheme.colorScheme.error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = MaterialTheme.typography.bodyMedium.fontSize * 1.6f
                    )
                }
                Spacer(Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    PrimaryButton(
                        text = stringResource(R.string.dialog_close),
                        onClick = onDismiss,
                        modifier = Modifier.focusRequester(closeFocus)
                    )
                }
            }
        }
    }
}

/** Nom de version de l'app (ex. « 1.1.0 »), lu depuis le PackageManager : le module feature n'a pas de BuildConfig d'app. */
@Composable
private fun appVersionName(): String {
    val context = LocalContext.current
    return remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: "?"
    }
}
