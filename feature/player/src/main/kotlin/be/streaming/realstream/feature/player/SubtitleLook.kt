@file:OptIn(UnstableApi::class)

package be.streaming.realstream.feature.player

import android.graphics.Color
import android.view.accessibility.CaptioningManager
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import be.streaming.realstream.core.domain.model.SubtitleBackground
import be.streaming.realstream.core.domain.model.SubtitleSize
import be.streaming.realstream.core.domain.model.SubtitleStyle

private const val HALF_BLACK = 0x80000000.toInt()

/** Part de l'image qu'un panneau peut prendre : au-delà, une phrase n'aurait plus la place de s'écrire à côté. */
private const val WIDEST_PANEL = 0.6f

/**
 * Où se posent les sous-titres.
 *
 * @property bottom place laissée dessous, en part de la hauteur
 * @property panel panneau ouvert, qui prend un côté de l'image : ils se centrent sur ce qui en reste
 */
internal data class SubtitlePlace(val bottom: Float, val panel: PlayerPanel?)

/** @param panelWidth largeur du panneau ouvert, en pixels */
internal fun SubtitleView.show(style: SubtitleStyle, bottom: Float, panelWidth: Int) {
    setBottomPaddingFraction(bottom)
    setPaddingRelative(0, 0, panelWidth.takeIf { it < resources.displayMetrics.widthPixels * WIDEST_PANEL } ?: 0, 0)
    // Un fichier peut donner sa taille à chaque phrase ; une taille choisie passe avant
    setApplyEmbeddedFontSizes(style.size == SubtitleSize.NORMAL)
    setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * systemScale() * style.size.factor)
    when (val background = style.background) {
        null -> setUserDefaultStyle()
        else -> setStyle(captionStyle(background))
    }
}

/** Taille demandée dans les réglages d'accessibilité d'Android. */
private fun SubtitleView.systemScale(): Float =
    context.getSystemService(CaptioningManager::class.java)?.takeIf { it.isEnabled }?.fontScale ?: 1f

/** Sans fond, un contour noir : du blanc ne se lirait pas sur la neige. */
private fun captionStyle(background: SubtitleBackground): CaptionStyleCompat {
    val color = when (background) {
        SubtitleBackground.NONE -> Color.TRANSPARENT
        SubtitleBackground.LIGHT -> HALF_BLACK
        SubtitleBackground.BLACK -> Color.BLACK
    }
    val edge = if (background == SubtitleBackground.NONE) CaptionStyleCompat.EDGE_TYPE_OUTLINE else CaptionStyleCompat.EDGE_TYPE_NONE
    return CaptionStyleCompat(Color.WHITE, color, Color.TRANSPARENT, edge, Color.BLACK, /* typeface = */ null)
}
