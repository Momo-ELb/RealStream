package be.streaming.realstream.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

@Composable
fun AuthScreen(
    onAuthenticated: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.startAuth() }
    LaunchedEffect(uiState) {
        if (uiState is AuthUiState.Authenticated) onAuthenticated()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        when (val state = uiState) {
            is AuthUiState.Loading -> {
                Text("Connexion en cours…", color = Color.White, fontSize = 24.sp)
            }

            is AuthUiState.ShowCode, is AuthUiState.Polling -> {
                val userCode = when (state) {
                    is AuthUiState.ShowCode -> state.userCode
                    is AuthUiState.Polling  -> state.userCode
                    else -> ""
                }
                val verificationUrl = when (state) {
                    is AuthUiState.ShowCode -> state.verificationUrl
                    is AuthUiState.Polling  -> state.verificationUrl
                    else -> ""
                }
                Text(
                    text = "Connectez votre compte Real-Debrid",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(32.dp))
                Text(
                    text = "Rendez-vous sur :",
                    color = Color.Gray,
                    fontSize = 20.sp
                )
                Text(
                    text = verificationUrl,
                    color = Color(0xFFE50914),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = "Code d'activation :",
                    color = Color.Gray,
                    fontSize = 20.sp
                )
                Text(
                    text = userCode,
                    color = Color.White,
                    fontSize = 64.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 8.sp
                )
                Spacer(modifier = Modifier.height(32.dp))
                Text(
                    text = "En attente de la confirmation…",
                    color = Color.Gray,
                    fontSize = 18.sp
                )
            }

            is AuthUiState.Error -> {
                Text(
                    text = state.message,
                    color = Color(0xFFE50914),
                    fontSize = 22.sp
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(onClick = { viewModel.retry() }) {
                    Text("Réessayer")
                }
            }

            else -> Unit
        }
    }
}
