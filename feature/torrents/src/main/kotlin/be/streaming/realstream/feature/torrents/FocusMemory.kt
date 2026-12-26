package be.streaming.realstream.feature.torrents

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged

/**
 * Retient quel élément d'un écran a eu le focus en dernier. Compose l'oublie quand on ouvre un autre écran : au retour, la
 * télécommande repartirait du coin de l'écran.
 */
@Stable
internal class FocusMemory(last: String? = null) {

    /** Clé du dernier élément qui a eu le focus. */
    var last by mutableStateOf(last)
        private set

    /** Clé de l'élément qui prendra le focus dès qu'il sera affiché. */
    var awaited by mutableStateOf<String?>(null)
        private set

    private val shown = mutableMapOf<String, FocusRequester>()

    /** Donne le focus à [key], tout de suite ou dès qu'il s'affiche. */
    fun moveTo(key: String) {
        last = key
        awaited = key
    }

    /** L'écran a changé de contenu : le prochain focus ira au premier élément. */
    fun forget() {
        last = null
    }

    /** Donne le focus à [key] s'il est affiché. */
    fun focus(key: String) {
        shown[key]?.requestFocus()
    }

    /** Rend le focus au dernier élément s'il est affiché, sinon le donne à [fallback]. */
    fun restore(fallback: String?) {
        (shown[last] ?: shown[fallback])?.requestFocus()
    }

    fun onShown(key: String, requester: FocusRequester) {
        shown[key] = requester
    }

    fun onHidden(key: String, requester: FocusRequester) {
        if (shown[key] === requester) shown.remove(key)
    }

    fun onFocused(key: String) {
        last = key
    }

    fun onRequested() {
        awaited = null
    }

    companion object {
        val Saver = Saver<FocusMemory, String>(save = { it.last.orEmpty() }, restore = { FocusMemory(it.ifEmpty { null }) })
    }
}

@Composable
internal fun rememberFocusMemory(): FocusMemory = rememberSaveable(saver = FocusMemory.Saver) { FocusMemory() }

/** Inscrit l'élément sous le nom [key] dans [memory], qui peut alors lui rendre le focus. À poser avant ce qui le rend cliquable. */
@Composable
internal fun Modifier.focusKey(key: String, memory: FocusMemory): Modifier {
    val requester = remember { FocusRequester() }
    DisposableEffect(key, memory) {
        memory.onShown(key, requester)
        onDispose { memory.onHidden(key, requester) }
    }
    if (memory.awaited == key) {
        LaunchedEffect(memory) {
            requester.requestFocus()
            memory.onRequested()
        }
    }
    return focusRequester(requester).onFocusChanged { if (it.isFocused) memory.onFocused(key) }
}

/** Affiche l'élément [index], s'il existe et ne l'est pas : on ne peut donner le focus qu'à ce qui est à l'écran. */
internal suspend fun LazyListState.show(index: Int) {
    if (index >= 0 && layoutInfo.visibleItemsInfo.none { it.index == index }) scrollToItem(index)
}

/** Ce qu'un onglet doit savoir du reste de l'écran pour gérer le focus de ses cartes. */
internal class TabContent(
    val memory: FocusMemory,
    /** Vrai en arrivant sur l'écran : le focus va aux cartes, pas au menu. */
    val takesFocus: Boolean,
    val onFocusTaken: () -> Unit,
    /** Il n'y a rien ici qui puisse prendre le focus : il va à l'onglet. */
    val onNothingToFocus: () -> Unit,
    /** La télécommande est dans le menu. */
    val isFocusElsewhere: Boolean
)

/** Donne le focus aux cartes [keys] en arrivant sur l'écran, puis veille à ce qu'il ne se perde pas si l'une d'elles disparaît. */
@Composable
internal fun TakeFocus(content: TabContent, keys: List<String>, isFocusElsewhere: Boolean = content.isFocusElsewhere) {
    LaunchedEffect(content.takesFocus) {
        if (!content.takesFocus || keys.isEmpty()) return@LaunchedEffect
        content.memory.moveTo(content.memory.last?.takeIf { it in keys } ?: keys.first())
        content.onFocusTaken()
    }
    KeepFocusOnNeighbour(keys, content.memory, isFocusElsewhere)
}

/**
 * L'élément qui avait le focus a quitté la liste (retiré des favoris, supprimé du compte) : celui qui a pris sa place le
 * reçoit. Sans cela, plus rien n'aurait le focus.
 *
 * @param keys les éléments, dans l'ordre de l'écran
 * @param isFocusElsewhere vrai si la télécommande est sur une autre partie de l'écran : on n'y touche pas
 */
@Composable
private fun KeepFocusOnNeighbour(keys: List<String>, memory: FocusMemory, isFocusElsewhere: Boolean) {
    val previous = remember { mutableStateOf(keys) }
    LaunchedEffect(keys) {
        val lost = memory.last
        val index = previous.value.indexOf(lost)
        previous.value = keys
        if (lost == null || lost in keys || index < 0 || isFocusElsewhere || keys.isEmpty()) return@LaunchedEffect
        memory.moveTo(keys[index.coerceAtMost(keys.lastIndex)])
    }
}
