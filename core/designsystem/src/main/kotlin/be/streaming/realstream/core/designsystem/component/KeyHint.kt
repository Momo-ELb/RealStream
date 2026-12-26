package be.streaming.realstream.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.theme.Chalk
import be.streaming.realstream.core.designsystem.theme.Night
import be.streaming.realstream.core.designsystem.theme.SlateLight

/** Ce que fait la touche [key] ici. [main] : la touche qu'on attend en premier. */
@Composable
fun KeyHint(key: String, action: String, modifier: Modifier = Modifier, main: Boolean = false) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = key,
            style = MaterialTheme.typography.labelMedium,
            color = if (main) Night else Color.White,
            modifier = Modifier
                .background(if (main) Color.White else SlateLight, CircleShape)
                .padding(horizontal = 9.dp, vertical = 2.dp)
        )
        Text(action, style = MaterialTheme.typography.bodySmall, color = Chalk)
    }
}
