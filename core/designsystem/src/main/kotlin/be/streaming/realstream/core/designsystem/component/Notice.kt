package be.streaming.realstream.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.device.LocalIsTelevision
import be.streaming.realstream.core.designsystem.theme.Panel

/** Avis passager, en bas de l'écran ; TalkBack le lit quand il apparaît. */
@Composable
fun Notice(text: String, visible: Boolean, modifier: Modifier = Modifier) {
    val margins = if (LocalIsTelevision.current) Modifier.padding(horizontal = 58.dp, vertical = 28.dp) else Modifier.padding(20.dp)
    AnimatedVisibility(visible, modifier.then(margins), enter = fadeIn(), exit = fadeOut()) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .semantics { liveRegion = LiveRegionMode.Polite }
                .background(Panel, MaterialTheme.shapes.large)
                .padding(horizontal = 24.dp, vertical = 12.dp)
        )
    }
}
