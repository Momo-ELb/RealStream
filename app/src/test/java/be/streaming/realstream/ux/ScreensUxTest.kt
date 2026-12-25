package be.streaming.realstream.ux

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.paging.PagingData
import be.streaming.realstream.core.domain.model.ApiException
import be.streaming.realstream.core.domain.model.DeviceCode
import be.streaming.realstream.core.domain.model.Favorite
import be.streaming.realstream.core.domain.model.PreferredPlayer
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentStatus
import be.streaming.realstream.core.domain.model.User
import be.streaming.realstream.core.domain.repository.AuthRepository
import be.streaming.realstream.core.domain.repository.FavoriteRepository
import be.streaming.realstream.core.domain.repository.MetadataRepository
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.domain.repository.StreamRepository
import be.streaming.realstream.core.domain.repository.TorrentRepository
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository
import be.streaming.realstream.core.domain.usecase.DeleteWatchProgressUseCase
import be.streaming.realstream.core.domain.usecase.GetDeviceCodeUseCase
import be.streaming.realstream.core.domain.usecase.GetStreamUrlUseCase
import be.streaming.realstream.core.domain.usecase.GetTorrentInfoUseCase
import be.streaming.realstream.core.domain.usecase.GetTorrentsUseCase
import be.streaming.realstream.core.domain.usecase.GetWatchProgressUseCase
import be.streaming.realstream.core.domain.usecase.PollAuthTokenUseCase
import be.streaming.realstream.core.domain.usecase.SaveWatchProgressUseCase
import be.streaming.realstream.feature.auth.AuthScreen
import be.streaming.realstream.feature.auth.AuthViewModel
import be.streaming.realstream.feature.player.PlayerScreen
import be.streaming.realstream.feature.player.PlayerViewModel
import be.streaming.realstream.feature.torrents.HomeScreen
import be.streaming.realstream.feature.torrents.LegalConsentScreen
import be.streaming.realstream.feature.torrents.SettingsScreen
import be.streaming.realstream.feature.torrents.SettingsViewModel
import be.streaming.realstream.feature.torrents.TorrentsViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import be.streaming.realstream.core.designsystem.R as DesignR
import be.streaming.realstream.feature.auth.R as AuthR
import be.streaming.realstream.feature.torrents.R as TorrentsR

/** Chaque écran, dans chaque langue, sur un téléviseur : rien de coupé, tout atteignable et nommé. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class ScreensUxTest(language: String) : TvScreenTest(language) {

    // ── Mentions légales : l'écran que tout le monde doit passer, à la télécommande seule ───────

    @Test
    fun `terms can be read and accepted with the remote only`() {
        var accepted = 0
        show { LegalConsentScreen(onAccepted = { accepted++ }) }
        assertUsable("Mentions légales")

        val acceptLabel = string(TorrentsR.string.consent_button_accept)
        val scrollHint = string(TorrentsR.string.consent_scroll_hint)
        compose.onNode(hasText(scrollHint) and hasClickAction()).assertIsNotEnabled()

        // Bas pour défiler ; une fois en bas, Bas donne la main à la case
        var presses = 0
        while (compose.onAllNodes(isToggleable()).fetchSemanticsNodes().none { it.isFocused() }) {
            press(Key.DirectionDown)
            check(++presses < 100) { "La case n'est jamais atteinte à la télécommande" }
        }
        press(Key.DirectionCenter)
        compose.onNode(isToggleable()).assertIsOn()

        compose.mainClock.advanceTimeBy(6_000)
        compose.waitForIdle()
        press(Key.DirectionDown)
        compose.onNodeWithText(acceptLabel).assertIsFocused()
        assertEquals("Accepté avant l'appui sur le bouton", 0, accepted)
        press(Key.DirectionCenter)
        assertEquals(1, accepted)
    }

    // ── Connexion ──────────────────────────────────────────────────────────────────────────────

    @Test
    fun `activation code, address and QR code are all visible`() {
        val auth = mockk<AuthRepository> {
            coEvery { getDeviceCode() } returns
                Result.success(DeviceCode("device", "ABCD1234", "https://real-debrid.com/device", 600, 5))
            coEvery { pollToken(any()) } returns Result.failure(IllegalStateException("authorization_pending"))
        }
        compose.mainClock.autoAdvance = false // l'indicateur d'attente tourne sans fin
        val viewModel = AuthViewModel(GetDeviceCodeUseCase(auth), PollAuthTokenUseCase(auth))
        show { AuthScreen(onAuthenticated = {}, viewModel = viewModel) }
        compose.mainClock.advanceTimeBy(1_000)

        compose.onNodeWithText("ABCD1234").assertIsDisplayed()
        compose.onNodeWithText("https://real-debrid.com/device").assertIsDisplayed()
        compose.onNodeWithContentDescription(string(AuthR.string.auth_qr_description))
            .assertIsDisplayed()
            .assertWidthIsAtLeast(180.dp) // encore lisible par un téléphone depuis le canapé
        compose.onNodeWithText(string(AuthR.string.auth_waiting)).assertIsDisplayed()
        compose.onNodeWithText(string(AuthR.string.auth_scan_opens_page)).assertIsDisplayed()
        assertUsable("Connexion")
    }

    // ── Réglages ───────────────────────────────────────────────────────────────────────────────

    @Test
    fun `settings are readable and every action has a name`() {
        val streams = mockk<StreamRepository> {
            coEvery { getUser() } returns
                Result.success(User(1, "mohamed", "m@example.com", "premium", 1, "2030-01-01T00:00:00.000Z", null))
        }
        val preferences = mockk<PlayerPreferenceRepository>(relaxed = true) {
            every { getPreferredPlayer() } returns flowOf(PreferredPlayer.EXOPLAYER)
            every { getLanguage() } returns flowOf("system")
        }
        val viewModel = SettingsViewModel(mockk(), streams, preferences)
        show { SettingsScreen(onBack = {}, onLogout = {}, viewModel = viewModel) }
        compose.waitForIdle()

        compose.onNodeWithText(string(TorrentsR.string.settings_title)).assertIsDisplayed()
        assertUsable("Réglages")
    }

    // ── Accueil ────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `home stays readable with long titles`() {
        val viewModel = homeViewModel()
        show { HomeScreen(onTorrentSelected = {}, onContinueWatching = { _, _, _ -> }, onOpenSettings = {}, viewModel = viewModel) }
        compose.waitForIdle()

        compose.onNodeWithContentDescription(string(TorrentsR.string.home_settings)).assertIsDisplayed()
        assertUsable("Accueil")
    }

    private fun homeViewModel(): TorrentsViewModel {
        val longName = "Un.Titre.De.Film.Vraiment.Tres.Long.Qui.Deborde.De.La.Carte.2024.MULTI.2160p.UHD.BluRay.mkv"
        val torrents = mockk<TorrentRepository> {
            every { getTorrents(any()) } returns flowOf(
                PagingData.from(listOf(Torrent("T1", "h", longName, 1, TorrentStatus.DOWNLOADED, 100, 0, 0, "2026-01-01", listOf("l"))))
            )
            coEvery { getUserInfo() } returns Result.success(Triple("mohamed", "m@example.com", "premium"))
            coEvery { checkDownloads() } returns Result.success(0)
        }
        val history = mockk<WatchHistoryRepository>(relaxed = true) {
            every { observeRecentInProgress() } returns flowOf(emptyList())
            coEvery { this@mockk.get(any()) } returns null
        }
        val favorites = mockk<FavoriteRepository> {
            every { observeFavorites() } returns flowOf(listOf(Favorite("T1", longName, 1)))
            every { observeFavoriteIds() } returns flowOf(setOf("T1"))
        }
        val metadata = mockk<MetadataRepository> { coEvery { resolveMetadata(any()) } returns Result.success(null) }
        val preferences = mockk<PlayerPreferenceRepository> { every { getLanguage() } returns flowOf("system") }
        return TorrentsViewModel(
            GetTorrentsUseCase(torrents), GetTorrentInfoUseCase(torrents), torrents, metadata, history, favorites, preferences
        )
    }

    // ── Lecteur (la lecture elle-même est testée sur l'émulateur : PlayerE2ETest) ────────────────

    @Test
    fun `a video that does not open can be retried or left with the remote only`() {
        var left = 0
        val streams = mockk<StreamRepository> { coEvery { unrestrictLink(any()) } returns Result.failure(ApiException(503)) }
        val viewModel = playerViewModel(streams)
        show { PlayerScreen(torrentLink = "link", title = "Sintel", onBack = { left++ }, viewModel = viewModel) }
        compose.waitForIdle()

        compose.onNodeWithText(string(DesignR.string.message_service_unavailable)).assertIsDisplayed()
        compose.onNodeWithText(string(DesignR.string.error_retry)).assertIsFocused()
        assertUsable("Lecteur en erreur")
        press(Key.DirectionCenter)
        coVerify(exactly = 2) { streams.unrestrictLink("link") }

        press(if (language == "ar") Key.DirectionLeft else Key.DirectionRight)
        compose.onNodeWithText(string(DesignR.string.error_back)).assertIsFocused()
        press(Key.DirectionCenter)
        assertEquals(1, left)
    }

    private fun playerViewModel(streams: StreamRepository): PlayerViewModel {
        val history = mockk<WatchHistoryRepository>(relaxed = true)
        val preferences = mockk<PlayerPreferenceRepository>(relaxed = true) { every { getSubtitleLanguage() } returns flowOf(null) }
        return PlayerViewModel(
            GetStreamUrlUseCase(streams), GetWatchProgressUseCase(history), SaveWatchProgressUseCase(history),
            DeleteWatchProgressUseCase(history), GetTorrentInfoUseCase(mockk()), preferences
        )
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = LANGUAGES.map { arrayOf(it) }
    }
}
