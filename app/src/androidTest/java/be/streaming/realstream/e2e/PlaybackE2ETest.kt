@file:OptIn(UnstableApi::class)

package be.streaming.realstream.e2e

import android.view.View
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.core.view.children
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

/** Base des tests de lecture : ExoPlayer lit une mire de 60 s servie par [FakeRealDebrid]. */
abstract class PlaybackE2ETest(onTelevision: Boolean) : E2ETest(onTelevision) {

    @Inject lateinit var history: WatchHistoryRepository

    /** De l'accueil à la lecture : la fiche de [title], puis [button]. */
    protected fun play(title: String, button: String = "Play") {
        acceptedTerms(); loggedIn()
        launch()
        waitFor(title)
        // Sa première affiche : la même se répète plus bas, parfois hors de l'écran
        compose.onAllNodes(named(title) and hasClickAction()).onFirst().performClick()
        waitFor(button)
        choose(button)
        waitForPlayback()
    }

    protected fun isInPlayer() = onPlayerView { true } == true

    protected fun selectedLanguages(type: Int): List<String?>? = onPlayer { player ->
        player.currentTracks.groups
            .filter { it.type == type && it.isSelected }
            .map { it.getTrackFormat(0).language }
    }

    protected fun waitForPlayback(from: Long = 300) =
        waitUntil("La vidéo n'avance pas au-delà de $from ms") { onPlayer { it.isPlaying && it.currentPosition > from } == true }

    /** Attend que la vidéo de [link] ait remplacé celle d'avant. */
    protected fun waitForPlaybackOf(link: String) = waitUntil("La vidéo de $link ne démarre pas") {
        onPlayer { it.isPlaying && it.currentMediaItem?.localConfiguration?.uri?.path == fake.videoPath(link) } == true
    }

    protected fun waitForProgress(link: String, isExpected: (WatchHistory) -> Boolean): WatchHistory {
        var progress: WatchHistory? = null
        waitUntil("Position de lecture non enregistrée") {
            progress = runBlocking { history.get(link) }
            progress?.let(isExpected) == true
        }
        return checkNotNull(progress)
    }

    protected fun waitUntil(failure: String, timeoutMs: Long = 30_000, condition: () -> Boolean) =
        compose.waitUntil(failure, timeoutMs, condition)

    /** Interroge le vrai ExoPlayer de l'écran ; null si aucun n'est affiché. */
    protected fun <T> onPlayer(read: (Player) -> T): T? = onPlayerView { view -> view.player?.let(read) }

    protected fun <T> onPlayerView(read: (PlayerView) -> T): T? = onActivity { it.window.decorView.findPlayerView()?.let(read) }

    private fun View.findPlayerView(): PlayerView? = when (this) {
        is PlayerView -> this
        is ViewGroup -> children.firstNotNullOfOrNull { it.findPlayerView() }
        else -> null
    }
}
