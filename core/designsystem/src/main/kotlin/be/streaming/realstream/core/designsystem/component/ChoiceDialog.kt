package be.streaming.realstream.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.designsystem.theme.Panel

/** Réponse proposée par [ChoiceDialog]. */
class DialogAction(val label: String, val onClick: () -> Unit)

/**
 * Question à deux réponses, pour la télécommande. [safe] a le focus : un appui de trop sur OK ne fait rien de grave.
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
    val safeFocus = remember { FocusRequester() }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(Unit) { safeFocus.requestFocus() }
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .background(Panel, MaterialTheme.shapes.large)
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            if (text != null) Text(text, style = MaterialTheme.typography.bodyLarge, color = Mist)
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvButton(safe.label, safe.onClick, Modifier.focusRequester(safeFocus))
                TvButton(other.label, other.onClick)
            }
        }
    }
}
