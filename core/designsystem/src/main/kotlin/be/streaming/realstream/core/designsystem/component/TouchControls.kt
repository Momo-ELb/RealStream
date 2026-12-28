package be.streaming.realstream.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.R
import be.streaming.realstream.core.designsystem.theme.Blue
import be.streaming.realstream.core.designsystem.theme.BrightBlue
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.designsystem.theme.Night
import be.streaming.realstream.core.designsystem.theme.Slate

/** Bouton qu'on touche. [main] : ce qu'on est venu faire, en blanc ; les autres sont en ardoise. */
@Composable
fun TouchButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    main: Boolean = false,
    enabled: Boolean = true
) {
    val color = if (main) Night else Color.White
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(if (main) Color.White else Slate)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
    ) {
        if (icon != null) Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (main) FontWeight.SemiBold else FontWeight.Medium),
            color = color,
            textAlign = TextAlign.Center
        )
    }
}

/** Annonce posée en haut de l'écran : quelque chose de nouveau attend. Son icône est bleue. */
@Composable
fun TouchPill(text: String, @DrawableRes icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(Slate)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(start = 14.dp, end = 17.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = BrightBlue, modifier = Modifier.size(20.dp))
        Text(text, color = Color.White, overflow = TextOverflow.Ellipsis, maxLines = 1, style = MaterialTheme.typography.labelMedium)
    }
}

/**
 * Filtre posé au-dessus d'une liste : blanc quand il s'applique.
 *
 * @param icon dessinée après le texte : ce qu'on ouvre en le touchant ; sans elle, le toucher suffit à le mettre ou à le retirer
 */
@Composable
fun TouchChip(text: String, isOn: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null) {
    val color = if (isOn) Night else Color.White
    val action = when (icon) {
        null -> Modifier.toggleable(isOn, role = Role.Checkbox) { onClick() }
        else -> Modifier.clickable(role = Role.Button, onClick = onClick)
    }
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(if (isOn) Color.White else Slate)
            .then(action)
            .heightIn(min = 48.dp)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (isOn && icon == null) Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Text(text, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
        if (icon != null) Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
    }
}

/** Fond d'un [TouchIconButton] posé sur une image. */
val ImageVeil = Night.copy(alpha = 0.6f)

/** Bouton rond qui ne montre qu'une icône ; [description] est lue par TalkBack. */
@Composable
fun TouchIconButton(
    @DrawableRes icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    background: Color = Color.Transparent,
    size: Dp = 48.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(painterResource(icon), contentDescription = description, tint = Color.White, modifier = Modifier.size(24.dp))
    }
}

/** Onglet : son trait bleu dit qu'on y est. */
@Composable
fun TouchTab(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color.White else Mist,
            maxLines = 1,
            modifier = Modifier.drawBehind {
                if (!selected) return@drawBehind
                val thickness = 3.dp.toPx()
                drawRoundRect(Blue, Offset(0f, size.height + 4.dp.toPx()), Size(size.width, thickness), CornerRadius(thickness / 2))
            }
        )
    }
}

/**
 * Ligne d'une liste qu'on touche ; [note] est écrite dessous.
 *
 * @param selected pour un choix : la ligne en cours est cochée, et TalkBack le dit ; null pour une action
 * @param end écrit au bout de la ligne
 */
@Composable
fun TouchListItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    note: String? = null,
    selected: Boolean? = null,
    end: String? = null
) {
    TouchRow(
        modifier = modifier,
        isLit = selected == true,
        action = when (selected) {
            null -> Modifier.clickable(role = Role.Button, onClick = onClick)
            else -> Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)
        }
    ) {
        when {
            icon != null -> Icon(painterResource(icon), contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            selected != null -> CheckMark(selected)
        }
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.labelLarge, color = Color.White)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = Mist)
        }
        if (end != null) Text(end, style = MaterialTheme.typography.bodySmall, color = Mist)
    }
}

/** Réglage qu'on active ou non en le touchant, marqué d'une coche. */
@Composable
fun TouchToggleItem(text: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) =
    TouchRow(modifier, isLit = false, Modifier.toggleable(checked, role = Role.Checkbox, onValueChange = onChange)) {
        CheckMark(checked)
        Text(text, Modifier.weight(1f), Color.White, style = MaterialTheme.typography.labelLarge)
    }

@Composable
private fun TouchRow(modifier: Modifier, isLit: Boolean, action: Modifier, content: @Composable RowScope.() -> Unit) = Row(
    modifier = modifier
        .fillMaxWidth()
        .clip(MaterialTheme.shapes.large)
        .then(if (isLit) Modifier.background(Slate) else Modifier)
        .then(action)
        .heightIn(min = 54.dp)
        .padding(horizontal = 14.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    content = content
)

/** Les textes restent alignés, coche ou pas. */
@Composable
private fun CheckMark(isVisible: Boolean) = Box(Modifier.size(20.dp)) {
    if (isVisible) Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = Color.White)
}
