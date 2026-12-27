package be.streaming.realstream.core.domain.model

/** @property factor taille du texte, par rapport à celle qu'Android donne aux sous-titres */
enum class SubtitleSize(val factor: Float) { SMALL(0.75f), NORMAL(1f), LARGE(1.35f), VERY_LARGE(1.7f) }

/** Ce qu'il y a derrière le texte. */
enum class SubtitleBackground { NONE, LIGHT, BLACK }

/**
 * Allure des sous-titres, la même pour toutes les vidéos.
 *
 * @property background null tant qu'on n'a rien choisi : ce sont alors les réglages d'accessibilité d'Android qui décident
 */
data class SubtitleStyle(val size: SubtitleSize = SubtitleSize.NORMAL, val background: SubtitleBackground? = null)
