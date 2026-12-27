package be.streaming.realstream.feature.player

import androidx.media3.common.C
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.TrackOutput
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FrameRateTest {

    private companion object {
        const val CINEMA = 24_000 / 1_001f
        const val NTSC = 60_000 / 1_001f
        const val US_PER_SECOND = 1_000_000.0
    }

    /** Heure de chaque image comme l'écrit un fichier MKV : à la milliseconde, et dans l'ordre où elles se décodent. */
    private fun mkv(rate: Double, frames: Int = 64, from: Double = 0.0): List<Long> =
        (0 until frames).map { Math.round((from + it / rate) * 1_000) * 1_000 }.chunked(4).flatMap { group -> group.take(1) + group.drop(1).reversed() }

    private fun mp4(rate: Double) = (0 until 64).map { (it * US_PER_SECOND / rate).toLong() }

    // ── Cadence d'une vidéo ───────────────────────────────────────────────────────────────────────

    @Test
    fun `usual rates are told apart, even when times are rounded`() {
        val rates = mapOf(
            24_000 / 1_001.0 to CINEMA, 24.0 to 24f, 25.0 to 25f, 30_000 / 1_001.0 to 30_000 / 1_001f, 30.0 to 30f, 50.0 to 50f,
            60_000 / 1_001.0 to NTSC, 60.0 to 60f
        )
        for ((real, expected) in rates) {
            assertEquals("MKV à $real", expected, frameRateOf(mkv(real)))
            assertEquals("MKV à $real, repris au milieu", expected, frameRateOf(mkv(real, from = 4_460.123)))
            assertEquals("MP4 à $real", expected, frameRateOf(mp4(real)))
        }
    }

    @Test
    fun `a video without a steady rate has none`() {
        assertNull("Trop peu d'images", frameRateOf(mkv(24.0, frames = 20)))
        assertNull("Une image manque", frameRateOf(mkv(24.0, frames = 65).sorted().filterIndexed { i, _ -> i != 20 }))
        assertNull("Une image sur deux dure plus longtemps", frameRateOf((0 until 64).map { it / 2 * 83_000L + it % 2 * 33_000L }))
        assertNull("Une cadence d'écran d'ordinateur", frameRateOf(mkv(15.0)))
    }

    /** Un lecteur de fichiers qui trouve les pistes [types], et dont on fournit les images. */
    private class FakeFile(private vararg val types: Int) {
        lateinit var tracks: List<TrackOutput>
        val extractor = mockk<Extractor>(relaxed = true) {
            every { init(any()) } answers {
                val output = firstArg<ExtractorOutput>()
                tracks = types.mapIndexed { id, type -> output.track(id, type) }
                output.endTracks()
            }
        }

        fun openWith(meter: FrameRateMeter): Extractor = meter.watch(ExtractorsFactory { arrayOf(extractor) }).createExtractors().single()
            .also { it.init(mockk(relaxed = true)) }

        fun load(times: List<Long>) = times.forEach { tracks.first().sampleMetadata(it, 0, 1, 0, null) }
    }

    @Test
    fun `the rate is measured while the video loads`() = runTest {
        val meter = FrameRateMeter()
        val file = FakeFile(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO)
        val extractor = file.openWith(meter)
        file.load(mkv(25.0, frames = 30))
        extractor.seek(1_000, 60_000_000) // reprise plus loin : les images du début ne comptent plus
        file.load(mkv(24_000 / 1_001.0, from = 60.0))
        assertEquals(CINEMA, meter.await())
    }

    @Test
    fun `sound alone, or a video too short, does not make the player wait`() = runTest {
        val meter = FrameRateMeter()
        FakeFile(C.TRACK_TYPE_AUDIO).openWith(meter)
        assertNull(meter.await())

        meter.reset()
        val file = FakeFile(C.TRACK_TYPE_VIDEO)
        every { file.extractor.read(any(), any()) } returns Extractor.RESULT_END_OF_INPUT
        file.openWith(meter).read(mockk(), mockk())
        assertNull(meter.await())
    }

    // ── Mode de l'écran ───────────────────────────────────────────────────────────────────────────

    private fun modes(vararg rates: Float) = rates.mapIndexed { i, rate -> ScreenMode(i + 1, 3840, 2160, rate) } + ScreenMode(99, 1920, 1080, CINEMA)

    private fun chosen(video: Float, current: Float, vararg rates: Float): Float? =
        modes(*rates).let { all -> screenModeFor(video, all.first { it.rate == current }, all)?.rate }

    @Test
    fun `the screen takes the rate of the film, in the same definition`() {
        assertEquals(CINEMA, chosen(CINEMA, current = 60f, 60f, NTSC, 50f, 24f, CINEMA))
        assertEquals("Le plus proche, à défaut", 24f, chosen(CINEMA, current = 60f, 60f, 50f, 24f))
        assertEquals("Deux fois la cadence, pour des menus fluides", 50f, chosen(25f, current = 60f, 60f, 50f, 25f))
        assertEquals(120f, chosen(24f, current = 60f, 60f, 24f, 120f))
    }

    @Test
    fun `a screen that suits the film does not change`() {
        assertNull("30 images sur un écran à 60", chosen(30f, current = 60f, 60f, 30f))
        assertNull("Une image de trop de temps en temps ne vaut pas un écran noir", chosen(30_000 / 1_001f, current = 60f, 60f, NTSC))
        assertNull("120 est un multiple de 24", chosen(24f, current = 120f, 120f, 24f))
        assertNull("Pas mieux dans cette définition", chosen(CINEMA, current = 60f, 60f, 50f))
    }
}
