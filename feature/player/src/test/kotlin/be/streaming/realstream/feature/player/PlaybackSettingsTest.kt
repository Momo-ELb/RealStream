package be.streaming.realstream.feature.player

import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioSink
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Décalage des sous-titres et vitesse, tels qu'ExoPlayer les reçoit. */
class PlaybackSettingsTest {

    // ── Sous-titres ───────────────────────────────────────────────────────────────────────────────

    @Test
    fun `delayed subtitles are shown the text of a moment ago`() {
        val texts = mockk<Renderer>(relaxed = true)
        val delay = SubtitleDelay()
        val delayed = delay.applyTo(texts)
        delayed.render(10_000_000, 0)
        delay.ms = 500
        delayed.render(10_000_000, 0)
        delay.ms = -500
        delayed.render(10_000_000, 0)
        verifyOrder {
            texts.render(10_000_000, any())
            texts.render(9_500_000, any())
            texts.render(10_500_000, any())
        }
    }

    @Test
    fun `the delay moves by a quarter of a second, then faster, up to a limit`() {
        assertEquals(250L, nextDelay(0, direction = 1, repeatCount = 0))
        assertEquals(-250L, nextDelay(0, direction = -1, repeatCount = 0))
        assertEquals(3_000L, nextDelay(2_000, direction = 1, repeatCount = 20))
        assertEquals(120_000L, nextDelay(119_900, direction = 1, repeatCount = 20))
    }

    // ── Vitesse ───────────────────────────────────────────────────────────────────────────────────

    private val surround = Format.Builder().setSampleMimeType(MimeTypes.AUDIO_E_AC3).build()
    private val decoded = Format.Builder().setSampleMimeType(MimeTypes.AUDIO_RAW).build()

    /** Un ampli, qui accepte le son sans qu'on le décode. */
    private val amplifier = mockk<AudioSink>(relaxed = true) { every { supportsFormat(any()) } returns true }
    private val player = mockk<ExoPlayer>(relaxed = true) { every { playbackState } returns Player.STATE_READY }

    private fun AudioSink.receive(format: Format) = configure(AudioSink.AudioSinkConfig.Builder(format).build())

    @Test
    fun `at another speed, the sound is decoded by the app, and the video opens again`() {
        val sound = AdaptableSound(tunnels = false)
        val sink = sound.watch(amplifier)
        assertTrue(sink.supportsFormat(surround))
        sink.receive(surround)

        sound.setSpeed(player, 1.25f)
        assertFalse("Un son qui n'est pas décodé garde sa vitesse", sink.supportsFormat(surround))
        assertTrue(sink.supportsFormat(decoded))
        verifyOrder {
            player.stop()
            player.prepare()
            player.setPlaybackSpeed(1.25f)
        }

        sink.receive(decoded)
        sound.setSpeed(player, 1f)
        assertTrue("Le 5.1 ne revient pas", sink.supportsFormat(surround))
        verify(exactly = 2) { player.prepare() }
    }

    @Test
    fun `when the app already decodes the sound, nothing is interrupted`() {
        val sound = AdaptableSound(tunnels = false)
        sound.watch(amplifier).receive(decoded)
        listOf(1.5f, 2f, 1f).forEach { sound.setSpeed(player, it) }
        verify(exactly = 0) { player.stop() }
        verify { player.setPlaybackSpeed(2f) }
        assertTrue(sound.canChangeSpeed(player))
    }
}
