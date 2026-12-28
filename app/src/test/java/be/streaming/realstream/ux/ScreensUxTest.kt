package be.streaming.realstream.ux

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.domain.fake.appUpdate
import be.streaming.realstream.core.domain.model.ApiException
import be.streaming.realstream.core.domain.model.Torrent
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
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import be.streaming.realstream.core.designsystem.R as DesignR
import be.streaming.realstream.feature.auth.R as AuthR
import be.streaming.realstream.feature.player.R as PlayerR
import be.streaming.realstream.feature.torrents.R as TorrentsR

/**
 * Chaque écran, dans chaque langue, sur un téléviseur : aucun texte de l'app n'est coupé, et tout ce qu'on peut choisir a un
 * nom. Ce que fait la télécommande est dans [RemoteControlTest].
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
class ScreensUxTest(language: String) : TvScreenTest(language) {

    @Test
    fun `first launch`() {
        show { FirstLaunchScreen(onAccepted = {}) }
        assertUsable("Avant de commencer")
        pressUntil(Key.DirectionDown, "La fin des textes n'est jamais atteinte") { isShown(string(TorrentsR.string.first_launch_accept)) }
        assertUsable("Avant de commencer, une fois tout lu")
    }

    // ── Connexion ─────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `login shows the code, the address and the QR code`() {
        val viewModel = SampleApp().login()
        show { AuthScreen(onAuthenticated = {}, viewModel = viewModel) }
        compose.onNodeWithText("ABCD 1234").assertIsDisplayed()
        compose.onNodeWithText("real-debrid.com/device").assertIsDisplayed()
        compose.onNodeWithContentDescription(string(AuthR.string.auth_qr_description))
            .assertIsDisplayed()
            .assertWidthIsAtLeast(230.dp) // lisible par un téléphone depuis le canapé
        assertUsable("Connexion")

        back()
        assertUsable("Quitter la connexion")
    }

    @Test
    fun `an expired code can be replaced`() {
        val viewModel = SampleApp().login()
        show { AuthScreen(onAuthenticated = {}, viewModel = viewModel) }
        compose.onNodeWithText("ABCD 1234").assertIsDisplayed()
        ShadowLooper.idleMainLooper(11, TimeUnit.MINUTES)
        assertFocused(string(AuthR.string.auth_new_code))
        assertUsable("Code expiré")
    }

    // ── Mise à jour ───────────────────────────────────────────────────────────────────────────────

    @Test
    fun `an update is announced in the menu`() {
        showLibrary(SampleApp(), hasUpdate = true)
        waitFor(Sample.DUNE)
        compose.onNodeWithText(string(TorrentsR.string.update_label)).assertIsDisplayed()
        assertUsable("Accueil, mise à jour annoncée", Sample.names)
    }

    @Test
    fun `an update is announced on the login screen`() {
        val viewModel = SampleApp().login()
        show { LoginScreen(onAuthenticated = {}, onOpenUpdate = {}, viewModel = viewModel) }
        compose.onNodeWithText("ABCD 1234").assertIsDisplayed()
        compose.onNodeWithText(string(TorrentsR.string.update_label)).assertIsDisplayed()
        assertUsable("Connexion, mise à jour annoncée")
    }

    @Test
    fun `every step of an update`() {
        val app = SampleApp(update = appUpdate(news = string(TorrentsR.string.changelog_content)))
        val viewModel = app.update()
        show { UpdateScreen(onBack = {}, viewModel = viewModel) }
        goThroughUpdate(app, viewModel) { assertUsable(it) }
    }

    @Test
    fun `without an update, its page says so`() {
        val viewModel = SampleApp().update()
        show { UpdateScreen(onBack = {}, viewModel = viewModel) }
        waitFor(string(TorrentsR.string.update_none))
        assertFocused(string(DesignR.string.error_back))
        assertUsable("À jour")
    }

    @Test
    fun `a search for updates that fails can be retried`() {
        val viewModel = SampleApp().apply { updates.latest = Result.failure(UnknownHostException()) }.update()
        show { UpdateScreen(onBack = {}, viewModel = viewModel) }
        waitFor(string(TorrentsR.string.update_check_failed))
        assertFocused(string(DesignR.string.error_retry))
        assertUsable("Recherche de mise à jour impossible")
    }

    // ── Bibliothèque ──────────────────────────────────────────────────────────────────────────────

    @Test
    fun `the four tabs of the library`() {
        val app = SampleApp(favorites = listOf(Sample.unknown, Sample.seasonOne))
        showLibrary(app)
        waitFor(Sample.DUNE)
        assertUsable("Accueil", Sample.names)
        press(Key.DirectionDown)
        assertUsable("Accueil, derniers ajouts", Sample.names)
        press(Key.DirectionDown)
        assertUsable("Accueil, séries", Sample.names)

        pressUntilFocused(Key.DirectionUp, string(TorrentsR.string.tab_home))
        for (tab in listOf(TorrentsR.string.tab_movies, TorrentsR.string.tab_shows, TorrentsR.string.tab_favorites)) {
            press(forward)
            assertFocused(string(tab))
            assertUsable(string(tab), Sample.names)
        }
    }

    @Test
    fun `without TMDB, titles come from the files`() {
        showLibrary(SampleApp(knownByTmdb = false))
        waitFor(Sample.UNKNOWN)
        assertUsable("Accueil sans TMDB", Sample.names)
        press(Key.DirectionDown)
        assertUsable("Accueil sans TMDB, derniers ajouts", Sample.names)
    }

    @Test
    fun `the menu of a title`() {
        showLibrary(SampleApp())
        waitFor(Sample.DUNE)
        holdOk() // un film commencé : toutes les actions
        assertFocused(string(TorrentsR.string.resume_at, positionText(1, 14, 20)))
        assertUsable("Menu d'un film commencé", Sample.names)
    }

    @Test
    fun `the filters of the movies, and what they leave`() {
        val seen = Sample.started("lien-strangelove", Sample.strangelove, positionMs = 5_700_000L, minutes = 95, at = 1)
        showLibrary(SampleApp(history = listOf(seen)))
        waitFor(Sample.DUNE)
        openFilters(tabsAway = 1)
        assertFocused(string(TorrentsR.string.filter_unseen_movies))
        waitFor("Comédie")
        assertUsable("Filtres des films", Sample.names)
        pressUntilFocused(Key.DirectionDown, "Comédie")
        press(Key.DirectionCenter)
        assertFocused("${string(TorrentsR.string.filter)}, Comédie")
        assertUsable("Films, un genre", Sample.names)

        press(Key.DirectionCenter)
        press(Key.DirectionCenter) // la seule comédie est déjà vue
        waitFor(string(TorrentsR.string.filter_no_movie))
        back()
        assertFocused("${string(TorrentsR.string.filter)}, ${string(TorrentsR.string.filter_two)}")
        assertUsable("Films, plus rien", Sample.names)
    }

    @Test
    fun `the filters of the series, and what they leave`() {
        showLibrary(SampleApp())
        waitFor(Sample.DUNE)
        openFilters(tabsAway = 2)
        assertUsable("Filtres des séries", Sample.names)
        press(Key.DirectionCenter)
        back()
        waitFor(string(TorrentsR.string.filter_no_show))
        assertFocused("${string(TorrentsR.string.filter)}, ${string(TorrentsR.string.filter_unseen_shows)}")
        assertUsable("Séries, plus rien", Sample.names)
    }

    @Test
    fun `without TMDB, there is no genre to choose`() {
        showLibrary(SampleApp(knownByTmdb = false))
        waitFor(Sample.UNKNOWN)
        openFilters(tabsAway = 1)
        waitFor(string(TorrentsR.string.filter_no_genre))
        assertUsable("Filtres sans genre", Sample.names + "Dune Part Two 2024")
    }

    private fun openFilters(tabsAway: Int) {
        pressUntilFocused(Key.DirectionUp, string(TorrentsR.string.tab_home))
        press(forward, tabsAway)
        press(Key.DirectionDown)
        press(Key.DirectionUp)
        pressUntilFocused(forward, string(TorrentsR.string.filter))
        press(Key.DirectionCenter)
    }

    @Test
    fun `deleting a title, from the question to the answer`() {
        val app = SampleApp()
        showLibrary(app)
        waitFor(Sample.DUNE)
        press(Key.DirectionDown)
        holdOk()
        pressUntilFocused(Key.DirectionDown, string(TorrentsR.string.delete))
        press(Key.DirectionCenter)
        assertFocused(string(TorrentsR.string.delete_keep))
        assertUsable("Supprimer un film", Sample.names)

        app.torrents.beforeDeleting = { awaitCancellation() }
        press(forward)
        press(Key.DirectionCenter)
        waitFor(string(TorrentsR.string.deleting))
        assertUsable("Suppression en cours", Sample.names)
        back()
        assertTrue("On ne peut plus l'arrêter", isShown(string(TorrentsR.string.deleting)))
    }

    @Test
    fun `a title that cannot be deleted says why`() {
        val app = SampleApp().apply { torrents.undeletable += Sample.seasonTwo.id }
        showDetail(app, Sample.seasonOne)
        waitFor(Sample.FOUNDATION)
        press(Key.DirectionUp)
        pressUntilFocused(forward, string(TorrentsR.string.options))
        press(Key.DirectionCenter)
        pressUntilFocused(Key.DirectionDown, string(TorrentsR.string.delete))
        press(Key.DirectionCenter)
        assertUsable("Supprimer une série", Sample.names)
        press(forward)
        press(Key.DirectionCenter)
        waitFor(string(TorrentsR.string.delete_failed, Sample.FOUNDATION))
        assertFocused(string(TorrentsR.string.dialog_close))
        assertUsable("Suppression impossible", Sample.names)
    }

    @Test
    fun `tabs with nothing in them`() {
        showLibrary(SampleApp(listOf(Sample.dune), history = emptyList()))
        waitFor(Sample.DUNE)
        pressUntilFocused(Key.DirectionUp, string(TorrentsR.string.tab_home))
        press(forward, times = 2)
        compose.onNodeWithText(string(TorrentsR.string.shows_empty)).assertIsDisplayed()
        assertUsable("Aucune série", Sample.names)
        press(forward)
        compose.onNodeWithText(string(TorrentsR.string.favorites_empty)).assertIsDisplayed()
        assertUsable("Aucun favori", Sample.names)
    }

    @Test
    fun `an empty account says what to do`() {
        showLibrary(SampleApp(emptyList(), history = emptyList()))
        waitFor(string(TorrentsR.string.library_empty))
        assertFocused(string(TorrentsR.string.library_refresh))
        assertUsable("Bibliothèque vide")
    }

    @Test
    fun `a library that cannot be received says why`() {
        val app = SampleApp(emptyList(), history = emptyList())
        app.torrents.onAccount = Result.failure(UnknownHostException())
        showLibrary(app)
        waitFor(string(DesignR.string.message_offline))
        assertFocused(string(DesignR.string.error_retry))
        assertUsable("Bibliothèque hors ligne")
    }

    @Test
    fun `offline, the last known library stays, with a notice`() {
        val app = SampleApp().apply { torrents.onAccount = Result.failure(UnknownHostException()) }
        showLibrary(app)
        waitFor(string(TorrentsR.string.library_outdated, string(DesignR.string.message_offline)))
        assertUsable("Accueil hors ligne", Sample.names)
    }

    @Test
    fun search() {
        val viewModel = SampleApp().library()
        show { SearchScreen(onOpenTitle = {}, onPlay = { _, _, _ -> }, viewModel = viewModel) }
        waitFor(Sample.DUNE)
        assertUsable("Recherche", Sample.names)

        compose.onNode(isFocused()).performTextInput("dune")
        compose.waitUntil(10_000) { !isShown(Sample.STRANGELOVE) }
        assertUsable("Recherche, un titre", Sample.names)

        compose.onNode(isFocused()).performTextInput(" xyz")
        waitFor(string(TorrentsR.string.search_none, "dune xyz"))
        assertUsable("Recherche sans résultat")
    }

    // ── Fiches ────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `the page of a movie`() {
        showDetail(SampleApp(favorites = listOf(Sample.strangelove)), Sample.strangelove)
        waitFor(Sample.STRANGELOVE)
        assertFocused(string(TorrentsR.string.resume_at, positionText(1, 14, 20)))
        val size = if (language == "en") "8.4" else if (language == "ar") "٨٫٤" else "8,4"
        compose.onNodeWithText(size, substring = true).assertIsDisplayed()
        assertUsable("Fiche d'un film", Sample.names)
    }

    @Test
    fun `the page of a movie on its way`() {
        showDetail(SampleApp(), Sample.arriving)
        waitFor(Sample.ARRIVING)
        assertFocused(string(TorrentsR.string.favorite_add))
        assertUsable("Fiche d'un film en chemin", Sample.names)
    }

    @Test
    fun `the page of a series`() {
        showDetail(SampleApp(), Sample.seasonOne)
        waitFor(Sample.FOUNDATION)
        compose.waitUntil(10_000) { isShown(string(TorrentsR.string.episode_named, 4, Sample.seasons.getValue(1)[3].title!!)) }
        assertUsable("Fiche d'une série", Sample.names)
    }

    @Test
    fun `the page of a series unknown to TMDB`() {
        showDetail(SampleApp(knownByTmdb = false), Sample.seasonOne)
        waitFor(string(TorrentsR.string.episode, 4))
        assertUsable("Fiche d'une série inconnue de TMDB", Sample.names)
    }

    @Test
    fun `the menu of a movie, from its page`() {
        showDetail(SampleApp(), Sample.strangelove)
        waitFor(Sample.STRANGELOVE)
        pressUntilFocused(forward, string(TorrentsR.string.options))
        press(Key.DirectionCenter)
        assertFocused(string(TorrentsR.string.mark_watched))
        assertUsable("Fiche d'un film, menu", Sample.names)
        press(Key.DirectionCenter)
        waitFor(string(TorrentsR.string.watched))
        assertUsable("Fiche d'un film vu", Sample.names)
    }

    @Test
    fun `the menus of an episode and of a series`() {
        showDetail(SampleApp(), Sample.seasonOne)
        waitFor(string(TorrentsR.string.episode_named, 4, Sample.seasons.getValue(1)[3].title!!))
        holdOk()
        assertFocused(string(TorrentsR.string.resume_at, positionText(minutes = 30, seconds = 0)))
        assertUsable("Menu d'un épisode", Sample.names)
        back()
        press(Key.DirectionUp)
        pressUntilFocused(forward, string(TorrentsR.string.options))
        press(Key.DirectionCenter)
        assertFocused(string(TorrentsR.string.whole_show))
        assertUsable("Menu d'une série", Sample.names)
    }

    // ── Paramètres ────────────────────────────────────────────────────────────────────────────────

    @Test
    fun settings() {
        val viewModel = SampleApp(update = appUpdate()).settings()
        show { SettingsScreen(onLogout = {}, onOpenUpdate = {}, onBack = {}, viewModel = viewModel) }
        waitFor("mohamed")
        val sections = listOf(
            TorrentsR.string.settings_section_account, TorrentsR.string.settings_section_player,
            TorrentsR.string.settings_section_language, TorrentsR.string.settings_section_about
        )
        sections.forEachIndexed { index, section ->
            if (index > 0) press(Key.DirectionDown)
            assertFocused(string(section))
            assertUsable("Paramètres, ${string(section)}")
        }
        press(forward)
        pressUntilFocused(Key.DirectionDown, string(TorrentsR.string.settings_changelog))
        press(Key.DirectionCenter)
        assertUsable("Nouveautés")
    }

    @Test
    fun `logging out asks first`() {
        val viewModel = SampleApp().settings()
        show { SettingsScreen(onLogout = {}, onOpenUpdate = {}, onBack = {}, viewModel = viewModel) }
        waitFor("mohamed")
        press(forward)
        press(Key.DirectionCenter)
        assertFocused(string(TorrentsR.string.settings_cancel))
        assertUsable("Se déconnecter")
    }

    // ── Lecteur (la lecture elle-même est testée sur l'émulateur : PlayerE2ETest) ─────────────────

    @Test
    fun `the player shows what is playing, then what comes next`() {
        val viewModel = SampleApp().player()
        show { PlayerScreen("lien-fondation-1-4", Sample.FOUNDATION, Sample.seasonOne.id, onBack = {}, viewModel = viewModel) }
        waitFor(string(PlayerR.string.player_episode, 5))
        assertUsable("Lecteur", Sample.names)

        compose.runOnUiThread { viewModel.onPlaybackEnded(durationMs = 3_120_000L) }
        assertFocused(string(PlayerR.string.player_play_now))
        assertUsable("Épisode suivant", Sample.names)
    }

    @Test
    fun `what can be set while watching`() {
        val viewModel = SampleApp(video = Sample.video).player()
        show { PlayerScreen("lien-dune", Sample.DUNE, Sample.dune.id, onBack = {}, viewModel = viewModel) }
        waitFor(string(PlayerR.string.player_panel_subtitles))
        press(Key.Captions)
        assertFocused(string(PlayerR.string.player_subtitles_off))
        assertUsable("Lecteur, langues")
        pressUntilFocused(Key.DirectionDown, string(PlayerR.string.player_subtitles_adjust))
        press(Key.DirectionCenter)
        assertFocused(string(PlayerR.string.player_subtitles_size_normal))
        assertUsable("Lecteur, réglage des sous-titres")
        back()
        back()
        press(Key.DirectionDown)
        pressUntilFocused(Key.DirectionRight, speedButton(1.0))
        press(Key.DirectionCenter)
        assertFocused(string(PlayerR.string.player_speed_normal))
        assertUsable("Lecteur, vitesse")
    }

    @Test
    fun `the opening credits can be skipped`() {
        val history = listOf(Sample.started("lien-dune", Sample.dune, positionMs = 10_000L, minutes = 1, at = 1))
        val viewModel = SampleApp(history = history, video = Sample.videoWithIntro).player()
        show { PlayerScreen("lien-dune", Sample.DUNE, Sample.dune.id, onBack = {}, viewModel = viewModel) }
        waitFor(string(PlayerR.string.player_skip_intro))
        assertUsable("Lecteur, pendant le générique")
        back()
        waitForState("Les commandes restent") { !isShown(string(PlayerR.string.player_restart)) }
        assertFocused(string(PlayerR.string.player_skip_intro))
        assertUsable("Passer le générique, sur l'image")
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

    private fun showLibrary(app: SampleApp, hasUpdate: Boolean = false) {
        val viewModel = app.library()
        val openUpdate = {}.takeIf { hasUpdate }
        show { LibraryScreen(onOpenTitle = {}, onPlay = { _, _, _ -> }, onOpenSearch = {}, onOpenSettings = {}, openUpdate, viewModel) }
    }

    private fun showDetail(app: SampleApp, torrent: Torrent) {
        val viewModel = app.detail()
        show { DetailScreen(torrent.id, onPlay = { _, _, _ -> }, onBack = {}, viewModel = viewModel) }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = LANGUAGES.map { arrayOf(it) }
    }
}
