package be.streaming.realstream.core.designsystem.component

import androidx.compose.foundation.focusGroup
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties

/** ← et → ne sortent pas d'ici. Au bout d'une rangée, la télécommande sauterait sinon à une carte d'une autre rangée. */
fun Modifier.horizontalMovesStayInside(): Modifier = focusProperties {
    onExit = {
        if (requestedFocusDirection == FocusDirection.Left || requestedFocusDirection == FocusDirection.Right) cancelFocusChange()
    }
}.focusGroup()

/** En arrivant ici par [direction], c'est [choose] qui donne le focus, et non le plus proche élément. */
fun Modifier.focusOnArrival(direction: FocusDirection, choose: () -> Unit): Modifier = focusProperties {
    onEnter = { if (requestedFocusDirection == direction) choose() }
}.focusGroup()

/** En partant d'ici par [direction], c'est [choose] qui donne le focus. */
fun Modifier.focusOnDeparture(direction: FocusDirection, choose: () -> Unit): Modifier = focusProperties {
    onExit = { if (requestedFocusDirection == direction) choose() }
}.focusGroup()

/**
 * Quand plus rien n'a le focus (écran qui s'ouvre, carte qui disparaît), Android le donne au premier élément de l'écran : un
 * onglet, qui changerait alors le contenu. Ici, c'est [choose] qui le donne.
 */
fun Modifier.defaultFocus(choose: () -> Unit): Modifier = focusProperties {
    onEnter = { if (requestedFocusDirection != FocusDirection.Enter) choose() } // Enter : l'app elle-même le donne à un élément
}.focusGroup()
