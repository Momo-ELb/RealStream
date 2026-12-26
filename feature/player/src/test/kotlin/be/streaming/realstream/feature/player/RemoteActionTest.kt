package be.streaming.realstream.feature.player

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Les touches de l'ADR-004, selon l'endroit où est la télécommande. */
class RemoteActionTest {

    private fun watching(keyCode: Int) = remoteAction(keyCode, onButtons = false)
    private fun onButtons(keyCode: Int) = remoteAction(keyCode, onButtons = true)

    @Test
    fun `while watching, the remote acts on playback`() {
        listOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER).forEach {
            assertEquals(RemoteAction.PLAY_PAUSE, watching(it))
        }
        assertEquals(RemoteAction.BACKWARD, watching(KeyEvent.KEYCODE_DPAD_LEFT))
        assertEquals(RemoteAction.FORWARD, watching(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(RemoteAction.SHOW_TITLE, watching(KeyEvent.KEYCODE_DPAD_UP))
        assertEquals(RemoteAction.SHOW_BUTTONS, watching(KeyEvent.KEYCODE_DPAD_DOWN))
    }

    @Test
    fun `on the buttons, the remote moves between them, and up goes back to the timeline`() {
        listOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN)
            .forEach { assertNull(onButtons(it)) }
        assertEquals(RemoteAction.SHOW_TITLE, onButtons(KeyEvent.KEYCODE_DPAD_UP))
    }

    /** Les télécommandes de box et les barres de son ont leurs propres touches de lecture. */
    @Test
    fun `media keys always work, wherever the remote is`() {
        mapOf(
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE to RemoteAction.PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY to RemoteAction.PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE to RemoteAction.PAUSE,
            KeyEvent.KEYCODE_MEDIA_REWIND to RemoteAction.BACKWARD,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD to RemoteAction.FORWARD,
            KeyEvent.KEYCODE_MEDIA_PREVIOUS to RemoteAction.PREVIOUS,
            KeyEvent.KEYCODE_MEDIA_NEXT to RemoteAction.NEXT,
            KeyEvent.KEYCODE_MEDIA_STOP to RemoteAction.LEAVE,
            KeyEvent.KEYCODE_CAPTIONS to RemoteAction.SHOW_LANGUAGES
        ).forEach { (key, action) ->
            assertEquals(action, watching(key))
            assertEquals(action, onButtons(key))
        }
    }

    @Test
    fun `back, home and volume are left to Android`() {
        listOf(KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_VOLUME_UP).forEach { assertNull(watching(it)) }
    }

    @Test
    fun `a press seeks 10 seconds, a held key goes faster`() {
        assertEquals(10_000L, seekStepMs(repeatCount = 0))
        assertEquals(10_000L, seekStepMs(repeatCount = 9))
        assertEquals(30_000L, seekStepMs(repeatCount = 10))
    }
}
