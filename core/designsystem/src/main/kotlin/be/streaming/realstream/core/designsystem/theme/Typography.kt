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

private fun style(size: Int, line: Int, weight: FontWeight, spacing: TextUnit = 0.em) = TextStyle(
    fontFamily = Rubik,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = weight,
    letterSpacing = spacing
)

/** Resserre les grands titres. Faux en arabe, où les lettres sont liées et se chevaucheraient. */
private fun spacing(tight: Boolean, value: Double): TextUnit = if (tight) value.em else 0.em

/** Textes du téléviseur. 16 sp au minimum : on lit à trois mètres. */
internal fun televisionTypography(tight: Boolean) = Typography(
    displayLarge = style(58, 60, FontWeight.Bold, spacing(tight, -0.022)), // titre d'une fiche
    displayMedium = style(46, 50, FontWeight.Bold, spacing(tight, -0.018)), // titre de l'accueil
    displaySmall = style(36, 42, FontWeight.Bold, spacing(tight, -0.02)), // titre d'un écran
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

/** Textes du téléphone : les mêmes rôles, à bout de bras. */
internal fun phoneTypography(tight: Boolean) = Typography(
    displayLarge = style(38, 42, FontWeight.Bold, spacing(tight, -0.015)),
    displayMedium = style(34, 38, FontWeight.Bold, spacing(tight, -0.015)),
    displaySmall = style(32, 40, FontWeight.Bold, spacing(tight, -0.01)),
    headlineLarge = style(26, 32, FontWeight.SemiBold),
    headlineMedium = style(18, 23, FontWeight.SemiBold),
    headlineSmall = style(20, 25, FontWeight.SemiBold),
    titleLarge = style(20, 25, FontWeight.SemiBold),
    titleMedium = style(21, 27, FontWeight.SemiBold),
    titleSmall = style(16, 21, FontWeight.SemiBold),
    bodyLarge = style(17, 26, FontWeight.Normal),
    bodyMedium = style(16, 25, FontWeight.Normal),
    bodySmall = style(15, 20, FontWeight.Normal),
    labelLarge = style(17, 24, FontWeight.Medium),
    labelMedium = style(16, 22, FontWeight.Medium), // onglets
    labelSmall = style(13, 16, FontWeight.Medium) // barre du bas
)

/** Textes de la tablette. */
internal fun tabletTypography(tight: Boolean) = Typography(
    displayLarge = style(56, 60, FontWeight.Bold, spacing(tight, -0.018)),
    displayMedium = style(50, 54, FontWeight.Bold, spacing(tight, -0.018)),
    displaySmall = style(42, 50, FontWeight.Bold, spacing(tight, -0.015)),
    headlineLarge = style(30, 36, FontWeight.SemiBold),
    headlineMedium = style(22, 28, FontWeight.SemiBold),
    headlineSmall = style(24, 30, FontWeight.SemiBold),
    titleLarge = style(22, 28, FontWeight.SemiBold),
    titleMedium = style(24, 30, FontWeight.SemiBold),
    titleSmall = style(18, 23, FontWeight.SemiBold),
    bodyLarge = style(19, 29, FontWeight.Normal),
    bodyMedium = style(18, 28, FontWeight.Normal),
    bodySmall = style(17, 22, FontWeight.Normal),
    labelLarge = style(19, 26, FontWeight.Medium),
    labelMedium = style(18, 24, FontWeight.Medium),
    labelSmall = style(16, 21, FontWeight.Medium)
)
