package be.streaming.realstream.core.domain.model

import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

fun Throwable.toUserMessage(): String = when {
    this is UnknownHostException || this is ConnectException ->
        "Pas de connexion internet. Vérifiez votre réseau."
    this is SocketTimeoutException || this is SocketException ->
        "La connexion a expiré. Réessayez dans un instant."
    message?.contains("401") == true ->
        "Session expirée. Reconnectez-vous dans les paramètres."
    message?.contains("403") == true ->
        "Accès refusé. Vérifiez votre abonnement Real-Debrid."
    message?.contains("404") == true ->
        "Ce contenu est introuvable."
    message?.contains("50") == true ->
        "Le service est temporairement indisponible. Réessayez."
    else -> "Une erreur inattendue s'est produite."
}

fun String.toPlaybackUserMessage(): String = when {
    contains("NO_EXCEEDS_CAPABILITIES", ignoreCase = true) ||
    contains("FORMAT_UNSUPPORTED", ignoreCase = true) ||
    contains("codec", ignoreCase = true) ->
        "Ce fichier ne peut pas être lu sur cet appareil."
    contains("network", ignoreCase = true) ||
    contains("UnknownHost", ignoreCase = true) ->
        "Impossible de charger la vidéo. Vérifiez votre connexion."
    contains("source", ignoreCase = true) ->
        "Impossible d'accéder à ce fichier."
    else -> "La lecture a rencontré une erreur."
}
