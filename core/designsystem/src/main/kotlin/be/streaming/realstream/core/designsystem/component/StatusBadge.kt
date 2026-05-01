package be.streaming.realstream.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class StatusType { Success, Warning, Error, Info }

@Composable
fun StatusBadge(
    label: String,
    type: StatusType,
    modifier: Modifier = Modifier
) {
    val color = when (type) {
        StatusType.Success -> be.streaming.realstream.core.designsystem.theme.Success
        StatusType.Warning -> be.streaming.realstream.core.designsystem.theme.Warning
        StatusType.Error -> MaterialTheme.colorScheme.error
        StatusType.Info -> be.streaming.realstream.core.designsystem.theme.Info
    }
    Text(
        text = label,
        color = color,
        style = MaterialTheme.typography.labelSmall,
        modifier = modifier
            .background(Color.Transparent, RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}
