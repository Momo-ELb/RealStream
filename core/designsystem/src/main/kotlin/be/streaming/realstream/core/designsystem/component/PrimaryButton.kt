package be.streaming.realstream.core.designsystem.component

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.focus.tvFocus
import be.streaming.realstream.core.designsystem.theme.OnPrimaryFocused
import be.streaming.realstream.core.designsystem.theme.PrimaryFocused
import be.streaming.realstream.core.designsystem.theme.SecondaryFocused

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = ButtonDefaults.shape
    Button(
        onClick = onClick,
        modifier = modifier.tvFocus(interactionSource, shape = shape),
        enabled = enabled,
        interactionSource = interactionSource,
        shape = shape,
        contentPadding = PaddingValues(horizontal = 32.dp, vertical = 16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isFocused) PrimaryFocused else MaterialTheme.colorScheme.primary,
            contentColor = if (isFocused) OnPrimaryFocused else MaterialTheme.colorScheme.onPrimary
        )
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun PrimaryIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = ButtonDefaults.shape
    Button(
        onClick = onClick,
        modifier = modifier.tvFocus(interactionSource, shape = shape),
        enabled = enabled,
        interactionSource = interactionSource,
        shape = shape,
        contentPadding = PaddingValues(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isFocused) PrimaryFocused else MaterialTheme.colorScheme.primary,
            contentColor = if (isFocused) OnPrimaryFocused else MaterialTheme.colorScheme.onPrimary
        )
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription)
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = ButtonDefaults.shape
    Button(
        onClick = onClick,
        modifier = modifier.tvFocus(interactionSource, shape = shape),
        enabled = enabled,
        interactionSource = interactionSource,
        shape = shape,
        contentPadding = PaddingValues(horizontal = 32.dp, vertical = 16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isFocused) SecondaryFocused else MaterialTheme.colorScheme.secondary,
            contentColor = MaterialTheme.colorScheme.onSecondary
        )
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}
