package be.streaming.realstream.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.theme.Blue
import be.streaming.realstream.core.designsystem.theme.BrightBlue
import be.streaming.realstream.core.designsystem.theme.Night
import be.streaming.realstream.core.designsystem.theme.Slate

/** Bouton de la télécommande : ardoise au repos, blanc avec les traits du logo quand il a le focus. */
@Composable
fun TvButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true
) {
    var focused by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalContentColor provides if (focused) Night else Color.White) {
        Row(
            modifier = modifier
                .onFocusChanged { focused = it.isFocused }
                .edgeFocus(focused)
                .background(if (focused) Color.White else Slate, CircleShape)
                .clickable(interactionSource = null, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
                .heightIn(min = 42.dp)
                .padding(start = 23.dp, end = 21.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            if (icon != null) Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(17.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Comme [TvButton], quand l'icône suffit ; [description] est lue par TalkBack. */
@Composable
fun TvRoundButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .background(if (focused) Color.White else Slate, CircleShape)
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .size(42.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(painterResource(icon), contentDescription = description, tint = if (focused) Night else Color.White, modifier = Modifier.size(18.dp))
    }
}

/**
 * Petit bouton posé à côté d'onglets.
 *
 * @param isNews quelque chose de nouveau attend : son icône est bleue
 */
@Composable
fun TvPill(text: String, @DrawableRes icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier, isNews: Boolean = false) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .background(if (focused) Color.White else Slate, CircleShape)
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .height(38.dp)
            .padding(start = 14.dp, end = 17.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val color = if (focused) Night else Color.White
        val iconColor = if (!isNews) color else if (focused) Blue else BrightBlue
        Icon(painterResource(icon), contentDescription = null, tint = iconColor, modifier = Modifier.size(18.dp))
        Text(text, color = color, overflow = TextOverflow.Ellipsis, maxLines = 1, style = MaterialTheme.typography.labelLarge)
    }
}

/** Bouton rond qui ne montre qu'une icône ; [description] est lue par TalkBack. */
@Composable
fun TvIconButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .background(if (focused) Color.White else Color.Transparent, CircleShape)
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .size(38.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = description,
            tint = if (focused) Night else LocalContentColor.current,
            modifier = Modifier.size(19.dp)
        )
    }
}
