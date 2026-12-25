package be.streaming.realstream.feature.player

import androidx.media3.common.PlaybackException
import be.streaming.realstream.core.domain.model.UserMessage
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackErrorsTest {

    @Test
    fun `each family of playback errors has its own message`() {
        val expected = mapOf(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED to UserMessage.VIDEO_OFFLINE,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT to UserMessage.VIDEO_OFFLINE,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS to UserMessage.VIDEO_UNREACHABLE,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED to UserMessage.VIDEO_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED to UserMessage.VIDEO_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES to UserMessage.VIDEO_UNSUPPORTED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED to UserMessage.PLAYBACK_FAILED,
            PlaybackException.ERROR_CODE_UNSPECIFIED to UserMessage.PLAYBACK_FAILED
        )
        expected.forEach { (code, message) -> assertEquals("code $code", message, playbackErrorMessage(code)) }
    }
}
