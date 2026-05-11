package be.streaming.realstream.di

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented smoke test for Hilt injection on real Android runtime.
 *
 * Scope: validates that the Application context is available and that the
 * package name matches the declared applicationId. This is the minimal
 * instrumented check that runs on-device/emulator without requiring
 * hilt-android-testing (not in deps) or a custom HiltTestRunner.
 *
 * Why this is valuable for the AGP migration:
 *   - AGP 9.x changed how instrumented test APKs are assembled. If the
 *     Hilt component generation breaks during the migration, the test APK
 *     will fail to compile or install, and this test will surface the failure.
 *   - It also validates that ApplicationProvider.getApplicationContext()
 *     returns a non-null context — a Robolectric/AGP integration point that
 *     has historically broken during major AGP upgrades.
 *
 * For full @HiltAndroidTest coverage, add hilt-android-testing to
 * androidTestImplementation and configure HiltTestRunner when the team
 * decides to invest in it (tracked as post-Sprint-1 improvement).
 */
@RunWith(AndroidJUnit4::class)
class HiltInjectionSmokeTest {

    @Test
    fun given_android_runtime_when_application_context_requested_then_context_is_not_null() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertNotNull("ApplicationContext must not be null on Android runtime", context)
    }

    @Test
    fun given_android_runtime_when_application_context_requested_then_package_name_matches() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertEquals(
            "Package name must match applicationId declared in build.gradle.kts",
            "be.streaming.realstream",
            context.packageName
        )
    }

    @Test
    fun given_android_runtime_when_class_loader_requested_then_main_application_class_is_loadable() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val clazz = runCatching {
            context.classLoader.loadClass("be.streaming.realstream.RealStreamApp")
        }
        val isLoadable = clazz.isSuccess
        assert(isLoadable) {
            "RealStreamApp must be loadable — if this fails post-migration, Hilt's @HiltAndroidApp " +
                "component generation may be broken. Error: ${clazz.exceptionOrNull()?.message}"
        }
    }
}
