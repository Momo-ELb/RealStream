@file:OptIn(UnstableApi::class)

package be.streaming.realstream.feature.player

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import androidx.annotation.IdRes
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.media3.ui.R as MediaR

/** Ce que montrent les boutons du lecteur. */
internal data class PlayerControls(
    val title: String,
    val hasPreviousEpisode: Boolean,
    val hasNextEpisode: Boolean,
    val hasSubtitles: Boolean,
    val subtitlesOn: Boolean,
    val soundOff: Boolean
)

/** Ce que font les boutons du lecteur. */
internal class PlayerActions(
    val restart: () -> Unit,
    val previousEpisode: () -> Unit,
    val nextEpisode: () -> Unit,
    val showTracks: (TrackPanelTarget) -> Unit,
    val onControlsVisibility: (Boolean) -> Unit
)

/**
 * L'image et les commandes de player_controller.xml.
 *
 * @param keepScreenOn vrai pendant la lecture : sans cela, l'économiseur d'écran du téléviseur démarre au milieu du film
 */
@Composable
internal fun VideoView(
    player: Player,
    controls: PlayerControls,
    actions: PlayerActions,
    keepScreenOn: Boolean,
    modifier: Modifier = Modifier
) {
    AndroidView(
        factory = { context ->
            (LayoutInflater.from(context).inflate(R.layout.player_view, null) as TvPlayerView).apply {
                this.player = player
                setControllerVisibilityListener(
                    PlayerView.ControllerVisibilityListener {
                        actions.onControlsVisibility(it == View.VISIBLE)
                        // Le bouton qui avait le focus vient d'être masqué : sans cela, la touche suivante est perdue.
                        if (!hasFocus()) requestFocus()
                    }
                )
                requestFocus()
            }
        },
        update = { view ->
            view.keepScreenOn = keepScreenOn
            view.show(controls, actions)
        },
        onRelease = { it.player = null }, // chaque épisode a sa vue : l'ancienne n'écoute plus le lecteur
        modifier = modifier
    )
}

private fun TvPlayerView.show(controls: PlayerControls, actions: PlayerActions) {
    findViewById<TextView>(R.id.tv_title).text = controls.title
    findViewById<ImageButton>(R.id.btn_subtitle).setImageResource(
        if (controls.subtitlesOn) MediaR.drawable.exo_ic_subtitle_on else MediaR.drawable.exo_ic_subtitle_off
    )
    button(R.id.btn_restart, onClick = actions.restart)
    button(R.id.btn_audio, dimmed = controls.soundOff) { actions.showTracks(TrackPanelTarget.AUDIO) }
    button(R.id.btn_subtitle, visible = controls.hasSubtitles) { actions.showTracks(TrackPanelTarget.SUBTITLE) }
    button(R.id.btn_prev_ep, visible = controls.hasPreviousEpisode, onClick = actions.previousEpisode)
    button(R.id.btn_next_ep, visible = controls.hasNextEpisode, onClick = actions.nextEpisode)
    onShowTracks = { actions.showTracks(if (controls.hasSubtitles) TrackPanelTarget.SUBTITLE else TrackPanelTarget.AUDIO) }
}

private fun View.button(@IdRes id: Int, visible: Boolean = true, dimmed: Boolean = false, onClick: () -> Unit) {
    findViewById<ImageButton>(id).apply {
        visibility = if (visible) View.VISIBLE else View.GONE
        imageTintList = ColorStateList.valueOf(if (dimmed) Color.GRAY else Color.WHITE)
        setOnClickListener { onClick() }
    }
}
