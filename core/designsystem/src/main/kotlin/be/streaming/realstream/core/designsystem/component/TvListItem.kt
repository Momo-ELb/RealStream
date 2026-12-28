package be.streaming.realstream.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.R
import be.streaming.realstream.core.designsystem.theme.Night

/** Ligne d'un menu ou d'une liste ; [note] est écrite au bout. */
@Composable
fun TvListItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    note: String? = null
) {
    ListRow(
        modifier = modifier,
        action = Modifier.clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
    ) {
        if (icon != null) Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
        Label(text, note)
    }
}

/** Choix d'une liste où un seul est retenu, marqué d'une coche. */
@Composable
fun TvChoiceItem(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null
) {
    ListRow(
        modifier = modifier,
        action = Modifier.selectable(selected, interactionSource = null, indication = null, role = Role.RadioButton, onClick = onClick)
    ) {
        CheckMark(selected)
        Label(text, note)
    }
}

/** Réglage qu'on active ou non, marqué d'une coche. */
@Composable
fun TvToggleItem(text: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, note: String? = null) {
    ListRow(
        modifier = modifier,
        action = Modifier.toggleable(checked, interactionSource = null, indication = null, role = Role.Checkbox, onValueChange = onChange)
    ) {
        CheckMark(checked)
        Label(text, note)
    }
}

/** Les textes restent alignés, coche ou pas. */
@Composable
private fun CheckMark(isVisible: Boolean) {
    if (isVisible) Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(18.dp))
    else Spacer(Modifier.size(18.dp))
}

@Composable
private fun ListRow(
    modifier: Modifier,
    action: Modifier,
    content: @Composable RowScope.() -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalContentColor provides if (focused) Night else Color.White) {
        Row(
            modifier = modifier
                .onFocusChanged { focused = it.isFocused }
                .edgeFocus(focused)
                .background(if (focused) Color.White else Color.Transparent, MaterialTheme.shapes.medium)
                .then(action)
                .fillMaxWidth()
                .heightIn(min = 42.dp)
                .padding(start = 23.dp, end = 16.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            content = content
        )
    }
}

@Composable
private fun RowScope.Label(text: String, note: String?) {
    Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
    if (note != null) {
        Text(note, style = MaterialTheme.typography.bodySmall, color = LocalContentColor.current.copy(alpha = 0.78f))
    }
}
