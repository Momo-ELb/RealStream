package be.streaming.realstream.feature.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class TrackNameTest {

    @Test
    fun `the language is named in the language of the app`() {
        assertEquals("Anglais", trackName("en", label = null, Locale.forLanguageTag("fr")))
        assertEquals("English", trackName("en", label = null, Locale.forLanguageTag("en")))
        assertEquals("Engels", trackName("en", label = null, Locale.forLanguageTag("nl")))
        assertEquals("İngilizce", trackName("en", label = null, Locale.forLanguageTag("tr")))
    }

    @Test
    fun `tracks of the same language keep what tells them apart`() {
        val french = Locale.forLanguageTag("fr")
        assertEquals("Français (VFF)", trackName("fr", "VFF", french))
        assertEquals("Français (VFQ)", trackName("fr", " VFQ ", french))
        assertEquals("Portugais (Brésil)", trackName("pt-BR", label = null, french))
        assertEquals("Le nom de la langue n'est pas répété", "Français", trackName("fr", "français", french))
    }

    @Test
    fun `a track without a language uses its label, or nothing`() {
        assertEquals("Commentaires", trackName(language = null, "Commentaires", Locale.FRENCH))
        assertEquals("Commentaires", trackName("und", "Commentaires", Locale.FRENCH))
        assertNull(trackName(language = null, label = "", Locale.FRENCH))
    }
}
