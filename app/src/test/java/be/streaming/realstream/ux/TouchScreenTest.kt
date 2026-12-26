package be.streaming.realstream.ux

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import be.streaming.realstream.feature.torrents.touch.LibraryBar
import be.streaming.realstream.feature.torrents.touch.LibraryPage
import be.streaming.realstream.feature.torrents.touch.TouchLibraryScreen

/** Base des tests au doigt, sur un téléphone ou une tablette. */
internal abstract class TouchScreenTest(language: String, device: Device) : ScreenTest(language, device) {

    /** Ce qui porte [name] et qu'on peut toucher ; s'il y en a plusieurs, celui du dessus. */
    protected fun button(name: String): SemanticsNodeInteraction = compose.onAllNodes(named(name) and hasClickAction()).onLast()

    protected fun tap(name: String) {
        button(name).performClick()
        compose.waitForIdle()
    }

    protected fun holdDown(name: String) {
        button(name).performTouchInput { longClick() }
        compose.waitForIdle()
    }

    /** Vérifie [screen] d'un bout à l'autre de ce qui défile. */
    protected fun assertUsableToTheEnd(screen: String, names: Collection<String> = emptyList()) {
        val scrolls = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        compose.waitUntil("$screen reste vide", WAIT_MS) { compose.onAllNodes(scrolls).fetchSemanticsNodes().isNotEmpty() }
        assertUsable(screen, names)
        val page = compose.onAllNodes(scrolls).onLast()
        var pages = 0
        while (true) {
            val node = page.fetchSemanticsNode()
            val range = node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) ?: return
            if (range.value() >= range.maxValue()) return
            check(pages++ < 60) { "$screen n'en finit pas" }
            page.performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, node.size.height * 0.8f) }
            assertUsable("$screen, plus bas", names)
        }
    }

    /** La bibliothèque et sa barre, comme dans l'app : ouvrir une fiche la retire, revenir la rétablit. */
    protected inner class TouchLibrary(app: SampleApp, hasUpdate: Boolean = false) {
        var page by mutableStateOf(LibraryPage.HOME)
        var opened by mutableStateOf<String?>(null)
            private set
        var played: String? = null
            private set
        val viewModel = app.library()

        init {
            show {
                val screens = rememberSaveableStateHolder()
                Column {
                    Box(Modifier.weight(1f)) {
                        if (opened == null) screens.SaveableStateProvider("bibliothèque") {
                            TouchLibraryScreen(
                                page = page,
                                onPage = { page = it },
                                onOpenTitle = { opened = it },
                                onPlay = { link, _, _ -> played = link },
                                onOpenSettings = { opened = "paramètres" },
                                onOpenUpdate = { opened = "mise à jour" }.takeIf { hasUpdate },
                                viewModel = viewModel
                            )
                        }
                    }
                    if (device == Device.PHONE) LibraryBar(page, onSelect = { page = it })
                }
            }
        }

        fun comeBack() {
            compose.runOnUiThread { opened = null }
            compose.waitForIdle()
        }
    }
}
