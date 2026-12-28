package be.streaming.realstream.ux

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import be.streaming.realstream.core.domain.fake.appUpdate
import be.streaming.realstream.core.domain.model.ApiException
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.feature.auth.AuthScreen
import be.streaming.realstream.feature.player.PlayerScreen
import be.streaming.realstream.feature.torrents.DetailScreen
import be.streaming.realstream.feature.torrents.FirstLaunchScreen
import be.streaming.realstream.feature.torrents.SettingsScreen
import be.streaming.realstream.feature.torrents.UpdateScreen
import be.streaming.realstream.feature.torrents.touch.LibraryPage
import be.streaming.realstream.navigation.LoginScreen
import io.mockk.coEvery
import kotlinx.coroutines.awaitCancellation
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import java.net.UnknownHostException
import be.streaming.realstream.core.designsystem.R as DesignR
import be.streaming.realstream.feature.player.R as PlayerR
import be.streaming.realstream.feature.torrents.R as TorrentsR

/**
 * Chaque écran, dans chaque langue, sur un téléphone étroit et sur une tablette debout puis couchée : aucun texte de l'app n'est
 * coupé, et tout ce qu'on touche a un nom et la taille d'un doigt. Ce que font les gestes est dans [TouchJourneysTest].
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
internal class TouchScreensTest(language: String, device: Device) : TouchScreenTest(language, device) {

    @Test
    fun `first launch`() {
        show { FirstLaunchScreen(onAccepted = {}) }
        assertUsableToTheEnd("Avant de commencer")
        compose.onNodeWithText(string(TorrentsR.string.first_launch_accept)).assertIsDisplayed()
    }

    @Test
    fun `login, and leaving it`() {
        val viewModel = SampleApp().login()
        show { AuthScreen(onAuthenticated = {}, viewModel = viewModel) }
        compose.onNodeWithText("ABCD 1234").assertIsDisplayed()
        assertUsableToTheEnd("Connexion")
        back()
        assertUsable("Quitter la connexion")
    }

    // ── Mise à jour ───────────────────────────────────────────────────────────────────────────────

    @Test
    fun `an update is announced on the home page`() {
        TouchLibrary(SampleApp(), hasUpdate = true)
        waitFor(Sample.STRANGELOVE)
        button(string(TorrentsR.string.update_label)).assertIsDisplayed()
        assertUsable("Accueil, mise à jour annoncée", Sample.names)
    }

    @Test
    fun `an update is announced on the login screen`() {
        val viewModel = SampleApp().login()
        show { LoginScreen(onAuthenticated = {}, onOpenUpdate = {}, viewModel = viewModel) }
        button(string(TorrentsR.string.update_label)).assertIsDisplayed()
        assertUsableToTheEnd("Connexion, mise à jour annoncée")
    }

    @Test
    fun `every step of an update`() {
        val app = SampleApp(update = appUpdate(news = string(TorrentsR.string.changelog_content)))
        val viewModel = app.update()
        show { UpdateScreen(onBack = {}, viewModel = viewModel) }
        goThroughUpdate(app, viewModel) { assertUsableToTheEnd(it) }
    }

    @Test
    fun `without an update, its page says so`() {
        val viewModel = SampleApp().update()
        show { UpdateScreen(onBack = {}, viewModel = viewModel) }
        waitFor(string(TorrentsR.string.update_none))
        assertUsable("À jour")
    }

    @Test
    fun `a search for updates that fails can be retried`() {
        val viewModel = SampleApp().apply { updates.latest = Result.failure(UnknownHostException()) }.update()
        show { UpdateScreen(onBack = {}, viewModel = viewModel) }
        waitFor(string(TorrentsR.string.update_check_failed))
        button(string(DesignR.string.error_retry)).assertIsDisplayed()
        assertUsable("Recherche de mise à jour impossible")
    }

    // ── Bibliothèque ──────────────────────────────────────────────────────────────────────────────

    @Test
    fun `every page of the library`() {
        val library = TouchLibrary(SampleApp(favorites = listOf(Sample.unknown, Sample.seasonOne)))
        waitFor(Sample.STRANGELOVE)
        for (page in LibraryPage.entries) {
            compose.runOnUiThread { library.page = page }
            assertUsableToTheEnd("Bibliothèque, $page", Sample.names)
        }
    }

    @Test
    fun `home without TMDB, and with nothing started`() {
        TouchLibrary(SampleApp(history = emptyList(), knownByTmdb = false))
        waitFor(Sample.UNKNOWN)
        assertUsableToTheEnd("Accueil sans TMDB", Sample.names)
    }

    @Test
    fun `the menu of a title`() {
        TouchLibrary(SampleApp())
        waitFor(Sample.STRANGELOVE)
        tap(string(TorrentsR.string.options))
        button(string(TorrentsR.string.continue_remove)).assertIsDisplayed()
        assertUsable("Menu d'un film commencé", Sample.names)
    }

    @Test
    fun `the filters of the movies, and what they leave`() {
        val library = TouchLibrary(SampleApp())
        waitFor(Sample.STRANGELOVE)
        compose.runOnUiThread { library.page = LibraryPage.MOVIES }
        tap(string(TorrentsR.string.filter_genre))
        waitFor("Comédie")
        assertUsable("Genres", Sample.names)
        tap("Comédie")
        assertUsable("Films, un genre", Sample.names)
        tap(string(TorrentsR.string.filter_unseen_movies))
        assertUsable("Films, deux filtres", Sample.names)

        compose.runOnUiThread { library.page = LibraryPage.SHOWS }
        tap(string(TorrentsR.string.filter_unseen_shows))
        waitFor(string(TorrentsR.string.filter_no_show))
        assertUsable("Séries, plus rien", Sample.names)
    }

    @Test
    fun `deleting a title, from the question to the answer`() {
        val app = SampleApp().apply { torrents.undeletable += Sample.strangelove.id }
        showDetail(app, Sample.strangelove)
        waitFor(Sample.STRANGELOVE)
        tap(string(TorrentsR.string.options))
        button(string(TorrentsR.string.delete)).performScrollTo()
        tap(string(TorrentsR.string.delete))
        waitFor(string(TorrentsR.string.delete_keep))
        assertUsable("Supprimer un film", Sample.names)
        tap(string(TorrentsR.string.delete_confirm))
        waitFor(string(TorrentsR.string.delete_failed, Sample.STRANGELOVE))
        assertUsable("Suppression impossible", Sample.names)
        app.torrents.beforeDeleting = { awaitCancellation() }
        tap(string(DesignR.string.error_retry))
        waitFor(string(TorrentsR.string.deleting))
        assertUsable("Suppression en cours", Sample.names)
    }

    @Test
    fun `pages with nothing in them`() {
        val library = TouchLibrary(SampleApp(listOf(Sample.dune), history = emptyList()))
        waitFor(Sample.DUNE)
        for ((page, message) in listOf(LibraryPage.SHOWS to TorrentsR.string.shows_empty, LibraryPage.FAVORITES to TorrentsR.string.favorites_empty)) {
            compose.runOnUiThread { library.page = page }
            compose.onNodeWithText(string(message)).assertIsDisplayed()
            assertUsable("Bibliothèque, $page vide")
        }
    }

    @Test
    fun `an empty account says what to do`() {
        TouchLibrary(SampleApp(emptyList(), history = emptyList()), hasUpdate = true)
        waitFor(string(TorrentsR.string.library_empty))
        button(string(TorrentsR.string.library_refresh)).assertIsDisplayed()
        button(string(TorrentsR.string.settings_title)).assertIsDisplayed()
        assertUsable("Bibliothèque vide")
    }

    @Test
    fun `a library that cannot be received says why`() {
        val app = SampleApp(emptyList(), history = emptyList())
        app.torrents.onAccount = Result.failure(UnknownHostException())
        TouchLibrary(app, hasUpdate = true)
        waitFor(string(DesignR.string.message_offline))
        button(string(DesignR.string.error_retry)).assertIsDisplayed()
        button(string(TorrentsR.string.update_label)).assertIsDisplayed()
        assertUsable("Bibliothèque hors ligne")
    }

    @Test
    fun search() {
        val library = TouchLibrary(SampleApp())
        waitFor(Sample.STRANGELOVE)
        compose.runOnUiThread { library.page = LibraryPage.SEARCH }
        compose.onNode(hasSetTextAction()).performTextInput("dune")
        compose.waitUntil(WAIT_MS) { !isShown(Sample.STRANGELOVE) }
        assertUsable("Recherche, un titre", Sample.names)

        compose.onNode(hasSetTextAction()).performTextInput(" xyz")
        waitFor(string(TorrentsR.string.search_none, "dune xyz"))
        assertUsable("Recherche sans résultat")
    }

    // ── Fiches ────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `the page of a movie`() {
        showDetail(SampleApp(favorites = listOf(Sample.strangelove)), Sample.strangelove)
        waitFor(Sample.STRANGELOVE)
        button(string(TorrentsR.string.resume_at, positionText(1, 14, 20))).assertIsDisplayed()
        button(string(TorrentsR.string.favorite_remove)).assertIsDisplayed()
        assertUsableToTheEnd("Fiche d'un film", Sample.names)
    }

    @Test
    fun `the page of a movie on its way`() {
        showDetail(SampleApp(), Sample.arriving)
        waitFor(Sample.ARRIVING)
        assertUsableToTheEnd("Fiche d'un film en chemin", Sample.names)
    }

    @Test
    fun `the page of a series`() {
        showDetail(SampleApp(), Sample.seasonOne)
        waitFor(Sample.FOUNDATION)
        val episode = Sample.seasons.getValue(1)[3].title!!
        compose.waitUntil(WAIT_MS) { isShown("4. $episode") || device == Device.PHONE }
        assertUsableToTheEnd("Fiche d'une série", Sample.names)
    }

    @Test
    fun `the page of a series unknown to TMDB`() {
        showDetail(SampleApp(knownByTmdb = false), Sample.seasonOne)
        waitFor(Sample.FOUNDATION)
        assertUsableToTheEnd("Fiche d'une série inconnue de TMDB", Sample.names)
    }

    @Test
    fun `the menus of the pages`() {
        // Couchée, une tablette ouvre la liste sur l'épisode à regarder
        val number = if (device == Device.WIDE_TABLET) 5 else 1
        val episode = "$number. ${Sample.seasons.getValue(1)[number - 1].title}"
        showDetail(SampleApp(), Sample.seasonOne)
        waitFor(Sample.FOUNDATION)
        tap(string(TorrentsR.string.options))
        button(string(TorrentsR.string.whole_show)).assertIsDisplayed()
        assertUsable("Menu d'une série", Sample.names)
        back()
        button("${string(TorrentsR.string.options)}, $episode").performScrollTo()
        tap("${string(TorrentsR.string.options)}, $episode")
        button(string(TorrentsR.string.mark_watched)).assertIsDisplayed()
        assertUsable("Menu d'un épisode", Sample.names)
    }

    // ── Paramètres ────────────────────────────────────────────────────────────────────────────────

    @Test
    fun settings() {
        val viewModel = SampleApp(update = appUpdate()).settings()
        show { SettingsScreen(onLogout = {}, onOpenUpdate = {}, onBack = {}, viewModel = viewModel) }
        waitFor("mohamed")
        assertUsableToTheEnd("Paramètres")
        tap(string(TorrentsR.string.settings_changelog))
        assertUsableToTheEnd("Nouveautés")
        back()
        tap(string(TorrentsR.string.settings_logout))
        assertUsable("Se déconnecter")
        back()
        tap(string(TorrentsR.string.settings_app_language))
        button("العربية").assertIsDisplayed()
        assertUsable("Langues")
    }

    // ── Lecteur (la lecture elle-même est testée sur l'émulateur : PhoneE2ETest) ───────────────────

    @Test
    fun `the player shows what is playing, then what comes next`() {
        val viewModel = SampleApp().player()
        show { PlayerScreen("lien-fondation-1-4", Sample.FOUNDATION, Sample.seasonOne.id, onBack = {}, viewModel = viewModel) }
        waitFor(string(PlayerR.string.player_season_episode, 1, 4) + comma + Sample.seasons.getValue(1)[3].title)
        assertUsable("Lecteur", Sample.names)

        compose.runOnUiThread { viewModel.onPlaybackEnded(durationMs = 3_120_000L) }
        waitFor(string(PlayerR.string.player_play_now))
        assertUsable("Épisode suivant", Sample.names)
    }

    @Test
    fun `what can be set while watching`() {
        val viewModel = SampleApp(video = Sample.video).player()
        show { PlayerScreen("lien-dune", Sample.DUNE, Sample.dune.id, onBack = {}, viewModel = viewModel) }
        waitFor(string(PlayerR.string.player_languages))
        tap(string(PlayerR.string.player_pause)) // les commandes restent
        tap(string(PlayerR.string.player_languages))
        assertUsableToTheEnd("Lecteur, langues")
        button(string(PlayerR.string.player_subtitles_adjust)).performScrollTo()
        tap(string(PlayerR.string.player_subtitles_adjust))
        assertUsableToTheEnd("Lecteur, réglage des sous-titres")
        back()
        back()
        tap(string(PlayerR.string.player_speed))
        assertUsableToTheEnd("Lecteur, vitesse")
    }

    @Test
    fun `the opening credits can be skipped`() {
        val history = listOf(Sample.started("lien-dune", Sample.dune, positionMs = 10_000L, minutes = 1, at = 1))
        val viewModel = SampleApp(history = history, video = Sample.videoWithIntro).player()
        show { PlayerScreen("lien-dune", Sample.DUNE, Sample.dune.id, onBack = {}, viewModel = viewModel) }
        waitFor(string(PlayerR.string.player_skip_intro))
        assertUsable("Lecteur, pendant le générique", Sample.names + "Science-Fiction")
    }

    @Test
    fun `a video that does not open says why`() {
        val app = SampleApp()
        coEvery { app.streams.unrestrictLink(any()) } returns Result.failure(ApiException(503))
        val viewModel = app.player()
        show { PlayerScreen("lien-dune", Sample.DUNE, Sample.dune.id, onBack = {}, viewModel = viewModel) }
        waitFor(string(DesignR.string.message_service_unavailable))
        assertUsable("Lecteur en erreur")
    }

    // ──────────────────────────────────────────────────────────────────────────────────────────────

    private val comma = if (language == "ar") "، " else ", "

    private fun showDetail(app: SampleApp, torrent: Torrent) {
        val viewModel = app.detail()
        show { DetailScreen(torrent.id, onPlay = { _, _, _ -> }, onBack = {}, viewModel = viewModel) }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}, {1}")
        fun screens(): List<Array<Any>> = listOf(Device.PHONE, Device.TABLET, Device.WIDE_TABLET).flatMap { device -> LANGUAGES.map { arrayOf(it, device) } }
    }
}
