package be.streaming.realstream.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** Coins des images, sur un téléviseur puis au doigt. */
val ImageCorner = 7.dp
val TouchImageCorner = 12.dp

val RealStreamShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(ImageCorner),
    medium = RoundedCornerShape(9.dp), // lignes d'une liste, panneaux
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(21.dp)
)
