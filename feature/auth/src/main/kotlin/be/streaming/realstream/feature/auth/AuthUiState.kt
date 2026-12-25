package be.streaming.realstream.feature.auth

import be.streaming.realstream.core.domain.model.UserMessage

sealed class AuthUiState {
    object Idle : AuthUiState()
    object Loading : AuthUiState()
    data class ShowCode(
        val userCode: String,
        val verificationUrl: String,
        val expiresIn: Int,
        val intervalSeconds: Int
    ) : AuthUiState()
    data class Polling(
        val userCode: String,
        val verificationUrl: String
    ) : AuthUiState()
    data class Error(val message: UserMessage) : AuthUiState()

    /** Le code n'a pas été validé à temps : il en faut un nouveau. */
    object CodeExpired : AuthUiState()
    object Authenticated : AuthUiState()
}
