package be.streaming.realstream

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import be.streaming.realstream.core.data.tv.WatchNextManager
import be.streaming.realstream.core.designsystem.theme.RealStreamTheme
import be.streaming.realstream.navigation.AppNavigation
import dagger.hilt.android.AndroidEntryPoint
import java.util.Locale

internal const val LOCALE_PREFS = "realstream_locale"
internal const val LOCALE_KEY   = "language"

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        val lang = newBase
            .getSharedPreferences(LOCALE_PREFS, Context.MODE_PRIVATE)
            .getString(LOCALE_KEY, "system") ?: "system"
        val ctx = if (lang == "system") newBase else {
            val config = Configuration(newBase.resources.configuration)
            config.setLocale(Locale.forLanguageTag(lang))
            newBase.createConfigurationContext(config)
        }
        super.attachBaseContext(ctx)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val playLink  = intent?.getStringExtra(WatchNextManager.EXTRA_PLAY_LINK)
        val playTitle = intent?.getStringExtra(WatchNextManager.EXTRA_PLAY_TITLE)
        setContent {
            RealStreamTheme {
                AppNavigation(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    initialPlayLink  = playLink,
                    initialPlayTitle = playTitle
                )
            }
        }
    }
}
