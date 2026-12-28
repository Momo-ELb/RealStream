package be.streaming.realstream.ux

import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import be.streaming.realstream.core.domain.fake.appUpdate
import be.streaming.realstream.core.domain.fake.torrent
import be.streaming.realstream.core.domain.model.ApiException
import be.streaming.realstream.core.domain.model.SubtitleBackground
import be.streaming.realstream.core.domain.model.SubtitleSize
import be.streaming.realstream.core.domain.model.SubtitleStyle
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.feature.auth.AuthScreen
import be.streaming.realstream.feature.player.PlayerScreen
import be.streaming.realstream.feature.torrents.DetailScreen
import be.streaming.realstream.feature.torrents.FirstLaunchScreen
import be.streaming.realstream.feature.torrents.SettingsScreen
import be.streaming.realstream.feature.torrents.UpdateScreen
import be.streaming.realstream.feature.torrents.touch.LibraryPage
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

/** Les parcours au doigt : ce que fait chaque geste, sur un téléphone (dans les deux sens de lecture) et sur une tablette. */
@RunWith(ParameterizedRobolectricTestRunner::class)
internal class TouchJourneysTest(language: String, device: Device) : TouchScreenTest(language, device) {

    // ── Première ouverture et connexion ───────────────────────────────────────────────────────────

    @Test
    fun `terms are accepted only once scrolled to the end`() {
        var accepted = 0
        show { FirstLaunchScreen(onAccepted = { accepted++ }) }
        val accept = compose.onNodeWithText(string(TorrentsR.string.first_launch_accept))
        accept.assertIsNotDisplayed()
        accept.performScrollTo().performClick()
        assertEquals(1, accepted)
    }

    @Test
    fun `one button copies the code and opens the site`() {
        val viewModel = SampleApp().login()
        show { AuthScreen(onAuthenticated = {}, viewModel = viewModel) }
        assertNull("Copié sans qu'on l'ait demandé", clipboard())
        tap(string(AuthR.string.auth_open_site, "real-debrid.com"))
        assertEquals("ABCD1234", clipboard())
        val site = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, site.action)
        assertEquals("https://real-debrid.com/device", site.dataString)
        assertTrue(isShown(string(AuthR.string.auth_copied)))
    }

    @Test
    fun `leaving the login asks first`() {
        val viewModel = SampleApp().login()
        show { AuthScreen(onAuthenticated = {}, viewModel = viewModel) }
        back()
        tap(string(AuthR.string.auth_cancel_continue))
        compose.onNodeWithText("ABCD 1234").assertIsDisplayed()
        back()
        tap(string(AuthR.string.auth_cancel_quit))
        assertTrue("« Quitter » ne quitte pas", compose.activity.isFinishing)
    }

    // ── Mise à jour ───────────────────────────────────────────────────────────────────────────────

    @Test
    fun `an update waits at the top of the home page`() {
        val library = TouchLibrary(SampleApp(), hasUpdate = true)
        waitFor(Sample.STRANGELOVE)
        tap(string(TorrentsR.string.update_label))
        assertEquals("mise à jour", library.opened)
    }

    @Test
    fun `an update asks for a permission once, then starts by itself`() {
        val app = SampleApp(update = appUpdate()).apply { updates.isAllowed = false }
        val viewModel = app.update()
        show { UpdateScreen(onBack = {}, viewModel = viewModel) }
        tap(string(TorrentsR.string.update_start))
        tap(string(TorrentsR.string.update_open_settings))
        val settings = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, settings.action)
        assertEquals("package:${compose.activity.packageName}", settings.dataString)
        comeBackToTheApp()
        assertFalse("Commencée sans l'autorisation", app.updates.isInstalling)

        app.updates.isAllowed = true
        comeBackToTheApp()
        assertTrue(app.updates.isInstalling)
        tap(string(TorrentsR.string.settings_cancel))
        assertFalse(app.updates.isInstalling)
        button(string(TorrentsR.string.update_start)).assertIsDisplayed()
    }

    @Test
    fun `the arrow at the top stops an update, then leaves`() {
        var left = 0
        val app = SampleApp(update = appUpdate())
        val viewModel = app.update()
        show { UpdateScreen(onBack = { left++ }, viewModel = viewModel) }
        tap(string(TorrentsR.string.update_start))
        tap(string(DesignR.string.error_back))
        assertFalse(app.updates.isInstalling)
        assertEquals(0, left)
        tap(string(DesignR.string.error_back))
        assertEquals(1, left)
    }

    // ── Bibliothèque ──────────────────────────────────────────────────────────────────────────────

    @Test
    fun `home resumes the last title in one tap`() {
        val library = TouchLibrary(SampleApp())
        waitFor(Sample.STRANGELOVE)
        tap(string(TorrentsR.string.resume_at, positionText(1, 14, 20)))
        assertEquals("lien-strangelove", library.played)
    }

    @Test
    fun `the other started titles are one row below`() {
        val library = TouchLibrary(SampleApp())
        waitFor(Sample.FOUNDATION)
        tap(string(TorrentsR.string.episode_time_left, 1, 4, string(DesignR.string.duration_minutes, 22)))
        assertEquals("lien-fondation-1-4", library.played)
    }

    @Test
    fun `with nothing started, home shows the latest title`() {
        val library = TouchLibrary(SampleApp(history = emptyList()))
        waitFor(Sample.DUNE)
        tap(string(TorrentsR.string.open_details))
        assertEquals(Sample.dune.id, library.opened)
    }

    @Test
    fun `a page is left as it was found`() {
        val library = TouchLibrary(SampleApp())
        waitFor(Sample.STRANGELOVE)
        tap(pageName(LibraryPage.MOVIES))
        sortBy(TorrentsR.string.sort_name)
        tap(Sample.UNKNOWN)
        assertEquals(Sample.unknown.id, library.opened)
        library.comeBack()
        button(string(TorrentsR.string.sort_name)).assertIsSelected()
        button(Sample.UNKNOWN).assertIsDisplayed()
    }

    @Test
    fun `back goes home before leaving`() {
        val library = TouchLibrary(SampleApp())
        waitFor(Sample.STRANGELOVE)
        tap(pageName(LibraryPage.SHOWS))
        back()
        assertEquals(LibraryPage.HOME, library.page)
        assertFalse(compose.activity.isFinishing)
        back()
        assertTrue(compose.activity.isFinishing)
    }

    @Test
    fun `movies can be sorted`() {
        TouchLibrary(SampleApp())
        waitFor(Sample.STRANGELOVE)
        tap(pageName(LibraryPage.MOVIES))
        assertTrue("Le dernier arrivé d'abord", comesFirst(Sample.DUNE, Sample.STRANGELOVE))
        sortBy(TorrentsR.string.sort_size)
        assertTrue("62 Go avant 8,4 Go", comesFirst(Sample.DUNE, Sample.STRANGELOVE))
        sortBy(TorrentsR.string.sort_name)
        assertTrue("D avant N", comesFirst(Sample.DUNE, Sample.ARRIVING))
    }

    @Test
    fun `movies are filtered by genre and by what was seen`() {
        TouchLibrary(SampleApp())
        waitFor(Sample.STRANGELOVE)
        tap(pageName(LibraryPage.MOVIES))
        val genre = string(TorrentsR.string.filter_genre)
        tap(genre)
        waitFor("Comédie")
        tap("Comédie")
        waitForState("Le genre ne filtre rien") { !isShown(Sample.DUNE) }
        assertTrue(isShown(Sample.STRANGELOVE))

        tap("$genre, Comédie")
        tap(string(TorrentsR.string.filter_all_genres))
        waitFor(Sample.DUNE)
        holdDown(Sample.DUNE)
        tap(string(TorrentsR.string.mark_watched))
        tap(string(TorrentsR.string.filter_unseen_movies))
        waitForState("Un film vu reste affiché") { !isShown(Sample.DUNE) }
    }

    @Test
    fun `a title is only deleted after a yes`() {
        val app = SampleApp()
        TouchLibrary(app)
        waitFor(Sample.STRANGELOVE)
        tap(pageName(LibraryPage.MOVIES))
        askToDelete(Sample.DUNE)
        tap(string(TorrentsR.string.delete_keep))
        assertTrue(isShown(Sample.DUNE))
        askToDelete(Sample.DUNE)
        tap(string(TorrentsR.string.delete_confirm))
        waitForState("Il est encore là") { !isShown(Sample.DUNE) }
    }

    private fun askToDelete(title: String) {
        holdDown(title)
        button(string(TorrentsR.string.delete)).performScrollTo()
        tap(string(TorrentsR.string.delete))
        waitFor(string(TorrentsR.string.delete_keep))
    }

    @Test
    fun `a long press opens the menu, which adds to the favorites`() {
        TouchLibrary(SampleApp())
        waitFor(Sample.STRANGELOVE)
        tap(pageName(LibraryPage.MOVIES))
        holdDown(Sample.DUNE)
        tap(string(TorrentsR.string.favorite_add))
        assertFalse("Le menu reste ouvert", isShown(string(TorrentsR.string.open_details)))
        tap(pageName(LibraryPage.FAVORITES))
        waitFor(Sample.DUNE)
    }

    @Test
    fun `the menu starts a movie over, or removes it from the home page`() {
        val app = SampleApp()
        val library = TouchLibrary(app)
        waitFor(Sample.STRANGELOVE)
        tap(string(TorrentsR.string.options))
        tap(string(TorrentsR.string.restart))
        compose.waitUntil(WAIT_MS) { library.played != null }
        assertEquals("lien-strangelove", library.played)
        assertNull("La position n'est pas oubliée", runBlocking { app.history.get("lien-strangelove") })

        waitFor(string(TorrentsR.string.resume_at, positionText(minutes = 30, seconds = 0)))
        tap(string(TorrentsR.string.options))
        tap(string(TorrentsR.string.continue_remove))
        waitFor(string(TorrentsR.string.open_details))
    }

    @Test
    fun `search finds a title at each letter, and can be cleared`() {
        val library = TouchLibrary(SampleApp())
        waitFor(Sample.STRANGELOVE)
        tap(pageName(LibraryPage.SEARCH))
        compose.onNode(hasSetTextAction()).performTextInput("fol")
        compose.waitUntil(WAIT_MS) { isShown(Sample.STRANGELOVE) && !isShown(Sample.UNKNOWN) }
        tap(Sample.STRANGELOVE)
        assertEquals(Sample.strangelove.id, library.opened)
        library.comeBack()
        compose.onNodeWithText("fol").assertIsDisplayed()
        tap(string(TorrentsR.string.search_clear))
        waitFor(Sample.DUNE)
    }

    @Test
    fun `pulling the page down shows what was just added`() {
        val app = SampleApp()
        TouchLibrary(app)
        waitFor(Sample.STRANGELOVE)
        tap(pageName(LibraryPage.MOVIES))
        app.torrents.onAccount = Result.success(listOf(torrent("neuf", "Metropolis.1927.1080p.mkv", added = "2026-12-26")) + Sample.torrents)
        button(Sample.DUNE).performTouchInput { swipeDown(startY = 0f, endY = height * 3f) }
        waitFor("Metropolis 1927")
    }

    // ── Fiches ────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `a movie is resumed, started over and added to the favorites from its page`() {
        val app = SampleApp()
        val played = showDetail(app, Sample.strangelove)
        waitFor(Sample.STRANGELOVE)
        tap(string(TorrentsR.string.resume_at, positionText(1, 14, 20)))
        assertEquals(listOf("lien-strangelove"), played)

        tap(string(TorrentsR.string.favorite_add))
        waitFor(string(TorrentsR.string.favorite_remove))

        tap(string(TorrentsR.string.restart))
        compose.waitUntil(WAIT_MS) { played.size == 2 }
        waitFor(string(TorrentsR.string.play))
    }

    @Test
    fun `a movie is marked as watched, then as never opened`() {
        val app = SampleApp()
        showDetail(app, Sample.strangelove)
        waitFor(Sample.STRANGELOVE)
        tap(string(TorrentsR.string.options))
        tap(string(TorrentsR.string.mark_watched))
        waitFor(string(TorrentsR.string.play_again))
        compose.onNodeWithText(string(TorrentsR.string.watched)).assertIsDisplayed()

        tap(string(TorrentsR.string.options))
        tap(string(TorrentsR.string.mark_unwatched))
        waitFor(string(TorrentsR.string.play))
        assertNull(runBlocking { app.history.get("lien-strangelove") })
    }

    @Test
    fun `an episode is marked as watched from its row`() {
        val app = SampleApp()
        showDetail(app, Sample.seasonOne)
        waitFor(Sample.FOUNDATION)
        // Couchée, une tablette ouvre la liste sur l'épisode à regarder
        val number = if (device == Device.WIDE_TABLET) 5 else 1
        val options = "${string(TorrentsR.string.options)}, $number. ${Sample.seasons.getValue(1)[number - 1].title}"
        waitFor(options)
        button(options).performScrollTo()
        tap(options)
        tap(string(TorrentsR.string.mark_watched))
        waitForState("L'épisode n'est pas vu") { runBlocking { app.history.get("lien-fondation-1-$number") }?.isFinished == true }
    }

    @Test
    fun `a series offers the episode to watch, and any other one`() {
        val played = showDetail(SampleApp(), Sample.seasonOne)
        waitFor(Sample.FOUNDATION)
        tap(string(TorrentsR.string.episode_resume_at, 4, positionText(minutes = 30, seconds = 0)))
        assertEquals(listOf("lien-fondation-1-4"), played)

        tap(string(TorrentsR.string.season, 2))
        val second = "2. ${Sample.seasons.getValue(2)[1].title}"
        compose.waitUntil(WAIT_MS) { isShown(second) }
        tap(second)
        assertEquals("lien-fondation-2-2", played.last())
    }

    @Test
    fun `after the last episode of a season, its page moves on to the next one`() {
        fun lastEpisode(minutes: Int) = Sample.started("lien-fondation-1-10", Sample.seasonOne, positionMs = minutes * 60_000L, minutes = 52, at = 1)
        val app = SampleApp(history = listOf(lastEpisode(minutes = 30)))
        showDetail(app, Sample.seasonOne)
        waitFor(string(TorrentsR.string.episode_resume_at, 10, positionText(minutes = 30, seconds = 0)))
        button(string(TorrentsR.string.season, 1)).assertIsSelected()

        runBlocking { app.history.save(lastEpisode(minutes = 52)) } // vu jusqu'au bout
        waitFor(string(TorrentsR.string.episode_play, 1))
        button(string(TorrentsR.string.season, 2)).assertIsSelected()
    }

    // ── Paramètres ────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `settings are changed by touching them`() {
        val viewModel = SampleApp().settings()
        var left = 0
        show { SettingsScreen(onLogout = {}, onOpenUpdate = {}, onBack = { left++ }, viewModel = viewModel) }
        waitFor("mohamed")
        button("VLC").performScrollTo()
        tap("VLC")
        button("VLC").assertIsSelected()

        tap(string(DesignR.string.error_back))
        assertEquals(1, left)

        button(string(TorrentsR.string.settings_app_language)).performScrollTo()
        tap(string(TorrentsR.string.settings_app_language))
        tap("Nederlands") // l'écran est alors recréé dans cette langue
        compose.waitUntil(WAIT_MS) { viewModel.language.value == "nl" }
    }

    @Test
    fun `logging out asks first`() {
        val viewModel = SampleApp().settings()
        var loggedOut = 0
        show { SettingsScreen(onLogout = { loggedOut++ }, onOpenUpdate = {}, onBack = {}, viewModel = viewModel) }
        waitFor("mohamed")
        tap(string(TorrentsR.string.settings_logout))
        tap(string(TorrentsR.string.settings_cancel))
        assertEquals(0, loggedOut)
        tap(string(TorrentsR.string.settings_logout))
        tap(string(TorrentsR.string.settings_logout)) // celui de la question, au-dessus
        compose.waitUntil(WAIT_MS) { loggedOut == 1 }
    }

    // ── Lecteur ───────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `a tap hides the controls, another one brings them back`() {
        val viewModel = SampleApp().player()
        show { PlayerScreen("lien-dune", Sample.DUNE, Sample.dune.id, onBack = {}, viewModel = viewModel) }
        val forward = string(PlayerR.string.player_forward, 10)
        waitFor(forward)
        val image = button(Sample.DUNE)
        // Loin des boutons du milieu
        assertEquals("Bandes autour de l'image, avec les commandes", setOf("#FF000000"), colorsAroundTheVideo())
        image.performTouchInput { click(Offset(width * 0.1f, height * 0.4f)) }
        compose.waitUntil("Les commandes restent", WAIT_MS) { !isShown(forward) }
        assertEquals("Bandes autour de l'image, sans les commandes", setOf("#FF000000"), colorsAroundTheVideo())
        image.performTouchInput { click(Offset(width * 0.1f, height * 0.4f)) }
        waitFor(forward)
    }

    @Test
    fun `subtitles and speed are set by touch`() {
        val viewModel = SampleApp(video = Sample.video).player()
        show { PlayerScreen("lien-dune", Sample.DUNE, Sample.dune.id, onBack = {}, viewModel = viewModel) }
        waitFor(string(PlayerR.string.player_languages))
        tap(string(PlayerR.string.player_pause)) // les commandes restent
        tap(string(PlayerR.string.player_languages))
        button(string(PlayerR.string.player_subtitles_adjust)).performScrollTo()
        tap(string(PlayerR.string.player_subtitles_adjust))
        tap(string(PlayerR.string.player_subtitles_size_large))
        tap(string(PlayerR.string.player_subtitles_background_light))
        waitForState("Le style ne change pas") {
            viewModel.subtitleStyle.value == SubtitleStyle(SubtitleSize.LARGE, SubtitleBackground.LIGHT)
        }
        button(string(PlayerR.string.player_subtitles_earlier)).performScrollTo()
        tap(string(PlayerR.string.player_subtitles_earlier))
        assertEquals(-250L, viewModel.subtitleDelayMs.value)
        holdDown(string(PlayerR.string.player_subtitles_earlier))
        assertTrue("Le bouton gardé enfoncé ne se répète pas", viewModel.subtitleDelayMs.value < -250L)

        back() // les langues
        back()
        tap(string(PlayerR.string.player_speed))
        tap(speedText(1.5))
        back()
        waitFor(speedButton(1.5))
    }

    @Test
    fun `one tap skips the opening credits`() {
        val history = listOf(Sample.started("lien-dune", Sample.dune, positionMs = 10_000L, minutes = 1, at = 1))
        val viewModel = SampleApp(history = history, video = Sample.videoWithIntro).player()
        show { PlayerScreen("lien-dune", Sample.DUNE, Sample.dune.id, onBack = {}, viewModel = viewModel) }
        val skip = string(PlayerR.string.player_skip_intro)
        waitFor(skip)
        tap(string(PlayerR.string.player_pause)) // les commandes restent
        tap(skip)
        waitFor(positionText(minutes = 0, seconds = 40))
        assertFalse(isShown(skip))
    }

    @Test
    fun `two taps skip, and the next one brings the controls back`() {
        val viewModel = SampleApp().player()
        show { PlayerScreen("lien-dune", Sample.DUNE, Sample.dune.id, onBack = {}, viewModel = viewModel) }
        val forward = string(PlayerR.string.player_forward, 10)
        waitFor(forward)
        val image = button(Sample.DUNE)
        image.performTouchInput { doubleClick(Offset(width * 0.85f, height * 0.4f)) }
        val skip = compose.activity.resources.getQuantityString(PlayerR.plurals.player_seconds, 10, 10)
        waitFor(skip)
        compose.waitUntil("Les commandes cachent l'annonce du saut", WAIT_MS) { !isShown(forward) }
        image.performTouchInput { click(Offset(width * 0.1f, height * 0.4f)) }
        waitFor(forward)
        assertFalse("L'annonce du saut cache les commandes", isShown(skip))
    }

    @Test
    fun `in the small window, nothing is left to touch and the end waits`() {
        shadowOf(compose.activity.packageManager).setSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE, true)
        var left = 0
        val viewModel = SampleApp().player()
        show { PlayerScreen("lien-dune", Sample.DUNE, Sample.dune.id, onBack = { left++ }, viewModel = viewModel) }
        waitFor(string(PlayerR.string.player_small_window))
        smallWindow(isOpen = true)
        assertTrue("Un bouton n'y tiendrait pas", compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().isEmpty())

        compose.runOnUiThread { viewModel.onPlaybackEnded(durationMs = 3_120_000L) }
        compose.waitForIdle()
        assertEquals("La fiche ne s'y lirait pas", 0, left)
        smallWindow(isOpen = false)
        compose.waitUntil(WAIT_MS) { left == 1 }
    }

    @Test
    fun `a video that stops in the small window can be retried once back`() {
        shadowOf(compose.activity.packageManager).setSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE, true)
        val app = SampleApp()
        coEvery { app.streams.unrestrictLink(any()) } returns Result.failure(ApiException(503))
        val viewModel = app.player()
        show { PlayerScreen("lien-dune", Sample.DUNE, Sample.dune.id, onBack = {}, viewModel = viewModel) }
        waitFor(string(DesignR.string.error_retry))
        smallWindow(isOpen = true)
        assertFalse(isShown(string(DesignR.string.error_retry)))
        smallWindow(isOpen = false)
        waitFor(string(DesignR.string.error_retry))
    }

    @Test
    fun `a video that does not open can be retried or left`() {
        var left = 0
        val app = SampleApp()
        coEvery { app.streams.unrestrictLink(any()) } returns Result.failure(ApiException(503))
        val viewModel = app.player()
        show { PlayerScreen("lien-dune", Sample.DUNE, Sample.dune.id, onBack = { left++ }, viewModel = viewModel) }
        waitFor(string(DesignR.string.error_retry))
        tap(string(DesignR.string.error_retry))
        coVerify(exactly = 2) { app.streams.unrestrictLink("lien-dune") }
        waitFor(string(DesignR.string.error_retry))
        tap(string(DesignR.string.error_back))
        assertEquals(1, left)
    }

    @Test
    fun `the next episode starts at once, or never`() {
        var left = 0
        val viewModel = SampleApp().player()
        show { PlayerScreen("lien-fondation-1-4", Sample.FOUNDATION, Sample.seasonOne.id, onBack = { left++ }, viewModel = viewModel) }
        waitForState("L'épisode suivant est inconnu") { viewModel.nowPlaying.value.next != null }
        compose.runOnUiThread { viewModel.onPlaybackEnded(durationMs = 3_120_000L) }
        waitFor(string(PlayerR.string.player_play_now))
        tap(string(PlayerR.string.player_play_now))
        waitForState("L'épisode suivant ne démarre pas") { viewModel.nowPlaying.value.video?.video?.episode == 5 }

        compose.runOnUiThread { viewModel.onPlaybackEnded(durationMs = 3_120_000L) }
        waitFor(string(PlayerR.string.player_stop_here))
        tap(string(PlayerR.string.player_stop_here))
        assertEquals(1, left)
    }

    // ──────────────────────────────────────────────────────────────────────────────────────────────

    /** Nom d'une page dans la barre du téléphone ou dans le menu de la tablette, où la recherche n'est qu'une icône. */
    private fun pageName(page: LibraryPage): String = string(
        when (page) {
            LibraryPage.HOME -> TorrentsR.string.tab_home
            LibraryPage.MOVIES -> TorrentsR.string.tab_movies
            LibraryPage.SHOWS -> TorrentsR.string.tab_shows
            LibraryPage.FAVORITES -> TorrentsR.string.tab_favorites
            LibraryPage.SEARCH -> if (device == Device.PHONE) TorrentsR.string.tab_search else TorrentsR.string.search_title
        }
    )

    /** La liste est triée hors du fil de l'écran : l'onglet change en même temps qu'elle. */
    private fun sortBy(label: Int) {
        tap(string(label))
        val selected = named(string(label)) and isSelected()
        compose.waitUntil("La liste n'est pas retriée", WAIT_MS) { compose.onAllNodes(selected).fetchSemanticsNodes().isNotEmpty() }
    }

    /** Ce que fait le système quand la vidéo passe dans la petite fenêtre, ou revient en grand. */
    private fun smallWindow(isOpen: Boolean) {
        compose.runOnUiThread { compose.activity.onPictureInPictureModeChanged(isOpen, compose.activity.resources.configuration) }
        compose.waitForIdle()
    }

    private fun clipboard(): String? =
        compose.activity.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.toString()

    /** Vrai si l'affiche de [first] est avant celle de [second], dans le sens de la lecture. */
    private fun comesFirst(first: String, second: String): Boolean {
        compose.waitForIdle()
        val (a, b) = listOf(first, second).map { button(it).fetchSemanticsNode().boundsInRoot.center }
        val isBefore = if (language == "ar") a.x > b.x else a.x < b.x
        return a.y < b.y - 1 || (a.y < b.y + 1 && isBefore)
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
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}, {1}")
        fun screens(): List<Array<Any>> =
            listOf(arrayOf("fr", Device.PHONE), arrayOf("ar", Device.PHONE), arrayOf("fr", Device.TABLET), arrayOf("ar", Device.WIDE_TABLET))
    }
}
