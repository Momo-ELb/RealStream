package be.streaming.realstream.feature.torrents

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.streaming.realstream.core.designsystem.component.ChoiceDialog
import be.streaming.realstream.core.designsystem.component.DialogAction
import be.streaming.realstream.core.designsystem.component.WaitingDialog
import be.streaming.realstream.core.designsystem.text.advice
import be.streaming.realstream.core.designsystem.text.text
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.UserMessage
import be.streaming.realstream.core.domain.model.toUserMessage
import be.streaming.realstream.core.domain.usecase.DeleteTitleUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import be.streaming.realstream.core.designsystem.R as DesignR

/** Où en est la suppression de [title]. */
internal sealed interface Deletion {
    val title: LibraryTitle

    /** L'utilisateur doit confirmer : on ne pourra pas revenir en arrière. */
    data class Asked(override val title: LibraryTitle) : Deletion
    data class Running(override val title: LibraryTitle) : Deletion
    data class Failed(override val title: LibraryTitle, val message: UserMessage) : Deletion
    data class Done(override val title: LibraryTitle) : Deletion
}

/**
 * Supprime un titre du compte Real-Debrid, une fois l'utilisateur d'accord.
 *
 * @param scope celui du ViewModel : quitter l'écran n'arrête pas une suppression en cours
 */
internal class TitleDeleter(private val scope: CoroutineScope, private val deleteTitle: DeleteTitleUseCase) {
    private val _deletion = MutableStateFlow<Deletion?>(null)

    /** Null quand il n'est question de rien supprimer. */
    val deletion: StateFlow<Deletion?> = _deletion.asStateFlow()

    fun ask(title: LibraryTitle) {
        _deletion.value = Deletion.Asked(title)
    }

    fun close() {
        _deletion.value = null
    }

    fun confirm() {
        val title = _deletion.value?.title ?: return
        _deletion.value = Deletion.Running(title)
        scope.launch {
            _deletion.value = deleteTitle(title).fold({ Deletion.Done(title) }, { Deletion.Failed(title, it.toUserMessage()) })
        }
    }
}

/**
 * La question, l'attente, et ce qui a empêché de supprimer.
 *
 * @param metadata fiche TMDB d'un titre, si on l'a
 */
@Composable
internal fun DeletionDialogs(deleter: TitleDeleter, metadata: (LibraryTitle) -> MediaMetadata?, onDeleted: () -> Unit = {}) {
    val deletion by deleter.deletion.collectAsStateWithLifecycle()
    when (val step = deletion) {
        null -> Unit
        is Deletion.Asked -> ChoiceDialog(
            title = stringResource(R.string.delete_ask, step.title.displayName(metadata(step.title))),
            safe = DialogAction(stringResource(R.string.delete_keep), deleter::close),
            other = DialogAction(stringResource(R.string.delete_confirm), deleter::confirm),
            onDismiss = deleter::close,
            text = stringResource(if (step.title is LibraryTitle.Show) R.string.delete_show else R.string.delete_movie, sizeText(step.title.bytes))
        )
        is Deletion.Running -> WaitingDialog(stringResource(R.string.deleting))
        is Deletion.Failed -> ChoiceDialog(
            title = stringResource(R.string.delete_failed, step.title.displayName(metadata(step.title))),
            safe = DialogAction(stringResource(R.string.dialog_close), deleter::close),
            other = DialogAction(stringResource(DesignR.string.error_retry), deleter::confirm),
            onDismiss = deleter::close,
            text = listOfNotNull(step.message.text(), step.message.advice()).joinToString("\n")
        )
        is Deletion.Done -> LaunchedEffect(Unit) {
            deleter.close()
            onDeleted()
        }
    }
}
