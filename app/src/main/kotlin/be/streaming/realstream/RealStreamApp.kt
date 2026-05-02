package be.streaming.realstream

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import org.conscrypt.Conscrypt
import java.security.Security

@HiltAndroidApp
class RealStreamApp : Application() {

    override fun onCreate() {
        // Remplace le provider Conscrypt système par la version embarquée (CA store à jour).
        // Nécessaire sur les Android TV dont le firmware n'a pas été mis à jour depuis 2019-2020
        // et qui manquent les CA modernes Cloudflare/DigiCert utilisées par TMDB.
        Security.insertProviderAt(Conscrypt.newProvider(), 1)
        super.onCreate()
    }
}
