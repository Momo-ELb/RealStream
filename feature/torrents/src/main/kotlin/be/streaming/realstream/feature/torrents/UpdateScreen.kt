package be.streaming.realstream.feature.torrents

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import be.streaming.realstream.core.designsystem.component.LoadingScreen
import be.streaming.realstream.core.designsystem.component.Logo
import be.streaming.realstream.core.designsystem.component.MessageAction
import be.streaming.realstream.core.designsystem.component.MessageScreen
import be.streaming.realstream.core.designsystem.component.TouchPill
import be.streaming.realstream.core.designsystem.component.TvButton
import be.streaming.realstream.core.designsystem.component.TvPill
import be.streaming.realstream.core.designsystem.component.WaitingLines
import be.streaming.realstream.core.designsystem.component.WatchProgressBar
import be.streaming.realstream.core.designsystem.device.LocalIsTelevision
import be.streaming.realstream.core.designsystem.text.appLocale
import be.streaming.realstream.core.designsystem.theme.Chalk
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.designsystem.theme.Panel
import be.streaming.realstream.core.designsystem.theme.SlateLight
import be.streaming.realstream.core.domain.model.UpdateFailure
import be.streaming.realstream.core.domain.model.UpdateStep
import be.streaming.realstream.feature.torrents.touch.UpdatePage
import be.streaming.realstream.core.designsystem.R as DesignR

private const val MEGABYTE = 1_000_000

/** Où trouver l'app quand elle n'arrive pas à se mettre à jour. */
private const val SITE = "github.com/Momo-ELb/RealStream"

/** Annonce d'une version à installer. */
@Composable
fun UpdatePill(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val text = stringResource(R.string.update_label)
    if (LocalIsTelevision.current) TvPill(text, DesignR.drawable.ic_update, onOpen, modifier, isNews = true)
    else TouchPill(text, DesignR.drawable.ic_update, onOpen, modifier)
}

/**
 * Ce que dit la page de mise à jour ; sa disposition dépend de l'appareil.
 *
 * @property text null pendant qu'Android installe : on ne sait pas où il en est
 * @property received part déjà téléchargée, de 0 à 1
 * @property actions la première est celle qu'on est venu faire. Au doigt, il n'y a qu'elle : la flèche du haut fait déjà « Plus tard »
 * @property steps marche à suivre ; elle prend la place des nouveautés ([news])
 */
internal class UpdateContent(
    val title: String,
    val text: String?,
    val actions: List<MessageAction>,
    val news: String,
    val received: Float? = null,
    val steps: List<String> = emptyList(),
    val willClose: Boolean = false
)

/** Mise à jour de RealStream, sur tous les appareils : ce que la nouvelle version apporte, puis son installation. */
@Composable
fun UpdateScreen(onBack: () -> Unit, viewModel: UpdateViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.onReturn()
        onPauseOrDispose {}
    }
    when (val shown = state) {
        is UpdateUiState.Checking -> LoadingScreen(stringResource(R.string.update_checking))
        is UpdateUiState.UpToDate -> MessageScreen(
            title = stringResource(R.string.update_none),
            advice = stringResource(R.string.update_none_advice, appVersionName()),
            actions = listOf(MessageAction(stringResource(DesignR.string.error_back), onClick = onBack)),
            illustration = { Logo(it) }
        )
        is UpdateUiState.CheckFailed -> MessageScreen(
            title = stringResource(R.string.update_check_failed),
            advice = stringResource(DesignR.string.message_offline_advice),
            actions = listOf(
                MessageAction(stringResource(DesignR.string.error_retry), DesignR.drawable.ic_refresh, viewModel::check),
                MessageAction(stringResource(DesignR.string.error_back), onClick = onBack)
            )
        )
        is UpdateUiState.Found -> FoundUpdate(shown, viewModel, onBack)
    }
}

@Composable
private fun FoundUpdate(state: UpdateUiState.Found, viewModel: UpdateViewModel, onLeave: () -> Unit) {
    val step = (state as? UpdateUiState.Updating)?.step
    if (step is UpdateStep.Confirming) {
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        // Android n'affiche sa question que si l'app est devant
        LaunchedEffect(step) { lifecycle.withResumed { step.ask() } }
    }
    val isUnderWay = state is UpdateUiState.NeedsPermission || step is UpdateStep.Downloading || step is UpdateStep.Confirming
    BackHandler(enabled = isUnderWay, onBack = viewModel::cancel)
    val content = contentOf(state, viewModel, onLeave)
    if (LocalIsTelevision.current) TelevisionUpdate(content)
    else UpdatePage(content, onBack = if (isUnderWay) viewModel::cancel else onLeave)
}

@Composable
private fun contentOf(state: UpdateUiState.Found, viewModel: UpdateViewModel, onLeave: () -> Unit): UpdateContent {
    val version = state.update.versionName
    val news = state.update.newsIn(appLocale().language)
    val later = MessageAction(stringResource(R.string.update_later), onClick = onLeave)
    return when (state) {
        is UpdateUiState.Offered -> UpdateContent(
            title = stringResource(R.string.update_offer, version),
            text = stringResource(R.string.update_offer_text, appVersionName(), sizeText(state.update.size)),
            actions = listOf(MessageAction(stringResource(R.string.update_start), DesignR.drawable.ic_update, viewModel::start), later),
            news = news,
            willClose = true
        )
        is UpdateUiState.NeedsPermission -> {
            val context = LocalContext.current
            val open = stringResource(R.string.update_open_settings)
            UpdateContent(
                title = stringResource(R.string.update_permission),
                text = stringResource(R.string.update_permission_why),
                actions = listOf(MessageAction(open, DesignR.drawable.ic_settings, context::openInstallSettings), later),
                news = news,
                steps = listOf(stringResource(R.string.update_step_open, open)) +
                    if (LocalIsTelevision.current) listOf(stringResource(R.string.update_step_list), stringResource(R.string.update_step_back))
                    else listOf(stringResource(R.string.update_step_switch), stringResource(R.string.update_step_return))
            )
        }
        is UpdateUiState.Updating -> when (val step = state.step) {
            is UpdateStep.Downloading -> UpdateContent(
                title = stringResource(R.string.update_downloading, version),
                text = stringResource(R.string.update_progress, sizeText(step.received / MEGABYTE * MEGABYTE), sizeText(state.update.size)),
                received = step.received.toFloat() / state.update.size,
                actions = listOf(MessageAction(stringResource(R.string.settings_cancel), DesignR.drawable.ic_close, viewModel::cancel)),
                news = news,
                willClose = true
            )
            is UpdateStep.Confirming -> UpdateContent(
                title = stringResource(R.string.update_confirm),
                text = stringResource(R.string.update_confirm_text, version),
                actions = listOf(MessageAction(stringResource(R.string.update_confirm_action), DesignR.drawable.ic_check, step.ask), later),
                news = news,
                willClose = true
            )
            is UpdateStep.Installing, is UpdateStep.Declined -> UpdateContent(
                title = stringResource(R.string.update_installing, version),
                text = null,
                actions = emptyList(),
                news = news,
                willClose = true
            )
            is UpdateStep.Failed -> UpdateContent(
                title = stringResource(step.reason.title),
                text = adviceFor(step.reason, version),
                actions = listOf(MessageAction(stringResource(DesignR.string.error_retry), DesignR.drawable.ic_refresh, viewModel::start), later),
                news = news
            )
        }
    }
}

private val UpdateFailure.title: Int
    get() = when (this) {
        UpdateFailure.DOWNLOAD -> R.string.update_failed
        UpdateFailure.NO_SPACE -> R.string.update_no_space
        UpdateFailure.REJECTED -> R.string.update_rejected
    }

@Composable
private fun adviceFor(failure: UpdateFailure, version: String): String = when (failure) {
    UpdateFailure.DOWNLOAD -> stringResource(R.string.update_failed_advice, appVersionName())
    UpdateFailure.NO_SPACE -> stringResource(R.string.update_no_space_advice)
    UpdateFailure.REJECTED -> stringResource(R.string.update_rejected_advice, version, SITE)
}

/** Là où l'on autorise RealStream à installer des applications. Avant Android 8, on n'a jamais à l'ouvrir. */
@SuppressLint("InlinedApi")
private fun Context.openInstallSettings() {
    val screens = listOf(
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", packageName, null)),
        Intent(Settings.ACTION_SETTINGS) // un fabricant a pu retirer l'autre
    )
    screens.firstOrNull { runCatching { startActivity(it) }.isSuccess }
}

/** Ce qui se passe à gauche ; ce que la version apporte, ou la marche à suivre, à droite. */
@Composable
private fun TelevisionUpdate(content: UpdateContent) {
    val first = remember { FocusRequester() }
    LaunchedEffect(content.title) { if (content.actions.isNotEmpty()) first.requestFocus() }
    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 58.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.width(388.dp)) {
            UpdateTitle(content.title)
            UpdateStatus(content, Modifier.padding(top = 13.dp).widthIn(max = 350.dp))
            if (content.actions.isNotEmpty()) {
                Row(Modifier.padding(top = 26.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    content.actions.forEachIndexed { index, action ->
                        TvButton(action.label, action.onClick, if (index == 0) Modifier.focusRequester(first) else Modifier, action.icon)
                    }
                }
            }
            if (content.willClose) {
                Text(stringResource(R.string.update_closes), Modifier.padding(top = 26.dp), Mist, style = MaterialTheme.typography.bodyMedium)
            }
        }
        val side = Modifier.width(416.dp).heightIn(max = 468.dp)
        if (content.steps.isEmpty()) TextPanel(listOf(newsSection(content.news)), rememberScrollState(), side) else UpdateSteps(content.steps, side)
    }
}

@Composable
internal fun newsSection(news: String) = TextSection(stringResource(R.string.settings_changelog), textBlocks(news, isDated = false))

/** Le titre de la page. Il change à chaque étape : TalkBack le relit. */
@Composable
internal fun UpdateTitle(title: String, modifier: Modifier = Modifier) = Text(
    text = title,
    style = MaterialTheme.typography.displaySmall,
    modifier = modifier.semantics {
        heading()
        liveRegion = LiveRegionMode.Polite
    }
)

/** Ce que la page dit sous son titre, et l'avancement du téléchargement. */
@Composable
internal fun UpdateStatus(content: UpdateContent, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(11.dp)) {
        if (content.received != null) WatchProgressBar(content.received, Modifier.padding(top = 14.dp), height = 6.dp)
        if (content.text != null) Text(content.text, style = MaterialTheme.typography.bodyLarge, color = Mist)
        else WaitingLines(Modifier.padding(top = 14.dp))
    }
}

/** La marche à suivre, numérotée. */
@Composable
internal fun UpdateSteps(steps: List<String>, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.background(Panel, RoundedCornerShape(9.dp)).padding(start = 24.dp, end = 28.dp, top = 26.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        steps.forEachIndexed { index, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(28.dp).background(SlateLight, CircleShape), contentAlignment = Alignment.Center) {
                    Text("%d".format(appLocale(), index + 1), style = MaterialTheme.typography.labelMedium.copy(lineHeight = 20.sp))
                }
                Text(step, style = MaterialTheme.typography.bodyLarge, color = Chalk)
            }
        }
    }
}
