package be.streaming.realstream.core.designsystem.device

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Largeur à partir de laquelle Android considère qu'un appareil est une tablette. */
private const val TABLET_MIN_WIDTH_DP = 600

/** Un téléphone couché est large, mais trop bas pour l'écran d'une tablette. */
private const val TABLET_MIN_HEIGHT_DP = 480

/** Largeur à partir de laquelle deux colonnes ont chacune assez de place. */
private const val TWO_COLUMNS_MIN_WIDTH_DP = 840

/** Un téléviseur se pilote à la télécommande, à trois mètres ; le reste se tient et se touche. */
fun Context.isTelevision(): Boolean =
    resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION ||
        packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

/** Vrai pour un téléphone, quel que soit le sens dans lequel on le tient. */
val Configuration.isPhone: Boolean get() = smallestScreenWidthDp < TABLET_MIN_WIDTH_DP

/** Voir [isTelevision] ; fourni par le thème. */
val LocalIsTelevision = staticCompositionLocalOf { false }

/** Place qu'a l'app dans une fenêtre qu'on touche : elle change quand on tourne la tablette ou qu'on partage l'écran. */
enum class TouchWindow(
    /** Marge à gauche et à droite. */
    val edge: Dp,
    /** Écart entre deux images. */
    val gap: Dp
) {
    PHONE(edge = 20.dp, gap = 12.dp),
    TABLET(edge = 40.dp, gap = 16.dp),

    /** Une tablette couchée. */
    WIDE_TABLET(edge = 56.dp, gap = 16.dp);

    val isTablet: Boolean get() = this != PHONE
}

// La configuration donne la taille de la fenêtre depuis l'API 35, et c'est la seule que les tests JVM savent régler
@SuppressLint("ConfigurationScreenWidthHeight")
@Composable
fun touchWindow(): TouchWindow {
    val window = LocalConfiguration.current
    return when {
        window.screenWidthDp < TABLET_MIN_WIDTH_DP || window.screenHeightDp < TABLET_MIN_HEIGHT_DP -> TouchWindow.PHONE
        window.screenWidthDp < TWO_COLUMNS_MIN_WIDTH_DP -> TouchWindow.TABLET
        else -> TouchWindow.WIDE_TABLET
    }
}
