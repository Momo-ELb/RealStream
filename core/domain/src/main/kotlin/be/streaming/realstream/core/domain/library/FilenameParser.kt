package be.streaming.realstream.core.domain.library

import be.streaming.realstream.core.domain.model.ParsedFilename

/**
 * Lit un nom de fichier Real-Debrid : titre, année, saison et épisode.
 *
 * Stratégie (cf. ADR-006) :
 * 1. Détecte pattern série SxxEyy → TvEpisode
 * 2. Détecte anime fansub `[GROUPE] Title - 01` → TvEpisode S01
 * 3. Sinon → Movie
 *
 * Tous les tags release (1080p, BluRay, x264, H264, HEVC, REPACK, ...) sont nettoyés
 * pour ne garder que le titre lisible.
 */
object FilenameParser {

    private val SEASON_EPISODE_REGEX = Regex(
        """\bS(\d{1,2})[\.\-_ ]?E(\d{1,3})\b""",
        RegexOption.IGNORE_CASE
    )

    // 1x05 ; une définition (1920x1080) n'est pas confondue : le nombre commence au milieu d'un mot
    private val SEASON_X_EPISODE_REGEX = Regex("""\b(\d{1,2})x(\d{2,3})\b""", RegexOption.IGNORE_CASE)

    // Saison complète : S01, S1, Season.1, Saison 1 — sans numéro d'épisode
    private val SEASON_ONLY_REGEX = Regex(
        """\b(?:S(\d{1,2})|[Ss]eason[\s._\-]+(\d{1,2})|[Ss]aison[\s._\-]+(\d{1,2}))\b""",
        RegexOption.IGNORE_CASE
    )

    // Le numéro est un mot entier : sans cela, « Dune 2021 » devenait l'épisode 202, et « 10bit » l'épisode 10.
    private val ANIME_REGEX = Regex(
        """^\[(?<group>[^\]]+)\]\s*(?<title>.+?)\s*[\-_ ]+\s*(?<ep>\d{1,3})(?=v\d|[\s\[(]|$)"""
    )

    // Nom du site collé devant le titre : « [ Torrent911.me ] », « www.Torrent9.tv - »
    private val SITE_REGEX = Regex("""^\s*(?:\[[^\]]*\]|www\.\S+\s+-)\s*""", RegexOption.IGNORE_CASE)

    private val YEAR_REGEX = Regex("""\b(19|20)\d{2}\b""")

    private val EXTENSION_REGEX = Regex(
        """\.(mkv|mp4|avi|wmv|mov|flv|webm|m4v|ts)$""",
        RegexOption.IGNORE_CASE
    )

    // Tags à supprimer après détection des champs structurés
    private val NOISE_TOKENS = listOf(
        // Quality
        "2160p", "1080p", "720p", "480p", "WEB-?DL", "WEB-?Rip", "WEBRip", "HDRip",
        "BluRay", "BDRip", "DVDRip", "HDTV", "PDTV", "BRRip", "WEB",
        // Codecs
        "x265", "x264", "H\\.?264", "H\\.?265", "HEVC", "AVC", "XviD", "DivX",
        // Audio
        "AAC2?\\.0", "AAC", "AC3", "DTS-?HD", "DTS", "MP3", "DDP5\\.1", "DD5\\.1",
        "Atmos", "TrueHD", "FLAC", "OPUS",
        // Lang
        "VOSTFR", "VOSTA", "VOST", "VOF", "VFF", "VFI", "VFQ", "MULTI", "VF", "VO",
        "FRENCH", "ENGLISH", "FR", "EN",
        // Misc
        "REPACK", "PROPER", "EXTENDED", "UNRATED", "DIRECTORS?\\.?CUT",
        "LIMITED", "FESTIVAL", "REMASTERED", "RERIP", "INTERNAL"
    )

    private val NOISE_REGEX = Regex(
        "\\b(?:${NOISE_TOKENS.joinToString("|")})\\b",
        RegexOption.IGNORE_CASE
    )

    // Groupe release en fin de nom : -GROUPE ou .GROUPE
    private val RELEASE_GROUP_REGEX = Regex("""[\-\.][A-Z0-9]{2,12}$""")

    fun parse(filename: String): ParsedFilename {
        // 1. Strip extension
        val withoutExtension = EXTENSION_REGEX.replace(filename, "")

        // 2. Anime fansub avant les autres patterns (ex: [Erai-raws] Title - 12 [1080p])
        ANIME_REGEX.find(withoutExtension)?.let { match ->
            // Accès par index : MatchGroupCollection.get(name) exige l'API 26, et minSdk est 24
            // (groupes : 1 = group, 2 = title, 3 = ep).
            val title = clean(match.groupValues[2])
            val ep = match.groupValues[3].toInt()
            return ParsedFilename.TvEpisode(
                title = title,
                year = null,
                seasonNumber = 1,
                episodeNumber = ep
            )
        }

        val noExt = SITE_REGEX.replace(withoutExtension, "").ifBlank { withoutExtension }

        // 3. Pattern série SxxEyy, ou 1x05
        (SEASON_EPISODE_REGEX.find(noExt) ?: SEASON_X_EPISODE_REGEX.find(noExt))?.let { match ->
            val before = noExt.substring(0, match.range.first)
            val year = extractYear(before)
            // Coupe le titre AVANT l'année si elle est présente (l'année est metadata, pas titre)
            val titleSource = if (year != null) before.substringBefore(year.toString()) else before
            return ParsedFilename.TvEpisode(
                title = clean(titleSource),
                year = year,
                seasonNumber = match.groupValues[1].toInt(),
                episodeNumber = match.groupValues[2].toInt()
            )
        }

        // 4. Saison complète : SXX ou Season N sans épisode
        SEASON_ONLY_REGEX.find(noExt)?.let { match ->
            val seasonNumber = (match.groupValues[1].toIntOrNull()
                ?: match.groupValues[2].toIntOrNull()
                ?: match.groupValues[3].toIntOrNull()) ?: return@let
            val before = noExt.substring(0, match.range.first)
            val year = extractYear(before)
            val titleSource = if (year != null) before.substringBefore(year.toString()) else before
            return ParsedFilename.TvSeason(
                title = clean(titleSource),
                year = year,
                seasonNumber = seasonNumber
            )
        }

        // 5. Sinon : film. L'année (si présente) délimite le titre.
        val year = extractYear(noExt)
        val title = if (year != null) {
            val cut = noExt.indexOf(year.toString())
            clean(noExt.substring(0, cut))
        } else {
            clean(noExt)
        }
        return ParsedFilename.Movie(title = title, year = year)
    }

    private fun extractYear(s: String): Int? {
        // Garde la dernière année trouvée (souvent le titre contient une saga "Movie 2 (2010)" → on veut 2010)
        return YEAR_REGEX.findAll(s).lastOrNull()?.value?.toInt()
    }

    private fun clean(raw: String): String {
        return raw
            .replace(NOISE_REGEX, " ")
            .replace(RELEASE_GROUP_REGEX, "")
            .replace(Regex("""[\.\-_]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}
