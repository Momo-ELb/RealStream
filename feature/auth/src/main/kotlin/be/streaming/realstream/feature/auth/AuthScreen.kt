package be.streaming.realstream.feature.auth

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.streaming.realstream.core.designsystem.component.ChoiceDialog
import be.streaming.realstream.core.designsystem.component.DialogAction
import be.streaming.realstream.core.designsystem.component.ErrorScreen
import be.streaming.realstream.core.designsystem.component.FittingTitle
import be.streaming.realstream.core.designsystem.component.LoadingScreen
import be.streaming.realstream.core.designsystem.component.Logo
import be.streaming.realstream.core.designsystem.component.MessageAction
import be.streaming.realstream.core.designsystem.component.MessageScreen
import be.streaming.realstream.core.designsystem.component.TouchButton
import be.streaming.realstream.core.designsystem.component.TouchIconButton
import be.streaming.realstream.core.designsystem.component.WaitingLines
import be.streaming.realstream.core.designsystem.device.LocalIsTelevision
import be.streaming.realstream.core.designsystem.text.appLocale
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.designsystem.theme.Panel
import be.streaming.realstream.core.designsystem.theme.Slate
import be.streaming.realstream.core.designsystem.R as DesignR

private const val CODE_GROUP = 4

/**
 * Connexion par code. Devant un téléviseur, on le tape sur un téléphone ou un ordinateur, jamais à la télécommande ; au doigt, un
 * bouton le copie et ouvre le site.
 */
@Composable
fun AuthScreen(onAuthenticated: () -> Unit, viewModel: AuthViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.startAuth() }
    LaunchedEffect(state) { if (state is AuthUiState.Authenticated) onAuthenticated() }

    when (val shown = state) {
        is AuthUiState.Loading -> LoadingScreen(stringResource(R.string.auth_loading))
        is AuthUiState.Waiting -> {
            ConfirmBeforeLeaving()
            if (LocalIsTelevision.current) CodeScreen(shown) else CodePage(shown)
        }
        is AuthUiState.Error -> ErrorScreen(shown.message, onRetry = viewModel::retry)
        is AuthUiState.CodeExpired -> MessageScreen(
            title = stringResource(R.string.auth_code_expired),
            advice = stringResource(R.string.auth_code_expired_advice),
            actions = listOf(MessageAction(stringResource(R.string.auth_new_code), DesignR.drawable.ic_refresh, viewModel::retry))
        )
        is AuthUiState.Idle, is AuthUiState.Authenticated -> Unit
    }
}

/** Un appui sur Retour ferait perdre le code qu'on est en train de taper sur son téléphone. */
@Composable
private fun ConfirmBeforeLeaving() {
    val activity = LocalActivity.current
    var isAsking by remember { mutableStateOf(false) }
    BackHandler { isAsking = true }
    if (isAsking) {
        ChoiceDialog(
            title = stringResource(R.string.auth_cancel_title),
            text = stringResource(R.string.auth_cancel_body),
            safe = DialogAction(stringResource(R.string.auth_cancel_continue)) { isAsking = false },
            other = DialogAction(stringResource(R.string.auth_cancel_quit)) { activity?.finish() },
            onDismiss = { isAsking = false }
        )
    }
}

@Composable
private fun CodeScreen(state: AuthUiState.Waiting) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 58.dp, top = 48.dp).width(520.dp)) {
            Text(
                text = stringResource(R.string.auth_title),
                style = MaterialTheme.typography.displaySmall.copy(fontSize = 38.sp, lineHeight = 43.sp),
                modifier = Modifier.semantics { heading() }
            )
            Step(1, stringResource(R.string.auth_step_open), Modifier.padding(top = 32.dp)) {
                Text(
                    text = state.verificationUrl.substringAfter("://"),
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 27.sp, lineHeight = 33.sp, textDirection = TextDirection.Ltr),
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
            Step(2, stringResource(R.string.auth_step_code), Modifier.padding(top = 26.dp)) {
                Code(state.userCode, MaterialTheme.typography.displayLarge.copy(fontSize = 70.sp, lineHeight = 78.sp))
            }
            WaitingForConfirmation(state.minutesLeft, Modifier.padding(top = 30.dp))
        }
        QrCode(state, Modifier.align(Alignment.TopEnd).padding(end = 58.dp, top = 98.dp))
    }
}

/** Le code, par groupes de quatre : on le recopie sans se perdre. TalkBack l'épelle. */
@Composable
private fun Code(code: String, style: TextStyle, modifier: Modifier = Modifier) {
    val spelled = code.toList().joinToString(" ")
    Text(
        text = code.chunked(CODE_GROUP).joinToString(" "),
        style = style.copy(letterSpacing = 0.035.em, textDirection = TextDirection.Ltr),
        maxLines = 1,
        modifier = modifier.semantics { contentDescription = spelled }
    )
}

@Composable
private fun WaitingForConfirmation(minutesLeft: Int, modifier: Modifier) {
    Row(modifier, Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
        WaitingLines()
        Column {
            Text(stringResource(R.string.auth_waiting), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.auth_minutes_left, minutesLeft), style = MaterialTheme.typography.bodyLarge, color = Mist)
        }
    }
}

/** Tout se passe sur l'appareil qu'on tient : copier le code, ouvrir le site, revenir. */
@Composable
private fun CodePage(state: AuthUiState.Waiting) {
    val context = LocalContext.current
    val browser = LocalUriHandler.current
    var isCopied by rememberSaveable(state.userCode) { mutableStateOf(false) }
    val address = state.verificationUrl.substringAfter("://")

    fun copy() {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("RealStream", state.userCode))
        isCopied = true
    }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(Modifier.widthIn(max = 480.dp)) {
            Logo(Modifier.width(72.dp))
            // « Real-Debrid-account », en néerlandais, ne tiendrait pas sur une ligne d'un petit téléphone
            FittingTitle(stringResource(R.string.auth_title), MaterialTheme.typography.displaySmall, smallest = 22, maxLines = 2, Modifier.padding(top = 28.dp))
            Text(stringResource(R.string.auth_touch_intro), Modifier.padding(top = 14.dp), Mist, style = MaterialTheme.typography.bodyLarge)
            Row(
                modifier = Modifier
                    .padding(top = 32.dp)
                    .fillMaxWidth()
                    .background(Panel, RoundedCornerShape(18.dp))
                    .padding(start = 22.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Code(state.userCode, MaterialTheme.typography.displaySmall, Modifier.weight(1f))
                TouchIconButton(
                    icon = if (isCopied) DesignR.drawable.ic_check else DesignR.drawable.ic_copy,
                    description = stringResource(if (isCopied) R.string.auth_copied else R.string.auth_copy),
                    onClick = ::copy
                )
            }
            TouchButton(
                text = stringResource(R.string.auth_open_site, address.substringBefore('/')),
                icon = DesignR.drawable.ic_open_site,
                onClick = {
                    copy()
                    // Sans navigateur, il ne se passe rien : le texte du bas dit comment faire autrement
                    runCatching { browser.openUri(state.verificationUrl) }
                },
                modifier = Modifier.padding(top = 16.dp).fillMaxWidth(),
                main = true
            )
            WaitingForConfirmation(state.minutesLeft, Modifier.padding(top = 32.dp))
            Text(
                text = stringResource(R.string.auth_other_device, address),
                style = MaterialTheme.typography.bodySmall,
                color = Mist,
                modifier = Modifier.padding(top = 36.dp)
            )
        }
    }
}

@Composable
private fun Step(number: Int, text: String, modifier: Modifier, content: @Composable () -> Unit) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Box(Modifier.size(32.dp).background(Slate, CircleShape), contentAlignment = Alignment.Center) {
            Text("%d".format(appLocale(), number), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
        }
        Column(Modifier.padding(top = 4.dp)) {
            Text(text, style = MaterialTheme.typography.bodyLarge, color = Mist)
            content()
        }
    }
}

@Composable
private fun QrCode(state: AuthUiState.Waiting, modifier: Modifier) {
    // Ne pas commencer par "https://" : les scanners Android traiteraient tout comme une URL
    // et encoderaient le \n en %0A → 404. Format texte = URL cliquable + code lisible.
    val content = remember(state.verificationUrl, state.userCode) { "Real-Debrid : ${state.verificationUrl}\nCode : ${state.userCode}" }
    val bitmap = remember(content) { generateQrBitmap(content).asImageBitmap() }
    Column(modifier.width(270.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            bitmap = bitmap,
            contentDescription = stringResource(R.string.auth_qr_description),
            modifier = Modifier.size(270.dp).background(Color.White, RoundedCornerShape(14.dp)).padding(18.dp)
        )
        Text(
            text = stringResource(R.string.auth_scan),
            style = MaterialTheme.typography.bodyLarge,
            color = Mist,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp)
        )
    }
}
