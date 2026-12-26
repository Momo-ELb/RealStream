package be.streaming.realstream.feature.auth

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.streaming.realstream.core.domain.model.DeviceCode
import be.streaming.realstream.core.domain.model.UserMessage
import be.streaming.realstream.core.domain.model.toUserMessage
import be.streaming.realstream.core.domain.usecase.GetDeviceCodeUseCase
import be.streaming.realstream.core.domain.usecase.PollAuthTokenUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

private const val TAG = "AuthViewModel"
private const val SECOND_MS = 1_000L

/** Le code affiché reste valable : on redemande au tour suivant au lieu d'obliger à tout recommencer. */
private val PASSING_FAILURES =
    setOf(UserMessage.OFFLINE, UserMessage.TIMEOUT, UserMessage.TOO_MANY_REQUESTS, UserMessage.SERVICE_UNAVAILABLE)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val getDeviceCode: GetDeviceCodeUseCase,
    private val pollAuthToken: PollAuthTokenUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow<AuthUiState>(AuthUiState.Idle)
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var login: Job? = null

    /** Affiche un code, sauf s'il y en a déjà un : l'utilisateur est peut-être en train de le taper. */
    fun startAuth() {
        if (login?.isActive != true) requestCode()
    }

    fun retry() {
        login?.cancel()
        requestCode()
    }

    private fun requestCode() {
        login = viewModelScope.launch {
            _uiState.value = AuthUiState.Loading
            getDeviceCode().fold(
                onSuccess = { waitForConfirmation(it) },
                onFailure = { _uiState.value = AuthUiState.Error(it.toUserMessage()) }
            )
        }
    }

    private suspend fun waitForConfirmation(code: DeviceCode) {
        val outcome = withTimeoutOrNull(code.expiresIn * SECOND_MS) {
            coroutineScope {
                val countdown = launch { showMinutesLeft(code) }
                poll(code).also { countdown.cancel() }
            }
        }
        if (outcome == null) Log.w(TAG, "Code non validé en ${code.expiresIn} s")
        _uiState.value = outcome ?: AuthUiState.CodeExpired
    }

    private suspend fun showMinutesLeft(code: DeviceCode) {
        for (minutes in (code.expiresIn + 59) / 60 downTo 1) {
            _uiState.value = AuthUiState.Waiting(code.userCode, code.verificationUrl, minutes)
            delay(60 * SECOND_MS)
        }
    }

    /** Interroge Real-Debrid jusqu'à ce que l'utilisateur ait confirmé, ou que le code soit refusé. */
    private suspend fun poll(code: DeviceCode): AuthUiState {
        var interval = code.interval
        while (true) {
            delay(interval * SECOND_MS)
            val error = pollAuthToken(code.deviceCode).exceptionOrNull() ?: return AuthUiState.Authenticated.also { Log.d(TAG, "Connecté") }
            val reason = error.message.orEmpty()
            when {
                "slow_down" in reason -> interval += 5
                "pending" in reason -> Unit
                error.toUserMessage() in PASSING_FAILURES -> Log.w(TAG, "Real-Debrid injoignable, nouvel essai dans $interval s", error)
                else -> {
                    Log.e(TAG, "Code refusé", error)
                    return AuthUiState.Error(error.toUserMessage())
                }
            }
        }
    }
}
