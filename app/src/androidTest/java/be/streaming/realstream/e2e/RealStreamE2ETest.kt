package be.streaming.realstream.e2e

import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Parcours de bout en bout sur l'émulateur Android TV, hors lecture ([PlayerE2ETest]).
 *
 * 1. Premier lancement : écran des CGU → défilement, délai, case à cocher → écran de connexion avec le
 *    code d'activation renvoyé par l'API.
 * 2. Déjà connecté : l'accueil liste les torrents, la fiche détail montre le bouton Lire / les épisodes, et chaque
 *    épisode ouvre son propre lien.
 * 3. Réglages : compte affiché, les 8 langues proposées, le passage en néerlandais recharge l'interface.
 * 4. Arabe : l'interface est en miroir (RTL) et traduite.
 * 5. Connexion complète : jeton chiffré sur le disque, effacé à la déconnexion. Jeton expiré : renouvelé sans rien
 *    montrer ; accès révoqué : retour à la connexion.
 * 6. Télécommande seule : de l'accueil à la fiche d'un film, puis Retour.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class RealStreamE2ETest : E2ETest() {

    @Test
    fun firstLaunch_consentThenActivationCodeFromApi() {
        launch()
        waitForText("Terms of Use & Legal Notices")
        // Tant qu'on n'a pas défilé jusqu'en bas, le bouton affiche l'invite de défilement
        // (texte présent deux fois : l'indication sous le texte et le libellé du bouton)
        compose.onAllNodesWithText("Scroll to the bottom to continue", substring = true).onFirst().assertIsDisplayed()

        // Défiler jusqu'en bas des textes légaux (action sémantique de la zone défilante)
        compose.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 1_000_000f) }
        compose.onNode(isToggleable()).performClick()
        // Compte à rebours de 5 s une fois en bas, puis le bouton devient « Accept & Continue »
        waitForText("Accept & Continue", timeoutMs = 25_000)
        compose.onNodeWithText("Accept & Continue").performClick()

        // Écran de connexion : le code d'activation vient du faux Real-Debrid
        waitForText(FakeRealDebrid.USER_CODE)
        compose.onNodeWithText("Connect your account").assertIsDisplayed()
    }

    @Test
    fun loggedIn_homeListsTorrentsAndOpensDetail() {
        acceptedTerms(); loggedIn()
        launch()

        waitForText(FakeRealDebrid.USERNAME, substring = true)
        waitForText(FakeRealDebrid.MOVIE_FILENAME)
        compose.onNodeWithText(FakeRealDebrid.SERIES_FILENAME).assertIsDisplayed()

        // Film : un seul fichier vidéo → bouton Lire
        compose.onNodeWithText(FakeRealDebrid.MOVIE_FILENAME).performClick()
        waitForText("Play", substring = true)
        compose.onNodeWithText("Back").assertIsDisplayed()
        compose.onNodeWithText("Back").performClick()

        // Série : deux fichiers → section Épisodes
        waitForText(FakeRealDebrid.SERIES_FILENAME)
        compose.onNodeWithText(FakeRealDebrid.SERIES_FILENAME).performClick()
        waitForText("Episodes")
        compose.onNodeWithText(FakeRealDebrid.EPISODE_2).assertIsDisplayed()
    }

    /** Un titre connu de TMDB remplace le nom du fichier sur l'accueil et sur la fiche. */
    @Test
    fun tmdb_titleAndSummaryReplaceTheFilename() {
        acceptedTerms(); loggedIn()
        tmdb.movies["Big Buck Bunny"] = BUNNY
        launch()

        waitForText("The Big Rabbit")
        compose.onNodeWithText("The Big Rabbit").performClick()
        waitForText("A peaceful rabbit settles scores.")
        compose.onNodeWithText("The Big Rabbit").assertIsDisplayed()
    }

    /** Le premier fichier du torrent n'est pas sélectionné : chaque épisode doit quand même ouvrir son propre lien. */
    @Test
    fun episode_opensItsOwnLink() {
        acceptedTerms(); loggedIn()
        launch()
        waitForText(FakeRealDebrid.SERIES_FILENAME)
        compose.onNodeWithText(FakeRealDebrid.SERIES_FILENAME).performClick()
        waitForText("Episodes")

        compose.onNodeWithText(FakeRealDebrid.EPISODE_2).performClick()
        compose.waitUntil(15_000) { fake.requestedLinks.isNotEmpty() }
        assertEquals(listOf(FakeRealDebrid.EPISODE_2_LINK), fake.requestedLinks)
    }

    @Test
    fun settings_showsAccountAndEightLanguages_switchToDutch() {
        acceptedTerms(); loggedIn()
        tmdb.movies["Big Buck Bunny"] = BUNNY
        launch()
        waitForText(FakeRealDebrid.USERNAME, substring = true)
        waitForText("The Big Rabbit")

        compose.onNodeWithContentDescription("Settings").performClick()
        waitForText("Connected account")
        compose.onNodeWithText(FakeRealDebrid.USERNAME).assertIsDisplayed()

        val endonyms = listOf("Français", "English", "Nederlands", "Español", "Italiano", "Türkçe", "Русский", "العربية")
        endonyms.forEach { compose.onNodeWithText(it).performScrollTo().assertIsDisplayed() }

        compose.onNodeWithText("Nederlands").performClick()
        // L'activité est recréée dans la langue choisie
        waitForText("Instellingen")
        compose.onNodeWithText("Systeemtaal").performScrollTo().assertIsDisplayed()
        // Les titres déjà affichés suivent aussi
        press(KeyEvent.KEYCODE_BACK)
        waitForText("Het Grote Konijn")
    }

    @Test
    fun arabic_isTranslatedAndRightToLeft() {
        acceptedTerms(); loggedIn(); language("ar")
        launch()

        waitForText("تورنتاتي")
        // Le nœud du titre arabe est mis en page de droite à gauche
        val direction = compose.onAllNodesWithText("تورنتاتي").onFirst().fetchSemanticsNode().layoutInfo.layoutDirection
        assertEquals(LayoutDirection.Rtl, direction)
    }

    /** Connexion complète, puis lecture des fichiers de l'app : aucun secret en clair sur le disque. */
    @Test
    fun login_storesTokenEncrypted_logoutErasesIt() {
        acceptedTerms()
        fake.pendingAuthorization = false
        launch()
        waitForText(FakeRealDebrid.USERNAME, substring = true, timeoutMs = 30_000)

        assertEquals("e2e-token", securePrefs.getString("access_token", null))
        val stored = listOf("shared_prefs", "databases", "files", "cache")
            .flatMap { File(context.applicationInfo.dataDir, it).walkTopDown() }
            .filter { it.isFile }
        assertTrue("Le fichier du jeton est introuvable", stored.any { it.name == "realstream_secure_prefs.xml" })
        listOf("e2e-token", "SECRET", "access_token").forEach { secret ->
            val leaks = stored.filter { secret in it.readBytes().toString(Charsets.ISO_8859_1) }
            assertEquals("« $secret » est en clair dans $leaks", emptyList<File>(), leaks)
        }

        compose.onNodeWithContentDescription("Settings").performClick()
        waitForText("Log out")
        compose.onNodeWithText("Log out").performClick()
        waitForText("Confirm")
        compose.onNodeWithText("Confirm").performClick()
        waitForText(FakeRealDebrid.USER_CODE)
        assertEquals(emptySet<String>(), securePrefs.all.keys)
    }

    /** Jeton expiré : l'app en demande un nouveau, l'utilisateur ne voit que sa liste. */
    @Test
    fun expiredToken_isRenewedSilently() {
        acceptedTerms(); loggedIn()
        fake.validToken = FakeRealDebrid.RENEWED_TOKEN
        launch()
        waitForText(FakeRealDebrid.MOVIE_FILENAME)
        assertEquals(FakeRealDebrid.RENEWED_TOKEN, securePrefs.getString("access_token", null))
    }

    /** Accès révoqué sur real-debrid.com : retour à l'écran de connexion, plus aucun secret sur l'appareil. */
    @Test
    fun revokedSession_returnsToLogin() {
        acceptedTerms(); loggedIn()
        fake.validToken = "aucun"
        fake.refreshRefused = true
        launch()
        waitForText(FakeRealDebrid.USER_CODE)
        assertEquals(emptySet<String>(), securePrefs.all.keys)
    }

    /** De l'accueil à la fiche d'un film avec les seules touches de la télécommande, puis Retour. */
    @Test
    fun remoteOnly_homeToDetailAndBack() {
        acceptedTerms(); loggedIn()
        launch()
        waitForText(FakeRealDebrid.MOVIE_FILENAME)

        val movieFocused = hasText(FakeRealDebrid.MOVIE_FILENAME) and isFocused()
        var presses = 0
        while (compose.onAllNodes(movieFocused).fetchSemanticsNodes().isEmpty()) {
            check(presses < 20) { "La carte du film n'est jamais atteinte à la télécommande" }
            // Descendre jusqu'aux cartes, puis revenir vers la première
            press(if (presses < 6) KeyEvent.KEYCODE_DPAD_DOWN else KeyEvent.KEYCODE_DPAD_LEFT)
            presses++
        }
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        waitForText("Play", substring = true)
        press(KeyEvent.KEYCODE_BACK)
        waitForText(FakeRealDebrid.SERIES_FILENAME)
        // Le focus revient sur le film qu'on vient de quitter
        compose.waitUntil(5_000) { compose.onAllNodes(movieFocused).fetchSemanticsNodes().isNotEmpty() }
    }

    private companion object {
        val BUNNY = mapOf(
            "en" to ("The Big Rabbit" to "A peaceful rabbit settles scores."),
            "nl" to ("Het Grote Konijn" to "Een vreedzaam konijn rekent af.")
        )
    }
}
