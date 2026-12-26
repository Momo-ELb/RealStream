package be.streaming.realstream.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.streaming.realstream.core.designsystem.R
import be.streaming.realstream.core.designsystem.device.LocalIsTelevision
import be.streaming.realstream.core.designsystem.text.advice
import be.streaming.realstream.core.designsystem.text.text
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.domain.model.UserMessage

/** Bouton proposé par un [MessageScreen]. */
class MessageAction(val label: String, @DrawableRes val icon: Int? = null, val onClick: () -> Unit)

/**
 * Rien à montrer : ce qui se passe ([title]), que faire ([advice]), et le bouton pour le faire. À la télécommande, le premier a
 * le focus : un appui sur OK suffit.
 *
 * @param takesFocus faux quand la télécommande est occupée ailleurs, dans un menu par exemple
 */
@Composable
fun MessageScreen(
    title: String,
    advice: String?,
    actions: List<MessageAction>,
    modifier: Modifier = Modifier,
    takesFocus: Boolean = true,
    illustration: @Composable (Modifier) -> Unit = { BrokenLogo(it) }
) {
    if (!LocalIsTelevision.current) {
        TouchMessageScreen(title, advice, actions, modifier, illustration)
        return
    }
    val firstAction = remember { FocusRequester() }
    LaunchedEffect(takesFocus, actions.isEmpty()) { if (takesFocus && actions.isNotEmpty()) firstAction.requestFocus() }

    Box(modifier.fillMaxSize().padding(horizontal = 58.dp), contentAlignment = Alignment.CenterStart) {
        Column(Modifier.widthIn(max = 560.dp).semantics { liveRegion = LiveRegionMode.Assertive }) {
            Text(title, style = MaterialTheme.typography.displayMedium.copy(fontSize = 42.sp))
            if (advice != null) {
                Spacer(Modifier.height(16.dp))
                Text(advice, style = MaterialTheme.typography.bodyLarge, color = Mist, modifier = Modifier.widthIn(max = 430.dp))
            }
            if (actions.isNotEmpty()) {
                Spacer(Modifier.height(26.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    actions.forEachIndexed { index, action ->
                        TvButton(
                            text = action.label,
                            icon = action.icon,
                            onClick = action.onClick,
                            modifier = if (index == 0) Modifier.focusRequester(firstAction) else Modifier
                        )
                    }
                }
            }
        }
        illustration(Modifier.align(Alignment.CenterEnd).width(260.dp))
    }
}

@Composable
private fun TouchMessageScreen(
    title: String,
    advice: String?,
    actions: List<MessageAction>,
    modifier: Modifier,
    illustration: @Composable (Modifier) -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().semantics { liveRegion = LiveRegionMode.Assertive }) {
            illustration(Modifier.width(112.dp))
            Text(title, Modifier.padding(top = 28.dp), style = MaterialTheme.typography.displaySmall)
            if (advice != null) Text(advice, Modifier.padding(top = 14.dp), Mist, style = MaterialTheme.typography.bodyLarge)
            if (actions.isNotEmpty()) {
                Column(Modifier.padding(top = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    actions.forEachIndexed { index, action ->
                        TouchButton(action.label, action.onClick, Modifier.fillMaxWidth(), action.icon, main = index == 0)
                    }
                }
            }
        }
    }
}

/** Une panne, avec « Réessayer » si ça peut servir, puis « Retour ». */
@Composable
fun ErrorScreen(
    message: UserMessage,
    modifier: Modifier = Modifier,
    takesFocus: Boolean = true,
    onRetry: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null
) = MessageScreen(
    title = message.text(),
    advice = message.advice(),
    actions = listOfNotNull(
        onRetry?.let { MessageAction(stringResource(R.string.error_retry), R.drawable.ic_refresh, it) },
        onBack?.let { MessageAction(stringResource(R.string.error_back), onClick = it) }
    ),
    modifier = modifier,
    takesFocus = takesFocus
)

/** Attente de plus d'un instant : le logo avance, [text] dit ce qu'on attend. */
@Composable
fun LoadingScreen(text: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(36.dp, Alignment.CenterVertically)
    ) {
        Logo(Modifier.width(150.dp), moving = true)
        Text(text, style = MaterialTheme.typography.titleLarge)
    }
}
