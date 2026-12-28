@file:OptIn(UnstableApi::class)

package be.streaming.realstream.feature.player

import androidx.activity.compose.LocalActivity
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import be.streaming.realstream.core.designsystem.device.LocalIsTelevision
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive

private const val PROGRESS_TICK_MS = 10_000L

/**
 * Délai après le dernier saut avant que la vidéo suive : chacun la ferait charger pour rien. Le doigt va plus vite que la
 * télécommande.
 */
private const val SEEK_DELAY_MS = 700L
private const val TOUCH_SEEK_DELAY_MS = 350L

private const val WIDESCREEN = 16 / 9f

/** Le lecteur vidéo, observable par l'écran. */
@Stable
internal class Playback(private val engine: Engine) {
    val player: Player = engine.player

    /** Vrai quand la lecture est demandée, même si la vidéo charge encore. */
    var isPlaying by mutableStateOf(player.playWhenReady)
        private set

    /** La vidéo est ouverte, mais attend que l'écran soit prêt ; null le reste du temps, sinon vrai si elle doit ensuite partir. */
    private var startsPlaying: Boolean? = null
    var isBuffering by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var bufferedMs by mutableLongStateOf(0L)
        private set

    /** 0 tant qu'elle n'est pas connue. */
    var durationMs by mutableLongStateOf(0L)
        private set
    var tracks by mutableStateOf(Tracks.EMPTY)
        private set

    /** Du début à la fin du générique ; null si le fichier n'en dit rien. */
    var intro by mutableStateOf<LongRange?>(null)
        private set

    /** Vrai quand une phrase est à l'écran. */
    var showsSubtitle by mutableStateOf(false)
        private set
    var speed by mutableFloatStateOf(NORMAL_SPEED)
        private set

    /** Largeur de l'image divisée par sa hauteur. */
    var aspectRatio by mutableFloatStateOf(WIDESCREEN)
        private set

    /** Où la lecture ira quand on aura fini de se déplacer ; null si l'on ne se déplace pas. */
    var seekTargetMs by mutableStateOf<Long?>(null)
        private set

    /** Vrai tant que le doigt est sur la ligne de temps : la vidéo attend qu'il la lâche. */
    var isHeld by mutableStateOf(false)
        private set

    /** Position à afficher : celle qu'on vise pendant un déplacement. */
    val shownPositionMs: Long get() = seekTargetMs ?: positionMs

    fun refresh() {
        val isLoaded = player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING
        isPlaying = startsPlaying ?: (player.playWhenReady && isLoaded)
        isBuffering = player.playbackState == Player.STATE_BUFFERING || startsPlaying == true
        positionMs = player.currentPosition.coerceAtLeast(0L)
        bufferedMs = player.bufferedPosition.coerceAtLeast(0L)
        durationMs = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        if (tracks != player.currentTracks) {
            tracks = player.currentTracks
            intro = introOf(tracks.chapters())
        }
        showsSubtitle = player.currentCues.cues.isNotEmpty()
        speed = player.playbackParameters.speed
        val image = player.videoSize
        if (image.width > 0 && image.height > 0) aspectRatio = image.width * image.pixelWidthHeightRatio / image.height
    }

    /** Déplace la tête de lecture ; la vidéo suit un instant plus tard, ou à [confirmSeek]. */
    fun seekBy(stepMs: Long) {
        if (durationMs > 0L) seekTargetMs = ((seekTargetMs ?: player.currentPosition) + stepMs).coerceIn(0L, durationMs)
    }

    /** Le doigt tient la tête de lecture à [part] de la vidéo, entre 0 et 1. */
    fun hold(part: Float) {
        if (durationMs <= 0L) return
        isHeld = true
        seekTargetMs = (part.coerceIn(0f, 1f) * durationMs).toLong()
    }

    /** Le geste a été interrompu : la lecture continue où elle en est. */
    fun cancelSeek() {
        isHeld = false
        seekTargetMs = null
    }

    /** @return faux si l'on n'était pas en train de se déplacer */
    fun confirmSeek(): Boolean {
        isHeld = false
        val target = seekTargetMs ?: return false
        seekTargetMs = null
        player.seekTo(target)
        refresh()
        return true
    }

    /** Va à la fin du générique, si la lecture n'y est pas déjà. */
    fun skipIntro() {
        val end = intro?.last ?: return
        cancelSeek()
        if (player.currentPosition < end) player.seekTo(end)
        refresh()
    }

    fun restart() {
        seekTargetMs = null
        player.seekTo(0L)
        play()
        refresh()
    }

    /**
     * Commence une vidéo qu'on vient d'ouvrir.
     *
     * @param prepareScreen ce que la lecture attend ; on peut entre-temps la mettre en pause
     */
    suspend fun start(prepareScreen: suspend () -> Unit) {
        startsPlaying = true
        refresh()
        try {
            prepareScreen()
        } finally {
            val plays = startsPlaying == true
            startsPlaying = null
            if (plays && currentCoroutineContext().isActive) player.play()
            refresh()
        }
    }

    fun play() = if (startsPlaying == null) player.play() else startWith(playing = true)

    fun pause() = if (startsPlaying == null) player.pause() else startWith(playing = false)

    private fun startWith(playing: Boolean) {
        startsPlaying = playing
        refresh()
    }

    fun togglePlayPause() = if (isPlaying) pause() else play()

    /** Faux si l'appareil ne sait lire le son de cette vidéo qu'à la vitesse normale. */
    fun canChangeSpeed(): Boolean = engine.sound.canChangeSpeed(engine.player)

    fun changeSpeed(speed: Float) = engine.sound.setSpeed(engine.player, speed)
}

/** ExoPlayer de l'écran : il joue ce que demande [viewModel], lui rend compte, et est libéré quand on quitte l'écran. */
@Composable
internal fun rememberPlayback(viewModel: PlayerViewModel): Playback {
    val context = LocalContext.current
    val engine = remember { buildEngine(context) }
    val playback = remember { Playback(engine) }
    val player = playback.player
    val isTelevision = LocalIsTelevision.current
    val activity = LocalActivity.current
    val screenRate = remember { if (isTelevision && activity != null) ScreenRate(activity) else null }

    DisposableEffect(player) {
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = playback.refresh()

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) viewModel.onPlaybackEnded(player.duration)
            }

            override fun onPlayerError(error: PlaybackException) = viewModel.onPlaybackError(error.errorCode)
        })
        onDispose {
            player.release()
            screenRate?.release()
        }
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val stream = state as? PlayerUiState.Ready
    LaunchedEffect(stream) {
        if (stream == null) {
            // Une autre vidéo se charge : la précédente s'arrête. À la fin, en revanche, la dernière image reste derrière « À suivre ».
            if (state is PlayerUiState.Loading || state is PlayerUiState.Error) {
                player.stop()
                player.clearMediaItems()
            }
            return@LaunchedEffect
        }
        engine.frameRate.reset()
        val title = MediaMetadata.Builder().setTitle(viewModel.nowPlaying.value.name).build()
        player.setMediaItem(MediaItem.Builder().setUri(stream.streamUrl).setMediaMetadata(title).build(), stream.resumeAtMs)
        player.prepare()
        playback.start { if (screenRate != null && viewModel.matchesFrameRate.first()) screenRate.follow(engine.frameRate) }
        while (true) {
            delay(PROGRESS_TICK_MS)
            // En pause ou en arrière-plan, rien n'est regardé : la date de lecture ne bouge pas
            if (player.isPlaying) viewModel.onProgress(player.currentPosition, player.duration)
        }
    }
    val seekDelay = if (isTelevision) SEEK_DELAY_MS else TOUCH_SEEK_DELAY_MS
    LaunchedEffect(playback.seekTargetMs, playback.isHeld) {
        if (playback.seekTargetMs == null || playback.isHeld) return@LaunchedEffect
        delay(seekDelay)
        playback.confirmSeek()
    }

    // Langue de sous-titres choisie lors d'une lecture précédente
    val subtitleLanguage by viewModel.preferredSubtitleLanguage.collectAsStateWithLifecycle()
    LaunchedEffect(subtitleLanguage) {
        val language = subtitleLanguage ?: return@LaunchedEffect
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setPreferredTextLanguage(language).build()
    }

    val subtitleDelay by viewModel.subtitleDelayMs.collectAsStateWithLifecycle()
    LaunchedEffect(subtitleDelay) { engine.subtitleDelay.ms = subtitleDelay }

    // Touche Accueil, autre app, veille : la lecture s'arrête, enregistre sa position et rend le décodeur. Au retour, elle
    // attend en pause au même endroit. Une vidéo en erreur n'est pas relancée : c'est le rôle de « Réessayer ».
    LifecycleStartEffect(player) {
        val wasStopped = player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0
        if (wasStopped && player.playerError == null) player.prepare()
        onStopOrDispose {
            viewModel.onProgress(player.currentPosition, player.duration)
            playback.pause()
            player.stop()
        }
    }
    return playback
}
