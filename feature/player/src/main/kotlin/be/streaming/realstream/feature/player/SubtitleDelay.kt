@file:OptIn(UnstableApi::class)

package be.streaming.realstream.feature.player

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer

private const val STEP_MS = 250L
private const val HELD_STEP_MS = 1_000L
private const val HELD_KEY_REPEATS = 8

/** Au-delà, ce ne sont pas les bons sous-titres. */
private const val LONGEST_DELAY_MS = 120_000L

/** Décalage des sous-titres : réglé par l'écran, lu par ExoPlayer sur son propre fil. */
internal class SubtitleDelay {
    @Volatile
    var ms = 0L

    fun applyTo(texts: Renderer): Renderer = DelayedTexts(texts, this)
}

/** Montre les sous-titres plus tard que ne le dit le fichier, ou plus tôt : on leur donne l'heure d'il y a un instant, ou celle d'après. */
private class DelayedTexts(texts: Renderer, private val delay: SubtitleDelay) : ForwardingRenderer(texts) {
    override fun render(positionUs: Long, elapsedRealtimeUs: Long) = super.render(positionUs - delay.ms * 1_000, elapsedRealtimeUs)
}

/**
 * Décalage suivant, un cran plus tôt ou plus tard.
 *
 * @param direction -1 pour plus tôt, 1 pour plus tard
 * @param repeatCount bouton gardé enfoncé, on va plus vite
 */
internal fun nextDelay(delayMs: Long, direction: Int, repeatCount: Int): Long {
    val step = if (repeatCount < HELD_KEY_REPEATS) STEP_MS else HELD_STEP_MS
    return (delayMs + direction * step).coerceIn(-LONGEST_DELAY_MS, LONGEST_DELAY_MS)
}
