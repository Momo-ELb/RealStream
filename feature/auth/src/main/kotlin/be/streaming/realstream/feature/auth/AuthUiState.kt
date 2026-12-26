package be.streaming.realstream.feature.auth

import be.streaming.realstream.core.domain.model.UserMessage

sealed interface AuthUiState {
    data object Idle : AuthUiState

    /** On demande un code à Real-Debrid. */
    data object Loading : AuthUiState

    /** Le code est affiché : l'utilisateur doit l'entrer sur le site avant [minutesLeft] minutes. */
    data class Waiting(val userCode: String, val verificationUrl: String, val minutesLeft: Int) : AuthUiState
    data class Error(val message: UserMessage) : AuthUiState

    /** Le code n'a pas été validé à temps : il en faut un nouveau. */
    data object CodeExpired : AuthUiState
    data object Authenticated : AuthUiState
}
