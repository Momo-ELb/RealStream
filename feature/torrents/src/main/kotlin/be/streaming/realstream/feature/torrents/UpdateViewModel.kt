package be.streaming.realstream.feature.torrents

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.streaming.realstream.core.domain.model.AppUpdate
import be.streaming.realstream.core.domain.model.UpdateStep
import be.streaming.realstream.core.domain.repository.UpdateRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val AWAITS_PERMISSION = "awaits_permission"

sealed interface UpdateUiState {
    data object Checking : UpdateUiState
    data object CheckFailed : UpdateUiState
    data object UpToDate : UpdateUiState

    /** Il y a une version à installer. */
    sealed interface Found : UpdateUiState {
        val update: AppUpdate
    }

    data class Offered(override val update: AppUpdate) : Found

    /** Android veut que l'utilisateur autorise d'abord RealStream à installer des applications. */
    data class NeedsPermission(override val update: AppUpdate) : Found
    data class Updating(override val update: AppUpdate, val step: UpdateStep) : Found
}

/** Propose une nouvelle version de RealStream et l'installe. Quitter l'écran abandonne le téléchargement. */
@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val updates: UpdateRepository,
    private val saved: SavedStateHandle
) : ViewModel() {

    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Checking)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private var installation: Job? = null

    init {
        updates.available.value?.let(::offer) ?: check()
    }

    fun check() {
        _state.value = UpdateUiState.Checking
        viewModelScope.launch {
            updates.check(force = true)
                .onSuccess { if (it == null) _state.value = UpdateUiState.UpToDate else offer(it) }
                .onFailure { _state.value = UpdateUiState.CheckFailed }
        }
    }

    /** Android ferme parfois l'app quand il lui donne l'autorisation : on reprend alors là où on en était. */
    private fun offer(update: AppUpdate) {
        if (saved.get<Boolean>(AWAITS_PERMISSION) == true && updates.canInstall()) install(update)
        else _state.value = UpdateUiState.Offered(update)
    }

    fun start() {
        val update = (state.value as? UpdateUiState.Found)?.update ?: return
        if (updates.canInstall()) {
            install(update)
        } else {
            saved[AWAITS_PERMISSION] = true
            _state.value = UpdateUiState.NeedsPermission(update)
        }
    }

    /** L'écran est de nouveau devant : l'utilisateur revient peut-être des réglages d'Android. */
    fun onReturn() {
        val state = state.value
        if (state is UpdateUiState.NeedsPermission && updates.canInstall()) install(state.update)
    }

    fun cancel() {
        installation?.cancel()
        saved[AWAITS_PERMISSION] = false
        (state.value as? UpdateUiState.Found)?.let { _state.value = UpdateUiState.Offered(it.update) }
    }

    private fun install(update: AppUpdate) {
        saved[AWAITS_PERMISSION] = false
        installation?.cancel()
        installation = viewModelScope.launch {
            updates.install(update).collect { step ->
                _state.value = if (step is UpdateStep.Declined) UpdateUiState.Offered(update) else UpdateUiState.Updating(update, step)
            }
        }
    }
}
