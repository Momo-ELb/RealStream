package be.streaming.realstream.feature.torrents.touch

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.component.TouchButton
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.feature.torrents.R
import be.streaming.realstream.feature.torrents.Section
import be.streaming.realstream.feature.torrents.UpdateContent
import be.streaming.realstream.feature.torrents.UpdateStatus
import be.streaming.realstream.feature.torrents.UpdateSteps
import be.streaming.realstream.feature.torrents.UpdateTitle
import be.streaming.realstream.feature.torrents.newsSection

/** Mise à jour au doigt : le bouton reste en bas de l'écran, sous ce qui défile. */
@Composable
internal fun UpdatePage(content: UpdateContent, onBack: () -> Unit) {
    TouchPage(R.string.update_label, onBack, footer = { UpdateFooter(content) }) {
        UpdateTitle(content.title, Modifier.padding(top = 10.dp))
        UpdateStatus(content, Modifier.padding(top = 10.dp))
        Column(Modifier.padding(top = 28.dp)) {
            if (content.steps.isEmpty()) Section(newsSection(content.news)) else UpdateSteps(content.steps, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun UpdateFooter(content: UpdateContent) {
    content.actions.firstOrNull()?.let {
        // Arrêter le téléchargement n'est pas ce qu'on est venu faire
        TouchButton(it.label, it.onClick, Modifier.fillMaxWidth(), it.icon, main = content.received == null)
    }
    if (content.willClose) {
        Text(
            text = stringResource(R.string.update_closes),
            style = MaterialTheme.typography.bodySmall,
            color = Mist,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp).fillMaxWidth()
        )
    }
}
