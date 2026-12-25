package be.streaming.realstream.core.designsystem.component

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester

/** Réponse proposée par [ChoiceDialog]. */
class DialogAction(val label: String, val onClick: () -> Unit)

/**
 * Question à deux réponses, pour la télécommande. [safe] a le focus : un appui de trop sur OK ne fait rien de grave.
 * [other] a une conséquence (quitter, se déconnecter, retirer). Retour appelle [onDismiss].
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
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title) },
        text = text?.let { { Text(it) } },
        confirmButton = {
            LaunchedEffect(Unit) { safeFocus.requestFocus() }
            PrimaryButton(text = safe.label, onClick = safe.onClick, modifier = Modifier.focusRequester(safeFocus))
        },
        dismissButton = { SecondaryButton(text = other.label, onClick = other.onClick) }
    )
}
