package be.streaming.realstream

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.streaming.realstream.core.designsystem.theme.RealStreamTheme
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.navigation.AppNavigation
import dagger.hilt.android.AndroidEntryPoint
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var prefs: PlayerPreferenceRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val languageCode by prefs.getLanguage().collectAsStateWithLifecycle(initialValue = "system")

            val localizedContext = if (languageCode == "system") {
                LocalContext.current
            } else {
                val locale = Locale.forLanguageTag(languageCode)
                val config = Configuration(resources.configuration)
                config.setLocale(locale)
                LocalContext.current.createConfigurationContext(config)
            }

            CompositionLocalProvider(LocalContext provides localizedContext) {
                RealStreamTheme {
                    AppNavigation(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    )
                }
            }
        }
    }
}
