package be.streaming.realstream.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.streaming.realstream.core.designsystem.component.PictureChoice
import be.streaming.realstream.core.designsystem.component.TouchIconButton
import be.streaming.realstream.core.designsystem.device.LocalIsTelevision
import be.streaming.realstream.core.designsystem.text.appLocale
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.designsystem.theme.Night
import be.streaming.realstream.core.designsystem.theme.Slate
import be.streaming.realstream.core.domain.model.SubtitleBackground
import be.streaming.realstream.core.domain.model.SubtitleSize
import be.streaming.realstream.core.domain.model.SubtitleStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import kotlin.math.abs
import be.streaming.realstream.core.designsystem.R as DesignR

private const val MS_PER_SECOND = 1_000.0
private const val TOUCH_REPEAT_MS = 110L

/** Taille, fond et décalage des sous-titres : l'image montre le résultat tout de suite. */
@Composable
internal fun SubtitleSettings(
    playback: Playback,
    style: SubtitleStyle,
    onStyle: (SubtitleStyle) -> Unit,
    delayMs: Long,
    onDelay: (Long) -> Unit,
    focus: FocusRequester,
    onBack: () -> Unit
) {
    val locale = appLocale()
    val arePictures = remember(playback.tracks) { playback.tracks.subtitleTracks(locale).any { it.isSelected && it.isPicture } }
    Title(onBack)
    if (!arePictures) {
        Setting(stringResource(R.string.player_subtitles_size), sizeName(style.size))
        Side {
            SubtitleSize.entries.forEach { size ->
                PictureChoice(sizeName(size), size == style.size, { onStyle(style.copy(size = size)) }, choice(size == style.size, focus)) {
                    Letters("A", letterSize(size))
                }
            }
        }
        // Tant qu'on n'a rien choisi, Android met un fond noir
        val current = style.background ?: SubtitleBackground.BLACK
        Setting(stringResource(R.string.player_subtitles_background), backgroundName(current))
        Side {
            SubtitleBackground.entries.forEach { background ->
                PictureChoice(backgroundName(background), background == current, { onStyle(style.copy(background = background)) }, Modifier.weight(1f)) {
                    BackgroundSample(background)
                }
            }
        }
    }
    Setting(stringResource(R.string.player_subtitles_delay), delayText(delayMs))
    Side {
        val delay by rememberUpdatedState(delayMs)
        val first = if (arePictures) Modifier.focusRequester(focus) else Modifier
        HeldButton(stringResource(R.string.player_subtitles_earlier), first.weight(1f)) { onDelay(nextDelay(delay, direction = -1, it)) }
        HeldButton(stringResource(R.string.player_subtitles_later), Modifier.weight(1f)) { onDelay(nextDelay(delay, direction = 1, it)) }
    }
    PanelNote(stringResource(R.string.player_subtitles_delay_note))
    if (arePictures) PanelNote(stringResource(R.string.player_subtitles_pictures))
}

/** Au doigt, la flèche ramène aux langues ; sur un téléviseur, c'est la touche Retour. */
@Composable
private fun Title(onBack: () -> Unit) {
    val title = stringResource(R.string.player_subtitles_adjust_title)
    if (LocalIsTelevision.current) return Heading(title)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TouchIconButton(DesignR.drawable.ic_back, stringResource(DesignR.string.error_back), onBack)
        Text(title, Modifier.padding(start = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall)
    }
}

/** Nom d'un réglage, et où il en est. */
@Composable
private fun Setting(name: String, value: String) {
    val isTelevision = LocalIsTelevision.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = if (isTelevision) 0.dp else 14.dp, top = if (isTelevision) 15.dp else 14.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(name, style = if (isTelevision) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium)
        Text(value, Modifier.weight(1f), Mist, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
    }
}

/** Des choix côte à côte. */
@Composable
private fun Side(content: @Composable RowScope.() -> Unit) = Row(
    modifier = Modifier.fillMaxWidth().padding(start = if (LocalIsTelevision.current) 0.dp else 14.dp),
    horizontalArrangement = Arrangement.spacedBy(7.dp),
    content = content
)

private fun RowScope.choice(isCurrent: Boolean, focus: FocusRequester): Modifier =
    Modifier.weight(1f).then(if (isCurrent) Modifier.focusRequester(focus) else Modifier)

@Composable
private fun sizeName(size: SubtitleSize): String = stringResource(
    when (size) {
        SubtitleSize.SMALL -> R.string.player_subtitles_size_small
        SubtitleSize.NORMAL -> R.string.player_subtitles_size_normal
        SubtitleSize.LARGE -> R.string.player_subtitles_size_large
        SubtitleSize.VERY_LARGE -> R.string.player_subtitles_size_very_large
    }
)

private fun letterSize(size: SubtitleSize): TextUnit = when (size) {
    SubtitleSize.SMALL -> 14.sp
    SubtitleSize.NORMAL -> 19.sp
    SubtitleSize.LARGE -> 25.sp
    SubtitleSize.VERY_LARGE -> 31.sp
}

@Composable
private fun backgroundName(background: SubtitleBackground): String = stringResource(
    when (background) {
        SubtitleBackground.NONE -> R.string.player_subtitles_background_none
        SubtitleBackground.LIGHT -> R.string.player_subtitles_background_light
        SubtitleBackground.BLACK -> R.string.player_subtitles_background_black
    }
)

/** Un dessin fait avec des lettres : le nom du choix dit déjà tout à TalkBack. */
@Composable
private fun Letters(text: String, size: TextUnit) =
    Text(text, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelLarge.copy(fontSize = size, lineHeight = size * 1.2f))

@Composable
private fun BackgroundSample(background: SubtitleBackground) {
    val color = when (background) {
        SubtitleBackground.NONE -> Color.Transparent
        SubtitleBackground.LIGHT -> Color.Black.copy(alpha = 0.5f)
        SubtitleBackground.BLACK -> Color.Black
    }
    val shadow = if (background == SubtitleBackground.NONE) Shadow(Color.Black, blurRadius = 7f) else null
    Text(
        text = "Aa",
        color = Color.White,
        style = MaterialTheme.typography.labelLarge.copy(shadow = shadow),
        modifier = Modifier.clearAndSetSemantics {}.background(color, RoundedCornerShape(3.dp)).padding(horizontal = 9.dp, vertical = 2.dp)
    )
}

/** « 0,5 s plus tard » */
@Composable
private fun delayText(delayMs: Long): String {
    if (delayMs == 0L) return stringResource(R.string.player_subtitles_delay_none)
    val seconds = NumberFormat.getInstance(appLocale()).format(abs(delayMs) / MS_PER_SECOND)
    return stringResource(if (delayMs > 0) R.string.player_subtitles_later_by else R.string.player_subtitles_earlier_by, seconds)
}

/**
 * Bouton qui agit dès qu'on appuie, et encore tant qu'on ne le lâche pas.
 *
 * @param onStep reçoit combien de fois il a déjà agi depuis qu'on appuie
 */
@Composable
private fun HeldButton(text: String, modifier: Modifier, onStep: (repeatCount: Int) -> Unit) {
    val isTelevision = LocalIsTelevision.current
    var focused by remember { mutableStateOf(false) }
    val isFocusShown = focused && isTelevision
    val step by rememberUpdatedState(onStep)
    val scope = rememberCoroutineScope()
    val press = if (isTelevision) {
        Modifier
            .onPreviewKeyEvent { event ->
                if (remoteAction(event.nativeKeyEvent.keyCode, onButtons = false) != RemoteAction.PLAY_PAUSE) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyDown) step(event.nativeKeyEvent.repeatCount)
                true
            }
            .clickable(interactionSource = null, indication = null, role = Role.Button) { step(0) }
    } else {
        Modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        val held = scope.launch {
                            delay(viewConfiguration.longPressTimeoutMillis)
                            var count = 0
                            while (true) {
                                step(count++)
                                delay(TOUCH_REPEAT_MS)
                            }
                        }
                        tryAwaitRelease()
                        held.cancel()
                    },
                    onLongPress = {}, // sans quoi, en relâchant, un appui long compterait aussi pour un appui court
                    onTap = { step(0) }
                )
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick {
                    step(0)
                    true
                }
            }
    }
    Box(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(CircleShape)
            .background(if (isFocusShown) Color.White else Slate)
            .then(press)
            .heightIn(min = if (isTelevision) 42.dp else 50.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (isFocusShown) Night else Color.White,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            textAlign = TextAlign.Center
        )
    }
}
