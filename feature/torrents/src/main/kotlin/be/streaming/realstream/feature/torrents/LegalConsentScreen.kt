package be.streaming.realstream.feature.torrents

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun parseStyledText(text: String, redColor: androidx.compose.ui.graphics.Color): AnnotatedString =
    buildAnnotatedString {
        var remaining = text
        while (remaining.isNotEmpty()) {
            val start = remaining.indexOf("{red}")
            if (start == -1) { append(remaining); break }
            append(remaining.substring(0, start))
            remaining = remaining.substring(start + 5)
            val end = remaining.indexOf("{/red}")
            if (end == -1) { withStyle(SpanStyle(color = redColor)) { append(remaining) }; break }
            withStyle(SpanStyle(color = redColor)) { append(remaining.substring(0, end)) }
            remaining = remaining.substring(end + 6)
        }
    }

private const val SCROLL_STEP = 320f

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LegalConsentScreen(onAccepted: () -> Unit) {
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()
    var isChecked by remember { mutableStateOf(false) }
    var timerSeconds by remember { mutableIntStateOf(5) }

    val scrollFocus = remember { FocusRequester() }
    val checkboxFocus = remember { FocusRequester() }
    val scrollInteractionSource = remember { MutableInteractionSource() }

    val reachedBottom by remember {
        derivedStateOf {
            scrollState.maxValue > 0 && scrollState.value >= scrollState.maxValue - 8
        }
    }

    // Initial focus goes to the scroll area, not the checkbox
    LaunchedEffect(Unit) { scrollFocus.requestFocus() }

    // Countdown starts only once user has scrolled to the bottom
    LaunchedEffect(reachedBottom) {
        if (reachedBottom && timerSeconds > 0) {
            while (timerSeconds > 0) {
                delay(1_000L)
                timerSeconds--
            }
        }
    }

    val canAccept = reachedBottom && timerSeconds == 0 && isChecked

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                modifier = Modifier
                    .widthIn(max = 900.dp)
                    .fillMaxSize()
                    .padding(horizontal = 48.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.consent_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.consent_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(16.dp))

                // Scrollable zone — captures D-pad to scroll manually
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .focusRequester(scrollFocus)
                        .clickable(
                            interactionSource = scrollInteractionSource,
                            indication = null,
                            onClick = {}
                        )
                        .onKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                            when (event.key) {
                                Key.DirectionDown -> {
                                    if (reachedBottom) {
                                        // Bottom reached: hand focus to checkbox
                                        checkboxFocus.requestFocus()
                                    } else {
                                        coroutineScope.launch { scrollState.scrollBy(SCROLL_STEP) }
                                    }
                                    true
                                }
                                Key.DirectionUp -> {
                                    coroutineScope.launch { scrollState.scrollBy(-SCROLL_STEP) }
                                    true
                                }
                                else -> false
                            }
                        },
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.medium
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(scrollState)
                            .padding(24.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.consent_section_legal),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = parseStyledText(
                                stringResource(R.string.legal_content),
                                MaterialTheme.colorScheme.error
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(24.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(24.dp))
                        Text(
                            text = stringResource(R.string.consent_section_terms),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = parseStyledText(
                                stringResource(R.string.terms_content),
                                MaterialTheme.colorScheme.error
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Scroll hint — kept in layout at all times to avoid scroll feedback loop;
                // visually hidden via alpha once the bottom is reached.
                Text(
                    text = stringResource(R.string.consent_scroll_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.alpha(if (!reachedBottom) 1f else 0f)
                )
                Spacer(Modifier.height(8.dp))

                // Checkbox row — D-pad up sends focus back to the scroll area
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(checkboxFocus)
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                                scrollFocus.requestFocus()
                                true
                            } else false
                        }
                        // Toute la ligne est la case : TalkBack lit son texte avec l'état coché
                        .toggleable(value = isChecked, role = Role.Checkbox, onValueChange = { isChecked = it })
                        .heightIn(min = 48.dp)
                ) {
                    Checkbox(
                        checked = isChecked,
                        onCheckedChange = null,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = stringResource(R.string.consent_checkbox),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Spacer(Modifier.height(16.dp))

                val buttonLabel = when {
                    !reachedBottom -> stringResource(R.string.consent_scroll_hint)
                    timerSeconds > 0 -> stringResource(R.string.consent_button_countdown, timerSeconds)
                    else -> stringResource(R.string.consent_button_accept)
                }

                Button(
                    onClick = { if (canAccept) onAccepted() },
                    enabled = canAccept,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text(
                        text = buttonLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
