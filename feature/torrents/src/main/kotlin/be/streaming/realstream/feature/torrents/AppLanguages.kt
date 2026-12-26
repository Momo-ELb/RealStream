package be.streaming.realstream.feature.torrents

/**
 * Langues de l'interface proposées dans Réglages › Langue.
 *
 * Les libellés sont des endonymes (le nom de la langue dans la langue elle-même) : ils ne se
 * traduisent pas, et doivent correspondre aux dossiers `values-xx/` et à `xml/locales_config.xml`.
 */
object AppLanguages {
    /** Suivre la langue de l'appareil. */
    const val SYSTEM = "system"

    data class Language(val code: String, val endonym: String)

    val supported: List<Language> = listOf(
        Language("fr", "Français"),
        Language("en", "English"),
        Language("nl", "Nederlands"),
        Language("es", "Español"),
        Language("it", "Italiano"),
        Language("tr", "Türkçe"),
        Language("ru", "Русский"),
        Language("ar", "العربية"),
    )

    /** Codes de langue (BCP 47) acceptés par `setLanguage`. */
    val codes: Set<String> = supported.map { it.code }.toSet()
}
