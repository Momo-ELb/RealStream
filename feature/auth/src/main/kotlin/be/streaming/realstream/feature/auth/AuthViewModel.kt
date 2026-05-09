package be.streaming.realstream.feature.auth

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.streaming.realstream.core.domain.usecase.GetDeviceCodeUseCase
import be.streaming.realstream.core.domain.usecase.PollAuthTokenUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "AuthViewModel"

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val getDeviceCode: GetDeviceCodeUseCase,
    private val pollAuthToken: PollAuthTokenUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow<AuthUiState>(AuthUiState.Idle)
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null

    fun startAuth() {
        viewModelScope.launch {
            _uiState.value = AuthUiState.Loading
            getDeviceCode().fold(
                onSuccess = { code ->
                    startPolling(
                        deviceCode = code.deviceCode,
                        userCode = code.userCode,
                        verificationUrl = code.verificationUrl,
                        intervalSeconds = code.interval
                    )
                },
                onFailure = { _uiState.value = AuthUiState.Error(AuthErrorType.UNKNOWN) }
            )
        }
    }

    private fun startPolling(
        deviceCode: String,
        userCode: String,
        verificationUrl: String,
        intervalSeconds: Int
    ) {
        var currentInterval = intervalSeconds
        pollingJob = viewModelScope.launch {
            _uiState.value = AuthUiState.Polling(userCode = userCode, verificationUrl = verificationUrl)
            Log.d(TAG, "Polling démarré — deviceCode=$deviceCode interval=${currentInterval}s")
            repeat(60) { attempt ->
                delay(currentInterval * 1000L)
                Log.d(TAG, "Poll #${attempt + 1} — appel pollAuthToken...")
                pollAuthToken(deviceCode).fold(
                    onSuccess = { token ->
                        Log.d(TAG, "✅ Token obtenu — accessToken=${token.accessToken.take(10)}...")
                        _uiState.value = AuthUiState.Authenticated
                        return@launch
                    },
                    onFailure = { error ->
                        val msg = error.message ?: "erreur inconnue"
                        Log.w(TAG, "Poll #${attempt + 1} échec: $msg")
                        when {
                            msg.contains("slow_down") -> currentInterval += 5
                            msg.contains("authorization_pending") || msg.contains("pending") -> Unit
                            else -> {
                                Log.e(TAG, "Erreur fatale lors du polling: $msg")
                                _uiState.value = AuthUiState.Error(AuthErrorType.UNKNOWN)
                                return@launch
                            }
                        }
                    }
                )
            }
            Log.e(TAG, "Polling expiré après 60 tentatives")
            _uiState.value = AuthUiState.Error(AuthErrorType.CODE_EXPIRED)
        }
    }

    fun retry() {
        pollingJob?.cancel()
        startAuth()
    }

    override fun onCleared() {
        pollingJob?.cancel()
        super.onCleared()
    }
}
