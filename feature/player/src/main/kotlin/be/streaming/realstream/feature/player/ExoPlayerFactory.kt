@file:OptIn(UnstableApi::class)

package be.streaming.realstream.feature.player

import android.content.Context
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import be.streaming.realstream.core.designsystem.device.isTelevision

/** Pas de ← et →, et des boutons reculer et avancer (ADR-004). */
internal const val SEEK_STEP_MS = 10_000L

/** ExoPlayer, et ce que l'app règle à l'intérieur (ADR-010). */
internal class Engine(
    val player: ExoPlayer,
    val subtitleDelay: SubtitleDelay,
    val sound: AdaptableSound,
    val frameRate: FrameRateMeter
)

internal fun buildEngine(context: Context): Engine {
    val subtitleDelay = SubtitleDelay()
    val sound = AdaptableSound(tunnels = context.isTelevision())
    val frameRate = FrameRateMeter()
    val trackSelector = DefaultTrackSelector(context).apply {
        setParameters(
            buildUponParameters()
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setAllowVideoNonSeamlessAdaptiveness(true)
                .setMaxAudioChannelCount(8)
                // L'image ne passe pas par l'app : précieux en 4K sur un téléviseur, mais certains téléphones l'affichent mal
                .setTunnelingEnabled(sound.tunnels)
        )
    }
    val film = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()
    val player = ExoPlayer.Builder(context)
        .setRenderersFactory(
            Renderers(context, subtitleDelay, sound)
                .setEnableDecoderFallback(true)
                .setMediaCodecSelector(buildHdrAwareCodecSelector())
        )
        .setMediaSourceFactory(DefaultMediaSourceFactory(context, frameRate.watch()))
        .setTrackSelector(trackSelector)
        // Une autre app prend le son (assistant, musique) ou le casque est débranché : la lecture se met en pause.
        .setAudioAttributes(film, /* handleAudioFocus = */ true)
        .setHandleAudioBecomingNoisy(true)
        .setSeekBackIncrementMs(SEEK_STEP_MS)
        .setSeekForwardIncrementMs(SEEK_STEP_MS)
        .build()
    return Engine(player, subtitleDelay, sound, frameRate)
}

private class Renderers(
    context: Context,
    private val subtitleDelay: SubtitleDelay,
    private val sound: AdaptableSound
) : DefaultRenderersFactory(context) {

    override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink? =
        super.buildAudioSink(context, enableFloatOutput, enableAudioOutputPlaybackParams)?.let(sound::watch)

    override fun buildTextRenderers(
        context: Context,
        output: TextOutput,
        outputLooper: Looper,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>
    ) {
        val texts = ArrayList<Renderer>()
        super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, texts)
        texts.mapTo(out, subtitleDelay::applyTo)
    }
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
