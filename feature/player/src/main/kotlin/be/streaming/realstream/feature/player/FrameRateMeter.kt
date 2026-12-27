@file:OptIn(UnstableApi::class)

package be.streaming.realstream.feature.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.ForwardingExtractor
import androidx.media3.extractor.ForwardingExtractorOutput
import androidx.media3.extractor.ForwardingExtractorsFactory
import androidx.media3.extractor.ForwardingTrackOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.TrackOutput
import kotlinx.coroutines.CompletableDeferred
import kotlin.math.abs

/** Images dont on lit l'heure : deux secondes de film, chargées de toute façon avant que la lecture commence. */
private const val FRAMES_READ = 64

/** Les images n'arrivent pas dans l'ordre où elles se montrent : il peut en manquer parmi les dernières. */
private const val FRAMES_USED = 48

/** Un fichier MKV arrondit l'heure de chaque image à la milliseconde. */
private const val LARGEST_GAP_US = 1_500.0
private const val US_PER_SECOND = 1_000_000.0

/** Cinéma (24 images par seconde, presque toujours ralenti de 0,1 %), télévision européenne et américaine. */
private val USUAL_RATES = listOf(24_000 / 1_001f, 24f, 25f, 30_000 / 1_001f, 30f, 50f, 60_000 / 1_001f, 60f)

/** Entre 23,976 et 24, il n'y a que 0,1 % d'écart. */
private const val SAME_RATE = 0.0004f

/**
 * Nombre d'images par seconde d'une vidéo.
 *
 * @param timesUs heure de chaque image, dans l'ordre du fichier
 * @return null s'il en manque, si elles ne se suivent pas à intervalles réguliers, ou si la cadence n'est pas une de celles des films
 */
internal fun frameRateOf(timesUs: List<Long>): Float? {
    if (timesUs.size < FRAMES_READ) return null
    val times = timesUs.sorted().take(FRAMES_USED).map { (it - timesUs.min()).toDouble() }
    // La droite qui passe au plus près de toutes les heures : les arrondis se compensent
    val middle = (times.size - 1) / 2.0
    val average = times.average()
    val slope = times.withIndex().sumOf { (i, time) -> (i - middle) * (time - average) } / times.indices.sumOf { (it - middle) * (it - middle) }
    val isRegular = times.withIndex().all { (i, time) -> abs(time - (average + (i - middle) * slope)) <= LARGEST_GAP_US }
    if (!isRegular || slope <= 0.0) return null
    val rate = (US_PER_SECOND / slope).toFloat()
    return USUAL_RATES.minBy { abs(it - rate) }.takeIf { abs(it / rate - 1f) < SAME_RATE }
}

/** Mesure la cadence d'une vidéo pendant qu'elle charge : la plupart des fichiers ne la donnent pas. */
internal class FrameRateMeter {
    @Volatile
    private var measure = CompletableDeferred<Float?>()

    /** À appeler avant d'ouvrir une autre vidéo. */
    fun reset() {
        measure = CompletableDeferred()
    }

    /** Attend d'avoir vu assez d'images ; null si la vidéo n'a pas de cadence régulière. */
    suspend fun await(): Float? = measure.await()

    /** De quoi lire les fichiers, en regardant passer les images. */
    fun watch(files: ExtractorsFactory = DefaultExtractorsFactory()): ExtractorsFactory = object : ForwardingExtractorsFactory(files) {
        override fun createExtractors(): Array<Extractor> = watched(super.createExtractors())

        override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> =
            watched(super.createExtractors(uri, responseHeaders))
    }

    private fun watched(extractors: Array<out Extractor>): Array<Extractor> {
        // Celle de la vidéo qu'on ouvre : la précédente peut encore charger un instant
        val measure = measure
        return Array(extractors.size) { WatchedExtractor(extractors[it], measure) }
    }
}

private class WatchedExtractor(extractor: Extractor, private val measure: CompletableDeferred<Float?>) : ForwardingExtractor(extractor) {
    private val videos = mutableMapOf<Int, WatchedVideo>()

    override fun init(output: ExtractorOutput) = super.init(object : ForwardingExtractorOutput(output) {
        override fun track(id: Int, type: Int): TrackOutput {
            val track = super.track(id, type)
            return if (type == C.TRACK_TYPE_VIDEO) videos.getOrPut(id) { WatchedVideo(track, measure) } else track
        }

        override fun endTracks() {
            super.endTracks()
            if (videos.isEmpty()) measure.complete(null)
        }
    })

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        val result = super.read(input, seekPosition)
        if (result == Extractor.RESULT_END_OF_INPUT) measure.complete(null)
        return result
    }

    override fun seek(position: Long, timeUs: Long) {
        videos.values.forEach { it.forget() }
        super.seek(position, timeUs)
    }
}

private class WatchedVideo(track: TrackOutput, private val measure: CompletableDeferred<Float?>) : ForwardingTrackOutput(track) {
    private val timesUs = ArrayList<Long>(FRAMES_READ)

    /** On saute ailleurs dans la vidéo : les heures ne se suivent plus. */
    fun forget() = timesUs.clear()

    override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
        super.sampleMetadata(timeUs, flags, size, offset, cryptoData)
        if (measure.isCompleted) return
        timesUs += timeUs
        if (timesUs.size == FRAMES_READ) measure.complete(frameRateOf(timesUs))
    }
}
