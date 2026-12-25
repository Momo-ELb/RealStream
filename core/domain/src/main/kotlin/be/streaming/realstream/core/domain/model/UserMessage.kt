package be.streaming.realstream.core.domain.model

import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.UnknownHostException

/** Ce que l'app dit d'une erreur à l'utilisateur. Le texte, dans la langue de l'app, est donné par `core/designsystem`. */
enum class UserMessage {
    OFFLINE,
    TIMEOUT,
    SESSION_EXPIRED,
    ACCESS_DENIED,
    NOT_FOUND,
    TOO_MANY_REQUESTS,
    SERVICE_UNAVAILABLE,
    UNEXPECTED,

    // Pendant la lecture
    VIDEO_UNSUPPORTED,
    VIDEO_OFFLINE,
    VIDEO_UNREACHABLE,
    PLAYBACK_FAILED
}

/**
 * Real-Debrid a répondu par une erreur.
 *
 * @param code code HTTP, seul à décider du message affiché
 * @param detail corps de la réponse, pour les journaux
 */
class ApiException(val code: Int, detail: String? = null) : IOException(listOfNotNull("HTTP $code", detail).joinToString(" : "))

fun Throwable.toUserMessage(): UserMessage = when (this) {
    is ApiException -> when (code) {
        401 -> UserMessage.SESSION_EXPIRED
        403 -> UserMessage.ACCESS_DENIED
        404 -> UserMessage.NOT_FOUND
        429 -> UserMessage.TOO_MANY_REQUESTS
        in 500..599 -> UserMessage.SERVICE_UNAVAILABLE
        else -> UserMessage.UNEXPECTED
    }
    is UnknownHostException, is ConnectException, is NoRouteToHostException -> UserMessage.OFFLINE
    is InterruptedIOException, is SocketException -> UserMessage.TIMEOUT
    else -> UserMessage.UNEXPECTED
}
