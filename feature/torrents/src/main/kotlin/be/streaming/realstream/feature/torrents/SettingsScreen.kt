package be.streaming.realstream.feature.torrents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.streaming.realstream.core.designsystem.component.PrimaryButton
import be.streaming.realstream.core.designsystem.component.SecondaryButton

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onLogout: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showLogoutDialog by remember { mutableStateOf(false) }

    if (uiState is SettingsViewModel.UiState.LoggedOut) {
        LaunchedEffect(Unit) { onLogout() }
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("Se deconnecter ?") },
            text = { Text("Votre compte sera oublie.") },
            confirmButton = {
                PrimaryButton(
                    text = "Confirmer",
                    onClick = {
                        showLogoutDialog = false
                        viewModel.logout()
                    }
                )
            },
            dismissButton = {
                SecondaryButton(
                    text = "Annuler",
                    onClick = { showLogoutDialog = false }
                )
            }
        )
    }

    when (val state = uiState) {
        is SettingsViewModel.UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Chargement…",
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
                    text = "Parametres",
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Spacer(modifier = Modifier.height(32.dp))

                SectionCard(title = "Compte") {
                    if (user == null) {
                        Text(
                            text = "Informations indisponibles",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "Compte connecte",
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
                            text = if (user.isPremium) "Premium — expire le ${user.expiration.take(10)}"
                                   else "Compte standard",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    PrimaryButton(
                        text = if (isLoggingOut) "Deconnexion…" else "Se deconnecter",
                        onClick = { if (!isLoggingOut) showLogoutDialog = true },
                        enabled = !isLoggingOut
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                SectionCard(title = "Lecteur") {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        SecondaryButton(
                            text = "Qualite : Auto",
                            onClick = {},
                            enabled = false
                        )
                        SecondaryButton(
                            text = "Sous-titres : Desactives",
                            onClick = {},
                            enabled = false
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                SectionCard(title = "A propos") {
                    Text(
                        text = "RealStream v1.0",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        SecondaryButton(
                            text = "Mentions legales",
                            onClick = {}
                        )
                        SecondaryButton(
                            text = "Conditions d'utilisation",
                            onClick = {}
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
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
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
