package be.streaming.realstream.core.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class UserMessageTest {

    @Test
    fun `network failures tell offline from slow`() {
        listOf(UnknownHostException("api.real-debrid.com"), ConnectException("refused"), NoRouteToHostException()).forEach {
            assertEquals("$it", UserMessage.OFFLINE, it.toUserMessage())
        }
        listOf(SocketTimeoutException("Read timed out"), InterruptedIOException("timeout"), SocketException("reset")).forEach {
            assertEquals("$it", UserMessage.TIMEOUT, it.toUserMessage())
        }
    }

    @Test
    fun `the HTTP code alone decides the message`() {
        val expected = mapOf(
            401 to UserMessage.SESSION_EXPIRED,
            403 to UserMessage.ACCESS_DENIED,
            404 to UserMessage.NOT_FOUND,
            429 to UserMessage.TOO_MANY_REQUESTS,
            500 to UserMessage.SERVICE_UNAVAILABLE,
            503 to UserMessage.SERVICE_UNAVAILABLE,
            204 to UserMessage.UNEXPECTED,
            400 to UserMessage.UNEXPECTED
        )
        expected.forEach { (code, message) -> assertEquals("HTTP $code", message, ApiException(code).toUserMessage()) }
        // Avant, un « 50 » n'importe où dans le texte annonçait une panne du service.
        assertEquals(UserMessage.ACCESS_DENIED, ApiException(403, """{"error":"traffic_exhausted","error_code":50}""").toUserMessage())
        assertEquals(UserMessage.UNEXPECTED, IOException("Expected 50 bytes, 401 received").toUserMessage())
    }

    @Test
    fun `anything else stays generic`() {
        assertEquals(UserMessage.UNEXPECTED, RuntimeException("Something went wrong").toUserMessage())
        assertEquals(UserMessage.UNEXPECTED, RuntimeException(null as String?).toUserMessage())
    }

    @Test
    fun `the response body is kept for the logs`() {
        assertEquals("HTTP 503 : hoster_unavailable", ApiException(503, "hoster_unavailable").message)
        assertEquals("HTTP 503", ApiException(503).message)
    }
}
