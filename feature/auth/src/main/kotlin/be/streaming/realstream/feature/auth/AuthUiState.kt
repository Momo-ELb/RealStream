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
    data class Polling(
        val userCode: String,
        val verificationUrl: String
    ) : AuthUiState()
    data class Error(val errorType: AuthErrorType) : AuthUiState()
    object Authenticated : AuthUiState()
}

enum class AuthErrorType { UNKNOWN, CODE_EXPIRED }
