package be.streaming.realstream.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import be.streaming.realstream.core.designsystem.theme.Night
import be.streaming.realstream.core.designsystem.theme.Panel

/** Largeur d'un [SidePanel]. */
val SidePanelWidth = 390.dp

/**
 * Panneau posé sur le bord de l'écran. Il a sa propre fenêtre : la télécommande y reste jusqu'à la fermeture, puis
 * retrouve l'élément qui l'a ouvert.
 *
 * @param dimmed assombrit le reste de l'écran ; faux dans le lecteur, où l'on choisit ses sous-titres en regardant l'image
 */
@Composable
fun SidePanel(onDismiss: () -> Unit, dimmed: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        SideEffect { (view.parent as? DialogWindowProvider)?.window?.setDimAmount(0f) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (dimmed) Night.copy(alpha = 0.7f) else Color.Transparent)
                .ignoreKeyAlreadyHeld(),
            contentAlignment = Alignment.CenterEnd
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(SidePanelWidth)
                    .background(Panel)
                    .padding(start = 32.dp, end = 58.dp, top = 30.dp, bottom = 28.dp),
                content = content
            )
        }
    }
}

/**
 * Un panneau peut s'ouvrir pendant que OK est maintenu : cette touche-là se répète, puis se relâche ici, et validerait la
 * première ligne. On attend donc un nouvel appui.
 */
@Composable
private fun Modifier.ignoreKeyAlreadyHeld(): Modifier {
    var ready by remember { mutableStateOf(false) }
    return onPreviewKeyEvent { event ->
        if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) ready = true
        !ready
    }
}
