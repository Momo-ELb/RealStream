package be.streaming.realstream.feature.auth

import androidx.activity.compose.LocalActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.streaming.realstream.core.designsystem.component.ErrorScreen
import be.streaming.realstream.core.designsystem.component.PrimaryButton

@Composable
fun AuthScreen(
    onAuthenticated: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showExitDialog by remember { mutableStateOf(false) }
    val activity = LocalActivity.current

    LaunchedEffect(Unit) { viewModel.startAuth() }
    LaunchedEffect(uiState) {
        if (uiState is AuthUiState.Authenticated) onAuthenticated()
    }

    // Intercept back during polling to avoid silent app exit
    BackHandler(enabled = uiState is AuthUiState.ShowCode || uiState is AuthUiState.Polling) {
        showExitDialog = true
    }

    if (showExitDialog) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.75f)),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                    .padding(48.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(stringResource(R.string.auth_cancel_title), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.auth_cancel_body), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 18.sp)
                Spacer(Modifier.height(32.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    PrimaryButton(text = stringResource(R.string.auth_cancel_continue), onClick = { showExitDialog = false })
                    PrimaryButton(text = stringResource(R.string.auth_cancel_quit), onClick = { activity?.finish() })
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        when (val state = uiState) {
            is AuthUiState.Loading -> LoadingContent()

            is AuthUiState.ShowCode, is AuthUiState.Polling -> {
                val userCode = when (state) {
                    is AuthUiState.ShowCode -> state.userCode
                    is AuthUiState.Polling -> state.userCode
                    else -> ""
                }
                val verificationUrl = when (state) {
                    is AuthUiState.ShowCode -> state.verificationUrl
                    is AuthUiState.Polling -> state.verificationUrl
                    else -> ""
                }
                PollingContent(userCode = userCode, verificationUrl = verificationUrl)
            }

            is AuthUiState.Error -> {
                val message = when (state.errorType) {
                    AuthErrorType.UNKNOWN -> stringResource(R.string.auth_error_unknown)
                    AuthErrorType.CODE_EXPIRED -> stringResource(R.string.auth_error_expired)
                }
                ErrorScreen(
                    message = message,
                    onPrimaryAction = { viewModel.retry() },
                    primaryActionLabel = stringResource(R.string.auth_retry)
                )
            }

            else -> Unit
        }
    }
}

@Composable
private fun LoadingContent() {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        SpinnerCyan()
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.auth_loading), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 20.sp)
    }
}

@Composable
private fun PollingContent(userCode: String, verificationUrl: String) {
    // Ne pas commencer par "https://" : les scanners Android traiteraient tout comme une URL
    // et encoderaient le \n en %0A → 404. Format texte = URL cliquable + code lisible.
    val qrContent = remember(verificationUrl, userCode) {
        "Real-Debrid : $verificationUrl\nCode : $userCode"
    }
    val qrBitmap = remember(qrContent) { generateQrBitmap(qrContent) }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 80.dp, vertical = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left panel — instructions + code
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                .padding(40.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = stringResource(R.string.auth_connect_account),
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Real-Debrid",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(32.dp))

            Text(text = stringResource(R.string.auth_go_to), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
            Spacer(Modifier.height(6.dp))
            Text(
                text = verificationUrl,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(32.dp))

            Text(text = stringResource(R.string.auth_activation_code), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
            Spacer(Modifier.height(20.dp))
            Text(
                text = userCode,
                color = Color.White,
                fontSize = 48.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 4.sp,
                lineHeight = 52.sp
            )
            Spacer(Modifier.height(32.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                SpinnerCyan(size = 20)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.auth_waiting),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 15.sp
                )
            }
        }

        // Right panel — QR code
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                .padding(40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = stringResource(R.string.auth_quick_login),
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.auth_scan_phone),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 15.sp
            )
            Spacer(Modifier.height(32.dp))

            Box(
                // Prend la place restante, au plus 300 dp : à 300 dp fixes, la ligne du dessous sortait du panneau
                modifier = Modifier
                    .weight(1f, fill = false)
                    .sizeIn(maxWidth = 300.dp, maxHeight = 300.dp)
                    .aspectRatio(1f, matchHeightConstraintsFirst = true)
                    .background(Color.White, RoundedCornerShape(12.dp))
                    .border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Image(
                    bitmap = qrBitmap.asImageBitmap(),
                    contentDescription = stringResource(R.string.auth_qr_description),
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.auth_scan_opens_page),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp
            )
        }
    }
}


@Composable
private fun SpinnerCyan(size: Int = 28) {
    val transition = rememberInfiniteTransition(label = "spinner")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "rotation"
    )
    Box(
        modifier = Modifier
            .size(size.dp)
            .rotate(angle)
            .border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(50))
    )
}
