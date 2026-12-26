package be.streaming.realstream.feature.player

import android.view.KeyEvent

private const val HELD_KEY_REPEATS = 10
private const val HELD_SEEK_STEP_MS = 30_000L

/** Ce que fait une touche de la télécommande pendant la lecture (ADR-004). */
internal enum class RemoteAction {
    PLAY_PAUSE, PLAY, PAUSE, BACKWARD, FORWARD, SHOW_TITLE, SHOW_BUTTONS, SHOW_LANGUAGES, PREVIOUS, NEXT, LEAVE
}

/**
 * @param onButtons vrai quand un bouton a le focus : les flèches et OK servent alors à passer de l'un à l'autre
 * @return null si la touche n'a pas de rôle ici
 */
internal fun remoteAction(keyCode: Int, onButtons: Boolean): RemoteAction? = when (keyCode) {
    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE ->
        RemoteAction.PLAY_PAUSE.takeIf { !onButtons }
    KeyEvent.KEYCODE_DPAD_LEFT -> RemoteAction.BACKWARD.takeIf { !onButtons }
    KeyEvent.KEYCODE_DPAD_RIGHT -> RemoteAction.FORWARD.takeIf { !onButtons }
    KeyEvent.KEYCODE_DPAD_UP -> RemoteAction.SHOW_TITLE
    KeyEvent.KEYCODE_DPAD_DOWN -> RemoteAction.SHOW_BUTTONS.takeIf { !onButtons }
    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> RemoteAction.PLAY_PAUSE
    KeyEvent.KEYCODE_MEDIA_PLAY -> RemoteAction.PLAY
    KeyEvent.KEYCODE_MEDIA_PAUSE -> RemoteAction.PAUSE
    KeyEvent.KEYCODE_MEDIA_REWIND -> RemoteAction.BACKWARD
    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> RemoteAction.FORWARD
    KeyEvent.KEYCODE_MEDIA_PREVIOUS -> RemoteAction.PREVIOUS
    KeyEvent.KEYCODE_MEDIA_NEXT -> RemoteAction.NEXT
    KeyEvent.KEYCODE_MEDIA_STOP -> RemoteAction.LEAVE
    KeyEvent.KEYCODE_CAPTIONS, KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK -> RemoteAction.SHOW_LANGUAGES
    else -> null
}

/** Une touche gardée enfoncée avance plus vite, pour traverser un film en quelques secondes. */
internal fun seekStepMs(repeatCount: Int): Long = if (repeatCount < HELD_KEY_REPEATS) SEEK_STEP_MS else HELD_SEEK_STEP_MS
