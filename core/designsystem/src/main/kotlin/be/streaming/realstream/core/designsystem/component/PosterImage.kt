package be.streaming.realstream.core.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade

/**
 * Affiche un poster TMDB avec gestion des 3 états :
 * - Loading : skeleton shimmer (dégradé animé)
 * - Success : image avec crossfade 300ms
 * - Error / null URL : fallback placeholder navy avec filename centré
 *
 * @param posterUrl URL TMDB ou null si pas de match
 * @param fallbackText texte affiché en placeholder (typiquement le filename brut)
 */
@Composable
fun PosterImage(
    posterUrl: String?,
    fallbackText: String,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(8.dp)

    if (posterUrl == null) {
        FallbackPoster(text = fallbackText, modifier = modifier.clip(shape))
        return
    }

    val context = LocalContext.current
    val painter = rememberAsyncImagePainter(
        model = ImageRequest.Builder(context)
            .data(posterUrl)
            .crossfade(300)
            .build()
    )
    val state = painter.state

    Box(modifier = modifier.clip(shape)) {
        when (state) {
            is AsyncImagePainter.State.Loading ->
                Box(modifier = Modifier.fillMaxSize().skeletonShimmer(shape))
            is AsyncImagePainter.State.Error ->
                FallbackPoster(text = fallbackText, modifier = Modifier.fillMaxSize())
            else -> Unit
        }
        Image(
            painter = painter,
            contentDescription = fallbackText,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun FallbackPoster(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface)
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis
        )
    }
}
