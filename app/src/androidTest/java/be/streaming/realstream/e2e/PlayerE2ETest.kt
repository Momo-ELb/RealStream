@file:OptIn(UnstableApi::class)

package be.streaming.realstream.e2e

import android.content.Intent
import android.media.tv.TvContract.WatchNextPrograms
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.streaming.realstream.e2e.FakeRealDebrid.Companion.MOVIE
import be.streaming.realstream.e2e.FakeRealDebrid.Companion.SERIES
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Lecture d'une vraie vidéo sur un téléviseur, de bout en bout.
 *
 * 1. Touche Accueil : pause, position enregistrée, écran libéré ; au retour, la lecture attend et reprend au même endroit.
 * 2. Fin d'un épisode : il est marqué « Vu », le suivant est annoncé puis démarre tout seul.
 * 3. Télécommande : ← et → déplacent la lecture, OK met en pause, ↓ mène aux boutons, dont les langues ; Retour masque les
 *    commandes, puis quitte.
 * 4. Vidéo injoignable : on peut réessayer à la télécommande, et c'est bien l'épisode en cours qui repart.
 * 5. Générique : le bouton prend le focus, OK mène à la suite.
 * 6. Ligne « Continuer à regarder » de l'accueil Android TV : la carte ouvre le film où il s'est arrêté.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class PlayerE2ETest : PlaybackE2ETest(onTelevision = true) {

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

        // Leur taille et leur décalage : Retour ramène à la ligne qui y menait
        pressUntilFocused(KeyEvent.KEYCODE_DPAD_DOWN, "Size, background and timing")
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        waitUntilFocused("Normal")
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        repeat(2) { press(KeyEvent.KEYCODE_DPAD_DOWN) }
        pressUntilFocused(KeyEvent.KEYCODE_DPAD_LEFT, "Earlier")
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        waitFor("0.25 s earlier")
        press(KeyEvent.KEYCODE_BACK)
        waitUntilFocused("Size, background and timing")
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
    fun speed_changesWhilePlaying_andSoundFollows() {
        play(MOVIE)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        waitUntilFocused("Start over")
        pressUntilFocused(KeyEvent.KEYCODE_DPAD_RIGHT, "Speed, 1×")
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        waitUntilFocused("Normal")
        pressUntilFocused(KeyEvent.KEYCODE_DPAD_DOWN, "2×")
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        waitUntil("La vitesse ne change pas") { onPlayer { it.playbackParameters.speed } == 2f }
        waitUntil("La lecture s'arrête") { onPlayer { it.isPlaying } == true }
        assertEquals("Plus de son à cette vitesse", 1, selectedLanguages(C.TRACK_TYPE_AUDIO)?.size)

        // En trois secondes, le film avance d'au moins quatre
        val before = checkNotNull(onPlayer { it.currentPosition })
        Thread.sleep(3_000)
        val advance = checkNotNull(onPlayer { it.currentPosition }) - before
        assertTrue("Le film n'a avancé que de $advance ms en 3 s", advance > 4_000)
    }

    /** Les chapitres d'un vrai fichier MKV : pendant le générique, OK mène à la suite. */
    @Test
    fun openingCredits_areSkippedWithOk() {
        fake.videoAsset = "intro.mkv"
        play(MOVIE)
        waitUntilFocused("Skip intro", timeoutMs = 20_000) // une fois les commandes masquées
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        waitForPlayback(from = 40_000)
        waitUntil("Le bouton reste après le générique") { !isShown("Skip intro") }
        assertTrue("Les commandes sont revenues", !isShown("Start over"))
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

    /** Retour masque d'abord les commandes, si elles sont affichées. */
    private fun leavePlayer() {
        repeat(2) { if (isInPlayer()) press(KeyEvent.KEYCODE_BACK) }
        waitUntil("Le lecteur reste affiché") { !isInPlayer() }
    }
}
