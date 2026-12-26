package be.streaming.realstream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Garde-fou i18n : chaque module qui a des chaînes doit les avoir dans les 8 langues de l'app
 * (fr, en, nl, es, it, tr, ru, ar), avec les mêmes clés et les mêmes jokers de format (%s, %1$s, %d).
 *
 * Test JVM pur : il lit les fichiers `strings.xml` du dépôt, sans Android.
 */
class ResourcesConsistencyTest {

    private val languages = listOf("fr", "nl", "es", "it", "tr", "ru", "ar")
    private val modules = listOf("app", "core/designsystem", "feature/auth", "feature/player", "feature/torrents")
    private val formatRegex = Regex("%(\\d+\\$)?[sd]")

    /** Racine du dépôt : Gradle lance les tests JVM depuis le dossier du module `app`. */
    private val root: File = generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }

    private fun elements(module: String, qualifier: String, tag: String): List<Element> {
        val file = File(root, "$module/src/main/res/$qualifier/strings.xml")
        assertTrue("Fichier manquant : ${file.relativeTo(root)}", file.exists())
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement.children(tag)
    }

    private fun Element.children(tag: String): List<Element> =
        getElementsByTagName(tag).let { nodes -> (0 until nodes.length).map { nodes.item(it) as Element } }

    private fun strings(module: String, qualifier: String): Map<String, String> =
        elements(module, qualifier, "string")
            .filter { it.getAttribute("translatable") != "false" }
            .associate { it.getAttribute("name") to it.textContent }

    /** Pour chaque nom, le texte par quantité (« one », « few », « other »…). */
    private fun plurals(module: String, qualifier: String): Map<String, Map<String, String>> =
        elements(module, qualifier, "plurals")
            .associate { plural -> plural.getAttribute("name") to plural.children("item").associate { it.getAttribute("quantity") to it.textContent } }

    private fun formats(text: String): List<String> = formatRegex.findAll(text).map { it.value }.sorted().toList()

    @Test
    fun `every module has the same keys in all 8 languages`() {
        modules.forEach { module ->
            val default = strings(module, "values")
            languages.forEach { lang ->
                val translated = strings(module, "values-$lang")
                assertEquals(
                    "$module/values-$lang : clés manquantes ${default.keys - translated.keys}, en trop ${translated.keys - default.keys}",
                    default.keys, translated.keys
                )
            }
        }
    }

    @Test
    fun `format arguments match the default language`() {
        modules.forEach { module ->
            val default = strings(module, "values")
            languages.forEach { lang ->
                val translated = strings(module, "values-$lang")
                default.forEach { (key, text) ->
                    assertEquals("$module/values-$lang/$key : jokers de format", formats(text), formats(translated.getValue(key)))
                }
            }
        }
    }

    /** Chaque langue a ses propres formes ; certaines se passent du nombre (« موسمان » : deux saisons), aucune n'en invente. */
    @Test
    fun `plurals exist in all 8 languages`() {
        modules.forEach { module ->
            val default = plurals(module, "values")
            languages.forEach { lang ->
                val translated = plurals(module, "values-$lang")
                assertEquals("$module/values-$lang : pluriels", default.keys, translated.keys)
                translated.forEach { (key, forms) ->
                    val expected = formats(default.getValue(key).getValue("other"))
                    assertEquals("$module/values-$lang/$key/other : jokers de format", expected, forms["other"]?.let(::formats))
                    forms.forEach { (quantity, text) ->
                        assertTrue("$module/values-$lang/$key/$quantity : jokers de format", expected.containsAll(formats(text)))
                    }
                }
            }
        }
    }

    @Test
    fun `legal texts keep their red markers balanced in every language`() {
        (listOf("values") + languages.map { "values-$it" }).forEach { qualifier ->
            val torrents = strings("feature/torrents", qualifier)
            listOf("legal_content", "terms_content").forEach { key ->
                val text = torrents.getValue(key)
                assertEquals(
                    "feature/torrents/$qualifier/$key : {red} et {/red} déséquilibrés",
                    Regex("\\{red}").findAll(text).count(), Regex("\\{/red}").findAll(text).count()
                )
            }
        }
    }

    @Test
    fun `locales_config lists exactly the supported languages`() {
        val file = File(root, "app/src/main/res/xml/locales_config.xml")
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("locale")
        val declared = (0 until nodes.length).map { nodes.item(it).attributes.getNamedItem("android:name").nodeValue }.toSet()
        assertEquals(setOf("fr", "en", "nl", "es", "it", "tr", "ru", "ar"), declared)
    }

    @Test
    fun `no hardcoded french left in compose screens`() {
        // Les textes visibles passent par stringResource : on refuse les littéraux français typiques.
        val suspects = listOf("n'est pas installé", "Retirer de la liste", "Erreur de lecture")
        val sources = modules.flatMap { m -> File(root, "$m/src/main").walkTopDown().filter { it.extension == "kt" }.toList() }
        sources.forEach { f ->
            val text = f.readText()
            suspects.forEach { s -> assertTrue("${f.relativeTo(root)} contient « $s » en dur", !text.contains("\"$s") && !text.contains("$s\"")) }
        }
    }
}
