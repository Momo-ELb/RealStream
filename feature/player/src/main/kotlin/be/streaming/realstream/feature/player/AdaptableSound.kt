@file:OptIn(UnstableApi::class)

package be.streaming.realstream.feature.player

import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector

internal const val NORMAL_SPEED = 1f

/**
 * Vitesse de lecture. Un téléviseur ou un ampli reçoit d'habitude le son du film tel quel, sans que l'app le décode : c'est ce qui
 * donne le 5.1, mais personne ne sait alors l'accélérer. À une autre vitesse, l'app ferme ces chemins et décode elle-même.
 *
 * @property tunnels vrai si l'image et le son vont droit au téléviseur à vitesse normale
 */
internal class AdaptableSound(val tunnels: Boolean) {

    /** Vrai à une autre vitesse que la normale. */
    @Volatile
    private var mustDecode = false

    /** Vrai si le son part en ce moment sans être décodé. */
    @Volatile
    private var isUndecoded = false
    private var wasUndecoded = false

    fun watch(sink: AudioSink): AudioSink = object : ForwardingAudioSink(sink) {
        override fun supportsFormat(format: Format) = isAllowed(format) && super.supportsFormat(format)

        override fun getFormatSupport(format: Format) =
            if (isAllowed(format)) super.getFormatSupport(format) else AudioSink.SINK_FORMAT_UNSUPPORTED

        override fun configure(audioSinkConfig: AudioSink.AudioSinkConfig) {
            isUndecoded = !audioSinkConfig.format.isDecoded
            super.configure(audioSinkConfig)
        }
    }

    private fun isAllowed(format: Format) = !mustDecode || format.isDecoded

    private val Format.isDecoded get() = sampleMimeType == MimeTypes.AUDIO_RAW

    /** Faux si l'appareil ne sait pas décoder le son de cette vidéo : à une autre vitesse, il n'y en aurait plus. */
    fun canChangeSpeed(player: ExoPlayer): Boolean {
        val format = player.audioFormat
        if (!isUndecoded || format == null) return true
        return runCatching { MediaCodecUtil.getDecoderInfosSoftMatch(MediaCodecSelector.DEFAULT, format, false, false) }
            .getOrDefault(emptyList()).isNotEmpty()
    }

    fun setSpeed(player: ExoPlayer, speed: Float) {
        val decodes = speed != NORMAL_SPEED
        if (decodes != mustDecode) {
            if (decodes) wasUndecoded = isUndecoded
            mustDecode = decodes
            if (tunnels) (player.trackSelectionParameters as? DefaultTrackSelector.Parameters)?.let {
                player.trackSelectionParameters = it.buildUpon().setTunnelingEnabled(!decodes).build()
            }
            // Le chemin du son se choisit en ouvrant la vidéo : elle est rouverte au même endroit
            if (wasUndecoded && player.playbackState != Player.STATE_IDLE) {
                player.stop()
                player.prepare()
            }
        }
        player.setPlaybackSpeed(speed)
    }
}
