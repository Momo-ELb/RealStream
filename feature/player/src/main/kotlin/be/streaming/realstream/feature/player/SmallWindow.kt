@file:OptIn(UnstableApi::class)

package be.streaming.realstream.feature.player

import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntSize
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import kotlin.math.roundToInt

/** Android refuse une fenêtre plus allongée que 2,39, dans un sens ou dans l'autre : un film en 2,40 perd un cheveu. */
private val WINDOW_RATIOS = 0.42f..2.38f
private const val RATIO_PRECISION = 1_000

/** Petite fenêtre du système (picture-in-picture) : la vidéo continue au-dessus des autres apps. */
@Stable
internal class SmallWindow(private val activity: ComponentActivity, private val enter: () -> Unit) {
    var isOpen by mutableStateOf(activity.isInPictureInPictureMode)
        private set
    private val onChange = Consumer<PictureInPictureModeChangedInfo> { isOpen = it.isInPictureInPictureMode }

    fun open() = enter()

    fun startListening() = activity.addOnPictureInPictureModeChangedListener(onChange)

    fun stopListening() = activity.removeOnPictureInPictureModeChangedListener(onChange)
}

/** @return null si l'appareil n'a pas de petite fenêtre */
@Composable
internal fun rememberSmallWindow(playback: Playback): SmallWindow? {
    val activity = LocalActivity.current as? ComponentActivity
    val exists = activity?.packageManager?.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) == true
    return if (exists && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) rememberSmallWindow(activity, playback) else null
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
private fun rememberSmallWindow(activity: ComponentActivity, playback: Playback): SmallWindow {
    val window = remember(activity) {
        SmallWindow(activity) { activity.enterPictureInPictureMode(windowParams(playback.aspectRatio, opensAlone = playback.isPlaying)) }
    }
    DisposableEffect(window) {
        window.startListening()
        onDispose {
            window.stopListening()
            // Hors du lecteur, quitter l'app ne doit rien ouvrir
            activity.setPictureInPictureParams(windowParams(playback.aspectRatio, opensAlone = false))
        }
    }
    // Quitter l'app pendant la lecture suffit à l'ouvrir : le système s'en charge depuis Android 12
    val screen = LocalWindowInfo.current.containerSize
    DisposableEffect(window, playback.isPlaying, playback.aspectRatio, screen) {
        // Dans la petite fenêtre, l'écran mesuré est le sien : Android garde alors la place que l'image avait en grand
        val image = if (activity.isInPictureInPictureMode) null else imageBounds(screen, playback.aspectRatio)
        activity.setPictureInPictureParams(windowParams(playback.aspectRatio, opensAlone = playback.isPlaying, image))
        val onLeavingApp = Runnable { if (playback.isPlaying && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) window.open() }
        activity.addOnUserLeaveHintListener(onLeavingApp)
        onDispose { activity.removeOnUserLeaveHintListener(onLeavingApp) }
    }
    return window
}

/** Place de l'image, au milieu de l'écran et aussi grande que possible. */
private fun imageBounds(screen: IntSize, aspectRatio: Float): Rect {
    val width = minOf(screen.width, (screen.height * aspectRatio).roundToInt())
    val height = minOf(screen.height, (screen.width / aspectRatio).roundToInt())
    val left = (screen.width - width) / 2
    val top = (screen.height - height) / 2
    return Rect(left, top, left + width, top + height)
}

/** @param image d'où Android part pour rapetisser la vidéo ; sans elle, il montre l'icône de l'app pendant le trajet */
@RequiresApi(Build.VERSION_CODES.O)
private fun windowParams(aspectRatio: Float, opensAlone: Boolean, image: Rect? = null): PictureInPictureParams {
    val ratio = Rational((aspectRatio.coerceIn(WINDOW_RATIOS) * RATIO_PRECISION).toInt(), RATIO_PRECISION)
    val params = PictureInPictureParams.Builder().setAspectRatio(ratio)
    if (image != null) params.setSourceRectHint(image)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) params.setAutoEnterEnabled(opensAlone)
    return params.build()
}

/** La vidéo prend tout l'écran ; un glissement depuis le bord fait revenir un instant l'heure et les gestes du système. */
@Composable
internal fun HideSystemBars() {
    val activity = LocalActivity.current ?: return
    DisposableEffect(activity) {
        val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { bars.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

/**
 * Fait connaître la lecture au système tant qu'elle est à l'écran : les boutons d'un casque et ceux de la petite fenêtre agissent sur
 * elle. L'app quittée, un casque ne doit pas relancer un film qu'on ne voit pas.
 */
@Composable
internal fun ShareWithSystem(player: Player, nowPlaying: NowPlaying, viewModel: PlayerViewModel) {
    val context = LocalContext.current
    val shared = remember(player, viewModel) { SharedPlayer(player, viewModel::playPrevious, viewModel::playNext) }
    val hasPrevious = nowPlaying.previous != null
    val hasNext = nowPlaying.next != null
    LaunchedEffect(shared, hasPrevious, hasNext) { shared.setNeighbours(hasPrevious, hasNext) }
    LifecycleStartEffect(shared) {
        // Deux lecteurs peuvent se croiser pendant un changement d'écran, et deux sessions ne peuvent pas porter le même nom
        val session = MediaSession.Builder(context, shared).setId("realstream-${System.identityHashCode(player)}").build()
        onStopOrDispose { session.release() }
    }
}

/**
 * Le lecteur vu par le système. « Précédent » et « Suivant » changent d'épisode, comme sur une télécommande ; ExoPlayer, lui, ramènerait
 * la vidéo à son début, et on perdrait l'endroit où l'on en était.
 */
private class SharedPlayer(player: Player, private val playPrevious: () -> Unit, private val playNext: () -> Unit) : ForwardingPlayer(player) {
    private val listeners = mutableSetOf<Player.Listener>()
    private var hasPrevious = false
    private var hasNext = false

    /** Un bouton qui ne mènerait à rien est éteint. */
    fun setNeighbours(hasPrevious: Boolean, hasNext: Boolean) {
        this.hasPrevious = hasPrevious
        this.hasNext = hasNext
        listeners.toList().forEach { it.onAvailableCommandsChanged(getAvailableCommands()) }
    }

    override fun addListener(listener: Player.Listener) {
        listeners += listener
        super.addListener(listener)
    }

    override fun removeListener(listener: Player.Listener) {
        listeners -= listener
        super.removeListener(listener)
    }

    override fun getAvailableCommands(): Player.Commands = super.getAvailableCommands().buildUpon()
        .removeAll(
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM
        )
        .addIf(Player.COMMAND_SEEK_TO_PREVIOUS, hasPrevious)
        .addIf(Player.COMMAND_SEEK_TO_NEXT, hasNext)
        .build()

    override fun isCommandAvailable(command: Int): Boolean = getAvailableCommands().contains(command)

    override fun seekToPrevious() = playPrevious()

    override fun seekToNext() = playNext()

    /** « Lecture », une fois la vidéo finie : la suivante, plutôt que la même depuis le début. */
    override fun seekToDefaultPosition() = if (hasNext) playNext() else super.seekToDefaultPosition()
}
