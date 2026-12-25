package be.streaming.realstream.feature.player

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Les touches de l'ADR-004, selon ce qui est affiché. */
class RemoteActionTest {

    private fun watching(keyCode: Int) = remoteAction(keyCode, buttonsVisible = false, onTimeBar = false)
    private fun onButtons(keyCode: Int) = remoteAction(keyCode, buttonsVisible = true, onTimeBar = false)
    private fun onTimeBar(keyCode: Int) = remoteAction(keyCode, buttonsVisible = true, onTimeBar = true)

    @Test
    fun `while watching, the remote acts on playback`() {
        listOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER).forEach {
            assertEquals(RemoteAction.PLAY_PAUSE, watching(it))
        }
        assertEquals(RemoteAction.SEEK, watching(KeyEvent.KEYCODE_DPAD_LEFT))
        assertEquals(RemoteAction.SEEK, watching(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(RemoteAction.SHOW_TRACKS, watching(KeyEvent.KEYCODE_DPAD_DOWN))
        assertNull("↑ affiche les commandes : c'est PlayerView qui le fait", watching(KeyEvent.KEYCODE_DPAD_UP))
    }

    @Test
    fun `once the buttons are shown, the remote moves between them`() {
        listOf(
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_UP
        ).forEach { assertNull(onButtons(it)) }
    }

    @Test
    fun `the time bar keeps seeking, and OK still pauses`() {
        assertEquals(RemoteAction.SEEK, onTimeBar(KeyEvent.KEYCODE_DPAD_LEFT))
        assertEquals(RemoteAction.SEEK, onTimeBar(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(RemoteAction.PLAY_PAUSE, onTimeBar(KeyEvent.KEYCODE_DPAD_CENTER))
        assertNull("↓ redescend vers les boutons", onTimeBar(KeyEvent.KEYCODE_DPAD_DOWN))
    }

    @Test
    fun `back and media keys are left to Android and PlayerView`() {
        listOf(KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD).forEach {
            assertNull(watching(it))
        }
    }

    @Test
    fun `a press seeks 10 seconds, a held key goes faster`() {
        assertEquals(10_000L, seekStepMs(repeatCount = 0))
        assertEquals(10_000L, seekStepMs(repeatCount = 9))
        assertEquals(30_000L, seekStepMs(repeatCount = 10))
    }
}
