package be.streaming.realstream.core.designsystem.component

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.theme.Night
import be.streaming.realstream.core.designsystem.theme.Slate
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade

/** Largeurs proposées par TMDB : la plus proche de ce qu'on affiche, l'image arrive plus vite et tient en mémoire. */
enum class ImageWidth(internal val path: String) { W342("w342"), W500("w500"), W780("w780"), W1280("w1280") }

private val TMDB_WIDTH = Regex("/w\\d+/")

/** Image de TMDB à la largeur [width]. */
fun String.atWidth(width: ImageWidth): String = replaceFirst(TMDB_WIDTH, "/${width.path}/")

/** Image d'un titre, coins arrondis. Tant qu'il n'y en a pas (TMDB muet, hors ligne), [fallback] la remplace. */
@Composable
fun TitleImage(
    url: String?,
    modifier: Modifier = Modifier,
    fallback: @Composable BoxScope.() -> Unit = {},
    overlay: @Composable BoxScope.() -> Unit = {}
) {
    var failed by remember(url) { mutableStateOf(false) }
    Box(modifier.clip(imageShape()).background(Slate)) {
        if (url == null || failed) {
            fallback()
        } else {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(url).crossfade(300).build(),
                contentDescription = null, // le titre est lu avec la carte
                contentScale = ContentScale.Crop,
                onError = { failed = true },
                modifier = Modifier.fillMaxSize()
            )
        }
        overlay()
    }
}

/** Carte d'un titre sans affiche : son nom en haut, puis [footer] en bas. */
@Composable
fun BoxScope.NameInsteadOfPoster(name: String, footer: @Composable ColumnScope.() -> Unit = {}) {
    Column(Modifier.matchParentSize().padding(11.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Column(content = footer)
    }
}

/**
 * Image en haut d'une page qu'on fait défiler : assombrie sous l'heure et la batterie, puis fondue dans la nuit, où commence le
 * texte. Sans image, une lueur ardoise garde la place.
 *
 * @param fadesAtEnd vrai quand autre chose est affiché à côté : l'image s'y fond aussi
 */
@Composable
fun TopImage(url: String?, modifier: Modifier = Modifier, fadesAtEnd: Boolean = false) {
    val veil = modifier.background(Slate).drawWithContent {
        drawContent()
        val clear = Night.copy(alpha = 0f)
        drawRect(
            Brush.verticalGradient(
                0f to Night.copy(alpha = 0.7f), 0.26f to clear, 0.4f to clear, 0.75f to Night.copy(alpha = 0.72f), 1f to Night,
                endY = size.height
            ),
            // Un pixel de plus : selon la densité de l'écran, la dernière ligne de l'image resterait claire
            size = size.copy(height = size.height + 1f)
        )
        if (fadesAtEnd) {
            val sides = listOf(clear, clear, Night)
            drawRect(Brush.horizontalGradient(if (layoutDirection == LayoutDirection.Ltr) sides else sides.reversed()))
        }
    }
    Box(veil) {
        if (url != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(url).crossfade(400).build(),
                contentDescription = null, // le titre est écrit dessous
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Décor derrière un titre : l'image remplit le bord droit et se fond dans la nuit à gauche et en bas, là où sont les textes.
 * Changer d'[url] fond l'une dans l'autre.
 */
@Composable
fun Backdrop(url: String?, modifier: Modifier = Modifier) {
    Crossfade(url, modifier.fadedIntoNight(), animationSpec = tween(400), label = "décor") { shown ->
        if (shown != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(shown).crossfade(400).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(Modifier.fillMaxSize())
        }
    }
}

private fun Modifier.fadedIntoNight() = drawWithContent {
    drawContent()
    val clear = Night.copy(alpha = 0f)
    val fromStart = arrayOf(0f to Night, 0.03f to Night, 0.28f to Night.copy(alpha = 0.86f), 0.76f to clear, 1f to clear)
    val stops = if (layoutDirection == LayoutDirection.Ltr) fromStart else fromStart.map { (at, color) -> 1f - at to color }.reversed().toTypedArray()
    drawRect(Brush.horizontalGradient(*stops))
    drawRect(Brush.verticalGradient(0f to Night.copy(alpha = 0.72f), 0.23f to clear, 0.45f to clear, 0.98f to Night, 1f to Night))
}

/** Assombrit le bas d'une image pour qu'un texte blanc s'y lise. */
fun Modifier.darkBottom(): Modifier = drawWithContent {
    drawRect(Brush.verticalGradient(0.26f to Color.Transparent, 0.62f to Night.copy(alpha = 0.55f), 1f to Night.copy(alpha = 0.96f)))
    drawContent()
}
