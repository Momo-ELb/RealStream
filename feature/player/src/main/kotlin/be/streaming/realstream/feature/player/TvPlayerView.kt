@file:OptIn(UnstableApi::class)

package be.streaming.realstream.feature.player

import android.content.Context
import android.util.AttributeSet
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.ui.DefaultTimeBar
import androidx.media3.ui.PlayerView
import androidx.media3.ui.R as MediaR

private const val HELD_KEY_REPEATS = 10
private const val HELD_SEEK_STEP_MS = 30_000L

internal enum class RemoteAction { PLAY_PAUSE, SEEK, SHOW_TRACKS }

/**
 * Ce que fait la touche [keyCode] (ADR-004), ou null si PlayerView s'en charge. Tant que les boutons sont masqués, la
 * télécommande agit sur la lecture ; une fois affichés, elle va de l'un à l'autre. La barre de progression garde ←, → et OK.
 */
internal fun remoteAction(keyCode: Int, buttonsVisible: Boolean, onTimeBar: Boolean): RemoteAction? = when (keyCode) {
    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
        RemoteAction.PLAY_PAUSE.takeIf { !buttonsVisible || onTimeBar }
    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT ->
        RemoteAction.SEEK.takeIf { !buttonsVisible || onTimeBar }
    KeyEvent.KEYCODE_DPAD_DOWN ->
        RemoteAction.SHOW_TRACKS.takeIf { !buttonsVisible }
    else -> null
}

/** Une touche gardée enfoncée avance plus vite, pour traverser un film en quelques secondes. */
internal fun seekStepMs(repeatCount: Int): Long = if (repeatCount < HELD_KEY_REPEATS) SEEK_STEP_MS else HELD_SEEK_STEP_MS

/** PlayerView piloté à la télécommande, voir [remoteAction]. */
internal class TvPlayerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : PlayerView(context, attrs) {

    /** L'utilisateur demande les pistes (↓). */
    var onShowTracks: () -> Unit = {}

    private val timeBar: DefaultTimeBar = findViewById(MediaR.id.exo_progress)

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val action = remoteAction(event.keyCode, isControllerFullyVisible, timeBar.isFocused)
            ?: return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN) perform(action, event)
        return true
    }

    private fun perform(action: RemoteAction, event: KeyEvent) {
        when (action) {
            // La barre prend la première touche ← ou → comme les suivantes ; elle déplace la lecture 1 s après la dernière.
            RemoteAction.SEEK -> {
                showController()
                timeBar.requestFocus()
                timeBar.setKeyTimeIncrement(seekStepMs(event.repeatCount))
                timeBar.dispatchKeyEvent(event)
            }
            // Pendant un déplacement, OK le valide tout de suite.
            RemoteAction.PLAY_PAUSE -> {
                val seekConfirmed = timeBar.isFocused && timeBar.dispatchKeyEvent(event)
                if (!seekConfirmed && event.repeatCount == 0) Util.handlePlayPauseButtonAction(player)
            }
            RemoteAction.SHOW_TRACKS -> if (event.repeatCount == 0) onShowTracks()
        }
    }
}
