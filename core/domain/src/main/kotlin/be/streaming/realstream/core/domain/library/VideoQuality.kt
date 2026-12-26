package be.streaming.realstream.core.domain.library

/** Définition de l'image annoncée par le nom du fichier. Les noms commerciaux sont les mêmes dans toutes les langues. */
enum class VideoQuality(val label: String, private val pattern: Regex) {
    UHD("4K", Regex("""\b(2160p|4k|uhd)\b""", RegexOption.IGNORE_CASE)),
    FULL_HD("Full HD", Regex("""\b(1080[pi]|fhd)\b""", RegexOption.IGNORE_CASE)),
    HD("HD", Regex("""\b(720p|hdtv)\b""", RegexOption.IGNORE_CASE));

    companion object {
        fun of(filename: String): VideoQuality? = entries.firstOrNull { it.pattern.containsMatchIn(filename) }
    }
}
