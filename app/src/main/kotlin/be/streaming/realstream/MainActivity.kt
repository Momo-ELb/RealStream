package be.streaming.realstream

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.text.TextUtils
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import be.streaming.realstream.core.data.tv.WatchNextManager
import be.streaming.realstream.core.designsystem.device.isTelevision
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

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Un téléviseur n'a ni barre d'état ni barre de navigation
        if (!isTelevision()) enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        // Recréée (changement de langue, mémoire), l'activité garde son intent : la vidéo a déjà été ouverte.
        if (savedInstanceState == null) openRequestedVideo(intent)
        // Sens de lecture suivant la langue choisie dans l'app (arabe = droite à gauche) : la fenêtre a été
        // créée avant que la locale forcée par attachBaseContext soit prise en compte par le DecorView.
        val rtl = TextUtils.getLayoutDirectionFromLocale(resources.configuration.locales[0]) == View.LAYOUT_DIRECTION_RTL
        window.decorView.layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            RealStreamTheme {
                AppNavigation(
                    mainViewModel = viewModel,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                )
            }
            }
        }
    }

    /** L'app était déjà ouverte. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openRequestedVideo(intent)
    }

    /** Carte de la ligne « Continuer à regarder » de l'accueil du téléviseur. */
    private fun openRequestedVideo(intent: Intent) {
        intent.getStringExtra(WatchNextManager.EXTRA_PLAY_LINK)?.let(viewModel::requestPlayback)
    }
}
