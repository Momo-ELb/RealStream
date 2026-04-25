package be.streaming.realstream.feature.player

sealed class PlayerUiState {
    object Idle : PlayerUiState()
    data class Loading(val title: String) : PlayerUiState()
    data class Ready(
        val title: String,
        val durationMs: Long,
        val positionMs: Long,
        val isPlaying: Boolean,
        val showControls: Boolean
    ) : PlayerUiState()
    data class Error(val message: String, val canRetry: Boolean = true) : PlayerUiState()
    object Ended : PlayerUiState()
}
