package be.streaming.realstream.ux

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import be.streaming.realstream.core.domain.fake.torrent
import be.streaming.realstream.core.domain.model.ApiException
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.feature.auth.AuthScreen
import be.streaming.realstream.feature.player.PlayerScreen
import be.streaming.realstream.feature.torrents.DetailScreen
import be.streaming.realstream.feature.torrents.FirstLaunchScreen
import be.streaming.realstream.feature.torrents.LibraryScreen
import be.streaming.realstream.feature.torrents.SearchScreen
import be.streaming.realstream.feature.torrents.SettingsScreen
import io.mockk.coEvery
import io.mockk.coVerify
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import be.streaming.realstream.core.designsystem.R as DesignR
import be.streaming.realstream.feature.auth.R as AuthR
import be.streaming.realstream.feature.player.R as PlayerR
import be.streaming.realstream.feature.torrents.R as TorrentsR

/**
 * Les parcours à la télécommande seule : où est le focus, et ce que fait chaque touche. De gauche à droite, et de droite à
 * gauche (arabe).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
class RemoteControlTest(language: String) : TvScreenTest(language) {

    // ── Première ouverture et connexion ───────────────────────────────────────────────────────────

    @Test
    fun `terms are accepted only once read to the end`() {
        var accepted = 0
        show { FirstLaunchScreen(onAccepted = { accepted++ }) }
        val accept = string(TorrentsR.string.first_launch_accept)
        val presses = pressUntilFocused(Key.DirectionDown, accept)
        assertTrue("Le texte ne défile pas", presses > 3)
        assertEquals("Accepté avant l'appui sur le bouton", 0, accepted)
        press(Key.DirectionCenter)
        assertEquals(1, accepted)
    }

    @Test
    fun `leaving the login asks first, with the focus on staying`() {
        val viewModel = SampleApp().login()
        show { AuthScreen(onAuthenticated = {}, viewModel = viewModel) }
        back()
        assertFocused(string(AuthR.string.auth_cancel_continue))
        press(Key.DirectionCenter)
        assertFalse(isShown(string(AuthR.string.auth_cancel_continue)))
        compose.onNodeWithText("ABCD 1234").assertIsDisplayed()

        back()
        press(forward)
        press(Key.DirectionCenter)
        assertTrue("« Quitter » ne quitte pas", compose.activity.isFinishing)
    }

    // ── Accueil ───────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `home opens on the first card, and comes back to the one that was opened`() {
        val home = Home(SampleApp())
        waitFor(Sample.DUNE)
        assertFocused(Sample.STRANGELOVE, "En arrivant :")

        press(Key.DirectionDown)
        assertFocused(Sample.DUNE, "Une rangée plus bas :")
        press(forward, times = 2)
        assertFocused(Sample.UNKNOWN)
        press(Key.DirectionCenter)
        assertEquals(Sample.unknown.id, home.opened)

        home.comeBack()
        assertFocused(Sample.UNKNOWN, "Au retour de la fiche :")
    }

    @Test
    fun `the arrows stay in a row until its end`() {
        Home(SampleApp())
        waitFor(Sample.DUNE)
        press(forward, times = 5) // deux cartes seulement
        assertFocused(Sample.FOUNDATION)
        press(backward, times = 5)
        assertFocused(Sample.STRANGELOVE)
    }

    @Test
    fun `OK on a started title plays it`() {
        val home = Home(SampleApp())
        waitFor(Sample.DUNE)
        press(Key.DirectionCenter)
        assertEquals("lien-strangelove", home.played)
    }

    @Test
    fun `back goes to the menu, then home, then leaves after a warning`() {
        Home(SampleApp())
        waitFor(Sample.DUNE)
        pressUntilFocused(Key.DirectionUp, string(TorrentsR.string.tab_home))
        press(forward)
        assertFocused(string(TorrentsR.string.tab_movies))
        press(Key.DirectionDown)
        assertFocused(Sample.DUNE, "Du menu à la grille :")

        back()
        assertFocused(string(TorrentsR.string.tab_movies), "Premier retour :")
        back()
        assertFocused(string(TorrentsR.string.tab_home), "Deuxième retour :")
        back()
        assertTrue(isShown(string(TorrentsR.string.home_back_to_exit)))
        assertFalse(compose.activity.isFinishing)
        back()
        assertTrue(compose.activity.isFinishing)
    }

    @Test
    fun `search and settings give the focus back to their button`() {
        val home = Home(SampleApp())
        waitFor(Sample.DUNE)
        pressUntilFocused(Key.DirectionUp, string(TorrentsR.string.tab_home))
        pressUntilFocused(forward, string(TorrentsR.string.settings_title))
        press(Key.DirectionCenter)
        assertEquals("paramètres", home.opened)
        home.comeBack()
        assertFocused(string(TorrentsR.string.settings_title))
    }

    // ── Menu d'un titre ───────────────────────────────────────────────────────────────────────────

    @Test
    fun `holding OK opens the menu of a title, and back returns to its card`() {
        Home(SampleApp())
        waitFor(Sample.DUNE)
        press(Key.DirectionDown)
        holdOk()
        assertFocused(string(TorrentsR.string.play))
        assertHighlighted(string(TorrentsR.string.play))
        back()
        assertFalse(isShown(string(TorrentsR.string.favorite_add)))
        assertFocused(Sample.DUNE)
    }

    @Test
    fun `a title removed from favorites leaves the focus on its neighbour, then on the tab`() {
        Home(SampleApp(favorites = listOf(Sample.dune, Sample.unknown)))
        waitFor(Sample.DUNE)
        pressUntilFocused(Key.DirectionUp, string(TorrentsR.string.tab_home))
        press(forward, times = 3)
        press(Key.DirectionDown)
        assertFocused(Sample.DUNE)

        removeFromFavorites()
        waitUntilFocused(Sample.UNKNOWN)
        removeFromFavorites()
        waitFor(string(TorrentsR.string.favorites_empty))
        waitUntilFocused(string(TorrentsR.string.tab_favorites))
    }

    private fun removeFromFavorites() {
        holdOk()
        pressUntilFocused(Key.DirectionDown, string(TorrentsR.string.favorite_remove))
        press(Key.DirectionCenter)
    }

    @Test
    fun `starting over forgets the position`() {
        val app = SampleApp()
        val home = Home(app)
        waitFor(Sample.DUNE)
        holdOk()
        press(Key.DirectionDown)
        assertFocused(string(TorrentsR.string.restart))
        press(Key.DirectionCenter)
        assertEquals("lien-strangelove", home.played)
        assertNull(runBlocking { app.history.get("lien-strangelove") })
    }

    // ── Films ─────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `movies are browsed row by row, and sorted`() {
        val movies = (1..20).map { torrent("%02d".format(it), "Film.%02d.2020.mkv".format(it), bytes = it * 1_000L) }
        Home(SampleApp(movies, history = emptyList()))
        waitFor("Film 20 2020")
        pressUntilFocused(Key.DirectionUp, string(TorrentsR.string.tab_home))
        press(forward)
        press(Key.DirectionDown)
        assertFocused("Film 20 2020", "Le dernier ajouté d'abord :")
        press(Key.DirectionDown)
        assertFocused("Film 14 2020", "Six affiches par rangée :")
        press(forward, times = 9)
        assertFocused("Film 09 2020", "Au bout de la rangée :")

        press(backward, times = 3)
        press(Key.DirectionUp, times = 2)
        assertFocused(string(TorrentsR.string.sort_recent), "Au-dessus de la première rangée, le tri :")
        press(forward)
        assertFocused(string(TorrentsR.string.sort_name))
        press(Key.DirectionCenter)
        compose.waitUntil(10_000) { !isShown("Film 20 2020") }
        press(Key.DirectionDown)
        assertFocused("Film 01 2020", "Après un tri, on repart du début :")
        press(Key.DirectionUp, times = 2)
        assertFocused(string(TorrentsR.string.tab_movies), "Au-dessus du tri, l'onglet où l'on est :")
    }

    // ── Recherche ─────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `down goes from the search field to the first result`() {
        val viewModel = SampleApp().library()
        var opened: String? = null
        show { SearchScreen(onOpenTitle = { opened = it }, onPlay = { _, _, _ -> }, viewModel = viewModel) }
        waitFor(Sample.STRANGELOVE)
        compose.onNode(isFocused()).performTextInput("folamour") // le titre donné par TMDB, pas celui du fichier
        compose.waitUntil(10_000) { !isShown(Sample.DUNE) }
        press(Key.DirectionDown)
        assertFocused(Sample.STRANGELOVE)
        press(Key.DirectionCenter)
        assertEquals(Sample.strangelove.id, opened)

        press(Key.DirectionUp)
        press(forward)
        assertFocused(string(TorrentsR.string.search_clear))
        press(Key.DirectionCenter)
        waitFor(Sample.DUNE)
        assertFocused(string(TorrentsR.string.search_hint), "Une fois effacé :")
    }

    // ── Fiches ────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `a movie resumes, or starts over`() {
        val app = SampleApp()
        val played = showDetail(app, Sample.strangelove)
        waitFor(Sample.STRANGELOVE)
        assertFocused(string(TorrentsR.string.resume_at, positionText(1, 14, 20)))
        press(forward)
        assertFocused(string(TorrentsR.string.restart))
        press(Key.DirectionCenter)
        assertEquals(listOf("lien-strangelove"), played)
        assertNull(runBlocking { app.history.get("lien-strangelove") })
    }

    @Test
    fun `a series opens on the episode to watch, and changes season`() {
        val played = showDetail(SampleApp(knownByTmdb = false), Sample.seasonTwo)
        waitFor(string(TorrentsR.string.episode, 4))
        assertFocused(string(TorrentsR.string.episode, 4))
        press(forward)
        assertFocused(string(TorrentsR.string.episode, 5))
        press(Key.DirectionCenter)
        assertEquals(listOf("lien-fondation-1-5"), played)

        press(Key.DirectionUp)
        assertFocused(string(TorrentsR.string.season, 1))
        press(forward)
        assertFocused(string(TorrentsR.string.season, 2))
        press(Key.DirectionDown)
        assertFocused(string(TorrentsR.string.episode, 1), "Au début de l'autre saison :")
        press(backward, times = 3)
        assertFocused(string(TorrentsR.string.episode, 1), "Avant le premier épisode, il n'y a rien :")
    }

    // ── Paramètres ────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `a section opens on the current choice`() {
        val viewModel = SampleApp().settings()
        show { SettingsScreen(onLogout = {}, onBack = {}, viewModel = viewModel) }
        waitFor("mohamed")
        press(Key.DirectionDown)
        press(forward)
        assertFocused("RealStream")
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        press(backward)
        assertFocused(string(TorrentsR.string.settings_section_player), "En revenant aux rubriques :")
        press(forward)
        assertFocused("VLC", "Le lecteur qu'on vient de choisir :")
    }

    @Test
    fun `legal notices are read to the end, and back returns to the list`() {
        val viewModel = SampleApp().settings()
        show { SettingsScreen(onLogout = {}, onBack = {}, viewModel = viewModel) }
        waitFor("mohamed")
        press(Key.DirectionDown, times = 3)
        press(forward)
        press(Key.DirectionDown)
        assertFocused(string(TorrentsR.string.settings_legal))
        press(Key.DirectionCenter)
        assertFalse(isShown(string(TorrentsR.string.settings_title)))
        press(Key.DirectionDown, times = 3)
        back()
        assertFocused(string(TorrentsR.string.settings_legal))
    }

    // ── Lecteur ───────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `a video that does not open can be retried or left`() {
        var left = 0
        val app = SampleApp()
        coEvery { app.streams.unrestrictLink(any()) } returns Result.failure(ApiException(503))
        val viewModel = app.player()
        show { PlayerScreen("lien-dune", Sample.DUNE, Sample.dune.id, onBack = { left++ }, viewModel = viewModel) }
        waitFor(string(DesignR.string.message_service_unavailable))
        assertFocused(string(DesignR.string.error_retry))
        press(Key.DirectionCenter)
        coVerify(exactly = 2) { app.streams.unrestrictLink("lien-dune") }

        press(forward)
        assertFocused(string(DesignR.string.error_back))
        press(Key.DirectionCenter)
        assertEquals(1, left)
    }

    @Test
    fun `the next episode can be stopped`() {
        var left = 0
        val viewModel = SampleApp().player()
        show { PlayerScreen("lien-fondation-1-4", Sample.FOUNDATION, Sample.seasonOne.id, onBack = { left++ }, viewModel = viewModel) }
        compose.waitUntil(10_000) { viewModel.nowPlaying.value.next != null }
        compose.runOnUiThread { viewModel.onPlaybackEnded(durationMs = 3_120_000L) }
        waitFor(string(PlayerR.string.player_play_now))
        press(forward)
        assertFocused(string(PlayerR.string.player_stop_here))
        press(Key.DirectionCenter)
        assertEquals(1, left)
    }

    // ──────────────────────────────────────────────────────────────────────────────────────────────

    /** Les listes se mettent à jour hors du fil de l'écran : on laisse au focus le temps d'arriver. */
    private fun waitUntilFocused(name: String) {
        runCatching {
            compose.waitUntil(10_000) { compose.onAllNodes(named(name)).fetchSemanticsNodes().any { isFocused().matches(it) } }
        }
        assertFocused(name)
    }

    /** L'accueil dans la navigation de l'app : ouvrir un autre écran le retire, revenir le rétablit. */
    private inner class Home(app: SampleApp) {
        var opened by mutableStateOf<String?>(null)
            private set
        var played: String? = null
            private set
        private val viewModel = app.library()

        init {
            show {
                val screens = rememberSaveableStateHolder()
                if (opened == null) screens.SaveableStateProvider("accueil") {
                    LibraryScreen(
                        onOpenTitle = { opened = it },
                        onPlay = { link, _, _ -> played = link },
                        onOpenSearch = { opened = "recherche" },
                        onOpenSettings = { opened = "paramètres" },
                        viewModel = viewModel
                    )
                }
            }
        }

        fun comeBack() {
            compose.runOnUiThread { opened = null }
            compose.waitForIdle()
        }
    }

    /** @return les liens des vidéos lancées, dans l'ordre */
    private fun showDetail(app: SampleApp, torrent: Torrent): List<String> {
        val played = mutableListOf<String>()
        val viewModel = app.detail()
        show { DetailScreen(torrent.id, onPlay = { link, _, _ -> played += link }, onBack = {}, viewModel = viewModel) }
        return played
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = listOf(arrayOf("fr"), arrayOf("ar"))
    }
}
