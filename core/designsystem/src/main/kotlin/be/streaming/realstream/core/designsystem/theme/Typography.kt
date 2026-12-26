package be.streaming.realstream.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import be.streaming.realstream.core.designsystem.R

/** Une seule police pour les 8 langues : latin, cyrillique et arabe. Licence dans `core/designsystem/licenses`. */
val Rubik = FontFamily(
    Font(R.font.rubik_regular, FontWeight.Normal),
    Font(R.font.rubik_medium, FontWeight.Medium),
    Font(R.font.rubik_semibold, FontWeight.SemiBold),
    Font(R.font.rubik_bold, FontWeight.Bold)
)

/**
 * Textes de la maquette. 16 sp au minimum : on lit à trois mètres.
 *
 * @param tight resserre les grands titres. Faux en arabe, où les lettres sont liées et se chevaucheraient.
 */
internal fun realStreamTypography(tight: Boolean): Typography {
    fun style(size: Int, line: Int, weight: FontWeight, spacing: TextUnit = 0.em) = TextStyle(
        fontFamily = Rubik,
        fontSize = size.sp,
        lineHeight = line.sp,
        fontWeight = weight,
        letterSpacing = if (tight) spacing else 0.em
    )
    return Typography(
        displayLarge = style(58, 60, FontWeight.Bold, (-0.022).em), // titre d'une fiche
        displayMedium = style(46, 50, FontWeight.Bold, (-0.018).em), // titre de l'accueil
        displaySmall = style(36, 42, FontWeight.Bold, (-0.02).em), // titre d'un écran
        headlineLarge = style(32, 38, FontWeight.SemiBold),
        headlineMedium = style(26, 31, FontWeight.SemiBold), // titre dans le lecteur
        headlineSmall = style(23, 28, FontWeight.SemiBold), // titre d'un panneau
        titleLarge = style(22, 26, FontWeight.SemiBold),
        titleMedium = style(20, 24, FontWeight.SemiBold), // titre d'une rangée
        titleSmall = style(17, 21, FontWeight.SemiBold), // titre d'une carte
        bodyLarge = style(17, 25, FontWeight.Normal),
        bodyMedium = style(16, 23, FontWeight.Normal), // texte courant
        bodySmall = style(16, 20, FontWeight.Normal), // une seule ligne
        labelLarge = style(17, 20, FontWeight.Medium), // boutons et listes
        labelMedium = style(16, 20, FontWeight.SemiBold),
        labelSmall = style(16, 20, FontWeight.Normal)
    )
}
