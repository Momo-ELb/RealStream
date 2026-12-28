@file:OptIn(UnstableApi::class)

package be.streaming.realstream.feature.player

import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.Chapter
import kotlinx.coroutines.delay

/** Le bouton reste sur l'image le temps de le voir ; ensuite, il est dans les commandes jusqu'à la fin du générique. */
private const val OFFERED_MS = 8_000L
private const val LOOK_EVERY_MS = 400L

/** Tout près de la fin, passer le générique ne ferait rien gagner. */
private const val TOO_LATE_MS = 3_000L

/** Plus court, c'est un titre ; plus long, autre chose que le générique porte son nom. */
private val USUAL_LENGTHS_MS = 10_000L..180_000L

/** « 02. Opening », « Chapter 2 - Opening ». */
private val NUMBER = Regex("""^(?:(?:chapter|chapitre)\s*)?\d+\s*[.:–-]\s*""", RegexOption.IGNORE_CASE)

/** Noms que les fichiers donnent au générique de début, seuls ou suivis d'un numéro. */
private val OPENING = Regex(
    """(?:opening(?: (?:credits|titles?|theme|sequence|song))?|op|main titles?|title sequence|theme song|""" +
        """g[ée]n[ée]rique(?: de d[ée]but)?|vorspann|sigla(?: iniziale)?|cabecera|jenerik|заставка|опенинг|オープニング|شارة(?: البداية)?)\s*\d*""",
    RegexOption.IGNORE_CASE
)

/** Souvent le générique, mais aussi la scène qui le précède : ne compte que si rien d'autre ne porte le nom du générique. */
private val INTRO = Regex("""intro(?:duction)?\s*\d*""", RegexOption.IGNORE_CASE)

/** Un chapitre du fichier ; [endMs] est nul s'il ne dit pas où il finit. */
internal data class VideoChapter(val name: String, val startMs: Long, val endMs: Long?)

/** Le générique de début ; null si les chapitres n'en parlent pas. */
internal fun introOf(chapters: List<VideoChapter>): LongRange? {
    val inOrder = chapters.sortedBy { it.startMs }
    fun find(name: Regex): LongRange? = inOrder.withIndex().firstNotNullOfOrNull { (index, chapter) ->
        val end = chapter.endMs ?: inOrder.getOrNull(index + 1)?.startMs
        val isNamed = name.matches(chapter.name.trim().replace(NUMBER, ""))
        if (isNamed && end != null && end - chapter.startMs in USUAL_LENGTHS_MS) chapter.startMs..end else null
    }
    return find(OPENING) ?: find(INTRO)
}

/** Media3 les joint à chaque piste d'un fichier MKV. */
internal fun Tracks.chapters(): List<VideoChapter> = groups
    .flatMap { group -> (0 until group.length).mapNotNull { group.getTrackFormat(it).metadata } }
    .flatMap { metadata -> (0 until metadata.length()).mapNotNull { metadata[it] as? Chapter } }
    .filter { !it.isHidden && it.startTimeMs != C.TIME_UNSET }
    .map { VideoChapter(it.title?.value.orEmpty(), it.startTimeMs, it.endTimeMs.takeIf { end -> end != C.TIME_UNSET && end > it.startTimeMs }) }
    .distinct()

/** Ce qu'on propose pendant le générique. */
@Stable
internal class IntroSkip(private val playback: Playback) {
    /** Vrai pendant tout le générique. */
    var isPossible by mutableStateOf(false)

    /** Vrai quand il commence : le bouton est posé sur l'image. */
    var isOffered by mutableStateOf(false)

    fun skip() {
        isPossible = false
        isOffered = false
        playback.skipIntro()
    }
}

/** Suit la lecture, et propose de passer le générique quand il commence. */
@Composable
internal fun rememberIntroSkip(playback: Playback): IntroSkip {
    val skip = remember(playback) { IntroSkip(playback) }
    LaunchedEffect(playback.intro) {
        skip.isPossible = false
        val intro = playback.intro ?: return@LaunchedEffect
        while (true) {
            skip.isPossible = playback.player.currentPosition in intro.first until intro.last - TOO_LATE_MS
            delay(LOOK_EVERY_MS)
        }
    }
    LaunchedEffect(skip.isPossible) { skip.isOffered = skip.isPossible }
    return skip
}

/** @param isSeen vrai quand le bouton est sur l'image : les commandes l'ont peut-être caché jusque-là */
@Composable
internal fun WithdrawOffer(skip: IntroSkip, isSeen: Boolean) = LaunchedEffect(isSeen) {
    if (!isSeen) return@LaunchedEffect
    delay(OFFERED_MS)
    skip.isOffered = false
}
