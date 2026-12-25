package be.streaming.realstream.feature.player

import be.streaming.realstream.core.domain.model.UserMessage

sealed class PlayerUiState {
    object Idle : PlayerUiState()
    data class Loading(val title: String) : PlayerUiState()

    /**
     * @param resumePositionMs position en ms à laquelle reprendre la lecture (0 si pas de reprise)
     */
    data class Ready(
        val title: String,
        val durationMs: Long,
        val positionMs: Long,
        val isPlaying: Boolean,
        val showControls: Boolean,
        val resumePositionMs: Long = 0L
    ) : PlayerUiState()

    data class Error(val message: UserMessage, val canRetry: Boolean = true) : PlayerUiState()
    object Ended : PlayerUiState()
}
