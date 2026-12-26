package be.streaming.realstream.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import be.streaming.realstream.core.designsystem.device.LocalIsTelevision
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.designsystem.theme.Panel

/** Réponse proposée par [ChoiceDialog]. */
class DialogAction(val label: String, val onClick: () -> Unit)

/**
 * Question à deux réponses. À la télécommande, [safe] a le focus : un appui de trop sur OK ne fait rien de grave.
 * [other] a une conséquence (quitter, se déconnecter). Retour appelle [onDismiss].
 */
@Composable
fun ChoiceDialog(
    title: String,
    safe: DialogAction,
    other: DialogAction,
    onDismiss: () -> Unit,
    text: String? = null
) {
    val isTelevision = LocalIsTelevision.current
    val padding = if (isTelevision) 32.dp else 24.dp
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .padding(horizontal = padding)
                .widthIn(max = 560.dp)
                .background(Panel, MaterialTheme.shapes.large)
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            if (text != null) Text(text, style = MaterialTheme.typography.bodyLarge, color = Mist)
            if (isTelevision) {
                val safeFocus = remember { FocusRequester() }
                LaunchedEffect(Unit) { safeFocus.requestFocus() }
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TvButton(safe.label, safe.onClick, Modifier.focusRequester(safeFocus))
                    TvButton(other.label, other.onClick)
                }
            } else {
                TouchButton(safe.label, safe.onClick, Modifier.padding(top = 10.dp).fillMaxWidth(), main = true)
                TouchButton(other.label, other.onClick, Modifier.fillMaxWidth())
            }
        }
    }
}
