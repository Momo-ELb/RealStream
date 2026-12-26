package be.streaming.realstream.feature.torrents.touch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.component.Logo
import be.streaming.realstream.core.designsystem.component.TouchButton
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.feature.torrents.R
import be.streaming.realstream.feature.torrents.Section
import be.streaming.realstream.feature.torrents.textsToAccept
import be.streaming.realstream.core.designsystem.R as DesignR

/** Première ouverture au doigt. Le bouton est au bout des textes : on n'accepte pas sans les avoir fait défiler. */
@Composable
internal fun FirstLaunchPage(onAccepted: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(Modifier.widthIn(max = 640.dp)) {
            Logo(Modifier.width(72.dp))
            Text(
                text = stringResource(R.string.first_launch_title),
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.padding(top = 28.dp).semantics { heading() }
            )
            Text(stringResource(R.string.first_launch_what), Modifier.padding(top = 14.dp), Mist, style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.first_launch_commitment), Modifier.padding(top = 12.dp), Mist, style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.padding(top = 24.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
                Icon(painterResource(DesignR.drawable.ic_arrow_down), contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.first_launch_scroll), style = MaterialTheme.typography.labelLarge)
            }
            textsToAccept().forEach {
                Column(Modifier.padding(top = 32.dp)) { Section(it) }
            }
            TouchButton(
                text = stringResource(R.string.first_launch_accept),
                icon = DesignR.drawable.ic_check,
                onClick = onAccepted,
                modifier = Modifier.padding(top = 32.dp).fillMaxWidth(),
                main = true
            )
        }
    }
}
