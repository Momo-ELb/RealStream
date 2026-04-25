package be.streaming.realstream.feature.auth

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
                onFailure = { _uiState.value = AuthUiState.Error(it.message ?: "Erreur inconnue") }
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
            _uiState.value = AuthUiState.Polling(
                userCode = userCode,
                verificationUrl = verificationUrl
            )
            repeat(60) {
                delay(currentInterval * 1000L)
                pollAuthToken(deviceCode).fold(
                    onSuccess = {
                        _uiState.value = AuthUiState.Authenticated
                        return@launch
                    },
                    onFailure = { error ->
                        if (error.message?.contains("slow_down") == true) currentInterval += 5
                    }
                )
            }
            _uiState.value = AuthUiState.Error("Code expiré. Réessayez.")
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
