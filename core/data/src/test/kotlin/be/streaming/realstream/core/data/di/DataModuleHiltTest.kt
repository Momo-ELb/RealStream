package be.streaming.realstream.core.data.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Non-regression test for the Hilt DI module structure in core:data.
 *
 * Goal: detect breaking changes between Hilt 2.51.1 → 2.59.2 without a full
 * @HiltAndroidTest setup (hilt-android-testing is not in this module's deps).
 *
 * Strategy: @InstallIn has CLASS retention (not RUNTIME) so it cannot be read
 * via Java reflection at test time. Instead we validate what IS visible at
 * runtime: @Module (RUNTIME retention), @Provides (RUNTIME), @Binds (RUNTIME).
 * This catches the most common Hilt migration failures:
 *   - Module class renamed or moved   → Class.forName throws ClassNotFoundException
 *   - @Provides/@Binds method removed → assertion on declaredMethods fails
 *   - Module split or merged          → method count changes
 */
class DataModuleHiltTest {

    @Test
    fun `given DataModule class when loaded then it is reachable on the classpath`() {
        val clazz = Class.forName("be.streaming.realstream.core.data.di.DataModule")
        assertNotNull(clazz)
    }

    @Test
    fun `given DataModule when inspecting annotations then Module annotation is present at runtime`() {
        val clazz = Class.forName("be.streaming.realstream.core.data.di.DataModule")
        val module = clazz.getAnnotation(Module::class.java)
        assertNotNull("DataModule must carry @Module (RUNTIME retention)", module)
    }

    @Test
    fun `given DataModule when listing provides methods then provideDatabase is declared`() {
        val clazz = Class.forName("be.streaming.realstream.core.data.di.DataModule")
        val method = clazz.declaredMethods.firstOrNull { m ->
            m.isAnnotationPresent(Provides::class.java) && m.name == "provideDatabase"
        }
        assertNotNull("DataModule must declare @Provides fun provideDatabase()", method)
    }

    @Test
    fun `given DataModule when listing provides methods then all four DAO providers are declared`() {
        val clazz = Class.forName("be.streaming.realstream.core.data.di.DataModule")
        val providesMethods = clazz.declaredMethods
            .filter { it.isAnnotationPresent(Provides::class.java) }
            .map { it.name }

        val expected = listOf(
            "provideTorrentDao",
            "provideWatchHistoryDao",
            "provideMetadataCacheDao",
            "provideFavoriteDao"
        )
        expected.forEach { name ->
            assertTrue("DataModule must declare @Provides fun $name()", name in providesMethods)
        }
    }

    @Test
    fun `given DataModule when listing provides methods then provideDataStore is declared`() {
        val clazz = Class.forName("be.streaming.realstream.core.data.di.DataModule")
        val method = clazz.declaredMethods.firstOrNull { m ->
            m.isAnnotationPresent(Provides::class.java) && m.name == "provideDataStore"
        }
        assertNotNull("DataModule must declare @Provides fun provideDataStore()", method)
    }

    @Test
    fun `given RepositoryModule class when loaded then it is reachable on the classpath`() {
        val clazz = Class.forName("be.streaming.realstream.core.data.di.RepositoryModule")
        assertNotNull(clazz)
    }

    @Test
    fun `given RepositoryModule when inspecting annotations then Module annotation is present at runtime`() {
        val clazz = Class.forName("be.streaming.realstream.core.data.di.RepositoryModule")
        val module = clazz.getAnnotation(Module::class.java)
        assertNotNull("RepositoryModule must carry @Module (RUNTIME retention)", module)
    }

    @Test
    fun `given RepositoryModule when listing binds methods then all repository bindings are declared`() {
        val clazz = Class.forName("be.streaming.realstream.core.data.di.RepositoryModule")
        val bindsMethods = clazz.declaredMethods
            .filter { it.isAnnotationPresent(Binds::class.java) }
            .map { it.name }

        val expected = listOf(
            "bindAuthRepository",
            "bindTorrentRepository",
            "bindStreamRepository",
            "bindWatchHistoryRepository",
            "bindPlayerPreferenceRepository",
            "bindFavoriteRepository",
            "bindAuthTokenProvider"
        )
        expected.forEach { name ->
            assertTrue("RepositoryModule must declare @Binds fun $name()", name in bindsMethods)
        }
    }

    @Test
    fun `given DataModule when counting provides methods then count matches expected module surface`() {
        val clazz = Class.forName("be.streaming.realstream.core.data.di.DataModule")
        val count = clazz.declaredMethods.count { it.isAnnotationPresent(Provides::class.java) }
        assertTrue(
            "DataModule must expose at least 6 @Provides methods (db + 4 DAOs + dataStore), got $count",
            count >= 6
        )
    }
}
