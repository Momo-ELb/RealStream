package be.streaming.realstream.core.designsystem.component

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import be.streaming.realstream.core.designsystem.device.LocalIsTelevision
import be.streaming.realstream.core.designsystem.theme.ImageCorner
import be.streaming.realstream.core.designsystem.theme.TouchImageCorner

/**
 * Image qu'on ouvre avec OK, ou en la touchant. Le contour du focus se dessine autour : laisser 17 dp à gauche et 8 dp ailleurs.
 *
 * @param description lue par TalkBack quand l'image ne contient aucun texte
 * @param onLongClick OK maintenu, ou appui long ; [longClickLabel] dit à TalkBack ce qu'il fait
 */
@Composable
fun ImageCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    longClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val isTelevision = LocalIsTelevision.current
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .imageFocus(focused, if (isTelevision) ImageCorner else TouchImageCorner)
            // La télécommande a le contour ; le doigt, une onde là où il touche
            .then(if (isTelevision) Modifier else Modifier.clip(imageShape()))
            .combinedClickable(
                interactionSource = null,
                indication = if (isTelevision) null else ripple(),
                role = Role.Button,
                onLongClickLabel = longClickLabel,
                onLongClick = onLongClick,
                onClick = onClick
            )
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
        content = content
    )
}

/** Coins d'une image, selon l'appareil. */
@Composable
internal fun imageShape(): Shape = RoundedCornerShape(if (LocalIsTelevision.current) ImageCorner else TouchImageCorner)
