package be.streaming.realstream.ux

import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import be.streaming.realstream.core.domain.fake.appUpdate
import be.streaming.realstream.core.domain.fake.torrent
import be.streaming.realstream.core.domain.model.ApiException
import be.streaming.realstream.core.domain.model.SubtitleSize
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.UpdateStep
import be.streaming.realstream.feature.auth.AuthScreen
import be.streaming.realstream.feature.player.PlayerScreen
import be.streaming.realstream.feature.torrents.DetailScreen
import be.streaming.realstream.feature.torrents.FirstLaunchScreen
import be.streaming.realstream.feature.torrents.LibraryScreen
import be.streaming.realstream.feature.torrents.SearchScreen
import be.streaming.realstream.feature.torrents.SettingsScreen
import be.streaming.realstream.feature.torrents.UpdateScreen
import be.streaming.realstream.navigation.LoginScreen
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
import org.robolectric.Shadows.shadowOf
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

    // ── Mise à jour ───────────────────────────────────────────────────────────────────────────────

    @Test
    fun `an update waits in the menu, and gives the focus back`() {
        val home = Home(SampleApp(), hasUpdate = true)
        waitFor(Sample.DUNE)
        pressUntilFocused(Key.DirectionUp, string(TorrentsR.string.tab_home))
        press(forward, times = 4)
        assertFocused(string(TorrentsR.string.update_label), "Après le dernier onglet :")
        press(Key.DirectionCenter)
        assertEquals("mise à jour", home.opened)
        home.comeBack()
        assertFocused(string(TorrentsR.string.update_label), "Au retour :")
    }

    @Test
    fun `an update can be reached when the login is stuck`() {
        val viewModel = SampleApp().login()
        var opened = 0
        show { LoginScreen(onAuthenticated = {}, onOpenUpdate = { opened++ }, viewModel = viewModel) }
        pressUntilFocused(Key.DirectionUp, string(TorrentsR.string.update_label))
        press(Key.DirectionCenter)
        assertEquals(1, opened)
    }

    @Test
    fun `OK alone installs an update, once Android allows it`() {
        val app = SampleApp(update = appUpdate()).apply { updates.isAllowed = false }
        val viewModel = app.update()
        show { UpdateScreen(onBack = {}, viewModel = viewModel) }
        assertFocused(string(TorrentsR.string.update_start))
        press(Key.DirectionCenter)
        assertFocused(string(TorrentsR.string.update_open_settings))
        press(Key.DirectionCenter)
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, shadowOf(compose.activity).nextStartedActivity.action)

        app.updates.isAllowed = true
        comeBackToTheApp()
        assertFocused(string(TorrentsR.string.settings_cancel), "Le téléchargement commence de lui-même :")

        var asked = 0
        compose.runOnUiThread { app.updates.advance(UpdateStep.Confirming { asked++ }) }
        assertFocused(string(TorrentsR.string.update_confirm_action))
        assertEquals("La question d'Android s'affiche sans attendre", 1, asked)
        press(Key.DirectionCenter)
        assertEquals("On peut la revoir", 2, asked)
    }

    @Test
    fun `back stops an update, then leaves`() {
        var left = 0
        val app = SampleApp(update = appUpdate())
        val viewModel = app.update()
        show { UpdateScreen(onBack = { left++ }, viewModel = viewModel) }
        press(Key.DirectionCenter)
        assertTrue(app.updates.isInstalling)
        back()
        assertFalse(app.updates.isInstalling)
        assertFocused(string(TorrentsR.string.update_start))

        press(forward)
        assertFocused(string(TorrentsR.string.update_later))
        press(forward)
        assertFocused(string(TorrentsR.string.update_later), "Des nouveautés qui tiennent en entier ne se parcourent pas :")
        press(Key.DirectionCenter)
        assertEquals(1, left)
    }

    @Test
    fun `long news are read with the arrows`() {
        val viewModel = SampleApp(update = appUpdate(news = "• Une nouveauté\n".repeat(40))).update()
        show { UpdateScreen(onBack = {}, viewModel = viewModel) }
        press(forward, times = 2)
        val presses = pressUntil(Key.DirectionDown, "Les nouveautés n'ont pas de fin") {
            compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).fetchSemanticsNode()
                .config[SemanticsProperties.VerticalScrollAxisRange].run { value() >= maxValue() }
        }
        assertTrue("Rien n'a défilé", presses > 1)
        pressUntilFocused(backward, string(TorrentsR.string.update_start))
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

    @Test
    fun `a title is only deleted after a yes, and its neighbour takes the focus`() {
        Home(SampleApp())
        waitFor(Sample.DUNE)
        pressUntilFocused(Key.DirectionUp, string(TorrentsR.string.tab_home))
        press(forward)
        press(Key.DirectionDown)
        assertFocused(Sample.DUNE)
        askToDelete()
        assertFocused(string(TorrentsR.string.delete_keep), "Un appui de trop ne supprime rien :")
        press(Key.DirectionCenter)
        assertFocused(Sample.DUNE)

        askToDelete()
        press(forward)
        press(Key.DirectionCenter)
        waitUntilFocused(Sample.STRANGELOVE)
        assertFalse("Il est encore là", isShown(Sample.DUNE))
    }

    private fun askToDelete() {
        holdOk()
        pressUntilFocused(Key.DirectionDown, string(TorrentsR.string.delete))
        press(Key.DirectionCenter)
    }

    @Test
    fun `deleting a series from its page leaves the page`() {
        var left = 0
        val app = SampleApp()
        val viewModel = app.detail()
        show { DetailScreen(Sample.seasonOne.id, onPlay = { _, _, _ -> }, onBack = { left++ }, viewModel = viewModel) }
        waitFor(Sample.FOUNDATION)
        press(Key.DirectionUp)
        pressUntilFocused(forward, string(TorrentsR.string.options))
        press(Key.DirectionCenter)
        pressUntilFocused(Key.DirectionDown, string(TorrentsR.string.delete))
        press(Key.DirectionCenter)
        press(forward)
        press(Key.DirectionCenter)
        waitForState("La fiche reste ouverte") { left == 1 }
        assertNull("La position reste", runBlocking { app.history.get("lien-fondation-1-4") })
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
    fun `movies are filtered by genre, until the filters are cleared`() {
        val home = Home(SampleApp())
        waitFor(Sample.DUNE)
        pressUntilFocused(Key.DirectionUp, string(TorrentsR.string.tab_home))
        press(forward)
        press(Key.DirectionDown)
        press(Key.DirectionUp)
        val filter = string(TorrentsR.string.filter)
        pressUntilFocused(forward, filter)
        press(Key.DirectionCenter)
        waitFor("Comédie")
        pressUntilFocused(Key.DirectionDown, "Comédie")
        press(Key.DirectionCenter)
        assertFocused("$filter, Comédie", "Choisir un genre referme le panneau :")
        assertFalse(isShown(Sample.DUNE))
        press(Key.DirectionDown)
        assertFocused(Sample.STRANGELOVE)

        press(Key.DirectionCenter)
        home.comeBack()
        assertFocused(Sample.STRANGELOVE, "Au retour de la fiche :")
        assertFalse("Le filtre est oublié", isShown(Sample.DUNE))

        // Marqué comme vu, le seul titre qui restait s'en va
        press(Key.DirectionUp)
        pressUntilFocused(forward, "$filter, Comédie")
        press(Key.DirectionCenter)
        press(Key.DirectionCenter)
        back()
        press(Key.DirectionDown)
        assertFocused(Sample.STRANGELOVE)
        holdOk()
        pressUntilFocused(Key.DirectionDown, string(TorrentsR.string.mark_watched))
        press(Key.DirectionCenter)
        waitUntilFocused(string(TorrentsR.string.filter_clear))
        press(Key.DirectionCenter)
        waitUntilFocused(Sample.DUNE)
    }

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

    @Test
    fun `episodes are marked as watched without moving the focus`() {
        val app = SampleApp(knownByTmdb = false)
        showDetail(app, Sample.seasonOne)
        waitFor(string(TorrentsR.string.episode, 4))
        holdOk()
        pressUntilFocused(Key.DirectionDown, string(TorrentsR.string.mark_episodes_watched, 1, 4))
        press(Key.DirectionCenter)
        waitForState("Les quatre premiers ne sont pas vus") { app.watchedEpisodes() == (1..4).toList() }
        assertFocused(string(TorrentsR.string.episode, 4), "Le menu refermé :")

        holdOk()
        pressUntilFocused(Key.DirectionDown, string(TorrentsR.string.mark_unwatched))
        press(Key.DirectionCenter)
        waitForState("Le quatrième reste vu") { app.watchedEpisodes() == (1..3).toList() }
        assertFocused(string(TorrentsR.string.episode, 4), "Le menu refermé :")

        press(Key.DirectionUp)
        pressUntilFocused(forward, string(TorrentsR.string.options))
        press(Key.DirectionCenter)
        assertFocused(string(TorrentsR.string.whole_show))
        pressUntilFocused(Key.DirectionDown, string(TorrentsR.string.season, 1))
        press(Key.DirectionCenter)
        waitForState("La saison n'est pas vue") { app.watchedEpisodes() == (1..10).toList() }
        assertNull("Une autre saison est marquée", runBlocking { app.history.get("lien-fondation-2-1") })
        assertFocused(string(TorrentsR.string.season, 1), "Le menu reste ouvert, pour en cocher d'autres :")
        back()
        assertFocused(string(TorrentsR.string.options), "Le menu refermé :")
    }

    private fun SampleApp.watchedEpisodes(): List<Int> =
        runBlocking { (1..10).filter { history.get("lien-fondation-1-$it")?.isFinished == true } }

    // ── Paramètres ────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `a section opens on the current choice`() {
        val viewModel = SampleApp().settings()
        show { SettingsScreen(onLogout = {}, onOpenUpdate = {}, onBack = {}, viewModel = viewModel) }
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
    fun `the television stops following the film when asked`() {
        val viewModel = SampleApp().settings()
        show { SettingsScreen(onLogout = {}, onOpenUpdate = {}, onBack = {}, viewModel = viewModel) }
        waitFor("mohamed")
        press(Key.DirectionDown)
        press(forward)
        pressUntilFocused(Key.DirectionDown, string(TorrentsR.string.settings_match_rate))
        assertTrue(viewModel.matchesFrameRate.value)
        press(Key.DirectionCenter)
        waitForState("Le réglage ne change pas") { !viewModel.matchesFrameRate.value }
    }

    @Test
    fun `legal notices are read to the end, and back returns to the list`() {
        val viewModel = SampleApp().settings()
        show { SettingsScreen(onLogout = {}, onOpenUpdate = {}, onBack = {}, viewModel = viewModel) }
        waitFor("mohamed")
        press(Key.DirectionDown, times = 3)
        press(forward)
        assertFocused(string(TorrentsR.string.update_label))
        press(Key.DirectionDown, times = 2)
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
    fun `subtitles and speed are set while watching, and back goes one step at a time`() {
        val viewModel = SampleApp(video = Sample.video).player()
        show { PlayerScreen("lien-dune", Sample.DUNE, Sample.dune.id, onBack = {}, viewModel = viewModel) }
        waitFor(string(PlayerR.string.player_panel_subtitles))
        val adjust = string(PlayerR.string.player_subtitles_adjust)
        press(Key.Captions)
        pressUntilFocused(Key.DirectionDown, adjust)
        press(Key.DirectionCenter)

        assertFocused(string(PlayerR.string.player_subtitles_size_normal), "Sur la taille en cours :")
        press(forward)
        press(Key.DirectionCenter)
        waitForState("La taille ne change pas") { viewModel.subtitleStyle.value.size == SubtitleSize.LARGE }
        press(Key.DirectionDown, times = 2)
        pressUntilFocused(forward, string(PlayerR.string.player_subtitles_later))
        press(Key.DirectionCenter)
        assertEquals(250L, viewModel.subtitleDelayMs.value)
        holdOk()
        assertTrue("La touche maintenue ne se répète pas", viewModel.subtitleDelayMs.value > 1_000L)

        back()
        assertFocused(adjust, "Retour aux langues :")
        back()
        assertFalse("Le panneau reste ouvert", isShown(adjust))
        press(Key.DirectionDown)
        pressUntilFocused(Key.DirectionRight, speedButton(1.0))
        press(Key.DirectionCenter)
        assertFocused(string(PlayerR.string.player_speed_normal))
        press(Key.DirectionDown)
        assertFocused(speedText(1.25))
        press(Key.DirectionCenter)
        back()
        press(Key.DirectionDown)
        waitFor(speedButton(1.25))
    }

    @Test
    fun `one key skips the opening credits`() {
        var left = 0
        val history = listOf(Sample.started("lien-dune", Sample.dune, positionMs = 10_000L, minutes = 1, at = 1))
        val viewModel = SampleApp(history = history, video = Sample.videoWithIntro).player()
        show { PlayerScreen("lien-dune", Sample.DUNE, Sample.dune.id, onBack = { left++ }, viewModel = viewModel) }
        val skip = string(PlayerR.string.player_skip_intro)
        waitFor(skip)
        press(Key.DirectionDown)
        assertFocused(skip, "Dans les commandes, c'est le premier bouton :")
        back()
        assertFocused(skip, "Sur l'image :")
        back()
        assertFalse("Retour ne le retire pas", isShown(skip))
        assertEquals("Retour quitte alors que le bouton était là", 0, left)

        press(Key.DirectionDown)
        assertFocused(skip)
        press(Key.DirectionCenter)
        assertFalse("Le générique est passé", isShown(skip))
        press(Key.DirectionUp)
        waitFor(positionText(minutes = 0, seconds = 40))
    }

    @Test
    fun `the bars around a wide film are pure black`() {
        val viewModel = SampleApp().player()
        show { PlayerScreen("lien-dune", Sample.DUNE, Sample.dune.id, onBack = {}, viewModel = viewModel) }
        val restart = string(PlayerR.string.player_restart)
        waitFor(restart)
        assertEquals("Avec les commandes", setOf("#FF000000"), colorsAroundTheVideo())
        back()
        compose.waitUntil("Les commandes restent", WAIT_MS) { !isShown(restart) }
        assertEquals("Sans les commandes", setOf("#FF000000"), colorsAroundTheVideo())
    }

    @Test
    fun `the next episode can be stopped`() {
        var left = 0
        val viewModel = SampleApp().player()
        show { PlayerScreen("lien-fondation-1-4", Sample.FOUNDATION, Sample.seasonOne.id, onBack = { left++ }, viewModel = viewModel) }
        waitForState("L'épisode suivant est inconnu") { viewModel.nowPlaying.value.next != null }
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
    private inner class Home(app: SampleApp, hasUpdate: Boolean = false) {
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
                        onOpenUpdate = { opened = "mise à jour" }.takeIf { hasUpdate },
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
