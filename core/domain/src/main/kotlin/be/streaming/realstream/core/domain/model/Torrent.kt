package be.streaming.realstream.core.domain.model

data class Torrent(
    val id: String,
    val hash: String,
    val filename: String,
    val bytes: Long,
    val status: TorrentStatus,
    val progress: Int,
    val seeders: Int,
    val speed: Long,
    val added: String,
    val links: List<String>,
    val files: List<TorrentFile> = emptyList()
) {
    /**
     * Vidéos lisibles, classées par nom, chacune avec le lien à demander à Real-Debrid.
     *
     * [links] contient un lien par fichier **sélectionné**, dans l'ordre des identifiants : l'identifiant seul ne donne
     * pas la position du lien dès qu'un fichier (échantillon, .nfo…) n'est pas sélectionné.
     */
    val videos: List<PlayableFile>
        get() = files.filter { it.selected }
            .sortedBy { it.id }
            .zip(links, ::PlayableFile)
            .filter { it.file.isVideo }
            .sortedBy { it.file.name }
}

/** Fichier vidéo d'un torrent et son lien Real-Debrid. */
data class PlayableFile(val file: TorrentFile, val link: String)

enum class TorrentStatus {
    MAGNET_ERROR,
    MAGNET_CONVERSION,
    WAITING_FILES_SELECTION,
    QUEUED,
    DOWNLOADING,
    DOWNLOADED,
    ERROR,
    VIRUS,
    COMPRESSING,
    UPLOADING,
    DEAD;

    val isPlayable: Boolean
        get() = this == DOWNLOADED
}
