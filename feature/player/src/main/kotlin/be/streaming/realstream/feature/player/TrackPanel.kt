package be.streaming.realstream.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import be.streaming.realstream.core.designsystem.component.FocusableCard

internal enum class TrackPanelTarget { AUDIO, SUBTITLE }

/** Un choix du panneau : une piste, ou « désactivé ». */
internal data class TrackOption(val label: String, val selected: Boolean, val onSelect: () -> Unit)

/**
 * Choix d'une piste, sur le bord de l'écran. Il a sa propre fenêtre : la télécommande y reste jusqu'à la fermeture, puis
 * retrouve le bouton du lecteur qui l'a ouvert.
 */
@Composable
internal fun TrackPanel(title: String, options: List<TrackOption>, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        KeepVideoBright()
        val current = remember { FocusRequester() }
        LaunchedEffect(Unit) { current.requestFocus() }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(min = 240.dp, max = 320.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                        shape = RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp)
                    )
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(16.dp))
                val focused = options.indexOfFirst { it.selected }.coerceAtLeast(0)
                options.forEachIndexed { index, option ->
                    TrackOptionItem(
                        option = option,
                        modifier = if (index == focused) Modifier.focusRequester(current) else Modifier,
                        onClick = { option.onSelect(); onDismiss() }
                    )
                }
                Spacer(Modifier.height(16.dp))
                FocusableCard(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.player_close),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

/** Android assombrit ce qui est derrière une fenêtre ; ici, on choisit ses sous-titres en regardant l'image. */
@Composable
private fun KeepVideoBright() {
    val view = LocalView.current
    SideEffect { (view.parent as? DialogWindowProvider)?.window?.setDimAmount(0f) }
}

@Composable
private fun TrackOptionItem(option: TrackOption, modifier: Modifier, onClick: () -> Unit) {
    FocusableCard(
        onClick = onClick,
        modifier = modifier.semantics { role = Role.RadioButton; selected = option.selected }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (option.selected) "●" else "○",
                color = if (option.selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = option.label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (option.selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
    Spacer(Modifier.height(4.dp))
}
