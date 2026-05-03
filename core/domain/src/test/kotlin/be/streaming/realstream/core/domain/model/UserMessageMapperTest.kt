package be.streaming.realstream.core.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class UserMessageMapperTest {

    // ── toUserMessage ─────────────────────────────────────────────────────────

    @Test
    fun `toUserMessage maps UnknownHostException to no-network message`() {
        val msg = UnknownHostException("api.real-debrid.com").toUserMessage()
        assertEquals("Pas de connexion internet. Vérifiez votre réseau.", msg)
    }

    @Test
    fun `toUserMessage maps ConnectException to no-network message`() {
        val msg = ConnectException("Connection refused").toUserMessage()
        assertEquals("Pas de connexion internet. Vérifiez votre réseau.", msg)
    }

    @Test
    fun `toUserMessage maps SocketTimeoutException to timeout message`() {
        val msg = SocketTimeoutException("Read timed out").toUserMessage()
        assertEquals("La connexion a expiré. Réessayez dans un instant.", msg)
    }

    @Test
    fun `toUserMessage maps SocketException to timeout message`() {
        val msg = SocketException("Connection reset").toUserMessage()
        assertEquals("La connexion a expiré. Réessayez dans un instant.", msg)
    }

    @Test
    fun `toUserMessage maps 401 message to session expired`() {
        val msg = Exception("HTTP 401 Unauthorized").toUserMessage()
        assertEquals("Session expirée. Reconnectez-vous dans les paramètres.", msg)
    }

    @Test
    fun `toUserMessage maps 403 message to access denied`() {
        val msg = Exception("HTTP 403 Forbidden").toUserMessage()
        assertEquals("Accès refusé. Vérifiez votre abonnement Real-Debrid.", msg)
    }

    @Test
    fun `toUserMessage maps 404 message to not found`() {
        val msg = Exception("HTTP 404 Not Found").toUserMessage()
        assertEquals("Ce contenu est introuvable.", msg)
    }

    @Test
    fun `toUserMessage maps 500 message to service unavailable`() {
        val msg = Exception("HTTP 500 Internal Server Error").toUserMessage()
        assertEquals("Le service est temporairement indisponible. Réessayez.", msg)
    }

    @Test
    fun `toUserMessage maps 503 message to service unavailable`() {
        val msg = Exception("HTTP 503 Service Unavailable").toUserMessage()
        assertEquals("Le service est temporairement indisponible. Réessayez.", msg)
    }

    @Test
    fun `toUserMessage maps unknown exception to generic message`() {
        val msg = RuntimeException("Something went wrong").toUserMessage()
        assertEquals("Une erreur inattendue s'est produite.", msg)
    }

    @Test
    fun `toUserMessage maps null-message exception to generic message`() {
        val msg = RuntimeException(null as String?).toUserMessage()
        assertEquals("Une erreur inattendue s'est produite.", msg)
    }

    // ── toPlaybackUserMessage ─────────────────────────────────────────────────

    @Test
    fun `toPlaybackUserMessage maps NO_EXCEEDS_CAPABILITIES to codec message`() {
        val msg = "ExoPlaybackException: ERROR_CODE_NO_EXCEEDS_CAPABILITIES".toPlaybackUserMessage()
        assertEquals("Ce fichier ne peut pas être lu sur cet appareil.", msg)
    }

    @Test
    fun `toPlaybackUserMessage maps FORMAT_UNSUPPORTED to codec message`() {
        val msg = "FORMAT_UNSUPPORTED: video/av01".toPlaybackUserMessage()
        assertEquals("Ce fichier ne peut pas être lu sur cet appareil.", msg)
    }

    @Test
    fun `toPlaybackUserMessage maps codec keyword to codec message`() {
        val msg = "No codec found for video/hevc".toPlaybackUserMessage()
        assertEquals("Ce fichier ne peut pas être lu sur cet appareil.", msg)
    }

    @Test
    fun `toPlaybackUserMessage maps network keyword to network message`() {
        val msg = "network error: connection refused".toPlaybackUserMessage()
        assertEquals("Impossible de charger la vidéo. Vérifiez votre connexion.", msg)
    }

    @Test
    fun `toPlaybackUserMessage maps UnknownHost in message to network message`() {
        val msg = "UnknownHostException: cdn.example.com".toPlaybackUserMessage()
        assertEquals("Impossible de charger la vidéo. Vérifiez votre connexion.", msg)
    }

    @Test
    fun `toPlaybackUserMessage maps source keyword to source message`() {
        val msg = "Unable to load media source".toPlaybackUserMessage()
        assertEquals("Impossible d'accéder à ce fichier.", msg)
    }

    @Test
    fun `toPlaybackUserMessage maps unknown message to generic playback error`() {
        val msg = "Unknown playback error".toPlaybackUserMessage()
        assertEquals("La lecture a rencontré une erreur.", msg)
    }

    @Test
    fun `toPlaybackUserMessage is case-insensitive for codec keywords`() {
        val msg = "CODEC unavailable".toPlaybackUserMessage()
        assertEquals("Ce fichier ne peut pas être lu sur cet appareil.", msg)
    }
}
