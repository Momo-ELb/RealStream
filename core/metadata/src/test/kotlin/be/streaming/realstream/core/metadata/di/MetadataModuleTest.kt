package be.streaming.realstream.core.metadata.di

import be.streaming.realstream.core.metadata.api.TmdbApiKeyInterceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.net.ssl.SSLContext

class MetadataModuleTest {

    @Test
    fun `default SSLContext TLS is available without custom configuration`() {
        val sslContext = SSLContext.getInstance("TLS")
        assertNotNull(sslContext)
    }

    @Test
    fun `default SSLContext provides a socket factory`() {
        val sslContext = SSLContext.getInstance("TLS").apply { init(null, null, null) }
        assertNotNull(sslContext.socketFactory)
    }

    @Test
    fun `TMDB key is sent to the server but never logged`() {
        val logs = mutableListOf<String>()
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("{}"))
            val client = OkHttpClient.Builder()
                .addInterceptor(TmdbApiKeyInterceptor("tmdb-key-value"))
                .addInterceptor(MetadataModule.httpLogging { logs += it })
                .build()
            client.newCall(Request.Builder().url(server.url("/3/search/movie?query=Dune")).build()).execute().close()

            assertEquals("tmdb-key-value", server.takeRequest().requestUrl!!.queryParameter("api_key"))
        }
        assertTrue(logs.isNotEmpty())
        assertFalse(logs.joinToString("\n"), logs.any { "tmdb-key-value" in it })
    }
}
