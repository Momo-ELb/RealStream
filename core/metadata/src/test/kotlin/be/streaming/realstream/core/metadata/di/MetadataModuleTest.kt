package be.streaming.realstream.core.metadata.di

import org.junit.Assert.assertNotNull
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
}
