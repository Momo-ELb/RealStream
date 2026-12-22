package be.streaming.realstream.core.domain.model

data class AuthToken(
    val accessToken: String,
    val refreshToken: String,
    val expiresIn: Long,
    val tokenType: String
) {
    /** Jamais les jetons en clair : cette chaîne peut finir dans un log ou un rapport de crash. */
    override fun toString(): String = "AuthToken(expiresIn=$expiresIn, tokenType=$tokenType, tokens masqués)"
}
