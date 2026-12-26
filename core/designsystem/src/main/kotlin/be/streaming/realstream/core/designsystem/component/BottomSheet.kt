package be.streaming.realstream.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.theme.Night
import be.streaming.realstream.core.designsystem.theme.Panel
import be.streaming.realstream.core.designsystem.theme.SlateOutline
import kotlinx.coroutines.launch

/**
 * Panneau qui monte du bas de l'écran, à portée du pouce. Toucher à côté, le tirer vers le bas ou Retour le referme.
 *
 * @param onDismiss le panneau est refermé
 * @param content reçoit de quoi le refermer : il redescend d'abord, puis [onDismiss] est appelé
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    // Jamais à moitié ouvert : on verrait la moitié des choix
    val sheet = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        containerColor = Panel,
        contentColor = Color.White,
        scrimColor = Night.copy(alpha = 0.7f),
        // La poignée de Material se touche sans dire à quoi elle sert ; celle-ci n'est qu'un dessin
        dragHandle = null
    ) {
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 10.dp, bottom = 16.dp)
                .size(36.dp, 4.dp)
                .background(SlateOutline, CircleShape)
        )
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 8.dp, end = 8.dp, bottom = 12.dp)) {
            content { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } }
        }
    }
}
