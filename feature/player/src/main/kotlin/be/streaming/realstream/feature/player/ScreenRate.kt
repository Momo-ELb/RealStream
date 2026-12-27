package be.streaming.realstream.feature.player

import android.app.Activity
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt

/** Le temps de charger quelques secondes d'un film très lourd ; ensuite, on le lit tel quel. */
private const val MEASURE_TIMEOUT_MS = 6_000L
private const val SWITCH_TIMEOUT_MS = 3_000L

/** L'écran reste noir encore un peu après avoir changé : la vidéo attend, pour qu'on n'en perde rien. */
private const val SETTLE_MS = 1_500L

/** 59,94 images par seconde sur un écran à 60 : une image de trop toutes les 17 secondes, que personne ne voit. */
private const val CLOSE_ENOUGH = 0.0015f

/** À l'arrondi près, le même nombre. */
private const val EXACT = 0.0003f

/** Un des modes de l'écran ; [rate] est son nombre d'images par seconde. */
internal data class ScreenMode(val id: Int, val width: Int, val height: Int, val rate: Float)

/**
 * Mode dans lequel l'écran montre chaque image du film aussi longtemps que les autres. Un film a 24 images par seconde : à 60, l'écran
 * en montre une deux fois et la suivante trois, et un mouvement de caméra saccade.
 *
 * @return null si l'écran convient déjà, ou s'il n'a pas mieux dans la même définition
 */
internal fun screenModeFor(frameRate: Float, current: ScreenMode, modes: List<ScreenMode>): ScreenMode? {
    if (gap(frameRate, current.rate) <= CLOSE_ENOUGH) return null
    return modes
        .filter { it.width == current.width && it.height == current.height && gap(frameRate, it.rate) <= CLOSE_ENOUGH }
        // Exactement la cadence du film d'abord ; puis la plus rapide, où les menus restent fluides
        .minWithOrNull(compareBy({ gap(frameRate, it.rate) > EXACT }, { -it.rate }))
}

/** De combien [screenRate] s'écarte du multiple de [frameRate] le plus proche. */
private fun gap(frameRate: Float, screenRate: Float): Float {
    val times = (screenRate / frameRate).roundToInt().coerceAtLeast(1)
    return abs(screenRate / (times * frameRate) - 1f)
}

/** Fait suivre à l'écran du téléviseur la cadence de la vidéo. */
internal class ScreenRate(private val activity: Activity) {

    private val display: Display? get() = activity.window.decorView.display
    private val displays: DisplayManager get() = activity.getSystemService(DisplayManager::class.java)

    /** Attend de connaître la cadence de la vidéo, puis que l'écran l'ait prise. Rend la main tout de suite s'il n'a rien à changer. */
    suspend fun follow(meter: FrameRateMeter) {
        val display = display ?: return
        val modes = display.supportedModes.map { it.toScreenMode() }
        val current = display.mode.toScreenMode()
        val hasChoice = modes.any { it.width == current.width && it.height == current.height && it.id != current.id }
        if (!hasChoice || isForbidden()) return
        val frameRate = withTimeoutOrNull(MEASURE_TIMEOUT_MS) { meter.await() } ?: return
        val mode = screenModeFor(frameRate, current, modes) ?: return
        ask(mode.id)
        if (withTimeoutOrNull(SWITCH_TIMEOUT_MS) { awaitMode(display, mode.id) } != null) delay(SETTLE_MS)
    }

    /** Rend à l'écran sa cadence habituelle. */
    fun release() = ask(0)

    private fun ask(modeId: Int) {
        val window = activity.window
        if (window.attributes.preferredDisplayModeId == modeId) return
        window.attributes = window.attributes.apply { preferredDisplayModeId = modeId }
    }

    /** Dans les réglages d'Android 12 et des suivants, « Faire correspondre la fréquence d'images » peut être sur « Jamais ». */
    private fun isForbidden(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        displays.matchContentFrameRateUserPreference == DisplayManager.MATCH_CONTENT_FRAMERATE_NEVER

    private suspend fun awaitMode(display: Display, modeId: Int) = suspendCancellableCoroutine { waiting ->
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                if (display.mode.modeId != modeId || !waiting.isActive) return
                displays.unregisterDisplayListener(this)
                waiting.resume(Unit)
            }
        }
        displays.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        waiting.invokeOnCancellation { displays.unregisterDisplayListener(listener) }
        listener.onDisplayChanged(display.displayId) // il a pu changer avant qu'on l'écoute
    }

    private fun Display.Mode.toScreenMode() = ScreenMode(modeId, physicalWidth, physicalHeight, refreshRate)
}
