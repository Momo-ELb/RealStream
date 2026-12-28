package be.streaming.realstream.core.data.update

import android.app.Application
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import be.streaming.realstream.core.domain.model.AppUpdate
import be.streaming.realstream.core.domain.model.UpdateFailure
import be.streaming.realstream.core.domain.model.UpdateStep
import be.streaming.realstream.core.network.di.UpdateModule
import be.streaming.realstream.core.network.di.UpdateSource
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.io.IOException
import java.security.MessageDigest
import java.time.Duration

/** Le vrai client HTTP face à un serveur qui répond comme GitHub, et le programme d'installation d'Android joué par Robolectric. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class UpdateRepositoryImplTest {

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val installer: PackageInstaller = context.packageManager.packageInstaller
    private val server = MockWebServer()
    private val routes = mutableMapOf<String, MockResponse>()
    private val apk = ByteArray(300_000) { (it % 251).toByte() }
    private val apkHash = MessageDigest.getInstance("SHA-256").digest(apk).toHexString()
    private val resultAction = "${context.packageName}.UPDATE_RESULT"
    private lateinit var updates: UpdateRepositoryImpl

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = routes[request.path] ?: MockResponse().setResponseCode(404)
        }
        server.start()
        shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName).longVersionCode = INSTALLED
        updates = updatesWith(ApkInstaller(context))
    }

    @After
    fun tearDown() = server.shutdown()

    private fun updatesWith(installer: ApkInstaller) =
        UpdateRepositoryImpl(UpdateSource(UpdateModule.updateApi(server.url("/releases/").toString())), installer)

    /** Publie une version. Comme chez GitHub, l'adresse de la dernière release renvoie vers celle du fichier. */
    private fun publish(
        versionCode: Long = INSTALLED + 1,
        versionName: String = "1.5.0",
        sha256: String = apkHash,
        file: MockResponse = MockResponse().setBody(Buffer().write(apk))
    ) {
        routes["/releases/latest/download/update.json"] = MockResponse().setResponseCode(302).setHeader("Location", "/fichiers/update.json")
        routes["/fichiers/update.json"] = MockResponse().setBody(
            """{"versionCode":$versionCode,"versionName":"$versionName","size":${apk.size},"sha256":"$sha256","news":{"fr":"Du neuf","en":"News"}}"""
        )
        routes["/releases/download/v$versionName/app-release.apk"] = file
    }

    // ── Recherche ─────────────────────────────────────────────────────────────────────────────

    @Test
    fun `a newer version is offered, with its news`() = runTest {
        publish()
        val update = updates.check().getOrThrow()!!
        assertEquals("1.5.0", update.versionName)
        assertEquals(apk.size.toLong(), update.size)
        assertEquals("Du neuf", update.newsIn("fr"))
        assertEquals("Une langue que l'app ne parle pas", "News", update.newsIn("de"))
        assertEquals(update, updates.available.value)
    }

    @Test
    fun `the installed version and older ones are not offered`() = runTest {
        for (version in listOf(INSTALLED, INSTALLED - 1)) {
            publish(versionCode = version)
            assertNull(updates.check(force = true).getOrThrow())
            assertNull(updates.available.value)
        }
    }

    @Test
    fun `a release still waiting for its APK offers nothing`() = runTest {
        assertEquals(Result.success(null), updates.check())
    }

    @Test
    fun `GitHub is asked once an hour, unless the user wants to know`() = runTest {
        repeat(3) { updates.check() }
        assertEquals(1, server.requestCount)
        updates.check(force = true)
        assertEquals(2, server.requestCount)
        ShadowSystemClock.advanceBy(Duration.ofHours(1))
        updates.check()
        assertEquals(3, server.requestCount)
    }

    @Test
    fun `after a failure, the next opening asks again`() = runTest {
        routes["/releases/latest/download/update.json"] = MockResponse().setResponseCode(503)
        assertTrue(updates.check().isFailure)
        publish()
        assertEquals("1.5.0", updates.check().getOrThrow()?.versionName)
    }

    /** Le nom de la version fait partie de l'adresse de l'APK. */
    @Test
    fun `information that makes no sense is refused`() = runTest {
        publish(versionName = "../../../autre/depot")
        assertTrue(updates.check().isFailure)
        publish(sha256 = "")
        assertTrue(updates.check().isFailure)
        routes["/fichiers/update.json"] = MockResponse().setBody("{}")
        assertTrue(updates.check().isFailure)
        assertNull(updates.available.value)
    }

    @Test
    fun `a debug build never looks for updates`() = runTest {
        val debug = UpdateRepositoryImpl(UpdateSource(api = null), ApkInstaller(context))
        assertFalse(debug.isSupported)
        assertEquals(Result.success(null), debug.check(force = true))
    }

    @Test
    fun `GitHub never sees the Real-Debrid token`() = runTest {
        publish()
        updates.check()
        repeat(server.requestCount) { assertNull(server.takeRequest().getHeader("Authorization")) }
    }

    // ── Installation ──────────────────────────────────────────────────────────────────────────

    @Test
    fun `the APK is downloaded, then handed to Android`() = runTest {
        publish()
        updates.install(offered()).test {
            assertEquals(UpdateStep.Installing, afterDownload())
            assertEquals(context.packageName, installer.mySessions.single().appPackageName)
            cancelAndIgnoreRemainingEvents()
        }
        assertNothingLeft()
    }

    /** Une app déjà autorisée se remplace sans question. Sinon, c'est à l'avancement qu'on voit que l'utilisateur a dit oui. */
    @Test
    fun `Android may ask first, and does not say when it gets a yes`() = runTest {
        publish()
        updates.install(offered()).test {
            assertEquals(UpdateStep.Installing, afterDownload())
            waitForAndroid()
            val session = installer.mySessions.single().sessionId
            shadowOf(installer).setSessionProgress(session, 0.8f) // l'APK est remis
            androidSays(PackageInstaller.STATUS_PENDING_USER_ACTION, question = Intent("question"))
            (awaitItem() as UpdateStep.Confirming).ask()
            assertEquals("question", shadowOf(context).nextStartedActivity.action)

            shadowOf(installer).setSessionProgress(session, 0.9f)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(UpdateStep.Installing, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertNothingLeft()
    }

    @Test
    fun `an installation ends with what Android says`() = runTest {
        publish()
        val endings = mapOf(
            PackageInstaller.STATUS_FAILURE_ABORTED to UpdateStep.Declined,
            PackageInstaller.STATUS_FAILURE_STORAGE to UpdateStep.Failed(UpdateFailure.NO_SPACE),
            PackageInstaller.STATUS_FAILURE_CONFLICT to UpdateStep.Failed(UpdateFailure.REJECTED) // une autre signature
        )
        for ((status, ending) in endings) {
            updates.install(offered()).test {
                assertEquals(UpdateStep.Installing, afterDownload())
                waitForAndroid()
                androidSays(status)
                assertEquals(ending, awaitItem())
                awaitComplete()
            }
            assertNothingLeft()
        }
    }

    @Test
    fun `a file that is cut, missing or not the announced one is not installed`() = runTest {
        val whole = MockResponse().setBody(Buffer().write(apk))
        val cut = MockResponse().setBody(Buffer().write(apk)).setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
        for ((file, sha256) in listOf(cut to apkHash, MockResponse().setResponseCode(404) to apkHash, whole to "0".repeat(64))) {
            publish(file = file, sha256 = sha256)
            updates.install(offered()).test {
                assertEquals(UpdateStep.Failed(UpdateFailure.DOWNLOAD), afterDownload())
                awaitComplete()
            }
            assertNothingLeft()
        }
    }

    @Test
    fun `without the space or the right to install, nothing is downloaded`() = runTest {
        publish()
        val update = offered()
        val requests = server.requestCount
        for ((problem, failure) in mapOf(NoSpaceException(IOException()) to UpdateFailure.NO_SPACE, SecurityException() to UpdateFailure.REJECTED)) {
            updatesWith(mockk { every { open(any()) } throws problem }).install(update).test {
                assertEquals(UpdateStep.Failed(failure), afterDownload())
                awaitComplete()
            }
        }
        assertEquals(requests, server.requestCount)
    }

    // ──────────────────────────────────────────────────────────────────────────────────────────

    private suspend fun offered(): AppUpdate = updates.check(force = true).getOrThrow()!!

    /** Passe les étapes du téléchargement, qui doivent avancer, et renvoie la suivante. */
    private suspend fun ReceiveTurbine<UpdateStep>.afterDownload(): UpdateStep {
        var step = awaitItem()
        assertEquals(UpdateStep.Downloading(received = 0), step)
        while (step is UpdateStep.Downloading) {
            val next = awaitItem()
            if (next is UpdateStep.Downloading) assertTrue("L'avancement recule", next.received > step.received)
            step = next
        }
        return step
    }

    /** L'APK est remis à Android sur un autre fil : on attend que l'app écoute sa réponse. */
    private fun waitForAndroid() {
        repeat(500) {
            if (isListening()) return
            Thread.sleep(10)
        }
        error("L'app n'écoute pas Android")
    }

    /** Robolectric ne protège pas sa liste : la lire pendant que l'app s'y ajoute échoue, et il faut la relire. */
    private fun isListening(): Boolean = try {
        shadowOf(installer).allSessionCallbacks.isNotEmpty()
    } catch (_: ConcurrentModificationException) {
        false
    }

    private fun androidSays(status: Int, question: Intent? = null) {
        val result = Intent(resultAction).setPackage(context.packageName).putExtra(PackageInstaller.EXTRA_STATUS, status)
        context.sendBroadcast(result.putExtra(Intent.EXTRA_INTENT, question))
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Ni APK à moitié reçu, ni récepteur oublié. */
    private fun assertNothingLeft() {
        assertTrue(installer.mySessions.isEmpty())
        assertTrue(shadowOf(installer).allSessionCallbacks.isEmpty())
        assertTrue(shadowOf(context).registeredReceivers.none { it.intentFilter.hasAction(resultAction) })
    }

    private companion object {
        const val INSTALLED = 6L
    }
}
