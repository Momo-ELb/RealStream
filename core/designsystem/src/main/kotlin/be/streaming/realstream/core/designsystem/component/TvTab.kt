package be.streaming.realstream.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.theme.Blue
import be.streaming.realstream.core.designsystem.theme.Night

private val SidePadding = 14.dp
private val Underline = 3.dp

/**
 * Onglet : blanc quand il a le focus, souligné de bleu quand c'est lui qu'on regarde.
 *
 * @param onFocus appelé quand la télécommande arrive dessus, pour montrer son contenu sans attendre OK
 */
@Composable
fun TvTab(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    onFocus: () -> Unit = {}
) {
    var focused by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalContentColor provides if (focused) Night else Color.White) {
        Row(
            modifier = modifier
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) onFocus()
                }
                .background(if (focused) Color.White else Color.Transparent, CircleShape)
                .drawBehind {
                    if (!selected || focused) return@drawBehind
                    val inset = SidePadding.toPx()
                    val height = Underline.toPx()
                    drawRoundRect(
                        color = Blue,
                        topLeft = Offset(inset, size.height - 2 * height),
                        size = Size(size.width - 2 * inset, height),
                        cornerRadius = CornerRadius(height / 2)
                    )
                }
                .selectable(selected, interactionSource = null, indication = null, role = Role.Tab, onClick = onClick)
                .padding(start = SidePadding, end = SidePadding, top = 7.dp, bottom = 9.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}
