package be.streaming.realstream.core.domain.model

/**
 * Version de RealStream plus récente que celle de l'appareil.
 *
 * @property size taille de l'APK, en octets
 * @property sha256 empreinte de l'APK, en hexadécimal
 * @property news nouveautés, par langue
 */
data class AppUpdate(
    val versionCode: Long,
    val versionName: String,
    val size: Long,
    val sha256: String,
    val news: Map<String, String>
) {
    /** Nouveautés dans [language], sinon en anglais. */
    fun newsIn(language: String): String = news[language] ?: news["en"].orEmpty()
}

/** Où en est l'installation d'une [AppUpdate]. */
sealed interface UpdateStep {

    /** @property received octets déjà reçus */
    data class Downloading(val received: Long) : UpdateStep

    /** Android veut une confirmation : [ask] affiche sa question par-dessus l'app. */
    class Confirming(val ask: () -> Unit) : UpdateStep

    /** Android installe. S'il y arrive, il ferme l'app : il n'y a pas d'étape après celle-ci. */
    data object Installing : UpdateStep

    /** La question d'Android a reçu un non. */
    data object Declined : UpdateStep

    data class Failed(val reason: UpdateFailure) : UpdateStep
}

enum class UpdateFailure {
    /** Le téléchargement s'est arrêté, ou le fichier reçu n'est pas celui annoncé. */
    DOWNLOAD,

    /** L'appareil n'a pas la place. */
    NO_SPACE,

    /** Android ne veut pas de cet APK, ou l'appareil interdit d'installer des applications. */
    REJECTED
}
