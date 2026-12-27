package be.streaming.realstream.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.device.LocalIsTelevision
import be.streaming.realstream.core.designsystem.theme.Blue
import be.streaming.realstream.core.designsystem.theme.Night
import be.streaming.realstream.core.designsystem.theme.Slate

/**
 * Choix qu'on montre au lieu de le nommer, à côté d'autres : une taille, un fond. Celui en cours est cerclé de bleu.
 *
 * @param description son nom, lu par TalkBack
 */
@Composable
fun PictureChoice(
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    picture: @Composable BoxScope.() -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val isFocusShown = focused && LocalIsTelevision.current
    CompositionLocalProvider(LocalContentColor provides if (isFocusShown) Night else Color.White) {
        Box(
            modifier = modifier
                .onFocusChanged { focused = it.isFocused }
                .height(if (LocalIsTelevision.current) 46.dp else 50.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(if (isFocusShown) Color.White else Slate)
                .then(if (selected) Modifier.border(2.5.dp, Blue, MaterialTheme.shapes.medium) else Modifier)
                .selectable(selected, role = Role.RadioButton, onClick = onClick)
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
            content = picture
        )
    }
}
