package be.streaming.realstream.core.domain.model

data class User(
    val id: Long,
    val username: String,
    val email: String,
    val type: String,
    val premium: Int,
    val expiration: String,
    val avatar: String?
) {
    val isPremium: Boolean get() = premium > 0
}
