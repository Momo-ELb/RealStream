package be.streaming.realstream.feature.player

import androidx.media3.common.PlaybackException
import be.streaming.realstream.core.domain.model.UserMessage

// Familles de codes de PlaybackException
private val LOADING_ERRORS = 2000..2999
private val READING_AND_DECODING_ERRORS = 3000..4999

/** Ce qu'on dit d'un arrêt de lecture : le réseau, le fichier, ou l'appareil qui ne sait pas le lire. */
internal fun playbackErrorMessage(errorCode: Int): UserMessage = when (errorCode) {
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> UserMessage.VIDEO_OFFLINE
    in LOADING_ERRORS -> UserMessage.VIDEO_UNREACHABLE
    in READING_AND_DECODING_ERRORS -> UserMessage.VIDEO_UNSUPPORTED
    else -> UserMessage.PLAYBACK_FAILED
}
