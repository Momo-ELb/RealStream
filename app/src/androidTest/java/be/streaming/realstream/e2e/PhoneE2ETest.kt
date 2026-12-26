@file:OptIn(UnstableApi::class)

package be.streaming.realstream.e2e

import android.accessibilityservice.AccessibilityService
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import be.streaming.realstream.MainActivity
import be.streaming.realstream.e2e.FakeRealDebrid.Companion.MOVIE
import be.streaming.realstream.e2e.FakeRealDebrid.Companion.SERIES
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Parcours de bout en bout sur l'émulateur d'un téléphone.
 *
 * 1. Première ouverture : on accepte au bout des textes, le code se copie, et la bibliothèque s'ouvre dès que Real-Debrid confirme.
 * 2. La barre du bas mène partout, même depuis une fiche.
 * 3. Lecture d'une vraie vidéo : l'écran se couche, et les gestes agissent sur elle.
 * 4. Quitter l'app pendant la lecture : la vidéo continue dans une petite fenêtre.
 * 5. Les boutons d'un casque changent d'épisode.
 * 6. Fin d'un épisode : on peut s'arrêter là, et la fiche propose le suivant.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class PhoneE2ETest : PlaybackE2ETest(onTelevision = false) {

    @Test
    fun firstLaunch_acceptTheTerms_copyTheCode_thenTheLibraryOpens() {
        launch()
        waitFor("Before you start")
        compose.onNodeWithText("Accept and continue").performScrollTo().performClick()

        waitFor("ABCD 1234")
        assertEquals("Un téléphone se tient debout", Configuration.ORIENTATION_PORTRAIT, orientation())
        choose("Copy code")
        waitFor("Code copied")
        val copied = onActivity { it.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text }
        assertEquals(FakeRealDebrid.USER_CODE, copied?.toString())

        fake.pendingAuthorization = false
        waitFor(MOVIE, timeoutMs = 30_000)
    }

    @Test
    fun theBarLeadsEverywhere_evenFromAPage() {
        acceptedTerms(); loggedIn()
        launch()
        waitFor("View details") // le dernier ajout, en grand
        choose("View details")
        waitFor("Season 1")

        choose("Movies")
        waitFor(MOVIE)
        choose(MOVIE)
        waitFor("Add to favorites")
        choose("Add to favorites")
        waitFor("Remove from favorites")
        choose("Back")
        waitFor("Largest") // le tri : on est revenu aux films

        choose("Favorites")
        waitFor(MOVIE)
        choose("Search")
        waitFor("Your whole library")
        compose.onNode(hasSetTextAction()).performTextInput("sint")
        compose.waitUntil(15_000) { isShown(SERIES) && !isShown(MOVIE) }
        waitUntil("Le clavier ne s'affiche pas") { isKeyboardShown() }
        compose.onNode(hasSetTextAction()).performImeAction() // « Rechercher », sur le clavier
        waitUntil("Le clavier reste affiché") { !isKeyboardShown() }
        press(KeyEvent.KEYCODE_BACK)
        waitFor("View details")
    }

    @Test
    fun playback_turnsTheScreen_andFollowsTheFingers() {
        play(MOVIE)
        waitUntil("L'écran ne se couche pas") { orientation() == Configuration.ORIENTATION_LANDSCAPE }

        // Les commandes s'effacent d'elles-mêmes ; un toucher les ramène
        waitUntil("Les commandes restent affichées") { !isShown(FORWARD) }
        showControls()
        choose("Pause")
        waitUntil("Le bouton ne met pas en pause") { onPlayer { it.playWhenReady } == false }
        choose("Resume playback")
        waitUntil("Le bouton ne relance pas la lecture") { onPlayer { it.isPlaying } == true }

        // Deux touchers à droite : 10 secondes plus loin
        val before = position()
        image().performTouchInput { doubleClick(Offset(width * 0.85f, height * 0.4f)) }
        waitFor("10 seconds")
        waitUntil("Toucher deux fois n'avance pas de 10 s", timeoutMs = 5_000) { onPlayer { it.currentPosition >= before + 10_000 } == true }
        waitUntil("L'annonce du saut reste affichée") { !isShown("10 seconds") }

        // La ligne de temps, tirée jusqu'au milieu
        showControls()
        compose.onNodeWithContentDescription("Position in the video").performTouchInput {
            swipe(Offset(width * 0.2f, centerY), Offset(width * 0.5f, centerY), durationMillis = 400)
        }
        waitUntil("La vidéo ne suit pas le doigt", timeoutMs = 5_000) { onPlayer { it.currentPosition in 28_000L..40_000L } == true }

        pressOnHeadset(KeyEvent.KEYCODE_MEDIA_PAUSE) // la mire ne dure que 60 s : elle finirait pendant qu'on choisit
        waitUntil("Le casque ne met pas en pause") { onPlayer { it.playWhenReady } == false }
        showControls()
        choose("Audio and subtitles")
        waitFor("None")
        compose.onAllNodes(named("English") and hasClickAction()).onFirst().performClick()
        waitUntil("Pas de sous-titres anglais") { selectedLanguages(C.TRACK_TYPE_TEXT) == listOf("en") }
        press(KeyEvent.KEYCODE_BACK)
        waitUntil("Le panneau reste ouvert") { !isShown("None") }
        assertTrue("Retour quitte au lieu de fermer le panneau", isInPlayer())

        press(KeyEvent.KEYCODE_BACK)
        waitUntil("Retour ne quitte pas") { !isInPlayer() }
        waitFor("Resume at 0:", substring = true)
        waitUntil("L'écran reste couché") { orientation() == Configuration.ORIENTATION_PORTRAIT }
        compose.onNodeWithText("Favorites").assertIsDisplayed() // la barre est revenue
    }

    @Test
    fun leavingTheApp_keepsTheVideoInASmallWindow() {
        play(MOVIE)
        InstrumentationRegistry.getInstrumentation().uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        waitUntil("La vidéo ne passe pas dans une petite fenêtre") { isInSmallWindow() }
        waitForPlayback(from = position() + 1_000)

        // Il n'y a rien avant ce film : ce bouton de la petite fenêtre ne doit pas le ramener à son début
        val before = position()
        pressOnHeadset(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        SystemClock.sleep(1_000)
        assertTrue("« Précédent » ramène le film à son début", position() >= before)

        // Comme l'icône de l'app
        val icon = Intent.makeMainActivity(ComponentName(context, MainActivity::class.java))
        context.startActivity(icon.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        waitUntil("La vidéo reste dans la petite fenêtre") { !isInSmallWindow() }
        waitForPlayback()
        waitUntil("L'accueil d'Android garde la main") { onActivity { it.hasWindowFocus() } == true } // il prendrait la touche
        press(KeyEvent.KEYCODE_BACK)
        waitUntil("Retour ne quitte pas") { !isInPlayer() }
    }

    @Test
    fun aHeadset_changesEpisode() {
        play(SERIES, "Play episode 1")
        showControls(SERIES)
        waitFor("Episode 2") // le bouton de l'épisode suivant : l'app sait ce qui vient
        pressOnHeadset(KeyEvent.KEYCODE_MEDIA_NEXT)
        waitForPlaybackOf(FakeRealDebrid.EPISODE_2_LINK)
        pressOnHeadset(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        waitForPlaybackOf(FakeRealDebrid.EPISODE_1_LINK)
    }

    @Test
    fun endOfEpisode_canStopThere() {
        play(SERIES, "Play episode 1")
        onPlayer { it.seekTo(58_000) }
        waitFor("Play now", timeoutMs = 30_000)
        choose("Stop here")
        waitUntil("Le lecteur reste affiché") { !isInPlayer() }
        waitFor("Play episode 2")
        assertEquals(listOf(FakeRealDebrid.EPISODE_1_LINK), fake.requestedLinks)
    }

    // ---------------------------------------------------------------------------------------------

    /** L'image du lecteur, sous ses commandes ; elle porte le nom de ce qu'on regarde. */
    private fun image(title: String = MOVIE): SemanticsNodeInteraction = compose.onNode(named(title) and hasClickAction())

    private fun showControls(title: String = MOVIE) {
        // Loin des boutons du milieu
        if (!isShown(FORWARD)) image(title).performTouchInput { click(Offset(width * 0.1f, height * 0.4f)) }
        waitFor(FORWARD)
    }

    /** Le bouton d'un casque, ou celui de la petite fenêtre : Android l'envoie à l'app qui joue. */
    private fun pressOnHeadset(keyCode: Int) {
        val audio = context.getSystemService(AudioManager::class.java)
        listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP).forEach { audio.dispatchMediaKeyEvent(KeyEvent(it, keyCode)) }
    }

    private fun position(): Long = checkNotNull(onPlayer { it.currentPosition })

    private fun isKeyboardShown(): Boolean =
        onActivity { ViewCompat.getRootWindowInsets(it.window.decorView)?.isVisible(WindowInsetsCompat.Type.ime()) } == true

    private fun orientation(): Int? = onActivity { it.resources.configuration.orientation }

    private fun isInSmallWindow(): Boolean = onActivity { it.isInPictureInPictureMode } == true

    private companion object {
        const val FORWARD = "Go forward 10 seconds"
    }
}
