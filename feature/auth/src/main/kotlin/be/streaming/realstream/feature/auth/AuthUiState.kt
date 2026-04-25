package be.streaming.realstream.feature.auth

sealed class AuthUiState {
    object Idle : AuthUiState()
    object Loading : AuthUiState()
    data class ShowCode(
        val userCode: String,
        val verificationUrl: String,
        val expiresIn: Int,
        val intervalSeconds: Int
    ) : AuthUiState()
    object Polling : AuthUiState()
    object Authenticated : AuthUiState()
    data class Error(val message: String) : AuthUiState()
}
