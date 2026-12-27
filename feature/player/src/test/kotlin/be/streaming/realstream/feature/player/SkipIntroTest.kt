package be.streaming.realstream.feature.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SkipIntroTest {

    /** Chapitres qui se suivent : le nom de chacun, et combien de secondes il dure. */
    private fun chapters(vararg lengths: Pair<String, Int>, withEnds: Boolean = true): List<VideoChapter> {
        var start = 0L
        return lengths.map { (name, seconds) ->
            val end = start + seconds * 1_000L
            VideoChapter(name, start, end.takeIf { withEnds }).also { start = end }
        }
    }

    @Test
    fun `the opening is found under its many names`() {
        val names = listOf(
            "Opening", "OP", "op1", "Opening Credits", "Main Title", "Générique", "Generique de début", "02. Opening", "Chapter 2 - Opening",
            "Sigla", "Заставка", "شارة البداية", "Intro"
        )
        for (name in names) assertEquals(name, 60_000L..150_000L, introOf(chapters("Prologue" to 60, name to 90, "Part A" to 600)))
    }

    /** Dans un animé, « Intro » est souvent la scène qui précède le générique : la passer ferait manquer le début. */
    @Test
    fun `intro only counts when nothing else is the opening`() {
        assertEquals(60_000L..150_000L, introOf(chapters("Intro" to 60, "Opening" to 90, "Part A" to 600)))
    }

    @Test
    fun `a chapter without an end stops where the next one starts`() {
        assertEquals(60_000L..150_000L, introOf(chapters("Prologue" to 60, "Opening" to 90, "Part A" to 600, withEnds = false)))
        assertNull("Personne ne dit où il finit", introOf(chapters("Prologue" to 60, "Opening" to 90, withEnds = false)))
    }

    @Test
    fun `other chapters are not skipped`() {
        assertNull(introOf(emptyList()))
        assertNull(introOf(chapters("Chapter 1" to 90, "Chapter 2" to 90)))
        assertNull(introOf(chapters("Opening Scene" to 90, "Générique de fin" to 90, "Ending" to 90, "Introduction du personnage" to 90)))
        assertNull("Trop long pour un générique", introOf(chapters("Opening" to 600)))
        assertNull("Un simple titre", introOf(chapters("Opening" to 5, "Part A" to 600)))
    }
}
