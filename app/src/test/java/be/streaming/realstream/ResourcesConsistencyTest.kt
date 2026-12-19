package be.streaming.realstream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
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

    private fun strings(module: String, qualifier: String): Map<String, String> {
        val file = File(root, "$module/src/main/res/$qualifier/strings.xml")
        assertTrue("Fichier manquant : ${file.relativeTo(root)}", file.exists())
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        return (0 until nodes.length)
            .map { nodes.item(it) }
            .filter { it.attributes.getNamedItem("translatable")?.nodeValue != "false" }
            .associate { it.attributes.getNamedItem("name").nodeValue to it.textContent }
    }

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
                    val expected = formatRegex.findAll(text).map { it.value }.sorted().toList()
                    val actual = formatRegex.findAll(translated.getValue(key)).map { it.value }.sorted().toList()
                    assertEquals("$module/values-$lang/$key : jokers de format", expected, actual)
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
