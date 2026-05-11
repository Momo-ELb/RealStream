package be.streaming.realstream

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import dagger.hilt.android.HiltAndroidApp
import org.conscrypt.Conscrypt
import java.security.Security

@HiltAndroidApp
class RealStreamApp : Application(), SingletonImageLoader.Factory {

    override fun onCreate() {
        // Remplace le provider Conscrypt système par la version embarquée (CA store à jour).
        // Nécessaire sur les Android TV dont le firmware n'a pas été mis à jour depuis 2019-2020
        // et qui manquent les CA modernes Cloudflare/DigiCert utilisées par TMDB.
        Security.insertProviderAt(Conscrypt.newProvider(), 1)
        super.onCreate()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .crossfade(true)
            .build()
}
