package be.streaming.realstream.feature.torrents

import be.streaming.realstream.feature.torrents.TextBlock.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class TextBlocksTest {

    private val languages = listOf("values", "values-fr", "values-nl", "values-es", "values-it", "values-tr", "values-ru", "values-ar")

    /** Gradle lance les tests JVM depuis le dossier du module. */
    private fun text(language: String, key: String): String {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$language/strings.xml"))
        val nodes = document.getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) }.first { it.attributes.getNamedItem("name").nodeValue == key }.textContent.replace("\\n", "\n")
    }

    @Test
    fun `a legal text is split into its date, headings, paragraphs and lists`() {
        val blocks = textBlocks("Mai 2026\n\n{red}Avis important.{/red}\n\n1. Éditeur\nUn paragraphe :\n— premier ;\n— second.")
        assertEquals(
            listOf(
                TextBlock(Kind.DATE, "Mai 2026"),
                TextBlock(Kind.PARAGRAPH, "Avis important.", isImportant = true),
                TextBlock(Kind.HEADING, "1. Éditeur"),
                TextBlock(Kind.PARAGRAPH, "Un paragraphe :"),
                TextBlock(Kind.ITEM, "premier ;"),
                TextBlock(Kind.ITEM, "second.")
            ),
            blocks
        )
    }

    @Test
    fun `a warning can run over several lines`() {
        val blocks = textBlocks("Mai 2026\n{red}4. Usages interdits\n— copier ;{/red}\nSuite")
        assertEquals(listOf(false, true, true, false), blocks.map { it.isImportant })
    }

    @Test
    fun `the news of an update do not start with a date`() {
        assertEquals(listOf(Kind.PARAGRAPH, Kind.ITEM), textBlocks("Du neuf :\n\n• Une page", isDated = false).map { it.kind })
    }

    /** Un titre ou un avertissement perdu dans une traduction changerait ce que l'utilisateur accepte. */
    @Test
    fun `legal texts have the same structure in every language`() {
        listOf("legal_content", "terms_content").forEach { key ->
            val expected = textBlocks(text("values-fr", key)).map { it.kind to it.isImportant }
            assertTrue(expected.size > 20)
            languages.forEach { assertEquals("$it/$key", expected, textBlocks(text(it, key)).map { block -> block.kind to block.isImportant }) }
        }
    }

    @Test
    fun `no marker is left on screen`() {
        languages.flatMap { language -> listOf("legal_content", "terms_content", "changelog_content").map { text(language, it) } }
            .flatMap(::textBlocks)
            .forEach { assertFalse(it.text, '{' in it.text || it.text.startsWith("•") || it.text.startsWith("—")) }
    }
}
