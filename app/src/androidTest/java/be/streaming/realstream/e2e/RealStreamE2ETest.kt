package be.streaming.realstream.e2e

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.streaming.realstream.e2e.FakeRealDebrid.Companion.MOVIE
import be.streaming.realstream.e2e.FakeRealDebrid.Companion.SERIES
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Parcours de bout en bout sur l'émulateur Android TV, hors lecture ([PlayerE2ETest]).
 *
 * 1. Première ouverture : les textes légaux se lisent jusqu'en bas avant d'accepter, puis vient la connexion, avec le code
 *    d'activation renvoyé par l'API.
 * 2. Déjà connecté : l'accueil range les titres, la fiche d'un film se lit, chaque épisode ouvre son propre lien.
 * 3. Paramètres : compte affiché, les 8 langues proposées, le passage en néerlandais recharge l'interface.
 * 4. Arabe : l'interface est en miroir (RTL) et traduite.
 * 5. Connexion complète : jeton chiffré sur le disque, effacé à la déconnexion. Jeton expiré : renouvelé sans rien
 *    montrer ; accès révoqué : retour à la connexion.
 * 6. Télécommande : de l'accueil à la fiche d'un film, puis Retour ; OK maintenu ajoute aux favoris, qui restent, ou supprime.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class RealStreamE2ETest : E2ETest(onTelevision = true) {

    @Test
    fun firstLaunch_readTermsThenActivationCodeFromApi() {
        launch()
        waitFor("Before you start")
        waitFor("Scroll to the bottom to accept")
        pressUntilFocused(KeyEvent.KEYCODE_DPAD_DOWN, "Accept and continue")
        press(KeyEvent.KEYCODE_DPAD_CENTER)

        // Écran de connexion : le code d'activation vient du faux Real-Debrid
        waitFor("ABCD 1234")
        compose.onNodeWithText("Connect your Real-Debrid account").assertIsDisplayed()
    }

    /** Le premier fichier du torrent n'est pas sélectionné : chaque épisode doit quand même ouvrir son propre lien. */
    @Test
    fun loggedIn_libraryThenDetailsAndEpisodes() {
        acceptedTerms(); loggedIn()
        launch()

        waitFor(MOVIE)
        choose(MOVIE)
        waitFor("Play")
        press(KeyEvent.KEYCODE_BACK)

        waitFor(SERIES)
        choose(SERIES)
        waitFor("Season 1")
        choose("Episode 2")
        compose.waitUntil(15_000) { fake.requestedLinks.isNotEmpty() }
        assertEquals(listOf(FakeRealDebrid.EPISODE_2_LINK), fake.requestedLinks)
    }

    /** Un titre connu de TMDB remplace le nom du fichier sur l'accueil et sur la fiche. */
    @Test
    fun tmdb_titleAndSummaryReplaceTheFilename() {
        acceptedTerms(); loggedIn()
        tmdb.movies["Big Buck Bunny"] = BUNNY
        launch()

        waitFor("The Big Rabbit")
        choose("The Big Rabbit")
        waitFor("Play")
        waitFor("A peaceful rabbit settles scores.")
        compose.onNodeWithText("The Big Rabbit").assertIsDisplayed()
    }

    @Test
    fun settings_showsAccountAndEightLanguages_switchToDutch() {
        acceptedTerms(); loggedIn()
        tmdb.movies["Big Buck Bunny"] = BUNNY
        launch()
        waitFor("The Big Rabbit")

        choose("Settings")
        waitFor(FakeRealDebrid.USERNAME)
        pressUntilFocused(KeyEvent.KEYCODE_DPAD_DOWN, "Language")
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        waitUntilFocused("Device language") // le choix en cours
        val endonyms = listOf("Français", "English", "Nederlands", "Español", "Italiano", "Türkçe", "Русский", "العربية")
        endonyms.forEach { compose.onNodeWithText(it).assertIsDisplayed() }

        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        waitUntilFocused("Nederlands")
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        // L'activité est recréée dans la langue choisie, au même endroit
        waitFor("Instellingen")
        waitUntilFocused("Nederlands")
        // Les titres déjà affichés suivent aussi
        press(KeyEvent.KEYCODE_BACK)
        waitFor("Het Grote Konijn")
    }

    @Test
    fun arabic_isTranslatedAndRightToLeft() {
        acceptedTerms(); loggedIn(); language("ar")
        launch()

        waitFor("الرئيسية")
        val direction = compose.onAllNodesWithText("الرئيسية").onFirst().fetchSemanticsNode().layoutInfo.layoutDirection
        assertEquals(LayoutDirection.Rtl, direction)
    }

    /** Connexion complète, puis lecture des fichiers de l'app : aucun secret en clair sur le disque. */
    @Test
    fun login_storesTokenEncrypted_logoutErasesIt() {
        acceptedTerms()
        fake.pendingAuthorization = false
        launch()
        waitFor(MOVIE, timeoutMs = 30_000)

        assertEquals("e2e-token", securePrefs.getString("access_token", null))
        val stored = listOf("shared_prefs", "databases", "files", "cache")
            .flatMap { File(context.applicationInfo.dataDir, it).walkTopDown() }
            .filter { it.isFile }
        assertTrue("Le fichier du jeton est introuvable", stored.any { it.name == "realstream_secure_prefs.xml" })
        listOf("e2e-token", "SECRET", "access_token").forEach { secret ->
            val leaks = stored.filter { secret in it.readBytes().toString(Charsets.ISO_8859_1) }
            assertEquals("« $secret » est en clair dans $leaks", emptyList<File>(), leaks)
        }

        choose("Settings")
        waitFor("Log out")
        choose("Log out")
        waitFor("Log out?")
        choose("Log out")
        waitFor("ABCD 1234")
        assertEquals(emptySet<String>(), securePrefs.all.keys)
    }

    /** Jeton expiré : l'app en demande un nouveau, l'utilisateur ne voit que sa bibliothèque. */
    @Test
    fun expiredToken_isRenewedSilently() {
        acceptedTerms(); loggedIn()
        fake.validToken = FakeRealDebrid.RENEWED_TOKEN
        launch()
        waitFor(MOVIE)
        assertEquals(FakeRealDebrid.RENEWED_TOKEN, securePrefs.getString("access_token", null))
    }

    /** Accès révoqué sur real-debrid.com : retour à l'écran de connexion, plus aucun secret sur l'appareil. */
    @Test
    fun revokedSession_returnsToLogin() {
        acceptedTerms(); loggedIn()
        fake.validToken = "aucun"
        fake.refreshRefused = true
        launch()
        waitFor("ABCD 1234")
        assertEquals(emptySet<String>(), securePrefs.all.keys)
    }

    /** De l'accueil à la fiche d'un film avec les seules touches de la télécommande, puis Retour. */
    @Test
    fun remoteOnly_homeToDetailAndBack() {
        acceptedTerms(); loggedIn()
        launch()
        waitFor(MOVIE)
        waitUntilFocused(SERIES) // le dernier ajouté
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        waitUntilFocused(MOVIE)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        waitUntilFocused("Play")
        press(KeyEvent.KEYCODE_BACK)
        // Le focus revient sur le film qu'on vient de quitter
        waitUntilFocused(MOVIE)
    }

    @Test
    fun holdingOk_addsToFavorites_whichStay() {
        acceptedTerms(); loggedIn()
        launch()
        waitFor(MOVIE)
        waitUntilFocused(SERIES)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        holdOk()
        // La touche encore enfoncée n'a rien choisi dans le menu qui vient de s'ouvrir
        waitUntilFocused("Play")
        assertEquals(emptyList<String>(), fake.requestedLinks)
        pressUntilFocused(KeyEvent.KEYCODE_DPAD_DOWN, "Add to favorites")
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        waitUntilFocused(MOVIE)

        scenario?.close()
        launch()
        waitFor(MOVIE)
        choose("Favorites")
        waitFor("Sort by")
        assertTrue(isShown(MOVIE))
        assertEquals("Un autre titre est dans les favoris", false, isShown(SERIES))
    }

    /** Le film quitte le compte, la bibliothèque et l'appareil ; le relancer ne le fait pas revenir. */
    @Test
    fun deletingAMovie_removesItFromTheAccount() {
        acceptedTerms(); loggedIn()
        launch()
        waitFor(MOVIE)
        waitUntilFocused(SERIES)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        holdOk()
        waitUntilFocused("Play")
        pressUntilFocused(KeyEvent.KEYCODE_DPAD_DOWN, "Delete from Real-Debrid")
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        waitUntilFocused("Keep")
        assertEquals(emptySet<String>(), fake.deletedTorrents.toSet())
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        waitUntilFocused("Delete")
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        waitUntilFocused(SERIES) // sa voisine
        assertEquals(setOf(FakeRealDebrid.MOVIE_ID), fake.deletedTorrents.toSet())
        assertEquals(false, isShown(MOVIE))

        scenario?.close()
        launch()
        waitFor(SERIES)
        assertEquals("Il est revenu", false, isShown(MOVIE))
    }

    private companion object {
        val BUNNY = mapOf(
            "en" to ("The Big Rabbit" to "A peaceful rabbit settles scores."),
            "nl" to ("Het Grote Konijn" to "Een vreedzaam konijn rekent af.")
        )
    }
}
