@file:OptIn(UnstableApi::class)

package be.streaming.realstream.e2e

import android.content.Intent
import android.media.tv.TvContract.WatchNextPrograms
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.core.view.children
import androidx.lifecycle.Lifecycle
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository
import be.streaming.realstream.e2e.FakeRealDebrid.Companion.MOVIE
import be.streaming.realstream.e2e.FakeRealDebrid.Companion.SERIES
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import javax.inject.Inject

/**
 * Lecture d'une vraie vidéo, de bout en bout : ExoPlayer lit une mire de 60 s servie par [FakeRealDebrid].
 *
 * 1. Touche Accueil : pause, position enregistrée, écran libéré ; au retour, la lecture attend et reprend au même endroit.
 * 2. Fin d'un épisode : il est marqué « Vu », le suivant est annoncé puis démarre tout seul.
 * 3. Télécommande : ← et → déplacent la lecture, OK met en pause, ↓ mène aux boutons, dont les langues ; Retour masque les
 *    commandes, puis quitte.
 * 4. Vidéo injoignable : on peut réessayer à la télécommande, et c'est bien l'épisode en cours qui repart.
 * 5. Ligne « Continuer à regarder » de l'accueil Android TV : la carte ouvre le film où il s'est arrêté.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class PlayerE2ETest : E2ETest() {

    @Inject lateinit var history: WatchHistoryRepository

    @Test
    fun home_pausesAndSaves_thenPlaybackResumesWhereItStopped() {
        play(MOVIE)
        onPlayer { it.seekTo(20_000) }
        waitForPlayback(from = 20_500)

        scenario?.moveToState(Lifecycle.State.CREATED) // touche Accueil
        assertEquals("La lecture continue derrière l'écran d'accueil", false, onPlayer { it.playWhenReady })
        val stoppedAt = waitForProgress(FakeRealDebrid.MOVIE_LINK) { it.positionMs >= 20_000 }.positionMs

        scenario?.moveToState(Lifecycle.State.RESUMED)
        waitUntil("La vidéo n'est pas rechargée au retour") { onPlayer { it.playbackState } == Player.STATE_READY }
        assertEquals("La lecture repart sans qu'on l'ait demandé", false, onPlayer { it.playWhenReady })
        assertEquals("Position perdue", stoppedAt.toDouble(), onPlayer { it.currentPosition.toDouble() } ?: 0.0, 1_000.0)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        waitForPlayback(from = stoppedAt)

        leavePlayer()
        waitFor("Resume at 0:", substring = true)
        compose.onAllNodes(named("Resume at 0:", substring = true) and hasClickAction()).onLast().performClick()
        waitForPlayback(from = stoppedAt)
    }

    @Test
    fun endOfEpisode_isMarkedWatched_andTheNextOneStarts() {
        play(SERIES, "Episode 1")
        onPlayer { it.seekTo(58_000) }

        waitUntilFocused("Play now", timeoutMs = 30_000)
        assertTrue(waitForProgress(FakeRealDebrid.EPISODE_1_LINK) { it.isFinished }.isFinished)
        waitUntil("L'épisode 2 ne démarre pas tout seul") { FakeRealDebrid.EPISODE_2_LINK in fake.requestedLinks }
        waitForPlayback()
        assertEquals("L'épisode 2 ne part pas du début", true, onPlayer { it.currentPosition < 30_000 })

        leavePlayer()
        waitFor("Watched", substring = true)
        waitUntilFocused("Episode 2") // celui qu'on vient de quitter
    }

    @Test
    fun remote_seeksPausesAndChoosesLanguages() {
        play(MOVIE)

        // Les commandes se masquent d'elles-mêmes. → : 10 s plus loin, puis OK met en pause et relance
        waitUntil("Les commandes restent affichées") { !isShown("Start over") }
        val before = checkNotNull(onPlayer { it.currentPosition })
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        waitUntil("→ n'avance pas de 10 s", timeoutMs = 5_000) { onPlayer { it.currentPosition >= before + 10_000 } == true }
        waitUntil("L'économiseur d'écran peut démarrer pendant le film") { onPlayerView { it.keepScreenOn } == true }
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        waitUntil("OK ne met pas en pause") { onPlayer { it.playWhenReady } == false }
        waitUntil("L'écran reste allumé pendant la pause") { onPlayerView { it.keepScreenOn } == false }
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        waitUntil("OK ne relance pas la lecture") { onPlayer { it.isPlaying } == true }

        // ↓ : les boutons ; le panneau des langues s'ouvre sur le choix en cours, et la lecture continue
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        waitUntilFocused("Start over")
        pressUntilFocused(KeyEvent.KEYCODE_DPAD_RIGHT, "Subtitles")
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        waitUntilFocused("None")
        pressUntilFocused(KeyEvent.KEYCODE_DPAD_DOWN, "English")
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        waitUntil("Pas de sous-titres anglais") { selectedLanguages(C.TRACK_TYPE_TEXT) == listOf("en") }
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        waitUntilFocused("English") // on ne sort pas du panneau
        pressUntilFocused(KeyEvent.KEYCODE_DPAD_UP, "None")
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        waitUntil("Les sous-titres restent affichés") { selectedLanguages(C.TRACK_TYPE_TEXT) == emptyList<String>() }
        press(KeyEvent.KEYCODE_BACK)
        waitUntil("Le panneau reste ouvert") { !isShown("None") }
        assertEquals("La lecture s'est arrêtée pendant le choix", true, onPlayer { it.playWhenReady })

        press(KeyEvent.KEYCODE_DPAD_UP)
        waitFor("Start over")
        press(KeyEvent.KEYCODE_BACK)
        waitUntil("Retour ne masque pas les commandes") { !isShown("Start over") }
        assertTrue("Retour quitte alors que les commandes étaient affichées", isInPlayer())
        press(KeyEvent.KEYCODE_BACK)
        waitUntil("Retour ne quitte pas") { !isInPlayer() }
    }

    @Test
    fun unreachableVideo_canBeRetriedWithTheRemote() {
        play(SERIES, "Episode 1")
        fake.brokenLinks += FakeRealDebrid.EPISODE_2_LINK
        onPlayer { it.seekTo(58_000) } // fin de l'épisode 1, puis échec sur le 2
        waitUntilFocused("Play now", timeoutMs = 30_000)
        press(KeyEvent.KEYCODE_DPAD_CENTER)

        waitUntilFocused("Retry", timeoutMs = 60_000)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        waitUntilFocused("Back")
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        fake.brokenLinks.clear()
        fake.requestedLinks.clear()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        waitForPlayback()
        assertEquals(listOf(FakeRealDebrid.EPISODE_2_LINK), fake.requestedLinks)
    }

    /** Le vrai fournisseur TV d'Android, qui refuse ce qu'une app n'a pas le droit de demander. */
    @Test
    fun startedFilm_hasACardOnTheTvHome_thatOpensItWhereItStopped() {
        context.contentResolver.delete(WatchNextPrograms.CONTENT_URI, null, null)
        play(MOVIE)
        onPlayer { it.seekTo(20_000) }
        waitForPlayback(from = 20_500)
        leavePlayer()

        val (title, open) = waitForCard()
        assertEquals(MOVIE, title)

        // L'app est ouverte sur la fiche du film
        context.startActivity(open)
        waitForPlayback(from = 20_500)

        // L'app est fermée ; Retour ramène ensuite à son accueil
        scenario?.close()
        scenario = ActivityScenario.launch(open)
        waitForPlayback(from = 20_500)
        leavePlayer()
        waitFor("Continue watching")
    }

    // ---------------------------------------------------------------------------------------------

    /** Titre de la carte de l'app dans « Continuer à regarder », et ce que l'accueil du téléviseur ouvre quand on la choisit. */
    private fun waitForCard(): Pair<String, Intent> {
        val columns = arrayOf(WatchNextPrograms.COLUMN_TITLE, WatchNextPrograms.COLUMN_INTENT_URI)
        var card: Pair<String, Intent>? = null
        waitUntil("Aucune carte dans « Continuer à regarder »") {
            card = context.contentResolver.query(WatchNextPrograms.CONTENT_URI, columns, null, null, null)?.use { cards ->
                if (cards.moveToFirst()) cards.getString(0) to Intent.parseUri(cards.getString(1), Intent.URI_INTENT_SCHEME) else null
            }
            card != null
        }
        return checkNotNull(card)
    }

    /** De l'accueil à la lecture : la fiche de [title], puis [button]. */
    private fun play(title: String, button: String = "Play") {
        acceptedTerms(); loggedIn()
        launch()
        waitFor(title)
        choose(title)
        waitFor(button)
        choose(button)
        waitForPlayback()
    }

    /** Retour masque d'abord les commandes, si elles sont affichées. */
    private fun leavePlayer() {
        repeat(2) { if (isInPlayer()) press(KeyEvent.KEYCODE_BACK) }
        waitUntil("Le lecteur reste affiché") { !isInPlayer() }
    }

    private fun isInPlayer() = onPlayerView { true } == true

    private fun selectedLanguages(type: Int): List<String?>? = onPlayer { player ->
        player.currentTracks.groups
            .filter { it.type == type && it.isSelected }
            .map { it.getTrackFormat(0).language }
    }

    private fun waitForPlayback(from: Long = 300) =
        waitUntil("La vidéo n'avance pas au-delà de $from ms") { onPlayer { it.isPlaying && it.currentPosition > from } == true }

    private fun waitForProgress(link: String, isExpected: (WatchHistory) -> Boolean): WatchHistory {
        var progress: WatchHistory? = null
        waitUntil("Position de lecture non enregistrée") {
            progress = runBlocking { history.get(link) }
            progress?.let(isExpected) == true
        }
        return checkNotNull(progress)
    }

    private fun waitUntil(failure: String, timeoutMs: Long = 30_000, condition: () -> Boolean) =
        compose.waitUntil(failure, timeoutMs, condition)

    /** Interroge le vrai ExoPlayer de l'écran ; null si aucun n'est affiché. */
    private fun <T> onPlayer(read: (Player) -> T): T? = onPlayerView { view -> view.player?.let(read) }

    private fun <T> onPlayerView(read: (PlayerView) -> T): T? {
        var result: T? = null
        scenario?.onActivity { activity -> result = activity.window.decorView.findPlayerView()?.let(read) }
        return result
    }

    private fun View.findPlayerView(): PlayerView? = when (this) {
        is PlayerView -> this
        is ViewGroup -> children.firstNotNullOfOrNull { it.findPlayerView() }
        else -> null
    }
}
