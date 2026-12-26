package be.streaming.realstream.core.domain.library

import be.streaming.realstream.core.domain.model.ParsedFilename
import be.streaming.realstream.core.domain.model.WatchHistory

/**
 * Une vidéo d'un titre.
 *
 * @property season saison lue dans le nom du fichier ; null pour un film, un bonus…
 */
data class Video(
    val torrentId: String,
    val link: String,
    val filename: String,
    val bytes: Long,
    val season: Int?,
    val episode: Int?
) {
    val isEpisode: Boolean get() = season != null && episode != null

    companion object {
        /** « 01 - Titre.mkv », « E01.mkv » ou « Episode 1.mkv » : dans le torrent d'une saison, la saison n'est pas répétée. */
        private val LEADING_NUMBER = Regex("""^(?:e(?:p(?:isode)?)?[\s._-]*)?(\d{1,3})\b""", RegexOption.IGNORE_CASE)

        /** @param torrentName nom du torrent, qui donne la saison quand celui du fichier ne le fait pas */
        fun of(torrentId: String, torrentName: String, link: String, filename: String, bytes: Long): Video {
            val parsed = FilenameParser.parse(filename) as? ParsedFilename.TvEpisode
            if (parsed != null) return Video(torrentId, link, filename, bytes, parsed.seasonNumber, parsed.episodeNumber)
            val season = (FilenameParser.parse(torrentName) as? ParsedFilename.TvSeason)?.seasonNumber
            val episode = season?.let { LEADING_NUMBER.find(filename) }?.groupValues?.get(1)?.toInt()
            return Video(torrentId, link, filename, bytes, season.takeIf { episode != null }, episode)
        }
    }
}

/** Dans l'ordre où on les regarde. Un épisode présent deux fois (deux qualités) n'y est qu'une : le premier de la liste reçue. */
fun List<Video>.inViewingOrder(): List<Video> =
    distinctBy { if (it.isEpisode) it.season to it.episode else it.link }
        .sortedWith(compareBy(nullsLast<Int>()) { video: Video -> video.season }.thenBy(nullsLast()) { it.episode }.thenBy { it.filename })

/** Ce que propose le bouton principal d'une fiche. */
data class NextVideo(val video: Video, val resumeAtMs: Long, val alreadyWatched: Boolean)

/**
 * La vidéo à lancer : celle qu'on a laissée en route en dernier, sinon celle qui suit la dernière vue, sinon la première.
 * Quand tout est vu, on recommence du début.
 *
 * @param history ce qu'on sait de chaque lien
 */
fun List<Video>.nextToWatch(history: (link: String) -> WatchHistory?): NextVideo? {
    if (isEmpty()) return null
    val started = mapNotNull { video -> history(video.link)?.takeIf { it.isInProgress }?.let { video to it } }.maxByOrNull { it.second.watchedAt }
    if (started != null) return NextVideo(started.first, started.second.positionMs, alreadyWatched = false)

    val lastWatched = indexOfLast { history(it.link)?.isFinished == true }
    val everythingWatched = lastWatched == lastIndex
    return NextVideo(if (everythingWatched) first() else this[lastWatched + 1], resumeAtMs = 0L, alreadyWatched = everythingWatched)
}
