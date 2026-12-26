package be.streaming.realstream.security

import android.content.Context
import android.content.pm.ComponentInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Surface d'attaque de l'app, lue dans le manifeste **fusionné** (bibliothèques comprises) et dans les fichiers XML de
 * réseau et de sauvegarde. Une bibliothèque qui ajoute une permission ou un composant ouvert fait échouer ce test.
 */
@RunWith(RobolectricTestRunner::class)
class AppSecurityTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    /** Gradle lance les tests JVM depuis le dossier du module `app`. */
    private fun xml(path: String): Document =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/$path"))

    private fun Document.elements(tag: String): List<Element> =
        getElementsByTagName(tag).let { nodes -> (0 until nodes.length).map { nodes.item(it) as Element } }

    @Test
    fun `no permission beyond the known list`() {
        val requested = context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty()
            // Permission interne qu'androidx.core ajoute pour ses récepteurs non exportés
            .filterNot { it == "${context.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION" }
        assertEquals(ALLOWED_PERMISSIONS, requested.toSet())
    }

    @Test
    fun `the main screen is the only component open to other apps`() {
        val flags = PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or
            PackageManager.GET_RECEIVERS or PackageManager.GET_PROVIDERS
        val info = context.packageManager.getPackageInfo(context.packageName, flags)
        val components: List<ComponentInfo> = info.activities.orEmpty().toList() + info.services.orEmpty() +
            info.receivers.orEmpty() + info.providers.orEmpty()
        val open = components.filter { it.exported }
            // Réservé au système et à adb (permission DUMP) : installation des profils de démarrage
            .filterNot { it.name == "androidx.profileinstaller.ProfileInstallReceiver" }
            // Outils de Compose, présents dans le build debug seulement (l'APK de release est contrôlé en CI)
            .filterNot { it.name in DEBUG_TOOLS }
        assertEquals(listOf("be.streaming.realstream.MainActivity"), open.map { it.name })
    }

    @Test
    fun `release traffic is https only and trusts system certificates only`() {
        val config = xml("res/xml/network_security_config.xml")
        val base = config.elements("base-config").single()
        assertEquals("false", base.getAttribute("cleartextTrafficPermitted"))
        assertTrue(config.elements("domain-config").none { it.getAttribute("cleartextTrafficPermitted") == "true" })
        assertEquals(listOf("system"), config.elements("certificates").map { it.getAttribute("src") }.distinct())
    }

    @Test
    fun `backups never contain the token file`() {
        val manifest = xml("AndroidManifest.xml").elements("application").single()
        assertEquals("@xml/backup_rules", manifest.getAttribute("android:fullBackupContent"))
        assertEquals("@xml/data_extraction_rules", manifest.getAttribute("android:dataExtractionRules"))

        val rules = xml("res/xml/data_extraction_rules.xml")
        val sections = xml("res/xml/backup_rules.xml").elements("full-backup-content") +
            rules.elements("cloud-backup") + rules.elements("device-transfer")
        assertEquals(3, sections.size)
        sections.forEach { section ->
            val excluded = section.getElementsByTagName("exclude").let { list ->
                (0 until list.length).map { list.item(it) as Element }.map { it.getAttribute("domain") to it.getAttribute("path") }
            }
            assertTrue(section.tagName, ("sharedpref" to "realstream_secure_prefs.xml") in excluded)
        }
    }

    @Test
    fun `one app for televisions, phones and tablets`() {
        val manifest = xml("AndroidManifest.xml")
        val required = manifest.elements("uses-feature").filter { it.getAttribute("android:required") != "false" }
        assertEquals("Google Play la cacherait aux autres appareils", emptyList<String>(), required.map { it.getAttribute("android:name") })
        val homes = manifest.elements("category").map { it.getAttribute("android:name") }.toSet()
        assertEquals(setOf("android.intent.category.LAUNCHER", "android.intent.category.LEANBACK_LAUNCHER"), homes)
    }

    @Test
    fun `external players are declared, otherwise Android 11 and later hides them`() {
        val declared = xml("AndroidManifest.xml").elements("queries").flatMap { queries ->
            queries.getElementsByTagName("package").let { list ->
                (0 until list.length).map { (list.item(it) as Element).getAttribute("android:name") }
            }
        }
        assertEquals(setOf("org.videolan.vlc", "com.mxtech.videoplayer.pro", "com.mxtech.videoplayer.ad"), declared.toSet())
    }

    private companion object {
        val ALLOWED_PERMISSIONS = setOf(
            "android.permission.INTERNET",
            // Media3 : adapter le débit au réseau, garder l'appareil éveillé pendant la lecture
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.WAKE_LOCK",
            // Mise à jour de l'app par elle-même (ADR-009)
            "android.permission.REQUEST_INSTALL_PACKAGES",
            "android.permission.UPDATE_PACKAGES_WITHOUT_USER_ACTION",
            // tvprovider : ligne « Continuer à regarder » de l'accueil Android TV
            "com.android.providers.tv.permission.READ_EPG_DATA",
            "com.android.providers.tv.permission.WRITE_EPG_DATA"
        )
        val DEBUG_TOOLS = setOf("androidx.activity.ComponentActivity", "androidx.compose.ui.tooling.PreviewActivity")
    }
}
