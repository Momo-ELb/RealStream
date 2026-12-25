package be.streaming.realstream.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.R

/** Ce qui n'a pas marché et que faire. La première action a le focus : un appui sur OK suffit. */
@Composable
fun ErrorScreen(
    message: String,
    modifier: Modifier = Modifier,
    onPrimaryAction: (() -> Unit)? = null,
    primaryActionLabel: String = stringResource(R.string.error_retry),
    onSecondaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String = stringResource(R.string.error_back)
) {
    val firstAction = remember { FocusRequester() }
    val hasAction = onPrimaryAction != null || onSecondaryAction != null
    LaunchedEffect(hasAction) { if (hasAction) firstAction.requestFocus() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "⚠",
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.error
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .widthIn(max = 600.dp)
                .semantics { liveRegion = LiveRegionMode.Assertive } // TalkBack lit l'erreur, pas seulement le bouton
        )
        if (hasAction) {
            Spacer(modifier = Modifier.height(32.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (onPrimaryAction != null) {
                    PrimaryButton(
                        text = primaryActionLabel,
                        onClick = onPrimaryAction,
                        modifier = Modifier.focusRequester(firstAction)
                    )
                }
                if (onSecondaryAction != null) {
                    SecondaryButton(
                        text = secondaryActionLabel,
                        onClick = onSecondaryAction,
                        modifier = if (onPrimaryAction == null) Modifier.focusRequester(firstAction) else Modifier
                    )
                }
            }
        }
    }
}
