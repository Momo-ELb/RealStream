package be.streaming.realstream.feature.torrents

import androidx.lifecycle.SavedStateHandle
import be.streaming.realstream.core.domain.fake.FakeUpdates
import be.streaming.realstream.core.domain.fake.appUpdate
import be.streaming.realstream.core.domain.model.UpdateFailure
import be.streaming.realstream.core.domain.model.UpdateStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class UpdateViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val update = appUpdate()

    private fun viewModel(updates: FakeUpdates, saved: SavedStateHandle = SavedStateHandle()) = main.owns(UpdateViewModel(updates, saved))

    @Test
    fun `a version already found is offered at once`() {
        val updates = FakeUpdates(known = update)
        assertEquals(UpdateUiState.Offered(update), viewModel(updates).state.value)
        assertEquals(0, updates.checks)
    }

    @Test
    fun `without one, the page looks for it, and can look again`() {
        val updates = FakeUpdates()
        assertEquals(UpdateUiState.UpToDate, viewModel(updates).state.value)

        updates.latest = Result.failure(IOException())
        val viewModel = viewModel(updates)
        assertEquals(UpdateUiState.CheckFailed, viewModel.state.value)
        updates.latest = Result.success(update)
        viewModel.check()
        assertEquals(UpdateUiState.Offered(update), viewModel.state.value)
    }

    @Test
    fun `an allowed app updates at once`() {
        val updates = FakeUpdates(known = update)
        val viewModel = viewModel(updates)
        viewModel.start()
        assertEquals(UpdateUiState.Updating(update, UpdateStep.Downloading(received = 0)), viewModel.state.value)
        updates.advance(UpdateStep.Installing)
        assertEquals(UpdateUiState.Updating(update, UpdateStep.Installing), viewModel.state.value)
    }

    @Test
    fun `otherwise it starts when the user comes back with the permission`() {
        val updates = FakeUpdates(known = update).apply { isAllowed = false }
        val viewModel = viewModel(updates)
        viewModel.start()
        viewModel.onReturn()
        assertEquals("Revenu sans l'avoir donnée", UpdateUiState.NeedsPermission(update), viewModel.state.value)

        updates.isAllowed = true
        viewModel.onReturn()
        assertTrue(updates.isInstalling)
    }

    /** C'est ce que fait Android 11 et plus au moment où l'utilisateur donne l'autorisation. */
    @Test
    fun `the update goes on even if Android closed the app meanwhile`() {
        val saved = SavedStateHandle()
        viewModel(FakeUpdates(known = update).apply { isAllowed = false }, saved).start()

        val reopened = FakeUpdates().apply { latest = Result.success(update) }
        viewModel(reopened, saved)
        assertTrue(reopened.isInstalling)

        val later = FakeUpdates(known = update)
        viewModel(later, saved)
        assertFalse("Commencée une seconde fois", later.isInstalling)
    }

    @Test
    fun `nothing starts by itself once the user has given up`() {
        val updates = FakeUpdates(known = update).apply { isAllowed = false }
        val viewModel = viewModel(updates)
        viewModel.start()
        viewModel.cancel()
        updates.isAllowed = true
        viewModel.onReturn()
        assertEquals(UpdateUiState.Offered(update), viewModel.state.value)
        assertFalse(updates.isInstalling)
    }

    @Test
    fun `cancelling stops the download`() {
        val updates = FakeUpdates(known = update)
        val viewModel = viewModel(updates)
        viewModel.start()
        viewModel.cancel()
        assertEquals(UpdateUiState.Offered(update), viewModel.state.value)
        assertFalse(updates.isInstalling)
    }

    @Test
    fun `a no to Android brings the offer back, and a failure can be retried`() {
        val updates = FakeUpdates(known = update)
        val viewModel = viewModel(updates)
        viewModel.start()
        updates.advance(UpdateStep.Declined)
        assertEquals(UpdateUiState.Offered(update), viewModel.state.value)

        viewModel.start()
        val failure = UpdateStep.Failed(UpdateFailure.DOWNLOAD)
        updates.advance(failure)
        assertEquals(UpdateUiState.Updating(update, failure), viewModel.state.value)
        viewModel.start()
        assertEquals(UpdateUiState.Updating(update, UpdateStep.Downloading(received = 0)), viewModel.state.value)
    }
}
