package be.streaming.realstream.feature.torrents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.streaming.realstream.core.designsystem.component.Logo
import be.streaming.realstream.core.designsystem.component.TvButton
import be.streaming.realstream.core.designsystem.device.LocalIsTelevision
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.feature.torrents.touch.FirstLaunchPage
import kotlinx.coroutines.flow.first
import be.streaming.realstream.core.designsystem.R as DesignR

/** Première ouverture : on n'accepte qu'après avoir fait défiler les mentions légales et les conditions jusqu'au bout. */
@Composable
fun FirstLaunchScreen(onAccepted: () -> Unit) {
    if (!LocalIsTelevision.current) {
        FirstLaunchPage(onAccepted)
        return
    }
    val scroll = rememberScrollState()
    val panel = remember { FocusRequester() }
    val accept = remember { FocusRequester() }
    var hasReadAll by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) { panel.requestFocus() }
    LaunchedEffect(Unit) {
        snapshotFlow { scroll.maxValue in 1 until Int.MAX_VALUE && !scroll.canScrollForward }.first { it }
        hasReadAll = true
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 58.dp, top = 56.dp).width(310.dp).fillMaxHeight()) {
            Logo(Modifier.width(66.dp))
            Text(
                text = stringResource(R.string.first_launch_title),
                style = MaterialTheme.typography.displaySmall.copy(lineHeight = 40.sp),
                modifier = Modifier.padding(top = 22.dp)
            )
            Text(stringResource(R.string.first_launch_what), Modifier.padding(top = 16.dp), Mist, style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.first_launch_commitment), Modifier.padding(top = 13.dp), Mist, style = MaterialTheme.typography.bodyLarge)
        }
        Column(Modifier.align(Alignment.TopEnd).padding(end = 58.dp, top = 36.dp)) {
            TextPanel(
                sections = textsToAccept(),
                scroll = scroll,
                modifier = Modifier.focusRequester(panel).size(486.dp, 388.dp),
                onLeaveDown = { if (hasReadAll) accept.requestFocus() }
            )
            Row(
                modifier = Modifier.padding(top = 28.dp).height(42.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                if (hasReadAll) {
                    TvButton(stringResource(R.string.first_launch_accept), onAccepted, Modifier.focusRequester(accept), DesignR.drawable.ic_check)
                } else {
                    Icon(painterResource(DesignR.drawable.ic_arrow_down), contentDescription = null, tint = Mist, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.first_launch_scroll), style = MaterialTheme.typography.labelLarge, color = Mist)
                }
            }
        }
    }
}

@Composable
internal fun textsToAccept(): List<TextSection> = listOf(
    TextSection(stringResource(R.string.settings_legal), textBlocks(stringResource(R.string.legal_content))),
    TextSection(stringResource(R.string.settings_terms), textBlocks(stringResource(R.string.terms_content)))
)
