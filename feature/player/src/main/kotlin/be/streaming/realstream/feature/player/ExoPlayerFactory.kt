@file:OptIn(UnstableApi::class)

package be.streaming.realstream.feature.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import be.streaming.realstream.core.designsystem.device.isTelevision

/** Pas de ← et →, et des boutons reculer et avancer (ADR-004). */
internal const val SEEK_STEP_MS = 10_000L

internal fun buildExoPlayer(context: Context): ExoPlayer {
    val trackSelector = DefaultTrackSelector(context).apply {
        setParameters(
            buildUponParameters()
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setAllowVideoNonSeamlessAdaptiveness(true)
                .setMaxAudioChannelCount(8)
                // L'image ne passe pas par l'app : précieux en 4K sur un téléviseur, mais certains téléphones l'affichent mal
                .setTunnelingEnabled(context.isTelevision())
        )
    }
    val film = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()
    return ExoPlayer.Builder(context)
        .setRenderersFactory(
            DefaultRenderersFactory(context)
                .setEnableDecoderFallback(true)
                .setMediaCodecSelector(buildHdrAwareCodecSelector())
        )
        .setTrackSelector(trackSelector)
        // Une autre app prend le son (assistant, musique) ou le casque est débranché : la lecture se met en pause.
        .setAudioAttributes(film, /* handleAudioFocus = */ true)
        .setHandleAudioBecomingNoisy(true)
        .setSeekBackIncrementMs(SEEK_STEP_MS)
        .setSeekForwardIncrementMs(SEEK_STEP_MS)
        .build()
}

private fun buildHdrAwareCodecSelector(): MediaCodecSelector =
    MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
        val decodedType = if (mimeType == MimeTypes.VIDEO_DOLBY_VISION) MimeTypes.VIDEO_H265 else mimeType
        try {
            MediaCodecUtil.getDecoderInfos(decodedType, requiresSecureDecoder, requiresTunnelingDecoder)
        } catch (_: MediaCodecUtil.DecoderQueryException) {
            emptyList()
        }
    }
